package app.chompass.services.ondevice

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.util.Log
import app.chompass.data.FreshDataStoreRule
import app.chompass.data.PreferencesStore
import app.chompass.models.AIProvider
import app.chompass.services.ai.AiError
import app.chompass.services.ai.ON_DEVICE_LLM_TAG
import com.google.ai.edge.litertlm.Backend
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild
import org.robolectric.shadows.ShadowLog

/**
 * #46 gateway behavior: GPU→CPU retry, no retry for vision, and the
 * defensive E4B→E2B resolution on sub-E4B devices.
 *
 * The LiteRT-LM native libs are never touched — [OnDeviceLlmGateway] gets a
 * fake [OnDeviceLlmEngine] via its engineFactory seam.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OnDeviceLlmGatewayTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private lateinit var prefs: PreferencesStore
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        // Robolectric reports armeabi-v7a; the app only supports arm64-v8a /
        // x86_64, so the capability gate would reject every model. Override so
        // the E4B-vs-E2B tests exercise real capability logic.
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a", "x86_64"))
        prefs = PreferencesStore(app)
        runBlocking {
            prefs.setSelectedAIProvider(AIProvider.ON_DEVICE)
            prefs.setSelectedAIModel(ModelCatalog.E2B.modelId)
        }
        // isDownloaded() only checks existence — a stub file suffices (no native load).
        File(app.filesDir, "models").apply { mkdirs() }
            .let { File(it, ModelCatalog.E2B.filename).writeText("stub") }
    }

    @After
    fun tearDown() {
        File(app.filesDir, "models").deleteRecursively()
        runBlocking { prefs.setSelectedAIProvider(AIProvider.GEMINI) }
    }

    private fun setMemoryInfo(totalMem: Long, availMem: Long, lowMemory: Boolean = false) {
        val mem = ActivityManager.MemoryInfo().apply {
            this.totalMem = totalMem
            this.availMem = availMem
            this.lowMemory = lowMemory
        }
        shadowOf(app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).setMemoryInfo(mem)
    }

    /** Vision preflight: availMem ≥ model size + 1.5 GiB headroom. */
    private fun withEnoughFreeMemoryForVision() =
        setMemoryInfo(8L * GB, ModelCatalog.E2B.sizeBytes + 4_000L * MB)

    /** Engine-load preflight: availMem ≥ model size + 512 MiB headroom. */
    private fun withEnoughFreeMemoryForLoad() =
        setMemoryInfo(8L * GB, ModelCatalog.E2B.sizeBytes + 1_000L * MB)

    private class FakeEngine(
        override val visionEnabled: Boolean,
        private val failures: MutableList<Throwable>,
    ) : OnDeviceLlmEngine {
        var closed = false
        var loaded = false
        override suspend fun ensureLoaded(): Long {
            if (failures.isNotEmpty()) throw failures.removeAt(0)
            loaded = true
            return 42L
        }
        override suspend fun generate(systemPrompt: String, userPrompt: String): String = """{"ok":true}"""
        override suspend fun generateWithImage(userPrompt: String, imageBytes: ByteArray, systemPrompt: String): String = """{"ok":true}"""
        override fun close() { closed = true }
    }

    private fun gateway(
        failures: List<Throwable>,
        engines: MutableList<FakeEngine>,
        backends: MutableList<Backend>,
        modelPaths: MutableList<String>,
    ): OnDeviceLlmGateway {
        val remaining = failures.toMutableList()
        return OnDeviceLlmGateway(
            context = app,
            prefs = prefs,
            engineFactory = { modelPath, _, backend, vision ->
                modelPaths += modelPath
                backends += backend
                FakeEngine(vision, remaining).also { engines += it }
            },
        )
    }

    @Test
    fun gpuInitFailure_retriesOnceOnCpu_forText() = runBlocking {
        withEnoughFreeMemoryForLoad()
        val engines = mutableListOf<FakeEngine>()
        val backends = mutableListOf<Backend>()
        val paths = mutableListOf<String>()
        val g = gateway(listOf(IllegalStateException("OpenCL init failed")), engines, backends, paths)

        val out = g.generate("sys", "user")

        assertEquals("""{"ok":true}""", out)
        assertEquals("GPU first, then CPU fallback", 2, backends.size)
        assertTrue("first attempt must be GPU", backends[0] is Backend.GPU)
        assertTrue("fallback must be CPU", backends[1] is Backend.CPU)
        assertEquals(2, engines.size)
        assertTrue("failed GPU engine must be closed", engines[0].closed)
        assertTrue("CPU engine must be loaded", engines[1].loaded)
        assertTrue(g.isLoaded)
    }

    @Test
    fun gpuInitFailure_isNotRetried_forVision() = runBlocking {
        withEnoughFreeMemoryForVision()
        val engines = mutableListOf<FakeEngine>()
        val backends = mutableListOf<Backend>()
        val paths = mutableListOf<String>()
        val g = gateway(listOf(IllegalStateException("OpenCL init failed")), engines, backends, paths)

        try {
            g.generateWithImage("user", byteArrayOf(1, 2, 3))
            fail("expected AiError.OnDeviceEngineInit")
        } catch (e: AiError.OnDeviceEngineInit) {
            // expected — vision never retries on CPU (upstream #2056)
        }
        assertEquals("vision must not retry on CPU", 1, backends.size)
        assertTrue(backends[0] is Backend.GPU)
        assertEquals(1, engines.size)
        assertTrue(engines[0].closed)
    }

    @Test
    fun visionInitFailure_logsEngineInitFailed_andThrowsOnDeviceEngineInit() = runBlocking {
        withEnoughFreeMemoryForVision()
        ShadowLog.clear()
        val engines = mutableListOf<FakeEngine>()
        val backends = mutableListOf<Backend>()
        val paths = mutableListOf<String>()
        val g = gateway(listOf(IllegalStateException("OpenCL init failed")), engines, backends, paths)

        try {
            g.generateWithImage("user", byteArrayOf(1, 2, 3))
            fail("expected AiError.OnDeviceEngineInit")
        } catch (e: AiError.OnDeviceEngineInit) {
            // expected — vision never retries on CPU (upstream #2056)
        }

        val failureLog = ShadowLog.getLogs().single {
            it.type == Log.ERROR && it.tag == ON_DEVICE_LLM_TAG && it.msg.contains("phase=engineInit_failed")
        }
        assertTrue(failureLog.msg.contains("backend=gpu"))
        assertTrue(failureLog.msg.contains("vision=true"))
        assertTrue(failureLog.msg.contains("model=${ModelCatalog.E2B.modelId}"))
        assertTrue(failureLog.msg.contains("err=IllegalStateException"))
        assertTrue(failureLog.msg.contains("msg=OpenCL init failed"))
        assertTrue(failureLog.throwable is IllegalStateException)
    }

    @Test
    fun visionPreflight_rejectsWhenFreeMemoryIsLow() = runBlocking {
        setMemoryInfo(8L * GB, availMem = ModelCatalog.E2B.sizeBytes + 100L * MB)
        val g = gateway(emptyList(), mutableListOf(), mutableListOf(), mutableListOf())

        try {
            g.generateWithImage("user", byteArrayOf(1, 2, 3))
            fail("expected AiError.OnDeviceLowMemory")
        } catch (e: AiError.OnDeviceLowMemory) {
            // expected — catchable, not an OS kill
        }
    }

    /** Text load gate: loading maps the weights into RSS (≈ model size), so
     *  below size + 512 MiB availMem the engine must be refused with a
     *  catchable error instead of thrashing the device's swap. */
    @Test
    fun loadPreflight_rejectsWhenFreeMemoryIsLow_forText() = runBlocking {
        setMemoryInfo(8L * GB, availMem = ModelCatalog.E2B.sizeBytes + 100L * MB)
        val engines = mutableListOf<FakeEngine>()
        val g = gateway(emptyList(), engines, mutableListOf(), mutableListOf())

        try {
            g.generate("sys", "user")
            fail("expected AiError.OnDeviceLowMemory")
        } catch (e: AiError.OnDeviceLowMemory) {
            // expected — the load must never start on a starved device
        }
        assertTrue("no engine may be created when the load is refused", engines.isEmpty())
        assertTrue(!g.isLoaded)
    }

    @Test
    fun persistedE4B_onSubE4BDevice_resolvesToE2B() = runBlocking {
        // 6 GB-class device (≈5.5 GiB usable): above E2B floor, below E4B floor.
        setMemoryInfo(totalMem = (5.5 * GB).toLong(), availMem = (5.5 * GB).toLong())
        prefs.setSelectedAIModel(ModelCatalog.E4B.modelId)

        val engines = mutableListOf<FakeEngine>()
        val backends = mutableListOf<Backend>()
        val paths = mutableListOf<String>()
        val g = gateway(emptyList(), engines, backends, paths)

        g.generate("sys", "user")

        assertEquals("exactly one engine — for E2B", 1, engines.size)
        assertTrue("must load the E2B file, not E4B", paths.single().endsWith(ModelCatalog.E2B.filename))
        assertTrue(engines[0].loaded)
    }

    /** Codeberg #54: the dispatcher's leg passes an explicit model id (primary
     *  or fallback) — the gateway must honor it instead of re-resolving the
     *  Settings-selected primary, or an on-device fallback would re-attempt
     *  the same model. */
    @Test
    fun explicitModelId_loadsThatModel_overridingPrefSelection() = runBlocking {
        // prefs selected = E2B (setUp); an explicit E4B request must load E4B.
        setMemoryInfo(totalMem = 8L * GB, availMem = ModelCatalog.E4B.sizeBytes + 1_000L * MB)
        stubModel(ModelCatalog.E4B)
        val engines = mutableListOf<FakeEngine>()
        val paths = mutableListOf<String>()
        val g = gateway(emptyList(), engines, mutableListOf(), paths)

        g.generate("sys", "user", modelId = ModelCatalog.E4B.modelId)

        assertEquals("exactly one engine — for E4B", 1, engines.size)
        assertTrue("must load the E4B file, not the pref-selected E2B", paths.single().endsWith(ModelCatalog.E4B.filename))
        assertTrue(engines[0].loaded)
    }

    /** #54 repro at gateway level: prefs primary = E4B, free memory fits E2B
     *  vision but not E4B vision. The fallback leg passes the E2B model id, so
     *  the call must succeed on E2B instead of re-failing the E4B preflight. */
    @Test
    fun visionWithExplicitFallbackModel_succeeds_whenPrimaryWouldOom() = runBlocking {
        prefs.setSelectedAIModel(ModelCatalog.E4B.modelId)
        setMemoryInfo(totalMem = 8L * GB, availMem = ModelCatalog.E2B.sizeBytes + 2_000L * MB)
        stubModel(ModelCatalog.E4B)
        stubModel(ModelCatalog.E2B)
        val engines = mutableListOf<FakeEngine>()
        val backends = mutableListOf<Backend>()
        val paths = mutableListOf<String>()
        val g = gateway(emptyList(), engines, backends, paths)

        val out = g.generateWithImage("user", byteArrayOf(1, 2, 3), modelId = ModelCatalog.E2B.modelId)

        assertEquals("""{"ok":true}""", out)
        assertEquals("exactly one engine — the fallback E2B", 1, engines.size)
        assertTrue("must load the E2B file, not E4B", paths.single().endsWith(ModelCatalog.E2B.filename))
        assertTrue(engines[0].loaded)
    }

    /** The other half of #54: without a fallback model, the same memory state
     *  must reject the E4B primary with the catchable low-memory error. */
    @Test
    fun visionPreflight_rejectsE4B_whenFreeMemoryTooLowForE4B() = runBlocking {
        prefs.setSelectedAIModel(ModelCatalog.E4B.modelId)
        // #46-scaled headroom: 8 GiB total → ≈0.8 GiB, so E4B vision needs
        // ≈4.5 GiB while E2B vision needs ≈3.4 GiB; ≈3.85 GiB free rejects
        // only the E4B primary.
        setMemoryInfo(totalMem = 8L * GB, availMem = ModelCatalog.E2B.sizeBytes + 1_200L * MB)
        stubModel(ModelCatalog.E4B)
        val g = gateway(emptyList(), mutableListOf(), mutableListOf(), mutableListOf())

        try {
            g.generateWithImage("user", byteArrayOf(1, 2, 3))
            fail("expected AiError.OnDeviceLowMemory")
        } catch (e: AiError.OnDeviceLowMemory) {
            // expected — the preflight blocks E4B vision on this memory state
        }
    }

    @Test
    fun `vision call on a resident engine does not charge the model size again`() = runBlocking {
        withEnoughFreeMemoryForVision()
        val engines = mutableListOf<FakeEngine>()
        val g = gateway(emptyList(), engines, mutableListOf(), mutableListOf())
        g.generateWithImage("p", byteArrayOf(1), "s")
        // Below model size + headroom, above the headroom alone: only a resident
        // engine passes, which is the #208 second-photo case.
        setMemoryInfo(8L * GB, 600L * MB)
        g.generateWithImage("p", byteArrayOf(1), "s")
        assertEquals(1, engines.size)
    }

    @Test
    fun `text call on a resident engine does not charge the model size again`() = runBlocking {
        withEnoughFreeMemoryForLoad()
        val engines = mutableListOf<FakeEngine>()
        val g = gateway(emptyList(), engines, mutableListOf(), mutableListOf())
        g.generate("s", "p")
        setMemoryInfo(8L * GB, 500L * MB)
        g.generate("s", "p")
        assertEquals(1, engines.size)
    }

    private fun stubModel(entry: OnDeviceModelEntry) {
        val file = File(app.filesDir, "models")
        file.mkdirs()
        val target = File(file, entry.filename)
        if (!target.exists()) target.writeText("stub")
    }

    private companion object {
        const val MB = 1024L * 1024
        const val GB = 1024L * MB
    }
}
