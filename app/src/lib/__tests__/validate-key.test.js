// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";
import { validateGeminiApiKey } from "../ai/validate-key.js";
import { sanitizeApiKey } from "../ai/key-storage.js";
import { loadCatalog } from "../i18n/catalogs/index.js";
import { setActiveLocale, t } from "../i18n/index.js";

await loadCatalog("en");
setActiveLocale("en");

/**
 * @param {number} status
 * @param {string} body
 */
function mockFetch(status, body) {
  const calls = [];
  const original = globalThis.fetch;
  globalThis.fetch = /** @type {any} */ (async (url, init) => {
    calls.push({ url, init });
    return {
      ok: status >= 200 && status < 300,
      status,
      text: async () => body,
    };
  });
  return {
    calls,
    restore() {
      globalThis.fetch = original;
    },
  };
}

test("validateGeminiApiKey_mapsRealKeyErrorToKeyRejected", async () => {
  const mock = mockFetch(400, JSON.stringify({ error: { message: "API key not valid. Please pass a valid API key." } }));
  try {
    const result = await validateGeminiApiKey("bad-key");
    assert.deepEqual(result, { ok: false, message: t("errors.key_rejected") });
  } finally {
    mock.restore();
  }
});

test("validateGeminiApiKey_showsProviderMessageForNonKeyReason", async () => {
  const mock = mockFetch(
    403,
    JSON.stringify({ error: { message: "Model `gemini-2.5-pro` is not available for your plan" } }),
  );
  try {
    const result = await validateGeminiApiKey("good-key");
    assert.deepEqual(result, {
      ok: false,
      message: "Model `gemini-2.5-pro` is not available for your plan",
    });
  } finally {
    mock.restore();
  }
});

test("validateGeminiApiKey_showsQuotaMessage", async () => {
  const mock = mockFetch(401, JSON.stringify({ error: { message: "Quota exceeded for this project" } }));
  try {
    const result = await validateGeminiApiKey("good-key");
    assert.deepEqual(result, { ok: false, message: "Quota exceeded for this project" });
  } finally {
    mock.restore();
  }
});

test("validateGeminiApiKey_stripsZeroWidthCharsFromPastedKey", async () => {
  const mock = mockFetch(200, "");
  try {
    const result = await validateGeminiApiKey("  AIza\u200B123\uFEFF  ");
    assert.deepEqual(result, { ok: true });
    assert.equal(mock.calls.length, 1);
    assert.equal(mock.calls[0].init.headers["x-goog-api-key"], "AIza123");
  } finally {
    mock.restore();
  }
});

test("validateGeminiApiKey_keyInvalidWinsOverModelWord", async () => {
  const mock = mockFetch(401, JSON.stringify({ error: { message: "Invalid API key for model gemini-2.5-pro" } }));
  try {
    const result = await validateGeminiApiKey("bad-key");
    assert.deepEqual(result, { ok: false, message: t("errors.key_rejected") });
  } finally {
    mock.restore();
  }
});

test("validateGeminiApiKey_showsPermissionAndRegionMessages", async () => {
  for (const message of ["Permission denied for this project", "User location is not supported"]) {
    const mock = mockFetch(403, JSON.stringify({ error: { message } }));
    try {
      const result = await validateGeminiApiKey("good-key");
      assert.deepEqual(result, { ok: false, message });
    } finally {
      mock.restore();
    }
  }
});

test("validateGeminiApiKey_showsUnderscoreDelimitedProviderCodes", async () => {
  for (const message of ["model_not_found: models/mistral-large", "permission_denied", "insufficient_quota"]) {
    const mock = mockFetch(401, JSON.stringify({ error: { message } }));
    try {
      const result = await validateGeminiApiKey("good-key");
      assert.deepEqual(result, { ok: false, message });
    } finally {
      mock.restore();
    }
  }
});

test("sanitizeApiKey_stripsWhitespaceAndZeroWidthChars", () => {
  assert.equal(sanitizeApiKey("  AIza\u200B123\u200D\u2060\uFEFF  "), "AIza123");
  assert.equal(sanitizeApiKey(null), "");
});
