import { afterEach, beforeEach, expect, it, vi } from "vitest";
import type { Env } from "../worker/letters";

// A fresh module per test clears the in-memory cooldowns.
let letter: typeof import("../worker/letters").letter;
beforeEach(async () => { vi.resetModules(); ({ letter } = await import("../worker/letters")); });
afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers(); });

const keys = { GROQ_API_KEY: "g", DEEPGRAM_API_KEY: "d", OPENROUTER_API_KEY: "o" };
const make = (extra: Partial<Env> = {}): Env => ({
  CONVEX_URL: "", AI: { run: async () => ({}) },
  GATE: { limit: async () => ({ success: true }) }, LIMIT: { limit: async () => ({ success: true }) },
  ...keys, ...extra,
});
const send = (path: string, body: BodyInit, env: Env, type = "audio/wav") =>
  letter(new Request("https://example.org/" + path, { method: "POST", body,
    headers: { authorization: "Bearer fake", "content-type": type } }), env, async () => {});

function wave(samples = 8) {
  const bytes = new Uint8Array(44 + samples * 2);
  const v = new DataView(bytes.buffer);
  [[0, 0x52494646], [8, 0x57415645], [12, 0x666d7420], [36, 0x64617461]].forEach(([at, tag]) => v.setUint32(at, tag));
  v.setUint32(4, bytes.length - 8, true); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true);
  v.setUint32(24, 16000, true); v.setUint32(28, 32000, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true);
  v.setUint32(40, samples * 2, true);
  return bytes;
}

const chat = (content: string, more: object = {}) => Response.json({ choices: [{ message: { content }, ...more }] });
const groqLetter = (title = "Home", body = "I arrived.") => chat(JSON.stringify({ title, body }));
const groqHeard = (text: string, segments?: object[]) => Response.json({ text, segments });
const deepgramHeard = (transcript: string, confidence = 0.95) =>
  Response.json({ results: { channels: [{ alternatives: [{ transcript, confidence }] }] } });
const status = (code: number, headers = {}) => new Response("raw provider detail", { status: code, headers });

function fetches(...replies: (Response | Error | "hang")[]) {
  const post = vi.fn((_url: string, init: RequestInit) => {
    const next = replies.shift();
    if (next === "hang") return new Promise<Response>((_, reject) =>
      init.signal!.addEventListener("abort", () => reject(init.signal!.reason)));
    return next instanceof Response ? Promise.resolve(next) : Promise.reject(next ?? Error("unexpected call"));
  });
  vi.stubGlobal("fetch", post);
  return post;
}
const hosts = (post: ReturnType<typeof fetches>) => post.mock.calls.map(c => new URL(c[0]).host);

const base = { requestId: "00000000-0000-4000-8000-000000000000", voice: 1, words: "I arrived." };
const write = (env: Env, flags: object = { allowGroq: true, allowRouter: true }) =>
  send("letter", JSON.stringify({ ...base, ...flags }), env, "application/json");
const hear = (env: Env) => send("transcribe", wave(), env);
const zdr = { OPENROUTER_ZDR_CONFIRMED: "true" };

it("keeps clients without consent flags on Cloudflare", async () => {
  const post = fetches();
  expect((await write(make(zdr), {})).status).toBe(503);
  expect((await write(make(zdr), { allowRouter: true })).status).toBe(503);
  expect((await write(make(zdr), { allowGroq: "true" })).status).toBe(503);
  expect(post).not.toHaveBeenCalled();
});

it("uses Groq only with consent, with a strict schema and supported parameters", async () => {
  const post = fetches(groqLetter());
  expect(await (await write(make())).json()).toEqual({ text: "Home\nI arrived.", provider: "groq" });
  const sent = JSON.parse(post.mock.calls[0][1].body as string);
  expect(sent).toMatchObject({ model: "openai/gpt-oss-20b", reasoning_effort: "low", include_reasoning: false,
    response_format: { type: "json_schema", json_schema: { strict: true } } });
  expect(sent).not.toHaveProperty("reasoning_format");
  expect(post.mock.calls[0][1].redirect).toBe("manual");
});

it("keeps OpenRouter off until zero data retention is confirmed", async () => {
  const post = fetches(status(500));
  expect((await write(make())).status).toBe(503);
  expect(hosts(post)).toEqual(["api.groq.com"]);
});

it("runs the whole writing order: two Cloudflare models, Groq, OpenRouter", async () => {
  const run = vi.fn(async () => ({}));
  const post = fetches(status(503), chat("Home\nI arrived."));
  const reply = await write(make({ ...zdr, AI: { run } }));
  expect(await reply.json()).toEqual({ text: "Home\nI arrived.", provider: "openrouter" });
  expect(run).toHaveBeenCalledTimes(2);
  expect(hosts(post)).toEqual(["api.groq.com", "openrouter.ai"]);
  expect(JSON.parse(post.mock.calls[1][1].body as string)).toMatchObject({ model: "openrouter/free",
    provider: { zdr: true, data_collection: "deny", max_price: { prompt: 0, completion: 0 } } });
});

it("returns a stable code and nothing from the provider when everything fails", async () => {
  fetches(status(500), status(401));
  const reply = await write(make(zdr));
  expect(reply.status).toBe(503);
  expect(await reply.text()).toBe('{"error":"unavailable"}');
});

it("treats malformed, refused, truncated, translated, oversized or empty writing as failure", async () => {
  for (const bad of [chat("not json"), chat('{"title":"Home"}'), groqLetter("", "I arrived."),
      groqLetter("Sorry", "I'm sorry, but I can't help with that."), groqLetter("Home", "x".repeat(500)),
      groqLetter("Home", "நான் வந்தேன்."), groqLetter("Home", "..."),
      chat('{"title":"Home","body":"I arr"}', { finish_reason: "length" }),
      new Response("<html>", { status: 200 })]) {
    const post = fetches(bad, chat("Home\nI arrived."));
    expect(await (await write(make(zdr))).json()).toMatchObject({ provider: "openrouter" });
    expect(post).toHaveBeenCalledTimes(2);
  }
});

it("skips providers whose key is absent", async () => {
  const post = fetches(deepgramHeard("Hi"));
  expect(await (await hear(make({ GROQ_API_KEY: undefined }))).json()).toEqual({ text: "Hi", provider: "deepgram" });
  expect(post).toHaveBeenCalledTimes(1);
  expect((await hear(make({ GROQ_API_KEY: undefined, DEEPGRAM_API_KEY: undefined }))).status).toBe(503);
});

it("rests a provider after 429 for Retry-After", async () => {
  vi.useFakeTimers({ toFake: ["Date"] });
  const post = fetches(status(429, { "retry-after": "30" }), groqHeard("one"), groqHeard("two"), deepgramHeard("three"));
  expect(await (await hear(make())).json()).toMatchObject({ text: "one", provider: "groq" });
  expect(await (await hear(make())).json()).toMatchObject({ text: "two", provider: "groq" });
  vi.setSystemTime(Date.now() + 31_000);
  expect(await (await hear(make())).json()).toEqual({ text: "three", provider: "deepgram" });
  expect(post).toHaveBeenCalledTimes(4);
});

it("rests after 5xx but not after a 4xx caused by the input", async () => {
  let post = fetches(status(400), groqHeard("b"), deepgramHeard("a"));
  expect(await (await hear(make())).json()).toMatchObject({ provider: "groq" });
  expect(await (await hear(make())).json()).toMatchObject({ provider: "deepgram" });
  expect(hosts(post)).toEqual(["api.deepgram.com", "api.groq.com", "api.deepgram.com"]);
  post = fetches(status(500), groqHeard("c"), groqHeard("d"));
  expect(await (await hear(make())).json()).toMatchObject({ provider: "groq" });
  expect(await (await hear(make())).json()).toMatchObject({ provider: "groq" });
  expect(hosts(post)).toEqual(["api.deepgram.com", "api.groq.com", "api.groq.com"]);
});

it.each([["Groq", 15_000], ["Deepgram", 20_000]])("times out %s and aborts its request", async (name, ms) => {
  vi.useFakeTimers();
  const post = name === "Groq" ? fetches(status(500), "hang") : fetches("hang", groqHeard("late"));
  const reply = hear(make());
  await vi.advanceTimersByTimeAsync(ms + 100);
  expect((await reply).status).toBe(name === "Groq" ? 503 : 200);
  expect(post.mock.calls[name === "Groq" ? 1 : 0][1].signal!.aborted).toBe(true);
});

it.each([["Groq text", 8_000, "openrouter.ai"], ["OpenRouter", 9_000, ""]])("times out %s", async (name, ms, next) => {
  vi.useFakeTimers();
  const post = name === "Groq text" ? fetches("hang", chat("Home\nI arrived.")) : fetches(status(500), "hang");
  const reply = write(make(zdr));
  await vi.advanceTimersByTimeAsync(ms + 100);
  expect((await reply).status).toBe(next ? 200 : 503);
  expect(post).toHaveBeenCalledTimes(2);
});

it("rejects a bad WAV header or content type before any provider", async () => {
  const post = fetches();
  const wrong = wave();
  wrong[24] = 0;
  const reply = await send("transcribe", wrong, make());
  expect([reply.status, await reply.json()]).toEqual([400, { error: "bad_audio" }]);
  expect((await send("transcribe", new Uint8Array(46), make())).status).toBe(400);
  expect((await send("transcribe", wave(), make(), "audio/mpeg")).status).toBe(415);
  expect(post).not.toHaveBeenCalled();
});

it("sends Deepgram Tamil and English hints with model-improvement opt-out", async () => {
  const post = fetches(deepgramHeard("வணக்கம் hello"));
  expect(await (await hear(make())).json()).toEqual({ text: "வணக்கம் hello", provider: "deepgram" });
  expect(post).toHaveBeenCalledTimes(1);
  const url = new URL(post.mock.calls[0][0]);
  expect(url.searchParams.getAll("language_hint")).toEqual(["ta", "en"]);
  expect(url.searchParams.get("language")).toBe("multi");
  expect(url.searchParams.get("mip_opt_out")).toBe("true");
});

const quiet = (no_speech_prob: number, avg_logprob: number) => [{ text: " Thank you.", no_speech_prob, avg_logprob }];

it("reports clear silence without sending the audio to a second company", async () => {
  const post = fetches(deepgramHeard(""));
  expect(await (await hear(make({ GROQ_API_KEY: undefined }))).json()).toEqual({ text: "", silent: true, provider: "deepgram" });
  expect(post).toHaveBeenCalledTimes(1);
});

it("confirms a Deepgram silence with Groq and otherwise keeps Deepgram first", async () => {
  const post = fetches(deepgramHeard(""), groqHeard(" Thank you.", quiet(0.98, -1.3)));
  expect(await (await hear(make())).json()).toEqual({ text: "", silent: true, provider: "groq" });
  expect(hosts(post)).toEqual(["api.deepgram.com", "api.groq.com"]);
});

it("falls back to Groq when Deepgram fails or returns a doubtful empty result", async () => {
  fetches(deepgramHeard(""), groqHeard(" Thank you.", quiet(0.8, -0.3)));
  expect(await (await hear(make())).json()).toEqual({ text: "", silent: true, provider: "groq" });
  fetches(deepgramHeard(""), groqHeard("Thank you."));
  expect(await (await hear(make())).json()).toEqual({ text: "Thank you.", provider: "groq" });
});

it("does not call a failure silence, or accept garbage", async () => {
  for (const first of [deepgramHeard("mumble", 0.1), deepgramHeard("x".repeat(6001)), Response.json({})]) {
    fetches(first, groqHeard("la la", [{ text: "la la", compression_ratio: 5 }]));
    const reply = await hear(make());
    expect([reply.status, await reply.json()]).toEqual([503, { error: "unavailable" }]);
  }
});

it("drops silent segments from an otherwise spoken recording", async () => {
  fetches(deepgramHeard(""), groqHeard("Hello. Thank you.", [{ text: "Hello.", no_speech_prob: 0.1, avg_logprob: -0.2 },
    { text: " Thank you.", no_speech_prob: 0.9, avg_logprob: -1.4 }]));
  expect(await (await hear(make())).json()).toEqual({ text: "Hello.", provider: "groq" });
});

it("opens a diary with the exact greeting and never accepts the greeting alone", async () => {
  const diary = () => send("letter", JSON.stringify({ ...base, voice: 0, allowGroq: true }), make(), "application/json");
  fetches(groqLetter("Home", "Dear Diary: I arrived."));
  expect(await (await diary()).json()).toMatchObject({ text: "Home\nDear Diary, I arrived." });
  fetches(groqLetter("Home", ""));
  expect((await diary()).status).toBe(503);
  fetches(groqLetter("Home", "Dear Diary,"));
  expect((await diary()).status).toBe(503);
});
