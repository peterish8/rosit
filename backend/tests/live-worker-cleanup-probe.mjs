// Temporary dev-only probe; requires the matching internal devCleanupProbe.
import { execFileSync } from "node:child_process";
import { createHash, randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
import { setTimeout as delay } from "node:timers/promises";
import { AwsClient } from "aws4fetch";
import { nativeCleanupClient, purgeExactVersions } from "../worker/b2-cleanup.ts";

if (process.env.ROSIT_DEV_CLEANUP_TEST !== "1") throw new Error("Explicit dev-test opt-in required");
if (!/^CONVEX_DEPLOYMENT=dev:/m.test(readFileSync(".env.local", "utf8"))) throw new Error("Only a development deployment may be tested");
const cli = "node_modules/convex/bin/main.js";
const invoke = (name, args) => {
  const output = execFileSync(process.execPath, [cli, "run", name, JSON.stringify(args)], { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] }).trim();
  return output ? JSON.parse(output) : null;
};
const marker = randomUUID().replaceAll("-", "");
const bytes = new TextEncoder().encode("rosit disposable cleanup probe");
const sha256 = createHash("sha256").update(bytes).digest("hex");
const account = JSON.parse(execFileSync(process.platform === "win32" ? "b2.exe" : "b2", ["account", "get"], { encoding: "utf8" }));
const bucket = "rosit-shared-memories-selftrust";
const endpoint = new URL(account.s3endpoint);
if (endpoint.protocol !== "https:" || !/^s3\.[a-z0-9-]+\.backblazeb2\.com$/.test(endpoint.hostname)) throw new Error("Invalid endpoint");
const native = await nativeCleanupClient({ B2_KEY_ID: account.applicationKeyId, B2_APPLICATION_KEY: account.applicationKey, B2_BUCKET: bucket });
const client = new AwsClient({ accessKeyId: account.applicationKeyId, secretAccessKey: account.applicationKey, service: "s3", region: endpoint.hostname.split(".")[1] });
let ids, key, phase = "setup";
try {
  ids = invoke("devCleanupProbe:setup", { marker, sha256 });
  key = `media/${ids.mediaId}/${sha256}`;
  const url = `${endpoint.origin}/${bucket}/${key}`;
  phase = "upload";
  for (let i = 0; i < 2; i++) {
    const result = await client.fetch(url, { method: "PUT", body: bytes, headers: { "Content-Type": "image/jpeg" } });
    if (!result.ok) throw new Error("upload failed");
  }
  invoke("devCleanupProbe:arm", { marker, ...ids });
  console.log("Synthetic object armed; waiting for the development Worker schedule.");
  phase = "scheduled cleanup";
  let complete = false;
  for (let i = 0; i < 48; i++) {
    if (invoke("devCleanupProbe:status", { marker, ...ids }).sweepCount >= 1) { complete = true; break; }
    await delay(10000);
  }
  if (!complete) throw new Error("scheduled cleanup did not finish");
  if ((await client.fetch(url, { method: "GET" })).status !== 404) throw new Error("object remained");
  console.log("Live development Worker removed both synthetic object versions and recorded its sweep.");
} catch {
  console.error(`Disposable development probe failed during ${phase}.`);
  process.exitCode = 1;
} finally {
  if (ids && key) {
    try {
      await purgeExactVersions(native.post, native.bucketId, key);
      invoke("devCleanupProbe:teardown", { marker, ...ids });
      console.log("Synthetic object and test metadata cleaned up.");
    } catch { console.error(`Synthetic cleanup failed; marker ${marker}, media ID ${ids.mediaId}.`); process.exitCode = 1; }
  }
}
