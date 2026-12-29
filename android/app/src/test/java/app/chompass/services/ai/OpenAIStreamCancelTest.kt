package app.chompass.services.ai

import app.chompass.models.AIProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * A caller that aborts consumption mid-stream throws [CancellationException]
 * from [OpenAICompatibleClient.analyzeStreaming]'s onDelta (or the watchdog
 * fires TimeoutCancellationException, its subtype). That exception must
 * propagate: the non-streaming fallback would run a second full request
 * against a caller that already gave up — and, with a live scope, return a
 * bogus success from the aborted consumption. The server must see exactly
 * one request.
 */
class OpenAIStreamCancelTest {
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

    private fun sseResponse(): MockResponse = MockResponse()
        .setHeader("Content-Type", "text/event-stream")
        .setBody(
            """data: {"choices":[{"delta":{"content":"Hel"}}]}""" + "\n\n" +
                """data: {"choices":[{"delta":{"content":"lo"}}]}""" + "\n\n"
        )

    private fun completionBody(): String {
        val choice = org.json.JSONObject()
            .put("message", org.json.JSONObject().put("content", "fallback"))
            .put("finish_reason", "stop")
        return org.json.JSONObject().put("choices", org.json.JSONArray().put(choice)).toString()
    }

    @Test
    fun cancellationFromOnDelta_propagates_andSendsNoSecondRequest() = runBlocking {
        // Second response would serve the non-streaming fallback on a
        // regression; its arrival is itself the failure signal.
        server.enqueue(sseResponse())
        server.enqueue(MockResponse().setBody(completionBody()))
        var exitError: Throwable? = null
        var result: OpenAIStreamResult? = null
        try {
            result = OpenAICompatibleClient.analyzeStreaming(
                client = OkHttpClient(),
                baseUrl = server.url("/v1").toString(),
                model = "test-model",
                apiKey = "test-key",
                prompt = "analyze",
                imageBytesList = emptyList(),
                provider = AIProvider.OPENROUTER,
                maxTokens = 256,
                onDelta = { throw CancellationException("caller stopped consuming") },
            )
        } catch (e: Throwable) {
            exitError = e
        }
        assertEquals(null, result)
        assertTrue(
            "expected CancellationException to propagate, got $exitError",
            exitError is CancellationException,
        )
        assertEquals(1, server.requestCount)
    }

    /** A provider that went silent mid-stream: the socket read alone would hang until the read timeout. */
    @Test
    fun cancellingTheCaller_abortsASilentStream_andSendsNoSecondRequest() = runBlocking {
        // MockWebServer holds back a partial body, so this one is by hand.
        val socketServer = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val connections = AtomicInteger()
        val clientHungUp = CompletableDeferred<Unit>()
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val socket = socketServer.accept()
                    connections.incrementAndGet()
                    val event = """data: {"choices":[{"delta":{"content":"Hel"}}]}""" + "\n\n"
                    socket.getInputStream().read()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nConnection: close\r\n\r\n$event".toByteArray())
                        flush()
                    }
                    runCatching { while (socket.getInputStream().read() != -1) Unit }
                    clientHungUp.complete(Unit)
                }
            }
        }
        val client = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()
        val firstDelta = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.Default) {
            OpenAICompatibleClient.analyzeStreaming(
                client = client,
                baseUrl = "http://127.0.0.1:${socketServer.localPort}/v1",
                model = "test-model",
                apiKey = "test-key",
                prompt = "analyze",
                imageBytesList = emptyList(),
                provider = AIProvider.OPENROUTER,
                maxTokens = 256,
                onDelta = { firstDelta.complete(Unit) },
            )
        }
        try {
            withTimeout(10_000) { firstDelta.await() }
            withTimeout(5_000) { job.cancelAndJoin() }
            withTimeout(5_000) { clientHungUp.await() }
            assertTrue(job.isCancelled)
            assertEquals(1, connections.get())
        } finally {
            socketServer.close()
        }
    }
}
