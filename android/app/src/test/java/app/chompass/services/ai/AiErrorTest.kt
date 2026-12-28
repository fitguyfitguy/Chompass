package app.chompass.services.ai

import app.chompass.R
import app.chompass.data.sanitizeKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.SocketTimeoutException

class AiErrorTest {
    private val keyRejected = "Your API key was rejected. Open Settings → AI Provider and re-paste a valid key."

    @Test
    fun badApiKeyOn400ReturnsKeyRejectedGuidance() {
        assertEquals(
            keyRejected,
            friendlyMessage(400, "API key not valid. Please pass a valid API key.")
        )
    }

    @Test
    fun keyInvalidMarkersOn400AreCaseInsensitive() {
        assertEquals(keyRejected, friendlyMessage(400, "api KEY not VALID. Please pass a valid API key."))
        assertEquals(keyRejected, friendlyMessage(400, "reason: API_KEY_INVALID"))
        assertEquals(keyRejected, friendlyMessage(400, "API key expired"))
        assertEquals(keyRejected, friendlyMessage(400, "reason: API_KEY_EXPIRED"))
    }

    @Test
    fun unauthorizedAndForbiddenReturnKeyRejectedGuidance() {
        assertEquals(keyRejected, friendlyMessage(401, "Unauthorized"))
        assertEquals(keyRejected, friendlyMessage(403, "Forbidden"))
        assertEquals(R.string.ai_error_key_rejected, friendlyMessageRes(401, "Unauthorized"))
        assertEquals(R.string.ai_error_key_rejected, friendlyMessageRes(403, "Forbidden"))
    }

    @Test
    fun unauthorizedWithPlanReasonReturnsProviderMessage() {
        val raw = "Model mistral-large is not included in your plan"
        assertEquals(raw, friendlyMessage(401, raw))
        assertEquals(0, friendlyMessageRes(401, raw))
    }

    @Test
    fun forbiddenWithQuotaReasonReturnsProviderMessage() {
        val raw = "insufficient_quota: You exceeded your current quota"
        assertEquals(raw, friendlyMessage(403, raw))
        assertEquals(0, friendlyMessageRes(403, raw))
    }

    @Test
    fun unauthorizedWithModelNotFoundReturnsModelUnavailable() {
        val raw = "model_not_found: models/mistral-large"
        assertEquals(modelUnavailable, friendlyMessage(401, raw))
        assertEquals(R.string.ai_error_model_unavailable, friendlyMessageRes(403, raw))
    }

    @Test
    fun unauthorizedKeyInvalidStillReturnsKeyRejected() {
        assertEquals(keyRejected, friendlyMessage(401, "Invalid API key"))
        assertEquals(R.string.ai_error_key_rejected, friendlyMessageRes(401, "Invalid API key"))
        assertEquals(keyRejected, friendlyMessage(403, "API key not found"))
        assertEquals(R.string.ai_error_key_rejected, friendlyMessageRes(403, "API key not found"))
    }

    @Test
    fun keySanitizationStripsWhitespaceAndInvisibleCharacters() {
        assertEquals("sk-abc123", sanitizeKey("  sk-\u200Babc\u200C123\u200D\u2060\uFEFF  "))
        assertEquals("", sanitizeKey("\u200B\uFEFF"))
    }

    @Test
    fun rateLimitReturnsRateLimitMessage() {
        assertEquals(
            "Rate limit hit on your API key. Wait a minute, or switch to another provider in Settings → AI Provider. On the free tier, the Flash-Lite model has the highest quota.",
            friendlyMessage(429, "Too many requests")
        )
    }

    @Test
    fun overloadedStatusesReturnOverloadedMessage() {
        val overloaded = "The AI provider is overloaded right now. We retried a few times. Please try again in a minute, or switch to a different provider/model in Settings → AI Provider."

        assertEquals(overloaded, friendlyMessage(503, "Service unavailable"))
        assertEquals(overloaded, friendlyMessage(529, "Overloaded"))
    }

    @Test
    fun nonKeyBadRequestReturnsRawMessage() {
        assertEquals(
            "Invalid JSON payload received.",
            friendlyMessage(400, "Invalid JSON payload received.")
        )
    }

    @Test
    fun locationUnsupportedOn400ReturnsGuidance() {
        assertEquals(
            locationUnsupported,
            friendlyMessage(400, "User location is not supported for the API use.")
        )
    }

    @Test
    fun locationUnsupportedFailedPreconditionReturnsGuidance() {
        assertEquals(
            locationUnsupported,
            friendlyMessage(
                400,
                "FAILED_PRECONDITION: User location is not supported for the API use."
            )
        )
    }

    @Test
    fun freeTierCountryRestrictionReturnsGuidance() {
        assertEquals(
            locationUnsupported,
            friendlyMessage(
                400,
                "Gemini API free tier is not available in your country. Please enable billing on your project in Google AI Studio."
            )
        )
    }

    @Test
    fun unmappedStatusReturnsRawMessage() {
        assertEquals("Internal error", friendlyMessage(500, "Internal error"))
    }

    @Test
    fun modelNotFoundOn404ReturnsGuidance() {
        assertEquals(
            modelUnavailable,
            friendlyMessage(404, "404 not found: models/gemini-3.7-flash is not found for API version v1beta")
        )
    }

    @Test
    fun modelNotFoundOn400ReturnsGuidance() {
        assertEquals(
            modelUnavailable,
            friendlyMessage(400, "MODEL_NOT_FOUND: models/gemini-2.5-pro is not found")
        )
    }

    @Test
    fun modelNotSupportedMarkerReturnsGuidance() {
        assertEquals(
            modelUnavailable,
            friendlyMessage(400, "models/gemini-2.5-pro is not supported for generateContent")
        )
    }

    @Test
    fun notFoundOn404WithoutMarkerReturnsRaw() {
        assertEquals("404 page gone", friendlyMessage(404, "404 page gone"))
    }

    @Test
    fun apiErrorDetailJoinsStatusAndProviderMessage() {
        assertEquals(
            "HTTP 401 · Invalid API Key",
            errorDetail(AiError.Api("rejected", messageRes = R.string.ai_error_key_rejected, httpStatus = 401, providerMessage = "Invalid API Key")),
        )
    }

    @Test
    fun apiErrorDetailIsStatusOnlyWhenProviderMessageBlank() {
        assertEquals("HTTP 429", errorDetail(AiError.Api("rate limited", httpStatus = 429, providerMessage = null)))
        assertEquals("HTTP 429", errorDetail(AiError.Api("rate limited", httpStatus = 429, providerMessage = "  ")))
    }

    @Test
    fun apiErrorDetailIsNullWithoutStatusAndProviderMessage() {
        assertNull(errorDetail(AiError.Api("rejected")))
    }

    @Test
    fun nonApiAiErrorDetailIsNull() {
        assertNull(errorDetail(AiError.Timeout))
        assertNull(errorDetail(AiError.InvalidResponse))
    }

    @Test
    fun onDeviceEngineInitDetailIncludesCauseClassAndMessage() {
        val detail = errorDetail(
            AiError.OnDeviceEngineInit(
                IllegalStateException("LiteRT-LM engine init failed (backend=gpu): OpenCL init failed")
            )
        )
        assertEquals(
            "IllegalStateException: LiteRT-LM engine init failed (backend=gpu): OpenCL init failed",
            detail,
        )
    }

    @Test
    fun onDeviceEngineInitDetailIncludesCauseChain() {
        val root = IllegalStateException("OpenCL init failed")
        val wrapped = RuntimeException("engine init", root)
        assertEquals(
            "RuntimeException: engine init ← IllegalStateException: OpenCL init failed",
            errorDetail(AiError.OnDeviceEngineInit(wrapped)),
        )
    }

    @Test
    fun onDeviceEngineInitDetailIsCapped() {
        val detail = errorDetail(AiError.OnDeviceEngineInit(IllegalStateException("x".repeat(700))))
        assertEquals(601, detail!!.length)
        assertEquals("IllegalStateException: " + "x".repeat(577) + "…", detail)
    }

    @Test
    fun foreignThrowableDetailUsesClassNameAndMessage() {
        assertEquals("SocketTimeoutException: timeout", errorDetail(SocketTimeoutException("timeout")))
    }

    @Test
    fun foreignThrowableWithoutMessageUsesClassNameOnly() {
        assertEquals("IllegalStateException", errorDetail(IllegalStateException()))
    }

    @Test
    fun longProviderMessageIsCappedForDialog() {
        val detail = errorDetail(AiError.Api("rejected", httpStatus = 500, providerMessage = "x".repeat(601)))
        assertEquals(601, detail!!.length)
        assertEquals("HTTP 500 · " + "x".repeat(589) + "…", detail)
    }

    private val locationUnsupported =
        "Gemini isn't available from this network location (country/IP). If you use a VPN, turn it off or switch to a residential exit. Datacenter/non-residential VPN IPs are often blocked. Or enable billing on the Google AI Studio project, try another network, or switch provider in Settings → AI Provider."
    private val modelUnavailable =
        "Your provider couldn't find this model. It may be paid-only on the free tier, restricted in your region, or the endpoint may be wrong. Switch to the default Flash model in Settings → AI Provider, or enable billing on your AI Studio project."
}
