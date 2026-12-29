import { ConvexHttpClient } from "convex/browser";
import { makeFunctionReference } from "convex/server";
import { AwsClient } from "aws4fetch";
import { nativeCleanupClient, purgeVersionBatch } from "./b2-cleanup";
import { runCleanup } from "./cleanup-runner";

type Media = { mimeType: string; size: number; sha256: string; completed?: boolean };
type Bucket = {
  get(key: string): Promise<{ body: ReadableStream; httpMetadata?: { contentType?: string } } | null>;
  head?(key: string): Promise<{ size: number; contentType: string } | null>;
  put(key: string, value: ArrayBuffer, options: { onlyIf: { etagDoesNotMatch: string }; httpMetadata: { contentType: string } }): Promise<unknown>;
};
type Env = { MEDIA: Bucket; CONVEX_URL: string };
type Authorize = (token: string, id: string, operation: "read" | "write") => Promise<Media | null>;
const maximum = 20 * 1024 * 1024;

// ConvexHttpClient reports a rejected JWT as a JSON error message.
function invalidAuthHeader(error: unknown): boolean {
  if (!(error instanceof Error)) return false;
  try { return JSON.parse(error.message).code === "InvalidAuthHeader"; }
  catch { return false; }
}


async function limitedBody(request: Request, size: number): Promise<ArrayBuffer | null> {
  if (!request.body) return null;
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  // Bound in-flight writes before retired uploads can be cleaned up.
  const timeout = setTimeout(() => { void reader.cancel("Upload timed out").catch(() => {}); }, 120000);
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > size || total > maximum) { await reader.cancel(); return null; }
      chunks.push(value);
    }
  } finally { clearTimeout(timeout); reader.releaseLock(); }
  if (total !== size) return null;
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.byteLength; }
  return bytes.buffer;
}

function errorResponse(status: number, code: string, message: string, requestId: string, extraHeaders: HeadersInit = {}): Response {
  if (status >= 500) console.error("Shared media gateway error", { requestId, code });
  return new Response(message, { status, headers: {
    "Cache-Control": "private, no-store",
    "X-Content-Type-Options": "nosniff",
    "X-Rosit-Error": code,
    "X-Rosit-Request-Id": requestId,
    ...extraHeaders,
  } });
}

async function markComplete(complete: (token: string, id: string) => Promise<void>, token: string, id: string, requestId: string): Promise<Response | null> {
  try { await complete(token, id); return null; }
  catch (error) {
    const message = error instanceof Error ? error.message : "";
    if (message.includes("Access denied") || message.includes("Sign in required")) return errorResponse(404, "media_not_found", "Not found", requestId);
    return errorResponse(503, "completion_pending", "Upload saved; confirmation is pending. Retry shortly.", requestId);
  }
}

export async function handle(request: Request, env: Env, authorize: Authorize, complete: (token: string, id: string) => Promise<void>, requestId = crypto.randomUUID()): Promise<Response> {
  const headers = { "Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff", "X-Rosit-Request-Id": requestId };
  const url = new URL(request.url);
  const match = /^\/media\/([a-zA-Z0-9]{16,128})$/.exec(url.pathname);
  if (!match) return errorResponse(404, "route_not_found", "Not found", requestId);
  if (request.method !== "GET" && request.method !== "PUT") return errorResponse(405, "method_not_allowed", "Method not allowed", requestId, { Allow: "GET, PUT" });
  const auth = /^Bearer ([^\s]+)$/.exec(request.headers.get("Authorization") ?? "");
  if (!auth) return errorResponse(401, "authentication_required", "Unauthorized", requestId);
  let media: Media | null;
  try { media = await authorize(auth[1], match[1], request.method === "GET" ? "read" : "write"); }
  catch (error) {
    if (invalidAuthHeader(error)) return errorResponse(401, "authentication_required", "Sign in again", requestId);
    return errorResponse(503, "authorization_unavailable", "Authorization temporarily unavailable", requestId);
  }
  if (!media) return errorResponse(404, "media_not_found", "Not found", requestId);
  if (!/^[a-f0-9]{64}$/.test(media.sha256) || !Number.isSafeInteger(media.size) || media.size < 1 || media.size > maximum || typeof media.mimeType !== "string") {
    return errorResponse(503, "invalid_media_record", "Media record unavailable", requestId);
  }
  const key = `media/${match[1]}/${media.sha256}`;
  if (request.method === "GET") return readMedia(env, key, media, headers, requestId);
  if (request.headers.get("Content-Type") !== media.mimeType) return errorResponse(400, "invalid_upload", "Invalid upload", requestId);
  // A successful reservation is immutable. A lost response can be retried
  // without creating another B2 version or charging storage again.
  if (media.completed) return new Response(null, { status: 201, headers });
  const body = await uploadBody(request, media, requestId);
  if (body instanceof Response) return body;
  return await storeMedia(env, key, media, body, requestId)
    ?? await markComplete(complete, auth[1], match[1], requestId)
    ?? new Response(null, { status: 201, headers });
}

async function readMedia(env: Env, key: string, media: Media, headers: Record<string, string>, requestId: string): Promise<Response> {
  let object: Awaited<ReturnType<Bucket["get"]>>;
  try { object = await env.MEDIA.get(key); }
  catch { return errorResponse(503, "storage_unavailable", "Shared storage is temporarily unavailable", requestId); }
  if (!object) return errorResponse(404, "media_not_found", "Not found", requestId);
  return new Response(object.body, { headers: { ...headers, "Content-Type": media.mimeType, "Content-Disposition": "attachment" } });
}

/** The uploaded bytes, if they are the ones that were announced. */
async function uploadBody(request: Request, media: Media, requestId: string): Promise<ArrayBuffer | Response> {
  let body: ArrayBuffer | null;
  try { body = await limitedBody(request, media.size); }
  catch { return errorResponse(400, "invalid_upload", "Upload body could not be read", requestId); }
  if (!body) return errorResponse(400, "invalid_upload", "Invalid upload", requestId);
  const digest = Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", body)), b => b.toString(16).padStart(2, "0")).join("");
  return digest === media.sha256 ? body : errorResponse(400, "invalid_upload", "Invalid upload", requestId);
}

/** Null when the bytes are in the store, also when an earlier try had put them there. */
async function storeMedia(env: Env, key: string, media: Media, body: ArrayBuffer, requestId: string): Promise<Response | null> {
  try {
    // B2 has no documented conditional PutObject header. HEAD makes retries safe
    // when storage accepted a prior request but Convex did not confirm it.
    const existing = env.MEDIA.head ? await env.MEDIA.head(key) : null;
    if (existing) {
      const same = existing.size === media.size && existing.contentType === media.mimeType;
      return same ? null : errorResponse(409, "upload_conflict", "Stored media does not match this upload", requestId);
    }
    const stored = await env.MEDIA.put(key, body, { onlyIf: { etagDoesNotMatch: "*" }, httpMetadata: { contentType: media.mimeType } });
    return stored ? null : errorResponse(409, "upload_conflict", "Upload conflicts with an existing object", requestId);
  } catch { return errorResponse(503, "storage_unavailable", "Shared storage is temporarily unavailable", requestId); }
}

type WorkerEnv = { CONVEX_URL: string; B2_ENDPOINT: string; B2_BUCKET: string; B2_REGION: string; B2_KEY_ID: string; B2_APPLICATION_KEY: string; MEDIA_GATEWAY_SECRET: string };

// The B2 PutObject adapter does not send a conditional-write header. The
// reserved SHA-256 makes the key content-addressed; the gateway checks bytes.
/** The store's own status and error code go to the log, never a key, a name or any content. */
async function refused(response: Response, what: string) {
  const code = /<Code>(\w{1,60})<\/Code>/.exec(await response.text().catch(() => ""))?.[1] ?? "";
  console.error(`${what}: ${response.status} ${code}`);
  return new Error(what);
}

export function b2Bucket(env: WorkerEnv): Bucket {
  const endpoint = new URL(env.B2_ENDPOINT);
  if (endpoint.protocol !== "https:" || !/^s3\.[a-z0-9-]+\.backblazeb2\.com$/.test(endpoint.hostname) || endpoint.hostname !== `s3.${env.B2_REGION}.backblazeb2.com` || endpoint.port || endpoint.username || endpoint.password || endpoint.pathname !== "/" || endpoint.search || endpoint.hash) throw new Error("Invalid storage endpoint");
  if (!/^[a-z0-9-]{6,50}$/.test(env.B2_BUCKET) || !env.B2_KEY_ID || !env.B2_APPLICATION_KEY || !/^[a-z0-9-]{1,32}$/.test(env.B2_REGION)) throw new Error("Invalid storage configuration");
  const client = new AwsClient({ accessKeyId: env.B2_KEY_ID, secretAccessKey: env.B2_APPLICATION_KEY, service: "s3", region: env.B2_REGION });
  const url = (key: string) => `${endpoint.origin}/${env.B2_BUCKET}/${key}`;
  return {
    async get(key) {
      const response = await client.fetch(url(key), { method: "GET", signal: AbortSignal.timeout(120000) });
      if (response.status === 404) return null;
      if (!response.ok || !response.body) throw await refused(response, "Storage read failed");
      return { body: response.body };
    },
    async head(key) {
      const response = await client.fetch(url(key), { method: "HEAD", signal: AbortSignal.timeout(120000) });
      if (response.status === 404) return null;
      const size = Number(response.headers.get("Content-Length"));
      const contentType = response.headers.get("Content-Type");
      if (!response.ok || !Number.isSafeInteger(size) || size < 0 || !contentType) throw await refused(response, "Storage check failed");
      return { size, contentType };
    },
    async put(key, value, options) {
      const response = await client.fetch(url(key), { method: "PUT", headers: { "Content-Type": options.httpMetadata.contentType }, body: value, signal: AbortSignal.timeout(120000) });
      if (!response.ok) throw await refused(response, "Storage write failed");
      return true;
    },
  };
}

export default {
  async fetch(request: Request, env: WorkerEnv): Promise<Response> {
    const requestId = crypto.randomUUID();
    try { return await handle(request, { CONVEX_URL: env.CONVEX_URL, MEDIA: b2Bucket(env) }, async (token, mediaId, operation) => {
      const client = new ConvexHttpClient(env.CONVEX_URL);
      client.setAuth(token);
      const reference = makeFunctionReference<"query", { mediaId: string; operation: "read" | "write" }, Media | null>("media:authorize");
      return await client.query(reference, { mediaId, operation });
    }, async (token, mediaId) => {
      const client = new ConvexHttpClient(env.CONVEX_URL);
      client.setAuth(token);
      const reference = makeFunctionReference<"mutation", { mediaId: string; gatewaySecret: string }, null>("media:complete");
      await client.mutation(reference, { mediaId, gatewaySecret: env.MEDIA_GATEWAY_SECRET });
    }, requestId); } catch {
      return errorResponse(503, "gateway_unavailable", "Shared service is temporarily unavailable", requestId);
    }
  },
  async scheduled(_event: unknown, env: WorkerEnv): Promise<void> {
    const client = new ConvexHttpClient(env.CONVEX_URL);
    const secret = env.MEDIA_GATEWAY_SECRET;
    const retire = makeFunctionReference<"mutation", { gatewaySecret: string }, number>("cleanup:retireExpired");
    const due = makeFunctionReference<"query", { gatewaySecret: string }, Array<{ mediaId: string; sha256: string; sweepAt: number }>>("cleanup:due");
    const record = makeFunctionReference<"mutation", { gatewaySecret: string; mediaId: string; sweepAt: number; complete: boolean }, boolean>("cleanup:recordSweep");
    let storage: Awaited<ReturnType<typeof nativeCleanupClient>> | undefined;
    try {
      const result = await runCleanup({
        retire: () => client.mutation(retire, { gatewaySecret: secret }),
        due: () => client.query(due, { gatewaySecret: secret }),
        purge: async key => {
          storage ??= await nativeCleanupClient(env);
          return purgeVersionBatch(storage.post, storage.bucketId, key);
        },
        record: (candidate, complete) => client.mutation(record, { gatewaySecret: secret, mediaId: candidate.mediaId, sweepAt: candidate.sweepAt, complete }),
        reportFailure: reason => console.error("Shared media cleanup step failed", { reason }),
      });
      // Aggregates only; never log object keys, account IDs or content.
      console.log("Shared media cleanup", result);
    } catch { console.error("Shared media cleanup unavailable"); }
  },
};
