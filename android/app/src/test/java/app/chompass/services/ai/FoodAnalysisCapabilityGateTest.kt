package app.chompass.services.ai

import android.app.Application
import androidx.datastore.preferences.core.edit
import app.chompass.data.Keys
import app.chompass.data.PreferencesStore
import app.chompass.models.AIProvider
import app.chompass.models.AiFeature
import app.chompass.models.AiProfile
import app.chompass.models.ServingUnitInferenceMode
import app.chompass.ui.home.EntryAnalysisPhase
import app.chompass.ui.home.FoodAnalysisProgress
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID

/**
 * Food-analysis capability gates must judge the profile the request is routed
 * to, not the active one. Each case pins an on-device active profile while the
 * Food-photos or Food-text slot points at a cloud profile (and the reverse),
 * which is exactly the setup that silently dropped constituents, disabled
 * grounded tool loops and forced heuristic serving units while the main
 * request already went to the cloud provider.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class FoodAnalysisCapabilityGateTest {
    private lateinit var server: MockWebServer
    private lateinit var prefs: PreferencesStore

    private fun chunk(text: String): String {
        val delta = JSONObject().put("content", text)
        val choice = JSONObject().put("delta", delta).put("finish_reason", "stop")
        return "data: " + JSONObject().put("choices", JSONArray().put(choice)) + "\n\n"
    }

    private fun mealJson(): String = """
        {"name":"Chicken bowl","calories":540,"protein":42.0,"carbs":60.0,"fat":0.0,
        "serving_size_grams":400.0,"emoji":"🍲","fiber":4.0,
        "constituents":[{"name":"chicken and rice","calories":540,"protein":42.0,"carbs":60.0,"fat":0.0,
        "serving_size_grams":400.0}],"unit_options":[]}
    """.trimIndent().replace("\n", "")

    private fun cloudProfile(name: String = "Cloud"): AiProfile = AiProfile(
        id = UUID.randomUUID(),
        name = name,
        provider = AIProvider.OPENROUTER,
        model = "model-a",
        baseUrl = server.url("/v1").toString(),
        createdAt = Instant.now(),
    )

    private fun onDeviceProfile(): AiProfile = AiProfile(
        id = UUID.randomUUID(),
        name = "On-device",
        provider = AIProvider.ON_DEVICE,
        createdAt = Instant.now(),
    )

    /** Analysis path: skip the second serving-unit call so each test makes one request. */
    private fun service(): FoodAnalysisService = FoodAnalysisService(
        prefs = prefs,
        okHttp = OkHttpClient(),
        keyLookup = { "key" },
        inferenceModeForTest = ServingUnitInferenceMode.GRAMS_ONLY,
    )

    /** Gate path: leave the mode to prefs so the routed-provider check actually runs. */
    private fun gateService(): FoodAnalysisService = FoodAnalysisService(
        prefs = prefs,
        okHttp = OkHttpClient(),
        keyLookup = { "key" },
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        runBlocking {
            prefs.dataStore.edit {
                it.remove(Keys.AI_PROFILES_JSON)
                it.remove(Keys.ACTIVE_AI_PROFILE_ID)
                it.remove(Keys.FALLBACK_AI_PROFILE_ID)
                AiFeature.entries.forEach { feature -> it.remove(Keys.featureAiProfileId(feature)) }
            }
            prefs.setFallbackEnabled(false)
            prefs.setMealConstituentsEnabled(true)
            prefs.setServingUnitInferenceMode(ServingUnitInferenceMode.AI_CALL)
            prefs.setAiFeaturesEnabled(true)
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
        // The DataStore is a process-wide singleton shared by every test class in
        // this JVM. Older suites configure themselves through the compat setters
        // (selectedAIProvider/customBaseUrl), which retarget the first profile of
        // that provider — leaving a mock-server profile behind would point their
        // requests at this closed port. Restore the empty store they expect.
        runBlocking {
            prefs.dataStore.edit {
                it.remove(Keys.AI_PROFILES_JSON)
                it.remove(Keys.ACTIVE_AI_PROFILE_ID)
                it.remove(Keys.FALLBACK_AI_PROFILE_ID)
                // Also restore the behaviour prefs this class writes, or a test
                // that turns constituents/mode off would leak into the next class:
                // removing the keys re-applies each setting's shipped default.
                it.remove(Keys.MEAL_CONSTITUENTS_ENABLED)
                it.remove(Keys.SERVING_UNIT_INFERENCE_MODE)
                it.remove(Keys.FALLBACK_ENABLED)
                it.remove(Keys.AI_FEATURES_ENABLED)
                AiFeature.entries.forEach { feature -> it.remove(Keys.featureAiProfileId(feature)) }
            }
        }
    }

    private suspend fun install(vararg profiles: AiProfile, active: AiProfile) {
        prefs.mutateProfiles { list -> profiles.forEach { list += it } }
        prefs.setActiveAiProfileId(active.id.toString())
    }

    // -- Grounded tool loop gate -------------------------------------------

    @Test
    fun groundedGate_activeOnDevice_photoRoutedToCloud_supportsTheLoop() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = device)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, cloud.id.toString())

        assertTrue(
            "photo requests run on the cloud profile, so the loop is available",
            service().supportsGroundedToolLoop(),
        )
    }

    @Test
    fun groundedGate_activeCloud_photoRoutedToOnDevice_disablesTheLoop() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = cloud)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, device.id.toString())

        assertFalse(
            "photo requests run on-device, so the grounded loop is not available",
            service().supportsGroundedToolLoop(),
        )
    }

    @Test
    fun groundedGate_withoutASlot_followsTheActiveProfile() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = cloud)
        assertTrue(service().supportsGroundedToolLoop())

        prefs.setActiveAiProfileId(device.id.toString())
        assertFalse(service().supportsGroundedToolLoop())
    }

    @Test
    fun groundedGate_staleSlot_fallsBackToTheActiveProfile() = runBlocking {
        val cloud = cloudProfile()
        install(cloud, active = cloud)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, UUID.randomUUID().toString())

        assertTrue(service().supportsGroundedToolLoop())
    }

    // -- Serving-unit inference gate ---------------------------------------

    @Test
    fun servingUnits_activeOnDevice_photoRoutedToCloud_usesTheAiCall() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = device)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, cloud.id.toString())

        assertEquals(
            ServingUnitInferenceMode.AI_CALL,
            gateService().servingUnitInferenceMode(AiFeature.FOOD_PHOTO),
        )
    }

    @Test
    fun servingUnits_activeCloud_photoRoutedToOnDevice_usesHeuristics() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = cloud)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, device.id.toString())

        assertEquals(
            ServingUnitInferenceMode.HEURISTIC,
            gateService().servingUnitInferenceMode(AiFeature.FOOD_PHOTO),
        )
    }

    @Test
    fun servingUnits_textSlotIsResolvedIndependentlyOfThePhotoSlot() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = device)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_TEXT, cloud.id.toString())

        assertEquals(
            ServingUnitInferenceMode.AI_CALL,
            gateService().servingUnitInferenceMode(AiFeature.FOOD_TEXT),
        )
        // The photo slot is still unset, so it follows the on-device active profile.
        assertEquals(
            ServingUnitInferenceMode.HEURISTIC,
            gateService().servingUnitInferenceMode(AiFeature.FOOD_PHOTO),
        )
    }

    @Test
    fun servingUnits_withoutASlot_followsTheActiveProfile() = runBlocking {
        val cloud = cloudProfile()
        install(cloud, active = cloud)
        assertEquals(
            ServingUnitInferenceMode.AI_CALL,
            gateService().servingUnitInferenceMode(AiFeature.FOOD_PHOTO),
        )
    }

    // -- Constituents parse gate -------------------------------------------

    @Test
    fun constituentsGate_dropsOnlyForAnOnDeviceReply() = runBlocking {
        val service = service()
        assertTrue("cloud reply keeps constituents", service.mealConstituentsRequested(AIProvider.OPENROUTER))
        assertTrue("unknown provider must not drop rows", service.mealConstituentsRequested(null))
        assertFalse("on-device reply has no constituent schema", service.mealConstituentsRequested(AIProvider.ON_DEVICE))
    }

    @Test
    fun constituentsGate_isOffWhenTheToggleIsOff() = runBlocking {
        prefs.setMealConstituentsEnabled(false)
        assertFalse(service().mealConstituentsRequested(AIProvider.OPENROUTER))
    }

    @Test
    fun photoAnalysis_activeOnDevice_routedToCloud_keepsConstituents() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = device)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_PHOTO, cloud.id.toString())
        server.enqueue(MockResponse().setBody(chunk(mealJson())))

        val result = service().analyzeFood(byteArrayOf(1, 2, 3, 4)) { }

        assertEquals(540, result.calories)
        assertEquals(1, server.requestCount)
        assertEquals(
            "the cloud reply's constituent rows must survive the parse gate",
            1,
            result.constituents.size,
        )
    }

    @Test
    fun textAnalysis_activeOnDevice_routedToCloud_keepsConstituents() = runBlocking {
        val cloud = cloudProfile()
        val device = onDeviceProfile()
        install(cloud, device, active = device)
        prefs.setFeatureAiProfileId(AiFeature.FOOD_TEXT, cloud.id.toString())
        server.enqueue(MockResponse().setBody(chunk(mealJson())))

        val result = service().analyzeText("chicken bowl") { }

        assertEquals(540, result.calories)
        assertEquals(
            "the cloud reply's constituent rows must survive the parse gate",
            1,
            result.constituents.size,
        )
    }

    // -- Privacy gate: no Open Food Facts lookup on-device ------------------

    @Test
    fun `on-device photo analysis skips the OFF barcode lookup`() = runBlocking {
        val device = onDeviceProfile()
        install(device, active = device)
        val phases = mutableListOf<FoodAnalysisProgress>()
        val service = FoodAnalysisService(
            prefs = prefs,
            callAiDelegate = { _, _, _ -> mealJson() },
            inferenceModeForTest = ServingUnitInferenceMode.GRAMS_ONLY,
        )

        service.analyzeAuto(byteArrayOf(1, 2, 3)) { phases += it }

        assertFalse(
            "on-device analysis must not reach Open Food Facts",
            phases.filterIsInstance<FoodAnalysisProgress.Phase>()
                .any { it.phase == EntryAnalysisPhase.LookingUpBarcode },
        )
    }
}
