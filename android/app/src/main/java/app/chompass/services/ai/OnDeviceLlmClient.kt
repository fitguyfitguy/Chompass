package app.chompass.services.ai

import android.util.Log
import app.chompass.services.ondevice.OnDeviceLlmEngine
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ToolSet
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shared log tag for the on-device LLM smoke test harness. */
const val ON_DEVICE_LLM_TAG = "FudOnDeviceLlm"

/** [Message.contents] is a list of [Content] parts; concatenates only the text parts. */
fun Message.plainText(): String =
    contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

/**
 * Wrapper around Google AI Edge's LiteRT-LM engine. Used both by the debug
 * smoke test ([app.chompass.services.OnDeviceLlmSmokeTest]) and,
 * in production, by [app.chompass.services.ondevice.OnDeviceLlmGateway]
 * for the [app.chompass.models.AIProvider.ON_DEVICE] dispatch
 * path (Tier A text; Tier B image; tool-calling stays debug/experimental).
 */
class OnDeviceLlmClient(
    private val modelPath: String,
    private val cacheDir: String,
    private val backend: Backend = Backend.GPU(),
    private val enableMtp: Boolean = false,
    private val enableVision: Boolean = false,
) : OnDeviceLlmEngine {
    val backendName: String get() = backend.name
    override val visionEnabled: Boolean get() = enableVision

    private var engine: Engine? = null

    /** Loads the model on first call; a no-op (returns 0) if already loaded. Returns load time in ms. */
    override suspend fun ensureLoaded(): Long = withContext(Dispatchers.Default) {
        if (engine != null) return@withContext 0L
        val start = System.nanoTime()
        val config = EngineConfig(
            modelPath = modelPath,
            backend = backend,
            visionBackend = if (enableVision) Backend.GPU() else null,
            cacheDir = cacheDir,
        )
        Log.i(
            ON_DEVICE_LLM_TAG,
            "op=ondevice_llm phase=engineInit_begin backend=$backendName mtp=$enableMtp " +
                "vision=$enableVision visionBackend=${if (enableVision) "gpu" else "none"} " +
                "note=gpu_cold_init_may_take_several_minutes"
        )
        try {
            if (backend is Backend.GPU && enableMtp) {
                enableGpuMtpIfAvailable()
            }
            coroutineScope {
                val heartbeat = launch {
                    var tick = 0
                    while (isActive) {
                        delay(15_000)
                        tick++
                        val elapsedMs = (System.nanoTime() - start) / 1_000_000
                        Log.i(
                            ON_DEVICE_LLM_TAG,
                            "op=ondevice_llm phase=engineInit_waiting backend=$backendName tick=$tick elapsedMs=$elapsedMs"
                        )
                    }
                }
                try {
                    val loaded = Engine(config)
                    loaded.initialize()
                    engine = loaded
                } finally {
                    heartbeat.cancel()
                }
            }
        } catch (e: Throwable) {
            Log.e(
                ON_DEVICE_LLM_TAG,
                "op=ondevice_llm phase=engineInit_failed backend=$backendName vision=$enableVision " +
                    "visionBackend=${if (enableVision) "gpu" else "none"} " +
                    "err=${e::class.java.simpleName} msg=${e.message} " +
                    "cause=${e.cause?.let { "${it::class.java.simpleName}: ${it.message}" }}",
                e,
            )
            throw IllegalStateException("LiteRT-LM engine init failed (backend=$backendName): ${e.message}", e)
        }
        val loadMs = (System.nanoTime() - start) / 1_000_000
        Log.i(ON_DEVICE_LLM_TAG, "op=ondevice_llm phase=engineInit backend=$backendName cacheDir=$cacheDir ms=$loadMs")
        loadMs
    }
    /** #68: raise the output cap now that 0.16.1+ exposes it; low temperature for JSON. Double the cap when MTP is on (#2816). */
    private fun entryConversationConfig(systemPrompt: String) = ConversationConfig(
        systemInstruction = Contents.of(systemPrompt),
        samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.1),
        maxOutputToken = if (enableMtp) 4096 else 2048,
    )

    /** Single-shot prompt/response, no tool calling. Used for Tier A (`analyzeText`) scenarios. */
    override suspend fun generate(systemPrompt: String, userPrompt: String): String = withContext(Dispatchers.Default) {
        val active = engine ?: error("Engine not initialized — call ensureLoaded() first")
        active.createConversation(
            entryConversationConfig(systemPrompt),
        ).use { conversation -> conversation.sendMessage(userPrompt).plainText() }
    }

    /**
     * Single-shot multimodal prompt/response. Image bytes must precede text in the content list.
     * Requires [enableVision] with `visionBackend = GPU` — otherwise native SIGSEGV.
     */
    override suspend fun generateWithImage(
        userPrompt: String,
        imageBytes: ByteArray,
        systemPrompt: String,
    ): String = withContext(Dispatchers.Default) {
        require(enableVision) { "Vision not enabled — construct OnDeviceLlmClient with enableVision=true" }
        val active = engine ?: error("Engine not initialized — call ensureLoaded() first")
        Log.i(
            ON_DEVICE_LLM_TAG,
            "op=ondevice_llm phase=visionSend backend=$backendName visionBackend=gpu " +
                "imageBytes=${imageBytes.size} promptChars=${userPrompt.length}"
        )
        active.createConversation(
            entryConversationConfig(systemPrompt),
        ).use { conversation ->
            conversation.sendMessage(
                Contents.of(
                    Content.ImageBytes(imageBytes),
                    Content.Text(userPrompt),
                )
            ).plainText()
        }
    }

    /**
     * Multiple image+text turns in one conversation — validates 2nd-image stability on GPU vision.
     */
    suspend fun generateMultiTurnWithImages(
        turns: List<Pair<ByteArray, String>>,
        systemPrompt: String = "",
    ): List<String> = withContext(Dispatchers.Default) {
        require(enableVision) { "Vision not enabled — construct OnDeviceLlmClient with enableVision=true" }
        require(turns.isNotEmpty()) { "At least one turn required" }
        val active = engine ?: error("Engine not initialized — call ensureLoaded() first")
        active.createConversation(
            ConversationConfig(systemInstruction = Contents.of(systemPrompt))
        ).use { conversation ->
            turns.mapIndexed { index, (imageBytes, userPrompt) ->
                Log.i(
                    ON_DEVICE_LLM_TAG,
                    "op=ondevice_llm phase=visionSend backend=$backendName visionBackend=gpu " +
                        "turn=$index imageBytes=${imageBytes.size} promptChars=${userPrompt.length}"
                )
                conversation.sendMessage(
                    Contents.of(
                        Content.ImageBytes(imageBytes),
                        Content.Text(userPrompt),
                    )
                ).plainText()
            }
        }
    }

    /**
     * Opens a tool-enabled conversation for Tier C (Coach) scenarios. LiteRT-LM's
     * native function-calling drives the tool round-trip internally.
     *
     * FOOTGUN: only the conversation *creation* runs on [Dispatchers.Default];
     * the returned [Conversation] executes `sendMessage` inference on the
     * **caller's** dispatcher. Always wrap `conversation.sendMessage(...)` in
     * `withContext(Dispatchers.Default)` — calling it from a Main-scoped
     * coroutine blocks input dispatch for the whole generation (observed as a
     * 5 s input-dispatch ANR from the smoke-test harness, 2026-08-22).
     */
    suspend fun createToolConversation(systemPrompt: String, toolSet: ToolSet): Conversation =
        withContext(Dispatchers.Default) {
            val active = engine ?: error("Engine not initialized — call ensureLoaded() first")
            active.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(systemPrompt),
                    tools = listOf(tool(toolSet)),
                )
            )
        }

    override fun close() {
        engine?.close()
        engine = null
    }

    companion object {
        @OptIn(ExperimentalApi::class)
        private fun enableGpuMtpIfAvailable() {
            runCatching {
                ExperimentalFlags.enableSpeculativeDecoding = true
                Log.i(ON_DEVICE_LLM_TAG, "op=ondevice_llm phase=engineConfig mtp=enabled")
                Log.w(
                    ON_DEVICE_LLM_TAG,
                    "op=ondevice_llm phase=engineConfig mtp=warning note=token_budget_bug_2816 " +
                        "draft+rejected tokens may count toward output limit; " +
                        "double maxOutputToken when MTP is on (entryConversationConfig uses 4096)",
                )
            }.onFailure {
                Log.w(ON_DEVICE_LLM_TAG, "op=ondevice_llm phase=engineConfig mtp=skipped err=${it.message}")
            }
        }

        fun backendFromIntentValue(value: String?): Backend = when (value?.lowercase()) {
            "cpu" -> Backend.CPU(numOfThreads = 4)
            else -> Backend.GPU()
        }

        fun backendLabel(backend: Backend): String = when (backend) {
            is Backend.CPU -> "cpu"
            is Backend.GPU -> "gpu"
            else -> backend.name.lowercase()
        }
    }
}
