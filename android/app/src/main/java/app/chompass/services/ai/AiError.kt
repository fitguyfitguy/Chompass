package app.chompass.services.ai

import android.content.Context
import androidx.annotation.StringRes
import app.chompass.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

/**
 * User-facing AI errors. Subclasses carry a [messageRes] so the UI layer can
 * show the user's language without threading a Context through the service
 * stack; [message] stays English (logs / raw fallback when [messageRes] is 0,
 * e.g. provider-supplied text in [Api]).
 */
sealed class AiError(
    message: String,
    @StringRes val messageRes: Int = 0,
    val formatArgs: Array<out Any> = emptyArray(),
    cause: Throwable? = null,
) : Exception(message, cause) {
    object NoApiKey : AiError("No API key configured. Add your key in Settings → AI Provider.", messageRes = R.string.ai_error_no_api_key)
    /** Codeberg #20 phase 2: the master AI-features switch is off; no data may leave. */
    object Disabled : AiError("AI features are turned off in Settings → AI & Speech.", messageRes = R.string.ai_error_disabled)
    object ImageConversionFailed : AiError("Failed to process the image.", messageRes = R.string.ai_error_image_conversion_failed)
    class Network(cause: Throwable) : AiError(
        connectionFailureMessage(cause),
        // Connection failures that map to an actionable hint (cleartext gate,
        // untrusted cert) show the English hint verbatim; everything else keeps
        // the localized generic network message.
        messageRes = if (connectionFailureHint(cause) != null) 0 else R.string.ai_error_network_format,
        formatArgs = arrayOf(cause.localizedMessage.orEmpty()),
        cause = cause,
    )
    object InvalidResponse : AiError("Could not understand the AI response. Please try again.", messageRes = R.string.ai_error_invalid_response)
    /** Reply arrived but was cut short at the provider (finishReason MAX_TOKENS and kin). */
    object ResponseTruncated : AiError("The reply hit the model's output limit before it finished — thinking counts toward the limit. Set Reasoning effort to Low or Off in Settings → AI Provider, or try a shorter question.", messageRes = R.string.ai_error_truncated)
    object Timeout : AiError(
        "The AI provider took too long to answer. Try again; if you use a self-hosted endpoint, raise the timeout in Settings → AI Provider.",
        messageRes = R.string.ai_error_timeout,
    )
    /**
     * HTTP-level failure from a provider. [providerMessage] holds the raw parsed
     * provider error text for the dialog detail line (null when the body had no
     * parsable message and the raw text is just the "HTTP <code>" sentinel).
     */
    class Api(
        raw: String,
        @StringRes messageRes: Int = 0,
        val httpStatus: Int? = null,
        val providerMessage: String? = null,
    ) : AiError(raw, messageRes = messageRes)
    class InvalidUrl(val url: String) : AiError("Invalid API URL. Check your provider settings.", messageRes = R.string.ai_error_invalid_url)
    /** Issue #8 follow-up: user-entered http:// URL with the "Allow insecure HTTP" toggle off. */
    object InsecureHttpBlocked : AiError(
        "Insecure HTTP is blocked. Turn on \"Allow insecure HTTP\" in Settings → AI & Speech, or use an https:// URL.",
        messageRes = R.string.ai_error_insecure_http_blocked,
    )
    object OnDeviceModelNotDownloaded : AiError("On-device model not downloaded yet. Open Settings → AI Provider → Model to download it.", messageRes = R.string.ai_error_on_device_model_not_downloaded)
    object OnDeviceUnsupportedDevice : AiError("This device doesn't meet the requirements for on-device AI. Choose a cloud provider in Settings → AI Provider.", messageRes = R.string.ai_error_on_device_unsupported_device)
    object OnDeviceLowMemory : AiError("Not enough free memory for on-device photo analysis right now. Try the smaller E2B model, close other apps, or switch providers in Settings → AI Provider.", messageRes = R.string.ai_error_on_device_low_memory)
    /** On-device engine failed to initialize (OpenCL/GPU or CPU) with no fallback left. */
    class OnDeviceEngineInit(cause: Throwable) : AiError(
        "The on-device model engine failed to start on this device. Try again, unload the model in Settings → AI Provider → Model, or switch to a cloud provider.",
        messageRes = R.string.ai_error_on_device_engine_init,
        cause = cause,
    )
}

/**
 * Whether a failed primary attempt is worth repeating on the fallback profile.
 *
 * Local failures are not: AI switched off, an image that cannot be converted,
 * a malformed or blocked endpoint URL. Those fail identically on every profile,
 * so a second call only delays the error the user has to act on.
 *
 * A rejected key (401/403) is also kept on the primary on purpose: a silent
 * provider switch would hide a dead/expired key the user has to re-paste, and
 * a fallback profile that lacks the capability (vision, for example) would turn
 * a clear "key rejected" into a confusing downstream failure.
 *
 * Everything else stays eligible, including 400 and 404: Gemini reports region
 * blocks and unavailable models as 400, and on-device low-memory/model-missing
 * errors are precisely what the fallback (smaller model or cloud profile) is
 * there to rescue.
 */
internal fun isFallbackEligible(error: Throwable): Boolean = when (error) {
    is AiError.Disabled,
    is AiError.ImageConversionFailed,
    is AiError.InvalidUrl,
    is AiError.InsecureHttpBlocked,
    -> false

    // The user cancelled: no second request. A read timeout stays eligible.
    is CancellationException -> error is TimeoutCancellationException

    is AiError.Api -> error.httpStatus != 401 && error.httpStatus != 403

    else -> true
}

/**
 * Resolve an [AiError] to the user's language at the UI boundary. Falls back
 * to the raw message (provider text) when the type carries no resource.
 */
fun AiError.userMessage(context: Context): String =
    if (messageRes != 0) context.getString(messageRes, *formatArgs) else message.orEmpty()

/** Secondary technical detail for the analysis error dialog: HTTP status and/or
 *  raw provider message for [Api], exception class + message for foreign errors.
 *  Null when the friendly message already says everything. */
internal fun errorDetail(e: Throwable): String? {
    val detail = when (e) {
        is AiError.Api -> listOfNotNull(
            e.httpStatus?.let { "HTTP $it" },
            e.providerMessage?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        is AiError.OnDeviceEngineInit -> generateSequence(e.cause) { it.cause }
            .take(5)
            .joinToString(" ← ") { t ->
                listOfNotNull(
                    t::class.java.simpleName,
                    t.message?.takeIf { it.isNotBlank() },
                ).joinToString(": ")
            }
        is AiError -> return null
        else -> listOfNotNull(
            e::class.java.simpleName,
            e.message?.takeIf { it.isNotBlank() },
        ).joinToString(": ")
    }
    if (detail.isBlank()) return null
    // Error bodies can be up to 64 KB (RetryPolicy.MAX_ERROR_BODY_BYTES); the dialog shows a capped line.
    return if (detail.length > 600) detail.take(600) + "…" else detail
}

internal fun friendlyMessage(status: Int, raw: String): String {
    val keyRejected = "Your API key was rejected. Open Settings → AI Provider and re-paste a valid key."
    val locationUnsupported =
        "Gemini isn't available from this network location (country/IP). If you use a VPN, turn it off or switch to a residential exit. Datacenter/non-residential VPN IPs are often blocked. Or enable billing on the Google AI Studio project, try another network, or switch provider in Settings → AI Provider."
    val modelUnavailable =
        "Your provider couldn't find this model. It may be paid-only on the free tier, restricted in your region, or the endpoint may be wrong. Switch to the default Flash model in Settings → AI Provider, or enable billing on your AI Studio project."
    val hasKeyInvalidMarker = keyInvalidMarker(raw)
    val hasLocationUnsupportedMarker = locationUnsupportedMarker(raw)
    val hasModelNotFoundMarker = modelNotFoundMarker(raw)

    return when (status) {
        503, 529 -> "The AI provider is overloaded right now. We retried a few times. Please try again in a minute, or switch to a different provider/model in Settings → AI Provider."
        429 -> "Rate limit hit on your API key. Wait a minute, or switch to another provider in Settings → AI Provider. On the free tier, the Flash-Lite model has the highest quota."
        400 -> when {
            hasKeyInvalidMarker -> keyRejected
            hasLocationUnsupportedMarker -> locationUnsupported
            hasModelNotFoundMarker -> modelUnavailable
            else -> raw
        }
        404 -> if (hasModelNotFoundMarker) modelUnavailable else raw
        401, 403 -> when {
            hasKeyInvalidMarker -> keyRejected
            hasLocationUnsupportedMarker -> locationUnsupported
            hasModelNotFoundMarker -> modelUnavailable
            nonKeyRefusalMarker(raw) -> raw
            else -> keyRejected
        }
        else -> when {
            hasLocationUnsupportedMarker -> locationUnsupported
            hasModelNotFoundMarker -> modelUnavailable
            else -> raw
        }
    }
}

/**
 * Localizable counterpart of [friendlyMessage]: maps the same status/marker
 * rules to a string resource (0 = keep the raw provider text). The English
 * [friendlyMessage] is kept for logs and for the raw-message fallback.
 */
internal fun friendlyMessageRes(status: Int, raw: String): Int = when (status) {
    503, 529 -> R.string.ai_error_provider_overloaded
    429 -> R.string.ai_error_rate_limit
    400 -> when {
        keyInvalidMarker(raw) -> R.string.ai_error_key_rejected
        locationUnsupportedMarker(raw) -> R.string.ai_error_location_unsupported
        modelNotFoundMarker(raw) -> R.string.ai_error_model_unavailable
        else -> 0
    }
    404 -> if (modelNotFoundMarker(raw)) R.string.ai_error_model_unavailable else 0
    401, 403 -> when {
        keyInvalidMarker(raw) -> R.string.ai_error_key_rejected
        locationUnsupportedMarker(raw) -> R.string.ai_error_location_unsupported
        modelNotFoundMarker(raw) -> R.string.ai_error_model_unavailable
        nonKeyRefusalMarker(raw) -> 0
        else -> R.string.ai_error_key_rejected
    }
    else -> when {
        locationUnsupportedMarker(raw) -> R.string.ai_error_location_unsupported
        modelNotFoundMarker(raw) -> R.string.ai_error_model_unavailable
        else -> 0
    }
}

private fun keyInvalidMarker(raw: String): Boolean =
    raw.contains("api key not valid", ignoreCase = true) ||
        raw.contains("api_key_invalid", ignoreCase = true) ||
        raw.contains("api key expired", ignoreCase = true) ||
        raw.contains("api_key_expired", ignoreCase = true) ||
        raw.contains("invalid api key", ignoreCase = true) ||
        raw.contains("invalid_api_key", ignoreCase = true) ||
        raw.contains("incorrect api key", ignoreCase = true) ||
        raw.contains("api key not found", ignoreCase = true) ||
        raw.contains("api_key_not_found", ignoreCase = true)

private fun locationUnsupportedMarker(raw: String): Boolean =
    raw.contains("location is not supported", ignoreCase = true) ||
        raw.contains("not available in your country", ignoreCase = true)

private fun modelNotFoundMarker(raw: String): Boolean =
    raw.contains("not found", ignoreCase = true) ||
        raw.contains("model_not_found", ignoreCase = true) ||
        raw.contains("not supported for", ignoreCase = true)

private val planOrQuotaRegex = Regex(
    "(?<![a-z])(plans?|tiers?|credits?|limits?)(?![a-z])",
    RegexOption.IGNORE_CASE,
)

private fun planOrQuotaMarker(raw: String): Boolean =
    raw.contains("quota", ignoreCase = true) ||
        raw.contains("insufficient", ignoreCase = true) ||
        raw.contains("billing", ignoreCase = true) ||
        raw.contains("subscription", ignoreCase = true) ||
        raw.contains("not included", ignoreCase = true) ||
        raw.contains("upgrade", ignoreCase = true) ||
        planOrQuotaRegex.containsMatchIn(raw)

/** Non-key refusals that should surface the provider's own message on 401/403. */
private fun nonKeyRefusalMarker(raw: String): Boolean =
    planOrQuotaMarker(raw) ||
        raw.contains("permission", ignoreCase = true) ||
        raw.contains("not enabled", ignoreCase = true) ||
        raw.contains("unsupported", ignoreCase = true) ||
        raw.contains("not available", ignoreCase = true) ||
        raw.contains("region", ignoreCase = true) ||
        raw.contains("country", ignoreCase = true)

/**
 * Maps common connection failures on custom endpoints to actionable hints instead of raw
 * platform exceptions. Cleartext is gated by [AiHttp.assertCleartextAllowed] ("CLEARTEXT
 * communication … not permitted by network security policy", OkHttp
 * [java.net.UnknownServiceException]); untrusted self-signed certs surface as
 * [java.security.cert.CertPathValidatorException] wrapped in an SSLHandshakeException.
 */
internal fun connectionFailureMessage(cause: Throwable): String =
    connectionFailureHint(cause) ?: "Network error: ${cause.localizedMessage}"

/** Returns the actionable hint for [cause] (walking the cause chain), or null when generic. */
internal fun connectionFailureHint(cause: Throwable): String? {
    var t: Throwable? = cause
    while (t != null) {
        val message = t.message.orEmpty()
        when {
            message.contains("CLEARTEXT communication", ignoreCase = true) ||
                message.contains("not permitted by network security policy", ignoreCase = true) ->
                return "Cleartext HTTP is blocked. Turn on \"Allow insecure HTTP\" in Settings → AI & Speech for plain-http endpoints, or use https://. A certificate you install on this phone is trusted for custom and Ollama endpoints."

            t is java.security.cert.CertPathValidatorException ||
                message.contains("Trust anchor", ignoreCase = true) ->
                return "The server's certificate isn't trusted. Install its CA certificate on this phone (Settings → Security → Install a certificate) and restart the app; custom and Ollama endpoints trust your installed certificates."

            // Codeberg #116: failed DNS lookup (after the retry ladder) — name the host
            // and point at the usual blockers. Message form: `Unable to resolve host
            // "<host>": No address associated with hostname`.
            t is java.net.UnknownHostException ->
                return "Could not resolve ${
                    Regex("Unable to resolve host \"([^\"]+)\"").find(message)?.groupValues?.get(1)
                        ?: message.ifBlank { "the endpoint host" }
                }. Check your internet connection — a VPN, private DNS, or ad-blocking DNS on this device can block the lookup."
        }
        t = t.cause
    }
    return null
}
