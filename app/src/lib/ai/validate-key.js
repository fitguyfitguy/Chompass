// @ts-check
/** Lightweight Gemini / Google AI Studio key probe (lists models; no generateContent). */
import { t } from "../i18n/index.js";
import { sanitizeApiKey } from "./key-storage.js";

const GEMINI_MODELS_URL = "https://generativelanguage.googleapis.com/v1beta/models";

/** Provider messages that name a bad key (checked before the non-key reasons). */
const KEY_INVALID = /(api key not valid|api_key_invalid|api key expired|api_key_expired|invalid api key|invalid_api_key|incorrect api key|api key not found|api_key_not_found)/i;

/** Provider messages that name a non-key refusal (model, plan, quota, region, permission). */
const NON_KEY_REASON = /(quota|insufficient|billing|subscription|not included|upgrade|permission|not enabled|unsupported|not available|region|country|location|model|not found|not supported for|(?:^|[^a-z])(?:plans?|tiers?|credits?|limits?)(?:[^a-z]|$))/i;

/**
 * Extract the provider's own error message from a failed response body.
 * @param {Response} res
 * @returns {Promise<string>}
 */
async function readProviderMessage(res) {
  const text = await res.text().catch(() => "");
  if (!text) return "";
  try {
    const data = JSON.parse(text);
    const message = data?.error?.message ?? data?.message ?? data?.detail;
    if (typeof message === "string" && message.trim()) return message.trim();
  } catch {
    /* non-JSON body — fall back to raw text */
  }
  return text.trim();
}

/**
 * @typedef {{ ok: true } | { ok: false, message: string }} ValidateKeyResult
 */

/**
 * @param {string} apiKey
 * @returns {Promise<ValidateKeyResult>}
 */
export async function validateGeminiApiKey(apiKey) {
  const key = sanitizeApiKey(apiKey);
  if (!key) return { ok: false, message: t("errors.paste_key_first") };

  let res;
  try {
    res = await fetch(GEMINI_MODELS_URL, {
      method: "GET",
      headers: { "x-goog-api-key": key },
    });
  } catch {
    return { ok: false, message: t("errors.network_check") };
  }

  if (res.ok) return { ok: true };

  if (res.status === 400 || res.status === 401 || res.status === 403) {
    const providerMessage = await readProviderMessage(res);
    if (providerMessage && !KEY_INVALID.test(providerMessage) && NON_KEY_REASON.test(providerMessage)) {
      return { ok: false, message: providerMessage };
    }
    return { ok: false, message: t("errors.key_rejected") };
  }

  const detail = await res.text().catch(() => "");
  return {
    ok: false,
    message: detail?.trim()
      ? t("errors.key_unverified", { status: res.status })
      : t("errors.key_unverified_retry", { status: res.status }),
  };
}
