package app.chompass.services.ai

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.util.UUID

/**
 * Provider-specific request headers for OpenAI-compatible endpoints that need
 * more than `Authorization` and `Content-Type`. Keyed by base URL host/path so
 * built-in providers and bundled-directory custom endpoints share one rule set.
 *
 * Session headers are per conversation: callers that make several requests for
 * one conversation (tool loops, compact retries, streaming fallbacks) pass the
 * same [sessionId]; one-shot callers let [apply] generate one.
 */
internal object ProviderHeaders {
    private data class Rule(
        val host: String,
        val pathPrefix: String = "",
        val staticHeaders: List<Pair<String, String>> = emptyList(),
        val sessionHeader: String? = null,
    )

    private val rules = listOf(
        Rule(
            host = "openrouter.ai",
            pathPrefix = "/api/v1",
            staticHeaders = listOf(
                "HTTP-Referer" to "https://codeberg.org/fitguy/chompass",
                "X-Title" to "Fud AI",
            ),
        ),
        Rule(
            host = "api.commandcode.ai",
            pathPrefix = "/provider/v1",
            sessionHeader = "CommandCode-Session-Id",
        ),
        Rule(
            host = "opencode.ai",
            staticHeaders = listOf("User-Agent" to "Chompass"),
            sessionHeader = "x-opencode-session",
        ),
        Rule(
            host = "api.cline.bot",
            pathPrefix = "/api/v1",
            staticHeaders = listOf("X-Response-Format" to "openai"),
        ),
        Rule(
            host = "api.githubcopilot.com",
            staticHeaders = listOf(
                "Copilot-Integration-Id" to "vscode-chat",
                "Editor-Version" to "vscode/1.98.0",
                "Editor-Plugin-Version" to "copilot-chat/0.26.7",
                "User-Agent" to "GitHubCopilotChat/0.26.7",
            ),
        ),
        Rule(
            host = "api.edenai.run",
            pathPrefix = "/v3",
            sessionHeader = "x-session-id",
        ),
        Rule(
            host = "synthorai.io",
            pathPrefix = "/v1",
            sessionHeader = "x-session-id",
        ),
    )

    private fun ruleFor(baseUrl: String): Rule? {
        val url = baseUrl.trim().toHttpUrlOrNull() ?: return null
        val host = url.host.lowercase()
        val path = url.encodedPath
        return rules.firstOrNull { rule ->
            rule.host == host && (rule.pathPrefix.isEmpty() || path.startsWith(rule.pathPrefix))
        }
    }

    /** True when [baseUrl] matches a provider with extra request headers. */
    fun recognizes(baseUrl: String): Boolean = ruleFor(baseUrl) != null

    /** New per-conversation id when [baseUrl] needs a session header, else null. */
    fun sessionIdFor(baseUrl: String): String? =
        if (ruleFor(baseUrl)?.sessionHeader != null) UUID.randomUUID().toString() else null

    /** Adds the provider's static headers and, when required, its session header. */
    fun apply(builder: Request.Builder, baseUrl: String, sessionId: String? = null) {
        val rule = ruleFor(baseUrl) ?: return
        rule.staticHeaders.forEach { (name, value) -> builder.addHeader(name, value) }
        rule.sessionHeader?.let { name ->
            builder.addHeader(name, sessionId ?: UUID.randomUUID().toString())
        }
    }
}
