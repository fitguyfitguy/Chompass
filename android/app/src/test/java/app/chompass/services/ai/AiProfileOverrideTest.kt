package app.chompass.services.ai

import android.app.Application
import androidx.datastore.preferences.core.edit
import app.chompass.data.FreshDataStoreRule
import app.chompass.data.PreferencesStore
import app.chompass.models.AiProfile
import app.chompass.models.AIProvider
import app.chompass.models.ServingUnitInferenceMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.Security
import java.security.cert.Certificate
import java.time.Instant
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.UUID

/**
 * One-off profile override ("Run with…" on a queue entry) + profile-keyed
 * fallback resolution: the override must dispatch the PROFILE's provider,
 * model, base URL, and per-profile API key — while the globally active
 * profile stays untouched — and the fallback must resolve through the
 * fallback slot profile (skipped entirely when it IS the active profile).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AiProfileOverrideTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private lateinit var serverA: MockWebServer
    private lateinit var serverB: MockWebServer
    private lateinit var prefs: PreferencesStore

    private lateinit var profileA: AiProfile
    private lateinit var profileB: AiProfile

    private fun chunk(text: String, finishReason: String): String {
        val delta = JSONObject().put("content", text)
        val choice = JSONObject().put("delta", delta).put("finish_reason", finishReason)
        return "data: " + JSONObject().put("choices", JSONArray().put(choice)) + "\n\n"
    }

    private fun mealJson(): String = """
        {"name":"Chicken bowl","calories":540,"protein":42.0,"carbs":60.0,"fat":0.0,
        "serving_size_grams":400.0,"emoji":"🍲","fiber":4.0,
        "constituents":[{"name":"chicken and rice","calories":540,"protein":42.0,"carbs":60.0,"fat":0.0,
        "serving_size_grams":400.0}],"unit_options":[]}
    """.trimIndent().replace("\n", "")

    private fun bodyOf(request: RecordedRequest): JSONObject = JSONObject(request.body.readUtf8())

    private fun newService(): FoodAnalysisService = FoodAnalysisService(
        prefs = prefs,
        okHttp = OkHttpClient(),
        keyLookup = { profile -> if (profile.id == profileB.id) "key-b" else "key-a" },
        inferenceModeForTest = ServingUnitInferenceMode.GRAMS_ONLY,
    )

    @Before
    fun setUp() {
        serverA = MockWebServer()
        serverB = MockWebServer()
        serverA.start()
        serverB.start()
        val context = RuntimeEnvironment.getApplication()
        prefs = PreferencesStore(context)
        runBlocking {
            prefs.dataStore.edit {
                it.remove(app.chompass.data.Keys.AI_PROFILES_JSON)
                it.remove(app.chompass.data.Keys.ACTIVE_AI_PROFILE_ID)
                it.remove(app.chompass.data.Keys.FALLBACK_AI_PROFILE_ID)
            }
            profileA = AiProfile(
                id = UUID.randomUUID(),
                name = "Primary A",
                provider = AIProvider.OPENROUTER,
                model = "model-a",
                baseUrl = serverA.url("/v1").toString(),
                createdAt = Instant.now(),
            )
            profileB = AiProfile(
                id = UUID.randomUUID(),
                name = "Override B",
                provider = AIProvider.OPENROUTER,
                model = "model-b",
                baseUrl = serverB.url("/v1").toString(),
                createdAt = Instant.now(),
            )
            prefs.mutateProfiles {
                it += profileA
                it += profileB
            }
            prefs.setActiveAiProfileId(profileA.id.toString())
            prefs.setFallbackAiProfileId(null)
            prefs.setFallbackEnabled(false)
            prefs.setMealConstituentsEnabled(true)
        }
    }

    @After
    fun tearDown() {
        serverA.shutdown()
        serverB.shutdown()
    }

    @Test
    fun override_dispatchesProfileModelUrlAndKey() = runBlocking {
        serverB.enqueue(MockResponse().setBody(chunk(mealJson(), "stop")))

        val result = newService().analyzeFood(
            byteArrayOf(1, 2, 3, 4),
            profileOverride = profileB,
        ) { }

        assertEquals(540, result.calories)
        // The override profile's endpoint served the call; the active profile's did not.
        assertEquals(1, serverB.requestCount)
        assertEquals(0, serverA.requestCount)
        val request = serverB.takeRequest()
        assertEquals("Bearer key-b", request.getHeader("Authorization"))
        assertEquals("model-b", bodyOf(request).getString("model"))
        // One-off override: the globally active profile is untouched.
        assertEquals(profileA.id, prefs.activeAiProfile.first()?.id)
    }

    @Test
    fun fallback_skippedWhenFallbackSlotIsTheActiveProfile() = runBlocking {
        prefs.setFallbackEnabled(true)
        prefs.setFallbackAiProfileId(profileA.id.toString())
        serverA.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"boom"}}"""))

        val error = runCatching { newService().analyzeFood(byteArrayOf(1, 2, 3, 4)) { } }.exceptionOrNull()

        assertTrue("error propagates without a fallback retry", error is AiError.Api)
        assertEquals(1, serverA.requestCount)
        assertEquals(0, serverB.requestCount)
    }

    @Test
    fun fallback_usesFallbackProfileUrlAndKey() = runBlocking {
        prefs.setFallbackEnabled(true)
        prefs.setFallbackAiProfileId(profileB.id.toString())
        serverA.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"boom"}}"""))
        serverB.enqueue(MockResponse().setBody(chunk(mealJson(), "stop")))

        val result = newService().analyzeFood(byteArrayOf(1, 2, 3, 4)) { }

        assertEquals(540, result.calories)
        assertEquals(1, serverA.requestCount)
        assertEquals(1, serverB.requestCount)
        val request = serverB.takeRequest()
        assertEquals("Bearer key-b", request.getHeader("Authorization"))
        assertEquals("model-b", bodyOf(request).getString("model"))
    }

    @Test
    fun fallback_skippedWhenAiWasSwitchedOffDuringThePrimaryCall() = runBlocking {
        prefs.setFallbackEnabled(true)
        prefs.setFallbackAiProfileId(profileB.id.toString())
        val switchOff = OkHttpClient.Builder().addInterceptor { chain ->
            chain.proceed(chain.request()).also { runBlocking { prefs.setAiFeaturesEnabled(false) } }
        }.build()
        val service = FoodAnalysisService(
            prefs = prefs,
            okHttp = switchOff,
            keyLookup = { "key" },
            inferenceModeForTest = ServingUnitInferenceMode.GRAMS_ONLY,
        )
        serverA.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"boom"}}"""))
        serverB.enqueue(MockResponse().setBody(chunk(mealJson(), "stop")))

        val error = runCatching { service.analyzeFood(byteArrayOf(1, 2, 3, 4)) { } }.exceptionOrNull()

        assertEquals(AiError.Disabled, error)
        assertEquals(1, serverA.requestCount)
        assertEquals("nothing may leave after the switch", 0, serverB.requestCount)
    }

    @Test
    fun override_doesNotFallBackToGlobalFallback() = runBlocking {
        prefs.setFallbackEnabled(true)
        prefs.setFallbackAiProfileId(profileA.id.toString())
        serverB.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"boom"}}"""))
        serverA.enqueue(MockResponse().setBody(chunk(mealJson(), "stop")))

        val error = runCatching {
            newService().analyzeFood(
                byteArrayOf(1, 2, 3, 4),
                profileOverride = profileB,
            ) { }
        }.exceptionOrNull()

        assertTrue("override failure must not fall through to the fallback profile", error is AiError.Api)
        assertEquals(1, serverB.requestCount)
        assertEquals(0, serverA.requestCount)
    }

    private class Sent(val body: JSONObject, val readTimeoutMillis: Int)

    /** Offline client: the primary answers 400, every other host answers a meal in [reply] shape. */
    private fun offlineClient(sent: MutableList<Sent>, reply: String, delayMillis: Long = 0): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            sent += Sent(JSONObject(Buffer().also { request.body!!.writeTo(it) }.readUtf8()), chain.readTimeoutMillis())
            if (delayMillis > 0) Thread.sleep(delayMillis)
            val primary = request.url.host == PRIMARY_HOST
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (primary) 400 else 200).message("test")
                .body((if (primary) """{"error":{"message":"boom"}}""" else reply).toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

    private suspend fun installFallback(primary: AiProfile, fallback: AiProfile) {
        prefs.mutateProfiles {
            it.clear()
            it += primary
            it += fallback
        }
        prefs.setActiveAiProfileId(primary.id.toString())
        prefs.setFallbackAiProfileId(fallback.id.toString())
        prefs.setFallbackEnabled(true)
    }

    private fun offlineService(client: OkHttpClient) = FoodAnalysisService(
        prefs = prefs,
        okHttp = client,
        keyLookup = { "key" },
        inferenceModeForTest = ServingUnitInferenceMode.GRAMS_ONLY,
    )

    @Test
    fun fallback_usesItsOwnCapTimeoutAndEffort() = withFakeUserCaStore {
        runBlocking {
            installFallback(
                primary = profileA.copy(baseUrl = "https://$PRIMARY_HOST/v1", readTimeoutSeconds = 30, reasoningEffort = "high"),
                fallback = profileB.copy(
                    provider = AIProvider.CUSTOM_OPENAI,
                    baseUrl = "https://fallback.example.test/v1",
                    readTimeoutSeconds = 300,
                    reasoningEffort = "disabled",
                ),
            )
            val sent = mutableListOf<Sent>()

            val result = offlineService(offlineClient(sent, chunk(mealJson(), "stop"))).analyzeFood(byteArrayOf(1, 2, 3, 4)) { }

            assertEquals(540, result.calories)
            assertEquals(2, sent.size)
            assertEquals("high", sent[0].body.getJSONObject("reasoning").getString("effort"))
            assertEquals(16384, sent[0].body.getInt("max_tokens"))
            assertEquals("none", sent[1].body.getString("reasoning_effort"))
            assertEquals(4096, sent[1].body.getInt("max_tokens"))
            assertEquals(300_000, sent[1].readTimeoutMillis)
        }
    }

    @Test
    fun fallback_usesItsOwnWebSearch() = runBlocking {
        installFallback(
            primary = profileA.copy(baseUrl = "https://$PRIMARY_HOST/v1", geminiGoogleSearch = false),
            fallback = profileB.copy(provider = AIProvider.GEMINI, model = null, baseUrl = null, geminiGoogleSearch = true),
        )
        val sent = mutableListOf<Sent>()
        val part = JSONObject().put("text", mealJson())
        val content = JSONObject().put("parts", JSONArray().put(part))
        val candidate = JSONObject().put("content", content).put("finishReason", "STOP")
        val reply = "data: " + JSONObject().put("candidates", JSONArray().put(candidate)) + "\n\n"

        offlineService(offlineClient(sent, reply)).analyzeFood(byteArrayOf(1, 2, 3, 4)) { }

        assertEquals(2, sent.size)
        assertTrue(sent[1].body.toString(), sent[1].body.has("tools"))
    }

    /** Virtual time jumps straight to the watchdog, so the clock reads its length. */
    @Test
    fun watchdog_coversTheFallbackProfilesTimeout() = withFakeUserCaStore {
        runTest {
            installFallback(
                primary = profileA.copy(baseUrl = "https://$PRIMARY_HOST/v1", readTimeoutSeconds = 30),
                fallback = profileB.copy(
                    provider = AIProvider.CUSTOM_OPENAI,
                    baseUrl = "https://fallback.example.test/v1",
                    readTimeoutSeconds = 900,
                ),
            )
            val client = offlineClient(mutableListOf(), chunk(mealJson(), "stop"), delayMillis = 500)

            val error = runCatching { offlineService(client).analyzeFood(byteArrayOf(1, 2, 3, 4)) { } }.exceptionOrNull()

            assertEquals(AiError.Timeout, error)
            assertEquals(1_800_000L, currentTime)
        }
    }

    /** Custom endpoints read AndroidCAStore, which Robolectric lacks: register an empty one. */
    private fun withFakeUserCaStore(block: () -> Unit) {
        val provider = FakeCaProvider()
        Security.addProvider(provider)
        try {
            block()
        } finally {
            Security.removeProvider(provider.name)
        }
    }

    private class FakeCaProvider : Provider("ChompassTestCa", 1.0, "") {
        init {
            put("KeyStore.AndroidCAStore", EmptyKeyStore::class.java.name)
        }
    }

    class EmptyKeyStore : KeyStoreSpi() {
        override fun engineGetKey(alias: String?, password: CharArray?): Key? = null
        override fun engineGetCertificateChain(alias: String?): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String?): Certificate? = null
        override fun engineGetCreationDate(alias: String?): Date? = null
        override fun engineSetKeyEntry(alias: String?, key: Key?, password: CharArray?, chain: Array<out Certificate>?) = Unit
        override fun engineSetKeyEntry(alias: String?, key: ByteArray?, chain: Array<out Certificate>?) = Unit
        override fun engineSetCertificateEntry(alias: String?, cert: Certificate?) = Unit
        override fun engineDeleteEntry(alias: String?) = Unit
        override fun engineAliases(): Enumeration<String> = Collections.emptyEnumeration()
        override fun engineContainsAlias(alias: String?): Boolean = false
        override fun engineSize(): Int = 0
        override fun engineIsKeyEntry(alias: String?): Boolean = false
        override fun engineIsCertificateEntry(alias: String?): Boolean = false
        override fun engineGetCertificateAlias(cert: Certificate?): String? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
    }

    private companion object {
        const val PRIMARY_HOST = "primary.example.test"
    }
}
