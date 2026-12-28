package app.chompass.services.ai

import app.chompass.models.AIProvider
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Provider-specific headers for OpenAI-compatible endpoints: CommandCode and
 * OpenCode session ids, ClinePass response format, GitHub Copilot client
 * headers, OpenRouter attribution, and optional session affinity on Eden AI /
 * Synthorai.
 */
class ProviderHeadersTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun requestFor(baseUrl: String, sessionId: String? = null): Request {
        val builder = Request.Builder().url("https://example.com/")
        ProviderHeaders.apply(builder, baseUrl, sessionId)
        return builder.build()
    }

    private fun completion(text: String, finishReason: String): String {
        val choice = JSONObject()
            .put("message", JSONObject().put("content", text))
            .put("finish_reason", finishReason)
        return JSONObject().put("choices", JSONArray().put(choice)).toString()
    }

    private fun rewritingClient(): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val rewritten = chain.request().newBuilder()
                    .url(server.url("/chat/completions"))
                    .build()
                chain.proceed(rewritten)
            }
            .build()

    @Test
    fun commandCode_sendsProvidedSessionId() {
        val request = requestFor("https://api.commandcode.ai/provider/v1", "conv-1")
        assertEquals("conv-1", request.header("CommandCode-Session-Id"))
    }

    @Test
    fun commandCode_generatesSessionIdWhenMissing() {
        val request = requestFor("https://api.commandcode.ai/provider/v1")
        val session = request.header("CommandCode-Session-Id")
        assertNotNull(session)
        assertTrue(session!!.isNotBlank())
    }

    @Test
    fun openCodeAndGo_sendSessionHeaderAndUserAgent() {
        listOf(
            "https://opencode.ai/inference/openai/v1",
            "https://opencode.ai/inference/go/openai/v1",
        ).forEach { baseUrl ->
            val request = requestFor(baseUrl, "conv-2")
            assertEquals("conv-2", request.header("x-opencode-session"))
            assertEquals("Chompass", request.header("User-Agent"))
        }
    }

    @Test
    fun clinePass_sendsOpenAiResponseFormat() {
        val request = requestFor("https://api.cline.bot/api/v1")
        assertEquals("openai", request.header("X-Response-Format"))
    }

    @Test
    fun githubCopilot_sendsRequiredClientHeaders() {
        val request = requestFor("https://api.githubcopilot.com")
        assertEquals("vscode-chat", request.header("Copilot-Integration-Id"))
        assertEquals("vscode/1.98.0", request.header("Editor-Version"))
        assertEquals("copilot-chat/0.26.7", request.header("Editor-Plugin-Version"))
        assertEquals("GitHubCopilotChat/0.26.7", request.header("User-Agent"))
    }

    @Test
    fun openRouter_sendsAttributionHeaders() {
        val request = requestFor("https://openrouter.ai/api/v1")
        assertEquals("https://codeberg.org/fitguy/chompass", request.header("HTTP-Referer"))
        assertEquals("Fud AI", request.header("X-Title"))
    }

    @Test
    fun edenAiAndSynthorai_sendOptionalSessionHeader() {
        listOf(
            "https://api.edenai.run/v3",
            "https://synthorai.io/v1",
        ).forEach { baseUrl ->
            val request = requestFor(baseUrl, "conv-3")
            assertEquals("conv-3", request.header("x-session-id"))
        }
    }

    @Test
    fun unknownBaseUrl_addsNoHeaders() {
        val request = requestFor("https://not-a-known-provider.example/v1")
        assertTrue(request.headers.names().isEmpty())
    }

    @Test
    fun sessionIdFor_onlyReturnsIdForSessionProviders() {
        assertNotNull(ProviderHeaders.sessionIdFor("https://api.commandcode.ai/provider/v1"))
        assertNotNull(ProviderHeaders.sessionIdFor("https://opencode.ai/inference/openai/v1"))
        assertNotNull(ProviderHeaders.sessionIdFor("https://opencode.ai/inference/go/openai/v1"))
        assertNotNull(ProviderHeaders.sessionIdFor("https://api.edenai.run/v3"))
        assertNotNull(ProviderHeaders.sessionIdFor("https://synthorai.io/v1"))
        assertNull(ProviderHeaders.sessionIdFor("https://api.cline.bot/api/v1"))
        assertNull(ProviderHeaders.sessionIdFor("https://api.githubcopilot.com"))
        assertNull(ProviderHeaders.sessionIdFor("https://openrouter.ai/api/v1"))
        assertNull(ProviderHeaders.sessionIdFor("https://not-a-known-provider.example/v1"))
    }

    @Test
    fun commandCode_compactRetryReusesSameSessionId() = runBlocking {
        server.enqueue(MockResponse().setBody(completion("partial", "length")))
        server.enqueue(MockResponse().setBody(completion("ok", "stop")))
        val result = OpenAICompatibleClient.analyze(
            client = rewritingClient(),
            baseUrl = "https://api.commandcode.ai/provider/v1",
            model = "test-model",
            apiKey = "test-key",
            prompt = "prompt",
            imageBytesList = emptyList(),
            provider = AIProvider.CUSTOM_OPENAI,
            maxTokens = 512,
        )
        assertEquals("ok", result)
        assertEquals(2, server.requestCount)
        val first = server.takeRequest()
        val second = server.takeRequest()
        val firstSession = first.getHeader("CommandCode-Session-Id")
        assertNotNull(firstSession)
        assertTrue(firstSession!!.isNotBlank())
        assertEquals(firstSession, second.getHeader("CommandCode-Session-Id"))
    }

    @Test
    fun clinePass_analyzeSendsResponseFormatHeader() = runBlocking {
        server.enqueue(MockResponse().setBody(completion("ok", "stop")))
        val result = OpenAICompatibleClient.analyze(
            client = rewritingClient(),
            baseUrl = "https://api.cline.bot/api/v1",
            model = "test-model",
            apiKey = "test-key",
            prompt = "prompt",
            imageBytesList = emptyList(),
            provider = AIProvider.CUSTOM_OPENAI,
            maxTokens = 512,
        )
        assertEquals("ok", result)
        assertEquals("openai", server.takeRequest().getHeader("X-Response-Format"))
    }
}
