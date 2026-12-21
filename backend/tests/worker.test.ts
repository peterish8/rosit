import { afterEach, describe, expect, test, vi } from "vitest";
import { b2Bucket, handle } from "../worker/index";

const id = "abcdefghijklmnop12345678";
const token = { Authorization: "Bearer test-token" };
const info = { mimeType: "image/jpeg", size: 3, sha256: "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad" };
function fixture() {
  const objects = new Map<string, ArrayBuffer>();
  const stats = { writes: 0 };
  const env = { CONVEX_URL: "https://example.test", MEDIA: {
    async get(key: string) { const body = objects.get(key); return body ? { body: new Response(body).body! } : null; },
    async head(key: string) { const body = objects.get(key); return body ? { size: body.byteLength, contentType: "image/jpeg" } : null; },
    async put(key: string, value: ArrayBuffer) { stats.writes++; objects.set(key, value); return {}; },
  } };
  return { env, objects, stats };
}
describe("private media gateway", () => {
  test("requires a bearer token and fails closed when authorization fails", async () => {
    const { env } = fixture();
    const unauthorized = await handle(new Request(`https://example.test/media/${id}`), env, async () => info, async () => {});
    expect(unauthorized.status).toBe(401);
    expect(unauthorized.headers.get("X-Rosit-Error")).toBe("authentication_required");
    expect(unauthorized.headers.get("X-Rosit-Request-Id")).toMatch(/^[0-9a-f-]{36}$/);
    expect((await handle(new Request(`https://example.test/media/${id}`, { headers: token }), env, async () => null, async () => {})).status).toBe(404);
    const unavailable = await handle(new Request(`https://example.test/media/${id}`, { headers: token }), env, async () => { throw new Error(); }, async () => {});
    expect(unavailable.status).toBe(503);
    expect(unavailable.headers.get("X-Rosit-Error")).toBe("authorization_unavailable");
    const expired = await handle(new Request(`https://example.test/media/${id}`, { headers: token }), env,
      async () => { throw new Error('{"code":"InvalidAuthHeader","message":"Invalid JWT"}'); }, async () => {});
    expect(expired.status).toBe(401);
    expect(expired.headers.get("X-Rosit-Error")).toBe("authentication_required");
    expect((await handle(new Request(`https://example.test/media/${id}`, { method: "DELETE", headers: token }), env, async () => info, async () => {})).status).toBe(405);
  });
  test("checks size and type, prevents overwrites, and reauthorizes reads", async () => {
    const { env, objects, stats } = fixture();
    const upload = (body: string, type = "image/jpeg") => new Request(`https://example.test/media/${id}`, { method: "PUT", headers: { ...token, "Content-Type": type }, body });
    expect((await handle(upload("abcd"), env, async () => info, async () => {})).status).toBe(400);
    expect((await handle(upload("ab"), env, async () => info, async () => {})).status).toBe(400);
    expect((await handle(upload("abc", "text/html"), env, async () => info, async () => {})).status).toBe(400);
    expect(objects.size).toBe(0);
    expect((await handle(upload("abc"), env, async () => info, async () => {})).status).toBe(201);
    expect((await handle(upload("xyz"), env, async () => info, async () => {})).status).toBe(400);
    expect((await handle(upload("abc"), env, async () => info, async () => {})).status).toBe(201);
    expect(stats.writes).toBe(1);
    const get = () => new Request(`https://example.test/media/${id}`, { headers: token });
    expect((await handle(get(), env, async () => null, async () => {})).status).toBe(404);
    const response = await handle(get(), env, async () => info, async () => {});
    expect(response.headers.get("Cache-Control")).toBe("private, no-store");
    expect(await response.text()).toBe("abc");
  });
  test("does not write a new object version for a completed upload retry", async () => {
    const { env, objects } = fixture();
    const req = new Request(`https://example.test/media/${id}`, { method: "PUT", headers: { ...token, "Content-Type": "image/jpeg" }, body: "abc" });
    expect((await handle(req, env, async () => ({ ...info, completed: true }), async () => { throw new Error("must not complete again"); })).status).toBe(201);
    expect(objects.size).toBe(0);
  });
  test("recovers a stored upload after completion confirmation failed", async () => {
    const { env, stats } = fixture();
    const req = () => new Request(`https://example.test/media/${id}`, { method: "PUT", headers: { ...token, "Content-Type": "image/jpeg" }, body: "abc" });
    const first = await handle(req(), env, async () => info, async () => { throw new Error("Convex unavailable"); });
    expect(first.status).toBe(503);
    expect(first.headers.get("X-Rosit-Error")).toBe("completion_pending");
    expect((await handle(req(), env, async () => info, async () => {})).status).toBe(201);
    expect(stats.writes).toBe(1);
  });
  test("turns storage exceptions into retryable codes without exposing provider errors", async () => {
    const { env } = fixture();
    const broken = { ...env, MEDIA: { ...env.MEDIA, async get() { throw new Error("secret bucket and object detail"); } } };
    const response = await handle(new Request(`https://example.test/media/${id}`, { headers: token }), broken, async () => ({ ...info, completed: true }), async () => {});
    expect(response.status).toBe(503);
    expect(response.headers.get("X-Rosit-Error")).toBe("storage_unavailable");
    expect(await response.text()).not.toContain("secret bucket");
  });
  test("times out a stalled upload without writing to storage", async () => {
    vi.useFakeTimers();
    try {
      const { env, objects } = fixture();
      let canceled = false;
      const body = new ReadableStream<Uint8Array>({ pull() { return new Promise(() => {}); }, cancel() { canceled = true; } });
      const req = new Request(`https://example.test/media/${id}`, { method: "PUT", headers: { ...token, "Content-Type": "image/jpeg" }, body, duplex: "half" } as RequestInit & { duplex: string });
      const pending = handle(req, env, async () => info, async () => {});
      await vi.advanceTimersByTimeAsync(120001);
      expect((await pending).status).toBe(400);
      expect(canceled).toBe(true);
      expect(objects.size).toBe(0);
    } finally { vi.useRealTimers(); }
  });
});

describe("Backblaze storage adapter", () => {
  afterEach(() => vi.unstubAllGlobals());
  test("signs private storage operations and rejects unsafe endpoints", async () => {
    const fetcher = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const method = input instanceof Request ? input.method : init?.method ?? "GET";
      if (method === "HEAD") return new Response(null, { status: 200, headers: { "Content-Length": "3", "Content-Type": "image/jpeg" } });
      if (method === "GET") return new Response("abc", { status: 200 });
      return new Response(null, { status: 200 });
    });
    vi.stubGlobal("fetch", fetcher);
    const env = { CONVEX_URL: "https://example.test", B2_ENDPOINT: "https://s3.eu-central-003.backblazeb2.com", B2_BUCKET: "rosit-test", B2_REGION: "eu-central-003", B2_KEY_ID: "test-key", B2_APPLICATION_KEY: "test-secret", MEDIA_GATEWAY_SECRET: "gateway-secret" };
    const store = b2Bucket(env);
    await store.put("media/test/hash", new TextEncoder().encode("abc").buffer, { onlyIf: { etagDoesNotMatch: "*" }, httpMetadata: { contentType: "image/jpeg" } });
    const signed = fetcher.mock.calls[0] as unknown as [Request];
    expect(signed[0].url).toBe("https://s3.eu-central-003.backblazeb2.com/rosit-test/media/test/hash");
    expect(signed[0].method).toBe("PUT");
    expect(signed[0].headers.get("authorization")).toContain("AWS4-HMAC-SHA256");
    expect(signed[0].headers.has("if-none-match")).toBe(false);
    await expect(store.head!("media/test/hash")).resolves.toEqual({ size: 3, contentType: "image/jpeg" });
    expect((fetcher.mock.calls[1] as unknown as [Request])[0].method).toBe("HEAD");
    expect(await new Response((await store.get("media/test/hash"))!.body).text()).toBe("abc");
    expect((fetcher.mock.calls[2] as unknown as [Request])[0].method).toBe("GET");
    expect(() => b2Bucket({ ...env, B2_ENDPOINT: "https://example.com" })).toThrow();
    expect(() => b2Bucket({ ...env, B2_REGION: "us-west-002" })).toThrow();
  });
});
