// @ts-check
// Thin fetch() clients for the three BYOK provider families, each normalized
// to one shape so coach.js doesn't need to know which provider it's talking
// to. No SDKs — these are plain REST calls, matching the public Messages /
// generateContent / chat.completions APIs directly.
import { escapeAttr } from "../ui/html.js";
import { t } from "../i18n/index.js";

/**
 * @typedef {Object} AiTool
 * @property {string} name
 * @property {string} description
 * @property {Object} inputSchema JSON Schema for the tool's input object
 */

/**
 * @typedef {Object} AiToolCall
 * @property {string} id
 * @property {string} name
 * @property {any} input
 * @property {string} [thoughtSignature]   gemini-3 signed function call (must round-trip)
 */

/**
 * @typedef {Object} AiMessage
 * @property {"user"|"assistant"} role
 * @property {string} [text]
 * @property {{mimeType: string, base64: string}} [image] single image (coach / legacy)
 * @property {{mimeType: string, base64: string}[]} [images] multi-angle meal photos
 * @property {AiToolCall[]} [toolCalls]           assistant turn requesting tool use
 * @property {{id: string, output: any}[]} [toolResults]  user turn answering tool calls
 */

/**
 * Resolve image list from a message (`images` wins; else singular `image`).
 * @param {AiMessage} m
 * @returns {{mimeType: string, base64: string}[]}
 */
export function messageImages(m) {
  if (m.images?.length) return m.images;
  if (m.image) return [m.image];
  return [];
}

/** @typedef {Object} AiResponse
 * @property {string} text
 * @property {AiToolCall[]} toolCalls
 */

/**
 * @typedef {Object} AiRequest
 * @property {string} systemPrompt
 * @property {AiMessage[]} messages
 * @property {AiTool[]} tools
 * @property {AbortSignal} [signal]
 * @property {(delta: string) => void} [onDelta] text fragments while streaming
 * @property {number} [maxTokens] response cap for providers that require one (Anthropic); default 4096
 */

/**
 * @param {{apiKey: string, model?: string}} config
 * @param {AiRequest} req
 * @returns {Promise<AiResponse>}
 */
export async function anthropicSend(config, req) {
  if (req.onDelta && !req.tools.length) {
    try {
      return await anthropicSendStreaming(config, req);
    } catch (err) {
      if (req.signal?.aborted) throw err;
      // Fall through to non-streaming for CORS / endpoint quirks.
    }
  }
  const body = {
    model: config.model || PROVIDERS.anthropic.defaultModel,
    max_tokens: req.maxTokens ?? 4096,
    system: req.systemPrompt,
    messages: req.messages.map(anthropicMessage),
  };
  if (req.tools.length) {
    body.tools = req.tools.map((t) => ({ name: t.name, description: t.description, input_schema: t.inputSchema }));
  }
  const res = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      "x-api-key": config.apiKey,
      "anthropic-version": "2023-06-01",
      "anthropic-dangerous-direct-browser-access": "true",
    },
    body: JSON.stringify(body),
    signal: req.signal,
  });
  if (!res.ok) throw new Error(`Anthropic API error ${res.status}: ${await safeText(res)}`);
  const data = await res.json();
  const text = data.content.filter((b) => b.type === "text").map((b) => b.text).join("");
  const toolCalls = data.content
    .filter((b) => b.type === "tool_use")
    .map((b) => ({ id: b.id, name: b.name, input: b.input }));
  return { text, toolCalls };
}

/**
 * @param {{apiKey: string, model?: string}} config
 * @param {AiRequest} req
 * @returns {Promise<AiResponse>}
 */
async function anthropicSendStreaming(config, req) {
  const body = {
    model: config.model || PROVIDERS.anthropic.defaultModel,
    max_tokens: req.maxTokens ?? 4096,
    stream: true,
    system: req.systemPrompt,
    messages: req.messages.map(anthropicMessage),
  };
  const res = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      accept: "text/event-stream",
      "x-api-key": config.apiKey,
      "anthropic-version": "2023-06-01",
      "anthropic-dangerous-direct-browser-access": "true",
    },
    body: JSON.stringify(body),
    signal: req.signal,
  });
  if (!res.ok) throw new Error(`Anthropic API error ${res.status}: ${await safeText(res)}`);
  let text = "";
  await readSse(res, (payload) => {
    let json;
    try {
      json = JSON.parse(payload);
    } catch {
      return;
    }
    if (json.type === "content_block_delta" && json.delta?.type === "text_delta" && json.delta.text) {
      text += json.delta.text;
      req.onDelta?.(json.delta.text);
    }
  });
  if (!text) throw new Error("Empty streaming response");
  return { text, toolCalls: [] };
}

/** @param {AiMessage} m */
export function anthropicMessage(m) {
  const content = [];
  for (const img of messageImages(m)) {
    content.push({ type: "image", source: { type: "base64", media_type: img.mimeType, data: img.base64 } });
  }
  if (m.text) content.push({ type: "text", text: m.text });
  if (m.toolCalls) for (const tc of m.toolCalls) content.push({ type: "tool_use", id: tc.id, name: tc.name, input: tc.input });
  if (m.toolResults) for (const tr of m.toolResults) content.push({ type: "tool_result", tool_use_id: tr.id, content: JSON.stringify(tr.output) });
  return { role: m.role, content };
}

const MODEL_NOT_FOUND_MARKERS = ["not found", "model_not_found", "not supported for"];
const MODEL_UNAVAILABLE_MSG =
  "Your provider couldn't find this model. It may be paid-only on the free tier, restricted in your region, or the endpoint may be wrong. Switch to the default Flash model in Settings, or enable billing on your AI Studio project.";

/** Mirrors Android AiError.kt model-not-found mapping for Gemini responses. */
function friendlyProviderError(status, text) {
  const lower = String(text).toLowerCase();
  const modelNotFound = MODEL_NOT_FOUND_MARKERS.some((m) => lower.includes(m));
  if (status === 404 && modelNotFound) return MODEL_UNAVAILABLE_MSG;
  if (status === 400 && modelNotFound) return MODEL_UNAVAILABLE_MSG;
  return text;
}

/**
 * @param {{apiKey: string, model?: string}} config
 * @param {AiRequest} req
 * @returns {Promise<AiResponse>}
 */
export async function geminiSend(config, req) {
  if (req.onDelta && !req.tools.length) {
    try {
      return await geminiSendStreaming(config, req);
    } catch (err) {
      if (req.signal?.aborted) throw err;
    }
  }
  const model = config.model || PROVIDERS.gemini.defaultModel;
  const body = {
    systemInstruction: { parts: [{ text: req.systemPrompt }] },
    contents: req.messages.map(geminiContent),
    tools: req.tools.length ? [{ functionDeclarations: req.tools.map((t) => ({ name: t.name, description: t.description, parameters: t.inputSchema })) }] : undefined,
  };
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;
  const res = await fetch(url, {
    method: "POST",
    headers: { "content-type": "application/json", "x-goog-api-key": config.apiKey },
    body: JSON.stringify(body),
    signal: req.signal,
  });
  if (!res.ok) {
    const text = await safeText(res);
    throw new Error(`Gemini API error ${res.status}: ${friendlyProviderError(res.status, text)}`);
  }
  const data = await res.json();
  const parts = data.candidates?.[0]?.content?.parts ?? [];
  const text = parts.filter((p) => p.text).map((p) => p.text).join("");
  const toolCalls = parts
    .filter((p) => p.functionCall)
    .map((p, i) => ({
      id: `${p.functionCall.name}-${i}`,
      name: p.functionCall.name,
      input: p.functionCall.args,
      thoughtSignature: p.thoughtSignature,
    }));
  return { text, toolCalls };
}

/**
 * @param {{apiKey: string, model?: string}} config
 * @param {AiRequest} req
 * @returns {Promise<AiResponse>}
 */
async function geminiSendStreaming(config, req) {
  const model = config.model || PROVIDERS.gemini.defaultModel;
  const body = {
    systemInstruction: { parts: [{ text: req.systemPrompt }] },
    contents: req.messages.map(geminiContent),
  };
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:streamGenerateContent?alt=sse`;
  const res = await fetch(url, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      accept: "text/event-stream",
      "x-goog-api-key": config.apiKey,
    },
    body: JSON.stringify(body),
    signal: req.signal,
  });
  if (!res.ok) {
    const text = await safeText(res);
    throw new Error(`Gemini API error ${res.status}: ${friendlyProviderError(res.status, text)}`);
  }
  let text = "";
  await readSse(res, (payload) => {
    let json;
    try {
      json = JSON.parse(payload);
    } catch {
      return;
    }
    const parts = json.candidates?.[0]?.content?.parts ?? [];
    for (const p of parts) {
      if (p.text) {
        text += p.text;
        req.onDelta?.(p.text);
      }
    }
  });
  if (!text) throw new Error("Empty streaming response");
  return { text, toolCalls: [] };
}

/** @param {AiMessage} m */
export function geminiContent(m) {
  const parts = [];
  for (const img of messageImages(m)) {
    parts.push({ inline_data: { mime_type: img.mimeType, data: img.base64 } });
  }
  if (m.text) parts.push({ text: m.text });
  if (m.toolCalls) for (const tc of m.toolCalls) parts.push({ functionCall: { name: tc.name, args: tc.input }, ...(tc.thoughtSignature ? { thoughtSignature: tc.thoughtSignature } : {}) });
  if (m.toolResults) for (const tr of m.toolResults) parts.push({ functionResponse: { name: tr.id.split("-")[0], response: tr.output } });
  return { role: m.role === "assistant" ? "model" : "user", parts };
}

/**
 * OpenRouter `reasoning` request body (upstream #194). "auto" = omit the
 * parameter entirely (the PWA's historical behavior). Explicit efforts exclude
 * reasoning from the response for stable JSON parsing — mirrors Android's
 * OpenAICompatibleClient.reasoningBody.
 * @param {string|undefined} effort "auto"|"low"|"medium"|"high"
 * @returns {{effort: string, exclude: boolean}|undefined}
 */
export function openRouterReasoningBody(effort) {
  if (!effort || effort === "auto") return undefined;
  return { effort, exclude: true };
}

/**
 * Strips inline reasoning some local models embed in content
 * (`<think>…</think>`; Qwen-class via LM Studio / Ollama — Codeberg #97).
 * Blocks span streamed chunks, so this runs on the assembled text only.
 * A trailing unterminated open tag is cut to the end: its content is
 * reasoning, never the answer. Mirrors Android
 * OpenAICompatibleClient.stripThinking.
 * @param {string} text
 * @returns {string}
 */
export function stripThinkBlocks(text) {
  const closed = text.replace(/<think(?:ing)?>[\s\S]*?<\/think(?:ing)?>/gi, "");
  const open = closed.search(/<think(?:ing)?>/i);
  if (open < 0) return closed.trim();
  return closed.slice(0, open).trim();
}

/** Official OpenAI endpoint, as opposed to a self-hosted OpenAI-compatible base. */
function isOfficialOpenAi(base) {
  return /^https:\/\/api\.openai\.com(\/|$)/.test(base);
}

/**
 * DeepSeek's own API, matched by exact host: gateways and lookalikes keep
 * their request shape. Mirrors Android OpenAICompatibleClient.isDeepSeekHost.
 * @param {string|undefined} baseUrl
 * @returns {boolean}
 */
export function isDeepSeekHost(baseUrl) {
  try {
    return new URL(baseUrl || "").hostname === "api.deepseek.com";
  } catch {
    return false;
  }
}

/**
 * DeepSeek thinks at effort "high" unless told otherwise. An explicit effort
 * keeps thinking on for calls without tools; everything else switches it off.
 * A request with `tools` must return the `reasoning_content` of every earlier
 * turn or it gets HTTP 400, and openAiMessages does not carry it. Mirrors
 * Android OpenAICompatibleClient.putDeepSeekThinking.
 * @param {string|undefined} effort "auto"|"low"|"medium"|"high"
 * @param {boolean} hasTools
 * @returns {{reasoning_effort: string}|{thinking: {type: string}}}
 */
function deepSeekThinking(effort, hasTools) {
  if (!hasTools && effort && effort !== "auto") return { reasoning_effort: effort };
  return { thinking: { type: "disabled" } };
}

/**
 * True when a URL would send credentials over unencrypted http:// to a
 * non-loopback host. Shared by the settings save-time guard and the dispatch
 * gate. Unparsable URLs fail closed.
 * @param {string|undefined} url
 * @returns {boolean}
 */
export function isInsecureHttpUrl(url) {
  if (!url || !url.startsWith("http://")) return false;
  try {
    const host = new URL(url).hostname.toLowerCase();
    return host !== "localhost" && host !== "127.0.0.1" && host !== "::1" && host !== "[::1]";
  } catch {
    return true;
  }
}

/**
 * Cleartext gate (Android AiHttp.assertCleartextAllowed parity): an http://
 * URL to a non-loopback host would send the API key unencrypted, so dispatch
 * sites reject it unless the user enabled "Allow insecure HTTP" in Settings →
 * AI. Loopback (localhost / 127.0.0.1 / ::1) stays allowed unconditionally —
 * that is the default local LLM setup.
 * @param {string|undefined} url
 * @param {boolean} allowInsecureHttp
 */
export function assertCleartextAllowed(url, allowInsecureHttp) {
  if (allowInsecureHttp || !isInsecureHttpUrl(url)) return;
  throw new Error(t("errors.insecure_http_blocked"));
}

/**
 * Chat Completions accepts `function` tools on the GPT-5.4+ and GPT-6 ids only
 * with reasoning off; the GPT-4.x ids are non-reasoning. Runtime-only lineup
 * ids (e.g. gpt-6-nebula, Codeberg #107) reject `none` with HTTP 400, so
 * curated-list membership is the gate. Mirrors Android
 * OpenAICompatibleClient.openAiToolReasoningEffort.
 * @param {string} model
 * @returns {boolean}
 */
function needsReasoningNoneForTools(model) {
  if (!PROVIDERS.openai_compatible.models.includes(model)) return false;
  return model.startsWith("gpt-5") || model.startsWith("gpt-6");
}

/** New per-conversation id for providers that require a session header. */
export function newSessionId() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID();
  return `chompass-${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`;
}

/**
 * Provider-specific request headers for OpenAI-compatible endpoints that need
 * more than Authorization/Content-Type. Mirrors Android ProviderHeaders.
 * @param {string|undefined} baseUrl
 * @param {string} [sessionId]
 * @returns {Record<string, string>}
 */
export function providerHeaders(baseUrl, sessionId) {
  /** @type {Record<string, string>} */
  const headers = {};
  if (!baseUrl) return headers;
  let url;
  try {
    url = new URL(baseUrl);
  } catch {
    return headers;
  }
  const host = url.hostname.toLowerCase();
  const path = url.pathname;
  if (host === "openrouter.ai" && path.startsWith("/api/v1")) {
    headers["HTTP-Referer"] = "https://codeberg.org/fitguy/chompass";
    headers["X-Title"] = "Fud AI";
  } else if (host === "api.commandcode.ai" && path.startsWith("/provider/v1")) {
    headers["CommandCode-Session-Id"] = sessionId || newSessionId();
  } else if (host === "opencode.ai") {
    headers["x-opencode-session"] = sessionId || newSessionId();
    headers["User-Agent"] = "Chompass";
  } else if (host === "api.cline.bot" && path.startsWith("/api/v1")) {
    headers["X-Response-Format"] = "openai";
  } else if (host === "api.edenai.run" && path.startsWith("/v3")) {
    headers["x-session-id"] = sessionId || newSessionId();
  } else if (host === "synthorai.io" && path.startsWith("/v1")) {
    headers["x-session-id"] = sessionId || newSessionId();
  }
  return headers;
}

/**
 * @param {{apiKey: string, model?: string, baseUrl?: string, reasoningEffort?: string, visionModel?: string, sessionId?: string}} config
 * @param {AiRequest} req
 * @returns {Promise<AiResponse>}
 */
export async function openAiCompatibleSend(config, req) {
  if (req.onDelta && !req.tools.length) {
    try {
      return await openAiCompatibleSendStreaming(config, req);
    } catch (err) {
      if (req.signal?.aborted) throw err;
    }
  }
  const base = (config.baseUrl || "https://api.openai.com/v1").replace(/\/$/, "");
  const officialOpenAi = isOfficialOpenAi(base);
  const model = config.model || PROVIDERS.openai_compatible.defaultModel;
  const messages = [{ role: "system", content: req.systemPrompt }, ...req.messages.flatMap(openAiMessages)];
  const body = {
    model,
    messages,
    tools: req.tools.length ? req.tools.map((t) => ({ type: "function", function: { name: t.name, description: t.description, parameters: t.inputSchema } })) : undefined,
  };
  if (officialOpenAi) {
    // Official OpenAI takes the flat reasoning_effort field, never OpenRouter's
    // `reasoning` object; its Chat Completions tool calls need reasoning off.
    if (req.tools.length && needsReasoningNoneForTools(model)) body.reasoning_effort = "none";
  } else if (isDeepSeekHost(base)) {
    Object.assign(body, deepSeekThinking(config.reasoningEffort, req.tools.length > 0));
  } else {
    const reasoning = openRouterReasoningBody(config.reasoningEffort);
    if (reasoning) body.reasoning = reasoning;
  }
  const res = await fetch(`${base}/chat/completions`, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      authorization: `Bearer ${config.apiKey}`,
      ...providerHeaders(base, config.sessionId),
    },
    body: JSON.stringify(body),
    signal: req.signal,
  });
  if (!res.ok) throw new Error(`OpenAI-compatible API error ${res.status}: ${await safeText(res)}`);
  const data = await res.json();
  const msg = data.choices[0].message;
  const toolCalls = (msg.tool_calls ?? []).map((tc) => ({ id: tc.id, name: tc.function.name, input: JSON.parse(tc.function.arguments || "{}") }));
  return { text: stripThinkBlocks(msg.content ?? ""), toolCalls };
}

/**
 * @param {{apiKey: string, model?: string, baseUrl?: string, reasoningEffort?: string, visionModel?: string, sessionId?: string}} config
 * @param {AiRequest} req
 * @returns {Promise<AiResponse>}
 */
async function openAiCompatibleSendStreaming(config, req) {
  const base = (config.baseUrl || "https://api.openai.com/v1").replace(/\/$/, "");
  const messages = [{ role: "system", content: req.systemPrompt }, ...req.messages.flatMap(openAiMessages)];
  const body = {
    model: config.model || PROVIDERS.openai_compatible.defaultModel,
    messages,
    stream: true,
  };
  const reasoning = openRouterReasoningBody(config.reasoningEffort);
  // Official OpenAI never takes OpenRouter's `reasoning` object. Streaming
  // carries no tools, so it needs no reasoning_effort either.
  if (isDeepSeekHost(base)) Object.assign(body, deepSeekThinking(config.reasoningEffort, false));
  else if (reasoning && !isOfficialOpenAi(base)) body.reasoning = reasoning;
  const res = await fetch(`${base}/chat/completions`, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      accept: "text/event-stream",
      authorization: `Bearer ${config.apiKey}`,
      ...providerHeaders(base, config.sessionId),
    },
    body: JSON.stringify(body),
    signal: req.signal,
  });
  if (!res.ok) throw new Error(`OpenAI-compatible API error ${res.status}: ${await safeText(res)}`);
  let text = "";
  await readSse(res, (payload) => {
    let json;
    try {
      json = JSON.parse(payload);
    } catch {
      return;
    }
    const piece = json.choices?.[0]?.delta?.content;
    if (typeof piece === "string" && piece) {
      text += piece;
      req.onDelta?.(piece);
    }
  });
  // Thinking stripped after assembly (blocks span chunks); an empty result
  // throws so openAiCompatibleSend falls back to the non-streaming path.
  const cleaned = stripThinkBlocks(text);
  if (!cleaned) throw new Error("Empty streaming response");
  return { text: cleaned, toolCalls: [] };
}

/**
 * @param {AiMessage} m
 * @returns {any[]}
 */
export function openAiMessages(m) {
  if (m.role === "assistant" && m.toolCalls?.length) {
    return [{
      role: "assistant",
      content: m.text || null,
      tool_calls: m.toolCalls.map((tc) => ({ id: tc.id, type: "function", function: { name: tc.name, arguments: JSON.stringify(tc.input) } })),
    }];
  }
  if (m.role === "user" && m.toolResults?.length) {
    return m.toolResults.map((tr) => ({ role: "tool", tool_call_id: tr.id, content: JSON.stringify(tr.output) }));
  }
  const imgs = messageImages(m);
  if (imgs.length) {
    return [{
      role: m.role,
      content: [
        { type: "text", text: m.text || "" },
        ...imgs.map((img) => ({
          type: "image_url",
          image_url: { url: `data:${img.mimeType};base64,${img.base64}` },
        })),
      ],
    }];
  }
  return [{ role: m.role, content: m.text || "" }];
}

async function safeText(res) {
  try {
    return await res.text();
  } catch {
    return "(no body)";
  }
}

/**
 * Read Server-Sent Event `data:` payloads from a fetch Response.
 * @param {Response} res
 * @param {(payload: string) => void} onData
 */
async function readSse(res, onData) {
  if (!res.body) throw new Error("No response body for streaming");
  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split(/\r?\n/);
    buffer = lines.pop() ?? "";
    for (const line of lines) {
      if (!line.startsWith("data:")) continue;
      const payload = line.slice(5).trim();
      if (!payload || payload === "[DONE]") continue;
      onData(payload);
    }
  }
  if (buffer.startsWith("data:")) {
    const payload = buffer.slice(5).trim();
    if (payload && payload !== "[DONE]") onData(payload);
  }
}

/**
 * @typedef {Object} ProviderMeta
 * @property {string} label
 * @property {(config: any, req: any) => Promise<AiResponse>} send
 * @property {string} defaultModel
 * @property {string} [defaultFallbackModel]
 * @property {string[]} models
 * @property {Object<string, string>} [modelTiers] Free-tier availability per model ("paid" | "varies"; missing = free)
 * @property {boolean} [supportsCustomModel]
 */

/** @type {Record<string, ProviderMeta>} */
export const PROVIDERS = {
  anthropic: {
    label: "Anthropic (Claude)",
    send: anthropicSend,
    defaultModel: "claude-haiku-5-5",
    defaultFallbackModel: "claude-sonnet-5-5",
    models: [
      "claude-haiku-5-5",
      "claude-sonnet-5-5",
      "claude-fable-5-2",
      "claude-opus-5-5",
      "claude-opus-5",
      "claude-haiku-4-5",
      "claude-sonnet-5",
      "claude-opus-4-8",
      "claude-sonnet-4-6",
      "claude-opus-4-7",
    ],
  },
  gemini: {
    label: "Google (Gemini)",
    send: geminiSend,
    defaultModel: "gemini-3.8-flash",
    defaultFallbackModel: "gemini-3.5-flash-lite",
    models: [
      "gemini-3.8-flash",
      "gemini-4-hydrogen",
      "gemini-4-neon",
      "gemini-4-carbon",
      "gemini-4-argon",
      "gemini-3.6-flash",
      "gemini-3.5-flash-lite",
      "gemini-3.1-flash-lite",
      "gemini-3.1-pro-preview",
    ],
    modelTiers: {
      "gemini-3.8-flash": "varies",
      "gemini-4-neon": "paid",
      "gemini-4-carbon": "paid",
      "gemini-4-argon": "paid",
      "gemini-3.1-pro-preview": "paid",
    },
  },
  openai_compatible: {
    label: "OpenAI-compatible",
    send: openAiCompatibleSend,
    defaultModel: "gpt-5.4-mini",
    defaultFallbackModel: "gpt-6-luna",
    supportsCustomModel: true,
    models: ["gpt-5.4-mini", "gpt-6-luna", "gpt-6.2-sol", "gpt-6.2-astra", "gpt-6.1-sol", "gpt-6.1-terra", "gpt-6-astra", "gpt-5.5", "gpt-5.6-sol", "gpt-5.6-terra", "gpt-5.6-luna", "gpt-6-sol"],
  },
};

/**
 * Resolve a model id against a provider's curated list (Android-style).
 * @param {keyof typeof PROVIDERS|string} providerId
 * @param {string|null|undefined} model
 * @param {"primary"|"fallback"} [role]
 */
export function resolveProviderModel(providerId, model, role = "primary") {
  const meta = PROVIDERS[providerId];
  if (!meta) return model || "";
  const fallbackDefault = meta.defaultFallbackModel || meta.models[1] || meta.defaultModel;
  const preferred = role === "fallback" ? fallbackDefault : meta.defaultModel;
  const trimmed = (model || "").trim();
  if (!trimmed) return preferred;
  if (meta.supportsCustomModel) return trimmed;
  if (meta.models.includes(trimmed)) return trimmed;
  return preferred;
}

/**
 * Resolve the vision-model slot (upstream #195). Blank/unknown ids fall back
 * to the primary model — "same as Model" is the default behavior.
 * @param {keyof typeof PROVIDERS|string} providerId
 * @param {string|null|undefined} visionModel
 * @param {string} primaryModel already-resolved primary model id
 */
export function resolveVisionModel(providerId, visionModel, primaryModel) {
  const meta = PROVIDERS[providerId];
  const trimmed = (visionModel || "").trim();
  if (!trimmed || !meta) return primaryModel;
  if (meta.supportsCustomModel) return trimmed;
  if (meta.models.includes(trimmed)) return trimmed;
  return primaryModel;
}

/**
 * `<option>` list for the vision-model select (blank = same as Model).
 * @param {keyof typeof PROVIDERS|string} providerId
 * @param {string|null|undefined} visionModel
 * @param {string} primaryModel
 */
export function visionModelOptionsHtml(providerId, visionModel, primaryModel) {
  const meta = PROVIDERS[providerId];
  if (!meta) return "";
  const current = resolveVisionModel(providerId, visionModel, primaryModel);
  const opts = meta.models.map((id) => `<option value="${id}" ${id === current ? "selected" : ""}>${id}</option>`);
  if (meta.supportsCustomModel && visionModel && !meta.models.includes(visionModel)) {
    opts.push(`<option value="${escapeAttr(visionModel)}" selected>${escapeAttr(visionModel)} (custom)</option>`);
  }
  if (meta.supportsCustomModel) opts.push(`<option value="__custom__">Custom…</option>`);
  return opts.join("");
}

/**
 * @param {keyof typeof PROVIDERS|string} providerId
 * @param {string|null|undefined} selected
 * @param {"primary"|"fallback"} [role]
 */
export function modelSelectOptionsHtml(providerId, selected, role = "primary") {
  const meta = PROVIDERS[providerId];
  if (!meta) return "";
  const current = resolveProviderModel(providerId, selected, role);
  const tierTag = (id) => {
    const tier = meta.modelTiers?.[id];
    if (tier === "paid") return " (paid-only)";
    if (tier === "varies") return " (free tier varies)";
    return "";
  };
  const opts = meta.models.map(
    (id) => `<option value="${id}" ${id === current ? "selected" : ""}>${id}${tierTag(id)}</option>`
  );
  if (meta.supportsCustomModel && selected && !meta.models.includes(selected)) {
    opts.push(`<option value="${escapeAttr(selected)}" selected>${escapeAttr(selected)} (custom)</option>`);
  }
  if (meta.supportsCustomModel) {
    opts.push(`<option value="__custom__">Custom…</option>`);
  }
  return opts.join("");
}

