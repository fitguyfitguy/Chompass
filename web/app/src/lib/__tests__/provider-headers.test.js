// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";
import { newSessionId, openAiCompatibleSend, providerHeaders } from "../ai/providers.js";

test("providerHeaders_commandCode_sendsSessionId", () => {
  const headers = providerHeaders("https://api.commandcode.ai/provider/v1", "conv-1");
  assert.equal(headers["CommandCode-Session-Id"], "conv-1");
});

test("providerHeaders_commandCode_generatesSessionIdWhenMissing", () => {
  const headers = providerHeaders("https://api.commandcode.ai/provider/v1");
  assert.ok(headers["CommandCode-Session-Id"]);
  assert.ok(headers["CommandCode-Session-Id"].length > 0);
});

test("providerHeaders_openCodeAndGo_sendSessionHeader", () => {
  for (const baseUrl of [
    "https://opencode.ai/inference/openai/v1",
    "https://opencode.ai/inference/go/openai/v1",
  ]) {
    const headers = providerHeaders(baseUrl, "conv-2");
    assert.equal(headers["x-opencode-session"], "conv-2");
    assert.equal(headers["User-Agent"], "Chompass");
  }
});

test("providerHeaders_clinePass_sendsOpenAiResponseFormat", () => {
  const headers = providerHeaders("https://api.cline.bot/api/v1");
  assert.equal(headers["X-Response-Format"], "openai");
});

test("providerHeaders_githubCopilot_sendsRequiredClientHeaders", () => {
  const headers = providerHeaders("https://api.githubcopilot.com");
  assert.equal(headers["Copilot-Integration-Id"], "vscode-chat");
  assert.equal(headers["Editor-Version"], "vscode/1.98.0");
  assert.equal(headers["Editor-Plugin-Version"], "copilot-chat/0.26.7");
  assert.equal(headers["User-Agent"], "GitHubCopilotChat/0.26.7");
});

test("providerHeaders_openRouter_sendsAttributionHeaders", () => {
  const headers = providerHeaders("https://openrouter.ai/api/v1");
  assert.equal(headers["HTTP-Referer"], "https://codeberg.org/fitguy/chompass");
  assert.equal(headers["X-Title"], "Fud AI");
});

test("providerHeaders_edenAiAndSynthorai_sendOptionalSessionHeader", () => {
  for (const baseUrl of ["https://api.edenai.run/v3", "https://synthorai.io/v1"]) {
    const headers = providerHeaders(baseUrl, "conv-3");
    assert.equal(headers["x-session-id"], "conv-3");
  }
});

test("providerHeaders_unknownBaseUrl_addsNoHeaders", () => {
  assert.deepEqual(providerHeaders("https://not-a-known-provider.example/v1"), {});
});

test("newSessionId_returnsNonEmptyId", () => {
  const id = newSessionId();
  assert.equal(typeof id, "string");
  assert.ok(id.length > 0);
});

test("openAiCompatibleSend_sendsProviderHeaders", async () => {
  const originalFetch = globalThis.fetch;
  /** @type {{url: string, init: RequestInit}} */
  const captured = { url: "", init: {} };
  globalThis.fetch = async (url, init) => {
    captured.url = String(url);
    captured.init = init ?? {};
    return new Response(JSON.stringify({ choices: [{ message: { content: "ok" } }] }), {
      status: 200,
      headers: { "content-type": "application/json" },
    });
  };
  try {
    const res = await openAiCompatibleSend(
      { apiKey: "k", baseUrl: "https://api.commandcode.ai/provider/v1", model: "m", sessionId: "conv-1" },
      { systemPrompt: "s", messages: [], tools: [] }
    );
    assert.equal(res.text, "ok");
    const headers = /** @type {Record<string, string>} */ (captured.init.headers);
    assert.equal(headers["CommandCode-Session-Id"], "conv-1");
    assert.equal(headers.authorization, "Bearer k");
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("openAiCompatibleSend_streamingSendsProviderHeaders", async () => {
  const originalFetch = globalThis.fetch;
  /** @type {{url: string, init: RequestInit}} */
  const captured = { url: "", init: {} };
  globalThis.fetch = async (url, init) => {
    captured.url = String(url);
    captured.init = init ?? {};
    return new Response('data: {"choices":[{"delta":{"content":"ok"}}]}\n\ndata: [DONE]\n\n', {
      status: 200,
      headers: { "content-type": "text/event-stream" },
    });
  };
  try {
    const res = await openAiCompatibleSend(
      { apiKey: "k", baseUrl: "https://opencode.ai/inference/go/openai/v1", model: "m", sessionId: "conv-2" },
      { systemPrompt: "s", messages: [], tools: [], onDelta: () => {} }
    );
    assert.equal(res.text, "ok");
    const headers = /** @type {Record<string, string>} */ (captured.init.headers);
    assert.equal(headers["x-opencode-session"], "conv-2");
    assert.equal(headers.accept, "text/event-stream");
  } finally {
    globalThis.fetch = originalFetch;
  }
});
