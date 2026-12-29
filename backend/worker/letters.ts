import { ConvexHttpClient } from "convex/browser";
import { makeFunctionReference } from "convex/server";

import { isVoice, MAX_AUDIO, Providers, suggestVision, transcribe, validRecording, VisionBucket, VisionMemory, writeLetter } from "./providers";

type Limiter = { limit(input: { key: string }): Promise<{ success: boolean }> };
export interface Env extends Providers {
  CONVEX_URL: string;
  /** Per address, before the session is checked. */
  GATE: Limiter;
  /** Per signed-in account. */
  LIMIT: Limiter;
}

const MAX_JSON = 16_000;
const MAX_VISION_JSON = 2_800_000;
const MAX_VISION_IMAGE = 2_000_000;
/** Whole-request deadlines for provider work. The app waits 42 s for a letter and 55 s for speech. */
const LETTER_MS = 32_000;
const SPEECH_MS = 40_000;
const VISION_MS = 20_000;
const UPLOAD_MS = 30_000;
const AUTH_MS = 8_000;

type ErrorCode = "not_found" | "unauthorized" | "rate_limited" | "too_large" | "unsupported_type" |
  "bad_request" | "bad_audio" | "bad_image" | "unavailable";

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

/** What each kind of request may send, how its requests are counted, and how long it may take. */
const BOUNDS: Record<string, { max: number; prefix: string; time: number }> = {
  "/transcribe": { max: MAX_AUDIO, prefix: "speech:", time: SPEECH_MS },
  "/vision": { max: MAX_VISION_JSON, prefix: "vision:", time: VISION_MS },
  "/letter": { max: MAX_JSON, prefix: "letters:", time: LETTER_MS },
};

export async function letter(request: Request, env: Env, authorize: (token: string) => Promise<void>) {
  const path = new URL(request.url).pathname;
  const speech = path === "/transcribe";
  const vision = path === "/vision";
  if ((!speech && !vision && path !== "/letter") || request.method !== "POST") return fail(404, "not_found");
  const { max, prefix, time } = BOUNDS[path];
  const token = /^Bearer (\S+)$/.exec(request.headers.get("authorization") || "")?.[1];
  if (!token || token.length > 4096) return fail(401, "unauthorized");
  const declared = request.headers.get("content-length");
  if (declared !== null && !(Number(declared) <= max)) return fail(413, "too_large");
    if ((speech && request.headers.get("content-type") !== "audio/wav") ||
        (vision && request.headers.get("content-type") !== "application/json")) return fail(415, "unsupported_type");

  try {
    const address = request.headers.get("CF-Connecting-IP") || "unknown";
    if (!(await env.GATE.limit({ key: prefix + address })).success) return fail(429, "rate_limited");
    try { await within(authorize(token), AbortSignal.timeout(AUTH_MS)); }
    catch { return fail(401, "unauthorized"); }
    if (!(await env.LIMIT.limit({ key: prefix + (account(token) ?? address) })).success) return fail(429, "rate_limited");

    const bytes = await readBody(request, max, AbortSignal.any([request.signal, AbortSignal.timeout(UPLOAD_MS)]));
    // Ends provider work when the whole request runs long or the app goes away.
    const signal = AbortSignal.any([request.signal, AbortSignal.timeout(time)]);

    if (vision) {
      let input: Record<string, unknown> | null = null;
      try { input = JSON.parse(new TextDecoder().decode(bytes)); } catch { /* rejected below */ }
      const encoded = input?.image;
      const rawBuckets = input?.buckets;
      const rawRecent = input?.recent;
      if (typeof encoded !== "string" || !Array.isArray(rawBuckets) || rawBuckets.length > 100 ||
          !Array.isArray(rawRecent) || rawRecent.length > 100) return fail(400, "bad_request");
      if (!encoded || encoded.length > Math.ceil(MAX_VISION_IMAGE * 4 / 3) + 4 ||
          !/^[A-Za-z0-9+/]*={0,2}$/.test(encoded)) return fail(400, "bad_image");
      let binary: string;
      try { binary = atob(encoded); } catch { return fail(400, "bad_image"); }
      if (binary.length < 4 || binary.length > MAX_VISION_IMAGE || binary.charCodeAt(0) !== 0xff ||
          binary.charCodeAt(1) !== 0xd8 || binary.charCodeAt(binary.length - 2) !== 0xff ||
          binary.charCodeAt(binary.length - 1) !== 0xd9) return fail(400, "bad_image");
      const buckets: VisionBucket[] = [];
      for (const value of rawBuckets) {
        const bucket = value as Record<string, unknown>;
        if (!bucket || typeof bucket.id !== "string" || !/^[a-f0-9-]{36}$/i.test(bucket.id) ||
            typeof bucket.name !== "string" || !bucket.name.trim() || bucket.name.length > 40) return fail(400, "bad_request");
        if (!buckets.some(old => old.id === bucket.id)) buckets.push({ id: bucket.id, name: bucket.name.trim() });
      }
      const ids = new Set(buckets.map(bucket => bucket.id));
      const recent: VisionMemory[] = [];
      for (const value of rawRecent) {
        const memory = value as Record<string, unknown>;
        if (!memory || typeof memory.bucketId !== "string" || !/^[a-f0-9-]{36}$/i.test(memory.bucketId) ||
            typeof memory.title !== "string" || memory.title.length > 120) return fail(400, "bad_request");
        if (ids.has(memory.bucketId) && memory.title.trim()) recent.push({ bucketId: memory.bucketId, title: memory.title.trim() });
      }
      const image = Uint8Array.from(binary, value => value.charCodeAt(0));
      const result = await suggestVision(env, image, buckets, recent, signal);
      return reply(200, result);
    }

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
      await client.query(makeFunctionReference<"query">("letters:authorize"), {});
    });
  }
};
