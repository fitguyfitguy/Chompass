package app.chompass.services.ai

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import app.chompass.data.Keys
import app.chompass.data.PreferencesStore
import app.chompass.models.AIProvider
import app.chompass.models.AiFeature
import app.chompass.models.AiProfile
import app.chompass.models.ServingUnitInferenceMode
import app.chompass.services.ondevice.ModelCatalog
import app.chompass.services.ondevice.ModelDownloadManager
import app.chompass.services.ondevice.OnDeviceLlmEngine
import app.chompass.services.ondevice.OnDeviceLlmGateway
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/**
 * End-to-end fallback: the primary leg fails on the wire, the fallback leg
 * produces the reply, and the parse-time constituents gate must follow the
 * provider that actually answered. Both directions run through the real
 * `dispatch()` chain — a MockWebServer for the cloud leg and a fake LiteRT
 * engine for the on-device leg.
 *
 * These are deliberately not direct gate calls: the point is that
 * `EntryAttemptState.provider` is written on the fallback path and read back by
 * `parseEntryFood`, which a unit test of the gate alone cannot prove.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class FallbackProviderCapabilityTest {
    private lateinit var server: MockWebServer
    private lateinit var prefs: PreferencesStore
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private class FakeEngine(private val reply: String) : OnDeviceLlmEngine {
        var visionCalls = 0
        override val visionEnabled: Boolean = true
        override suspend fun ensureLoaded(): Long = 0L
        override suspend fun generate(systemPrompt: String, userPrompt: String): String =
            error("photo analysis never sends text-only calls")
        override suspend fun generateWithImage(userPrompt: String, imageBytes: ByteArray, systemPrompt: String): String {
            visionCalls++
            return reply
        }
        override fun close() = Unit
    }

    /** Reply carries constituents even though the on-device schema asks for none. */
    private fun mealWithConstituents(): String = """
        {"name":"Chicken bowl","calories":540,"protein":42.0,"carbs":60.0,"fat":0.0,
        "serving_size_grams":400.0,"emoji":"🍲",
        "constituents":[{"name":"chicken and rice","calories":540,"protein":42.0,"carbs":60.0,
        "fat":0.0,"serving_size_grams":400.0}],"unit_options":[]}
    """.trimIndent().replace("\n", "")

    private fun chunk(text: String): String {
        val delta = JSONObject().put("content", text)
        val choice = JSONObject().put("delta", delta).put("finish_reason", "stop")
        return "data: " + JSONObject().put("choices", JSONArray().put(choice)) + "\n\n"
    }

    private fun cloudProfile(name: String = "Cloud"): AiProfile = AiProfile(
        id = UUID.randomUUID(),
        name = name,
        provider = AIProvider.OPENROUTER,
        model = "model-a",
        baseUrl = server.url("/v1").toString(),
        createdAt = Instant.now(),
    )

    private fun onDeviceProfile(model: String = ModelCatalog.E2B.modelId): AiProfile = AiProfile(
        id = UUID.randomUUID(),
        name = "On-device",
        provider = AIProvider.ON_DEVICE,
        model = model,
        createdAt = Instant.now(),
    )

    @Before
    fun setUp() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "x86_64"))
        server = MockWebServer()
        server.start()
        prefs = PreferencesStore(app)
        runBlocking {
            prefs.dataStore.edit {
                it.remove(Keys.AI_PROFILES_JSON)
                it.remove(Keys.ACTIVE_AI_PROFILE_ID)
                it.remove(Keys.FALLBACK_AI_PROFILE_ID)
                it.remove(Keys.MEAL_CONSTITUENTS_ENABLED)
                it.remove(Keys.FALLBACK_ENABLED)
                it.remove(Keys.AI_FEATURES_ENABLED)
                AiFeature.entries.forEach { feature -> it.remove(Keys.featureAiProfileId(feature)) }
            }
            prefs.setAiFeaturesEnabled(true)
            prefs.setMealConstituentsEnabled(true)
        }
        // isDownloaded() only checks existence — stub files suffice (no native load).
        listOf(ModelCatalog.E2B, ModelCatalog.E4B).forEach { stubModel(it) }
    }

    @After
    fun tearDown() {
        server.shutdown()
        File(app.filesDir, "models").deleteRecursively()
        runBlocking {
            prefs.dataStore.edit {
                it.remove(Keys.AI_PROFILES_JSON)
                it.remove(Keys.ACTIVE_AI_PROFILE_ID)
                it.remove(Keys.FALLBACK_AI_PROFILE_ID)
                it.remove(Keys.MEAL_CONSTITUENTS_ENABLED)
                it.remove(Keys.FALLBACK_ENABLED)
                it.remove(Keys.AI_FEATURES_ENABLED)
                AiFeature.entries.forEach { feature -> it.remove(Keys.featureAiProfileId(feature)) }
            }
        }
    }

    private fun stubModel(entry: app.chompass.services.ondevice.OnDeviceModelEntry) {
        val file = ModelDownloadManager(app).modelFile(entry)
        file.parentFile?.mkdirs()
        if (!file.exists()) file.writeBytes(byteArrayOf(1))
    }

    /** Free-memory shape the gateway's vision preflight reads. */
    private fun setMemory(totalBytes: Long, availBytes: Long) {
        val mem = ActivityManager.MemoryInfo().apply {
            totalMem = totalBytes
            availMem = availBytes
        }
        shadowOf(app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).setMemoryInfo(mem)
    }

    private fun service(gateway: OnDeviceLlmGateway): FoodAnalysisService = FoodAnalysisService(
        prefs = prefs,
        okHttp = OkHttpClient(),
        onDeviceGateway = gateway,
        onDeviceModelDownloaded = { true },
        keyLookup = { "key" },
        inferenceModeForTest = ServingUnitInferenceMode.GRAMS_ONLY,
    )

    private suspend fun install(vararg profiles: AiProfile, active: AiProfile) {
        prefs.mutateProfiles { list -> profiles.forEach { list += it } }
        prefs.setActiveAiProfileId(active.id.toString())
        prefs.setFallbackEnabled(true)
    }

    @Test
    fun cloudPrimaryFails_onDeviceFallbackAnswers_dropsConstituents() = runBlocking {
        setMemory(totalBytes = 16L * 1024 * 1024 * 1024, availBytes = 8L * 1024 * 1024 * 1024)
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = cloud)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, cloud.id.toString())
        prefs.setFallbackAiProfileId(device.id.toString())
        // 400 is not retried by RetryPolicy and is fallback-eligible.
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"primary down"}}"""))

        val engine = FakeEngine(mealWithConstituents())
        val gateway = OnDeviceLlmGateway(app, prefs, engineFactory = { _, _, _, _ -> engine })

        val result = service(gateway).analyzeFood(byteArrayOf(1, 2, 3, 4)) { }

        assertEquals("the fallback leg must have produced the reply", 1, engine.visionCalls)
        assertEquals(1, server.requestCount)
        assertEquals(540, result.calories)
        assertTrue(
            "the on-device fallback answered, so its reply's constituents are dropped",
            result.constituents.isEmpty(),
        )
    }

    @Test
    fun onDevicePrimaryFails_cloudFallbackAnswers_keepsConstituents() = runBlocking {
        // Far below any model's vision preflight → primary on-device leg fails.
        setMemory(totalBytes = 8L * 1024 * 1024 * 1024, availBytes = 128L * 1024 * 1024)
        val device = onDeviceProfile()
        val cloud = cloudProfile()
        install(cloud, device, active = device)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, device.id.toString())
        prefs.setFallbackAiProfileId(cloud.id.toString())
        server.enqueue(MockResponse().setBody(chunk(mealWithConstituents())))

        val engine = FakeEngine(mealWithConstituents())
        val gateway = OnDeviceLlmGateway(app, prefs, engineFactory = { _, _, _, _ -> engine })

        val result = service(gateway).analyzeFood(byteArrayOf(1, 2, 3, 4)) { }

        assertEquals("the exhausted on-device leg must not generate", 0, engine.visionCalls)
        assertEquals(1, server.requestCount)
        assertEquals(540, result.calories)
        assertEquals(
            "the cloud fallback answered, so its constituents must survive",
            1,
            result.constituents.size,
        )
    }

    @Test
    fun sameModelOnAnotherServer_fallsBack() = runBlocking {
        val second = MockWebServer()
        second.start()
        try {
            val primary = cloudProfile()
            val fallback = cloudProfile("Second server").copy(baseUrl = second.url("/v1").toString())
            install(primary, fallback, active = primary)
            prefs.setFallbackAiProfileId(fallback.id.toString())
            server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"primary down"}}"""))
            second.enqueue(MockResponse().setBody(chunk(mealWithConstituents())))

            val result = service(OnDeviceLlmGateway(app, prefs)).analyzeFood(byteArrayOf(1, 2, 3, 4)) { }

            assertEquals(540, result.calories)
            assertEquals(1, server.requestCount)
            assertEquals(1, second.requestCount)
        } finally {
            second.shutdown()
        }
    }

    @Test
    fun sameModelOnTheSameServer_isNotRetried() = runBlocking {
        val primary = cloudProfile()
        // Same address typed with a trailing slash.
        val fallback = cloudProfile("Twin").copy(baseUrl = server.url("/v1/").toString())
        install(primary, fallback, active = primary)
        prefs.setFallbackAiProfileId(fallback.id.toString())
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"primary down"}}"""))

        val error = runCatching {
            service(OnDeviceLlmGateway(app, prefs)).analyzeFood(byteArrayOf(1, 2, 3, 4)) { }
        }.exceptionOrNull()

        assertTrue(error is AiError.Api)
        assertEquals(1, server.requestCount)
    }
}
