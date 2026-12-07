// Explicit opt-in: creates two versions of one random synthetic object, then
// permanently removes only that exact object. Requires Node with TS stripping.
import { execFileSync } from "node:child_process";
import { createHash, randomUUID } from "node:crypto";
import { AwsClient } from "aws4fetch";
import { nativeCleanupClient, purgeExactVersions } from "../worker/b2-cleanup.ts";

if (process.env.ROSIT_B2_LIVE_SMOKE !== "1" || !process.env.ROSIT_B2_TEST_BUCKET) {
  throw new Error("Set ROSIT_B2_LIVE_SMOKE=1 and ROSIT_B2_TEST_BUCKET to run the disposable storage test.");
}
const account = JSON.parse(execFileSync(process.platform === "win32" ? "b2.exe" : "b2", ["account", "get"], { encoding: "utf8" }));
const bucket = process.env.ROSIT_B2_TEST_BUCKET;
const endpoint = new URL(account.s3endpoint);
if (endpoint.protocol !== "https:" || !/^s3\.[a-z0-9-]+\.backblazeb2\.com$/.test(endpoint.hostname)) throw new Error("Invalid B2 endpoint");
const region = endpoint.hostname.split(".")[1];
const data = new TextEncoder().encode("rosit-disposable-cleanup-smoke");
const hash = createHash("sha256").update(data).digest("hex");
const key = `media/${randomUUID().replaceAll("-", "")}/${hash}`;
const native = await nativeCleanupClient({ B2_KEY_ID: account.applicationKeyId, B2_APPLICATION_KEY: account.applicationKey, B2_BUCKET: bucket });
const client = new AwsClient({ accessKeyId: account.applicationKeyId, secretAccessKey: account.applicationKey, service: "s3", region });
const url = `${endpoint.origin}/${bucket}/${key}`;
let phase = "upload";
try {
  for (let i = 0; i < 2; i++) {
    const result = await client.fetch(url, { method: "PUT", body: data, headers: { "Content-Type": "image/jpeg" } });
    if (!result.ok) throw new Error("upload failed");
  }
  phase = "head-check";
  const head = await client.fetch(url, { method: "HEAD" });
  if (!head.ok || Number(head.headers.get("Content-Length")) !== data.byteLength || head.headers.get("Content-Type") !== "image/jpeg") throw new Error("head check failed");
  // Confirm the isolated object is visible through the official B2 CLI too.
  execFileSync(process.platform === "win32" ? "b2.exe" : "b2", ["file", "info", `b2://${bucket}/${key}`], { encoding: "utf8", stdio: ["ignore", "ignore", "pipe"] });
  phase = "cleanup";
  const removed = await purgeExactVersions(native.post, native.bucketId, key);
  if (removed !== 2) throw new Error("unexpected version count");
  if (await purgeExactVersions(native.post, native.bucketId, key) !== 0) throw new Error("cleanup not idempotent");
  const check = await client.fetch(url, { method: "GET" });
  if (check.status !== 404) throw new Error("object remained after cleanup");
  console.log("Disposable B2 test: two versions uploaded, B2 CLI info and HEAD passed, both versions removed, retry empty, GET 404.");
} catch {
  // Best effort only for the randomly generated synthetic key, never a prefix.
  try { await purgeExactVersions(native.post, native.bucketId, key); } catch { console.error("Disposable cleanup failed; inspect the B2 test bucket for the synthetic object."); }
  throw new Error(`Disposable B2 test failed during ${phase}.`);
}
