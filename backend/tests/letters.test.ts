import { afterEach, expect, it, vi } from "vitest";
import { letter, type Env } from "../worker/letters";

afterEach(() => { vi.useRealTimers(); });

const good = { choices: [{ message: { content: "Sea\nI saw the sea." } }] };
const sea = { words: "I saw the sea.", voice: 0, requestId: "00000000-0000-4000-8000-000000000000" };

function setup(run: Env["AI"]["run"] = vi.fn(async () => good), extra: Partial<Env> = {}) {
  const env: Env = { CONVEX_URL: "", AI: { run },
    GATE: { limit: vi.fn(async () => ({ success: true })) },
    LIMIT: { limit: vi.fn(async () => ({ success: true })) }, ...extra };
  return env;
}
const request = (body: BodyInit = JSON.stringify(sea), headers: Record<string, string> = {}, path = "letter") =>
  new Request("https://example.org/" + path, { method: "POST", body,
    headers: { authorization: "Bearer fake", ...headers }, duplex: "half" } as RequestInit);
const jpeg = () => btoa(String.fromCharCode(0xff, 0xd8, 1, 2, 0xff, 0xd9));
const allow = async () => {};
const code = async (r: Response) => ((await r.json()) as { error: string }).error;

it("answers only the supported POST routes", async () => {
  const env = setup();
  expect((await letter(new Request("https://example.org/letter"), env, allow)).status).toBe(404);
  expect((await letter(request("{}", {}, "other"), env, allow)).status).toBe(404);
  expect((await letter(new Request("https://example.org/vision"), env, allow)).status).toBe(404);
});

it("refuses a missing or invalid session before reading the body or calling a provider", async () => {
  const run = vi.fn(async () => good);
  const env = setup(run);
  const missing = new Request("https://example.org/letter", { method: "POST", body: "{}" });
  expect((await letter(missing, env, allow)).status).toBe(401);
  const bad = request();
  const reply = await letter(bad, env, async () => { throw Error(); });
  expect([reply.status, await code(reply)]).toEqual([401, "unauthorized"]);
  expect(bad.bodyUsed).toBe(false);
  expect(env.LIMIT.limit).not.toHaveBeenCalled();
  expect(run).not.toHaveBeenCalled();
});

it("limits by address before the session check, and by account before the body", async () => {
  const authorize = vi.fn(allow);
  const run = vi.fn(async () => good);
  const blocked = setup(run, { GATE: { limit: async () => ({ success: false }) } });
  const reply = await letter(request(), blocked, authorize);
  expect([reply.status, reply.headers.get("retry-after"), await code(reply)]).toEqual([429, "60", "rate_limited"]);
  expect(authorize).not.toHaveBeenCalled();

  const env = setup(run);
  vi.mocked(env.LIMIT.limit).mockResolvedValue({ success: false });
  const token = "a." + btoa(JSON.stringify({ sub: "person-1" })) + ".c";
  const limited = request(JSON.stringify(sea), { authorization: "Bearer " + token });
  expect((await letter(limited, env, authorize)).status).toBe(429);
  expect(env.LIMIT.limit).toHaveBeenCalledWith({ key: "letters:person-1" });
  expect(limited.bodyUsed).toBe(false);
  expect(run).not.toHaveBeenCalled();
});

it("classifies only the selected image and suggests one of the owner's local buckets", async () => {
  const bucketId = "00000000-0000-4000-8000-000000000001";
  let model = "";
  let data: unknown;
  let signal: AbortSignal | undefined;
  const run = vi.fn(async (name: string, input: unknown, options: { signal: AbortSignal }) => {
    model = name; data = input; signal = options.signal;
    return [{ label: "mountain", score: 0.92 }, { label: "tree", score: 0.73 }, { label: "noise", score: 0.03 }];
  });
  const env = setup(run);
  const input = { image: jpeg(), buckets: [{ id: bucketId, name: "Trips" }],
    recent: [{ bucketId, title: "Mountain tree walk" }, { bucketId, title: "Mountain tree day" }] };
  const reply = await letter(request(JSON.stringify(input), { "content-type": "application/json" }, "vision"), env, allow);
  expect([reply.status, await reply.json()]).toEqual([200, {
    labels: ["mountain", "tree"], bucketId, newBucketName: null,
  }]);
  expect(run).toHaveBeenCalledTimes(1);
  expect(model).toBe("@cf/microsoft/resnet-50");
  expect(data).toEqual({ image: [255, 216, 1, 2, 255, 217] });
  expect(signal).toBeInstanceOf(AbortSignal);
  expect(reply.headers.get("cache-control")).toBe("private, no-store");
});

it("offers a local bucket when no existing bucket matches the image", async () => {
  const env = setup(vi.fn(async () => [{ label: "tabby cat", score: 0.91 }]));
  const reply = await letter(request(JSON.stringify({ image: jpeg(), buckets: [], recent: [] }),
    { "content-type": "application/json" }, "vision"), env, allow);
  expect([reply.status, await reply.json()]).toEqual([200, {
    labels: ["tabby cat"], bucketId: null, newBucketName: "Animals",
  }]);
});

it("rejects malformed images, invalid context and the wrong vision content type before inference", async () => {
  const run = vi.fn(async () => []);
  const env = setup(run);
  for (const input of [
    { image: "not base64!", buckets: [], recent: [] },
    { image: btoa("not a jpeg"), buckets: [], recent: [] },
    { image: jpeg(), buckets: [{ id: "bad", name: "Trips" }], recent: [] },
    { image: jpeg(), buckets: [], recent: [{ bucketId: "bad", title: "Today" }] },
  ]) {
    const reply = await letter(request(JSON.stringify(input), { "content-type": "application/json" }, "vision"), env, allow);
    expect(reply.status).toBe(400);
  }
  expect((await letter(request("{}", { "content-type": "image/jpeg" }, "vision"), env, allow)).status).toBe(415);
  expect(run).not.toHaveBeenCalled();
});

it("enforces size while streaming when there is no content-length", async () => {
  let pulled = 0;
  const cancel = vi.fn();
  const endless = new ReadableStream({ pull(c) { pulled++; c.enqueue(new Uint8Array(4000)); }, cancel });
  const big = request(endless);
  expect(big.headers.has("content-length")).toBe(false);
  const reply = await letter(big, setup(), allow);
  expect([reply.status, await code(reply)]).toEqual([413, "too_large"]);
  expect(pulled).toBeLessThan(10);
  expect(cancel).toHaveBeenCalled();
  expect((await letter(request("{}", { "content-length": "999999999" }), setup(), allow)).status).toBe(413);
});

it("rejects bad input", async () => {
  for (const body of ["not json", "null", JSON.stringify({ ...sea, voice: 3 }),
      JSON.stringify({ ...sea, words: "x".repeat(3001) }), JSON.stringify({ ...sea, requestId: "1" })])
    expect((await letter(request(body), setup(), allow)).status).toBe(400);
});

it("names the provider and keeps the text field", async () => {
  const reply = await letter(request(), setup(), allow);
  expect(await reply.json()).toEqual({ text: "Sea\nDear Diary, I saw the sea.", provider: "cloudflare" });
  expect(reply.headers.get("cache-control")).toBe("private, no-store");
});

it("asks the second free model when the first fails, and gives up only when both do", async () => {
  const run = vi.fn().mockRejectedValueOnce(Error("busy")).mockResolvedValueOnce(good).mockRejectedValue(Error("quota"));
  const env = setup(run);
  expect((await letter(request(), env, allow)).status).toBe(200);
  expect(run.mock.calls[0][0]).not.toBe(run.mock.calls[1][0]);
  const failed = await letter(request(), env, allow);
  expect([failed.status, await code(failed)]).toEqual([503, "unavailable"]);
});

it("hedges a slow model and aborts the loser", async () => {
  vi.useFakeTimers();
  const run = vi.fn().mockReturnValueOnce(new Promise(() => {})).mockResolvedValue(good);
  const reply = letter(request(), setup(run), allow);
  await vi.advanceTimersByTimeAsync(6000);
  expect(run).toHaveBeenCalledTimes(1);
  await vi.advanceTimersByTimeAsync(600);
  expect((await reply).status).toBe(200);
  expect(run.mock.calls[0][2].signal.aborted).toBe(true);
});

it("stops when both free models hang", async () => {
  vi.useFakeTimers();
  const run = vi.fn(() => new Promise<never>(() => {}));
  const reply = letter(request(), setup(run), allow);
  await vi.advanceTimersByTimeAsync(14_600);
  expect((await reply).status).toBe(503);
});

it("cancels provider work when the client goes away", async () => {
  const gone = new AbortController();
  const run = vi.fn((..._: Parameters<Env["AI"]["run"]>) => new Promise<never>(() => {}));
  const source = new Request("https://example.org/letter", { method: "POST", body: JSON.stringify(sea),
    headers: { authorization: "Bearer fake" }, signal: gone.signal });
  const reply = letter(source, setup(run), allow);
  await vi.waitFor(() => expect(run).toHaveBeenCalled());
  gone.abort();
  expect((await reply).status).toBe(503);
  expect(run.mock.calls[0][2].signal.aborted).toBe(true);
  expect(run).toHaveBeenCalledTimes(1);
});

it("holds each letter to its style and counts speech apart from letters", async () => {
  const token = "a." + btoa(JSON.stringify({ sub: "person-1" })) + ".b";
  const answer = (content: string) => vi.fn(async () => ({ choices: [{ message: { content } }] }));
  const ask = async (voice: number, content: string) => {
    const env = setup(answer(content));
    const sent = request(JSON.stringify({ requestId: "00000000-0000-4000-8000-000000000000", voice, words: "We reached the sea." }),
      { authorization: "Bearer " + token });
    return (await letter(sent, env, async () => {}));
  };
  const diary = await ask(0, "The sea\nToday we reached the sea.");
  expect((await diary.json() as { text: string }).text).toBe("The sea\nDear Diary, Today we reached the sea.");
  expect((await ask(1, "The sea\nDear Diary, we reached the sea.")).status).toBe(503);

  const env = setup(answer(""));
  const heard = new Request("https://letters.test/transcribe", { method: "POST", body: new Uint8Array(46),
    headers: { authorization: "Bearer " + token, "content-type": "audio/wav" } });
  await letter(heard, env, async () => {});
  expect(env.LIMIT.limit).toHaveBeenCalledWith({ key: "speech:person-1" });
});
