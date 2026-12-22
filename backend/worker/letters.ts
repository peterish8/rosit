import { ConvexHttpClient } from "convex/browser";
import { makeFunctionReference } from "convex/server";

import { isVoice, MAX_AUDIO, Providers, transcribe, validRecording, writeLetter } from "./providers";

type Limiter = { limit(input: { key: string }): Promise<{ success: boolean }> };
export interface Env extends Providers {
  CONVEX_URL: string;
  /** Per address, before the session is checked. */
  GATE: Limiter;
  /** Per signed-in account. */
  LIMIT: Limiter;
}

const MAX_JSON = 16_000;
/** Whole-request deadlines for provider work. The app waits 42 s for a letter and 55 s for speech. */
const LETTER_MS = 32_000;
const SPEECH_MS = 40_000;
const UPLOAD_MS = 30_000;
const AUTH_MS = 8_000;

type ErrorCode = "not_found" | "unauthorized" | "rate_limited" | "too_large" | "unsupported_type" |
  "bad_request" | "bad_audio" | "unavailable";

const reply = (status: number, body: object, extra: Record<string, string> = {}) => Response.json(body, {
  status, headers: { "Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff", ...extra },
});
const fail = (status: number, error: ErrorCode) =>
  reply(status, { error }, status === 429 ? { "Retry-After": "60" } : {});

class TooLarge extends Error {}

function within<T>(work: Promise<T>, signal: AbortSignal) {
  return new Promise<T>((resolve, reject) => {
    const stop = () => reject(signal.reason);
    if (signal.aborted) stop();
    else signal.addEventListener("abort", stop, { once: true });
    work.then(resolve, reject).finally(() => signal.removeEventListener("abort", stop));
  });
}

/** Counts bytes as they arrive, so a missing or false Content-Length cannot get past the limit. */
async function readBody(request: Request, max: number, signal: AbortSignal) {
  const reader = request.body?.getReader();
  if (!reader) return new Uint8Array(0);
  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    for (;;) {
      const { done, value } = await within(reader.read(), signal);
      if (done) break;
      total += value.byteLength;
      if (total > max) throw new TooLarge();
      chunks.push(value);
    }
  } catch (error) {
    reader.cancel().catch(() => {});
    throw error;
  }
  const bytes = new Uint8Array(total);
  let at = 0;
  for (const chunk of chunks) { bytes.set(chunk, at); at += chunk.byteLength; }
  return bytes;
}

/** Only read after the token has been verified. */
function account(token: string) {
  try {
    const sub = JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/"))).sub;
    return typeof sub === "string" && sub ? sub : null;
  } catch { return null; }
}

export async function letter(request: Request, env: Env, authorize: (token: string) => Promise<void>) {
  const path = new URL(request.url).pathname;
  const speech = path === "/transcribe";
  if ((!speech && path !== "/letter") || request.method !== "POST") return fail(404, "not_found");
  const token = /^Bearer (\S+)$/.exec(request.headers.get("authorization") || "")?.[1];
  if (!token || token.length > 4096) return fail(401, "unauthorized");
  const max = speech ? MAX_AUDIO : MAX_JSON;
  const declared = request.headers.get("content-length");
  if (declared !== null && !(Number(declared) <= max)) return fail(413, "too_large");
  if (speech && request.headers.get("content-type") !== "audio/wav") return fail(415, "unsupported_type");

  try {
    const address = request.headers.get("CF-Connecting-IP") || "unknown";
    if (!(await env.GATE.limit({ key: address })).success) return fail(429, "rate_limited");
    try { await within(authorize(token), AbortSignal.timeout(AUTH_MS)); }
    catch { return fail(401, "unauthorized"); }
    if (!(await env.LIMIT.limit({ key: account(token) ?? address })).success) return fail(429, "rate_limited");

    const bytes = await readBody(request, max, AbortSignal.any([request.signal, AbortSignal.timeout(UPLOAD_MS)]));
    // Ends provider work when the whole request runs long or the app goes away.
    const signal = AbortSignal.any([request.signal, AbortSignal.timeout(speech ? SPEECH_MS : LETTER_MS)]);

    if (speech) {
      if (!validRecording(bytes.buffer)) return fail(400, "bad_audio");
      const { value, provider } = await transcribe(env, bytes.buffer, signal);
      return reply(200, { text: value, provider, ...(value ? {} : { silent: true }) });
    }

    let input: Record<string, unknown> | null = null;
    try { input = JSON.parse(new TextDecoder().decode(bytes)); } catch { /* rejected below */ }
    const words = input?.words;
    const voice = input?.voice;
    if (typeof words !== "string" || !words.trim() || words.length > 3000 || !isVoice(voice) ||
        !/^[a-f0-9-]{36}$/i.test(String(input?.requestId))) return fail(400, "bad_request");
    const { value, provider } = await writeLetter(env, words, voice,
      { groq: input?.allowGroq === true, router: input?.allowRouter === true }, signal);
    return reply(200, { text: value, provider });
  } catch (error) {
    return error instanceof TooLarge ? fail(413, "too_large") : fail(503, "unavailable");
  }
}

export default {
  fetch(request: Request, env: Env) {
    return letter(request, env, async token => {
      const client = new ConvexHttpClient(env.CONVEX_URL, { logger: false });
      client.setAuth(token);
      await client.query(makeFunctionReference<"query">("buckets:listMine"), { paginationOpts: { cursor: null, numItems: 1 } });
    });
  }
};
