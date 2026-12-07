import { ConvexHttpClient } from "convex/browser";
import { makeFunctionReference } from "convex/server";
import { AwsClient } from "aws4fetch";
import { nativeCleanupClient, purgeVersionBatch } from "./b2-cleanup";
import { runCleanup } from "./cleanup-runner";

type Media = { mimeType: string; size: number; sha256: string; completed?: boolean };
type Bucket = {
  get(key: string): Promise<{ body: ReadableStream; httpMetadata?: { contentType?: string } } | null>;
  put(key: string, value: ArrayBuffer, options: { onlyIf: { etagDoesNotMatch: string }; httpMetadata: { contentType: string } }): Promise<unknown>;
};
type Env = { MEDIA: Bucket; CONVEX_URL: string };
type Authorize = (token: string, id: string, operation: "read" | "write") => Promise<Media | null>;
const maximum = 20 * 1024 * 1024;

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

export async function handle(request: Request, env: Env, authorize: Authorize, complete: (token: string, id: string) => Promise<void>): Promise<Response> {
  const headers = { "Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff" };
  const url = new URL(request.url);
  const match = /^\/media\/([a-zA-Z0-9]{16,128})$/.exec(url.pathname);
  if (!match || (request.method !== "GET" && request.method !== "PUT")) return new Response("Not found", { status: 404, headers });
  const auth = /^Bearer ([^\s]+)$/.exec(request.headers.get("Authorization") ?? "");
  if (!auth) return new Response("Unauthorized", { status: 401, headers });
  let media: Media | null;
  try { media = await authorize(auth[1], match[1], request.method === "GET" ? "read" : "write"); }
  catch { return new Response("Authorization unavailable", { status: 503, headers }); }
  if (!media) return new Response("Not found", { status: 404, headers });
  if (!/^[a-f0-9]{64}$/.test(media.sha256)) return new Response("Invalid media", { status: 503, headers });
  const key = `media/${match[1]}/${media.sha256}`;
  if (request.method === "GET") {
    const object = await env.MEDIA.get(key);
    if (!object) return new Response("Not found", { status: 404, headers });
    return new Response(object.body, { headers: { ...headers, "Content-Type": media.mimeType, "Content-Disposition": "attachment" } });
  }
  if (request.headers.get("Content-Type") !== media.mimeType || media.size < 1 || media.size > maximum) return new Response("Invalid upload", { status: 400, headers });
  // A successful reservation is immutable. A lost response may be retried
  // without creating another B2 file version or charging storage again.
  if (media.completed) return new Response(null, { status: 201, headers });
  const body = await limitedBody(request, media.size);
  if (!body) return new Response("Invalid upload", { status: 400, headers });
  const digest = Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", body)), b => b.toString(16).padStart(2, "0")).join("");
  if (digest !== media.sha256) return new Response("Invalid upload", { status: 400, headers });
  const stored = await env.MEDIA.put(key, body, { onlyIf: { etagDoesNotMatch: "*" }, httpMetadata: { contentType: media.mimeType } });
  if (stored) await complete(auth[1], match[1]);
  return new Response(null, { status: stored ? 201 : 409, headers });
}

type WorkerEnv = { CONVEX_URL: string; B2_ENDPOINT: string; B2_BUCKET: string; B2_REGION: string; B2_KEY_ID: string; B2_APPLICATION_KEY: string; MEDIA_GATEWAY_SECRET: string };

// B2 does not implement conditional PutObject. The reserved SHA-256 makes the
// object name content-addressed; the gateway checks the bytes before every PUT.
export function b2Bucket(env: WorkerEnv): Bucket {
  const endpoint = new URL(env.B2_ENDPOINT);
  if (endpoint.protocol !== "https:" || !/^s3\.[a-z0-9-]+\.backblazeb2\.com$/.test(endpoint.hostname) || endpoint.pathname !== "/") throw new Error("Invalid storage endpoint");
  if (!/^[a-zA-Z0-9-]{6,50}$/.test(env.B2_BUCKET)) throw new Error("Invalid bucket name");
  const client = new AwsClient({ accessKeyId: env.B2_KEY_ID, secretAccessKey: env.B2_APPLICATION_KEY, service: "s3", region: env.B2_REGION });
  const url = (key: string) => `${endpoint.origin}/${env.B2_BUCKET}/${key}`;
  return {
    async get(key) {
      const response = await client.fetch(url(key), { method: "GET", signal: AbortSignal.timeout(120000) });
      if (response.status === 404) return null;
      if (!response.ok || !response.body) throw new Error("Storage read failed");
      return { body: response.body };
    },
    async put(key, value, options) {
      const response = await client.fetch(url(key), { method: "PUT", headers: { "Content-Type": options.httpMetadata.contentType }, body: value, signal: AbortSignal.timeout(120000) });
      if (!response.ok) throw new Error("Storage write failed");
      return true;
    },
  };
}

export default {
  async fetch(request: Request, env: WorkerEnv): Promise<Response> {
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
    }); } catch { return new Response("Storage unavailable", { status: 503, headers: { "Cache-Control": "private, no-store" } }); }
  },
  async scheduled(_event: unknown, env: WorkerEnv): Promise<void> {
    const client = new ConvexHttpClient(env.CONVEX_URL);
    const secret = env.MEDIA_GATEWAY_SECRET;
    const retire = makeFunctionReference<"mutation", { gatewaySecret: string }, number>("cleanup:retireExpired");
    const due = makeFunctionReference<"query", { gatewaySecret: string }, Array<{ mediaId: string; sha256: string; sweepAt: number }>>("cleanup:due");
    const record = makeFunctionReference<"mutation", { gatewaySecret: string; mediaId: string; sweepAt: number }, boolean>("cleanup:recordSweep");
    let storage: Awaited<ReturnType<typeof nativeCleanupClient>> | undefined;
    try {
      const result = await runCleanup({
        retire: () => client.mutation(retire, { gatewaySecret: secret }),
        due: () => client.query(due, { gatewaySecret: secret }),
        purge: async key => {
          storage ??= await nativeCleanupClient(env);
          return purgeVersionBatch(storage.post, storage.bucketId, key);
        },
        record: candidate => client.mutation(record, { gatewaySecret: secret, mediaId: candidate.mediaId, sweepAt: candidate.sweepAt }),
        reportFailure: reason => console.error("Shared media cleanup step failed", { reason }),
      });
      // Aggregates only; never log object keys, account IDs or content.
      console.log("Shared media cleanup", result);
    } catch { console.error("Shared media cleanup unavailable"); }
  },
};
