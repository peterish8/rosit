import { afterEach, describe, expect, test, vi } from "vitest";
import { b2Bucket, handle } from "../worker/index";

const id = "abcdefghijklmnop12345678";
const token = { Authorization: "Bearer test-token" };
const info = { mimeType: "image/jpeg", size: 3, sha256: "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad" };
function fixture() {
  const objects = new Map<string, ArrayBuffer>();
  const env = { CONVEX_URL: "https://example.test", MEDIA: {
    async get(key: string) { const body = objects.get(key); return body ? { body: new Response(body).body! } : null; },
    async put(key: string, value: ArrayBuffer) { objects.set(key, value); return {}; },
  } };
  return { env, objects };
}
describe("private media gateway", () => {
  test("requires a bearer token and fails closed when authorization fails", async () => {
    const { env } = fixture();
    expect((await handle(new Request(`https://example.test/media/${id}`), env, async () => info, async () => {})).status).toBe(401);
    expect((await handle(new Request(`https://example.test/media/${id}`, { headers: token }), env, async () => null, async () => {})).status).toBe(404);
    expect((await handle(new Request(`https://example.test/media/${id}`, { headers: token }), env, async () => { throw new Error(); }, async () => {})).status).toBe(503);
  });
  test("checks size and type, prevents overwrites, and reauthorizes reads", async () => {
    const { env, objects } = fixture();
    const upload = (body: string, type = "image/jpeg") => new Request(`https://example.test/media/${id}`, { method: "PUT", headers: { ...token, "Content-Type": type }, body });
    expect((await handle(upload("abcd"), env, async () => info, async () => {})).status).toBe(400);
    expect((await handle(upload("ab"), env, async () => info, async () => {})).status).toBe(400);
    expect((await handle(upload("abc", "text/html"), env, async () => info, async () => {})).status).toBe(400);
    expect(objects.size).toBe(0);
    expect((await handle(upload("abc"), env, async () => info, async () => {})).status).toBe(201);
    expect((await handle(upload("xyz"), env, async () => info, async () => {})).status).toBe(400);
    expect((await handle(upload("abc"), env, async () => info, async () => {})).status).toBe(201);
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
    const fetch = vi.fn(async () => new Response("abc", { status: 200 }));
    vi.stubGlobal("fetch", fetch);
    const env = { CONVEX_URL: "https://example.test", B2_ENDPOINT: "https://s3.eu-central-003.backblazeb2.com", B2_BUCKET: "rosit-test", B2_REGION: "eu-central-003", B2_KEY_ID: "test-key", B2_APPLICATION_KEY: "test-secret", MEDIA_GATEWAY_SECRET: "gateway-secret" };
    const store = b2Bucket(env);
    await store.put("media/test/hash", new TextEncoder().encode("abc").buffer, { onlyIf: { etagDoesNotMatch: "*" }, httpMetadata: { contentType: "image/jpeg" } });
    const signed = fetch.mock.calls[0] as unknown as [Request];
    expect(signed[0].url).toBe("https://s3.eu-central-003.backblazeb2.com/rosit-test/media/test/hash");
    expect(signed[0].headers.get("authorization")).toContain("AWS4-HMAC-SHA256");
    expect(signed[0].headers.has("if-none-match")).toBe(false);
    expect(await new Response((await store.get("media/test/hash"))!.body).text()).toBe("abc");
    expect(() => b2Bucket({ ...env, B2_ENDPOINT: "https://example.com" })).toThrow();
  });
});
