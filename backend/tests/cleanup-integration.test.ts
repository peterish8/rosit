/// <reference types="vite/client" />
import { expect, test } from "vitest";
import { convexTest } from "convex-test";
import { makeFunctionReference } from "convex/server";
import schema from "../convex/schema";
import { api } from "../convex/_generated/api";
import type { Id } from "../convex/_generated/dataModel";
import { purgeVersionBatch } from "../worker/b2-cleanup";
import { runCleanup } from "../worker/cleanup-runner";

const modules = import.meta.glob("../convex/**/*.ts");
const retire = makeFunctionReference<"mutation", any, number>("cleanup:retireExpired");
const due = makeFunctionReference<"query", any, Array<{ mediaId: string; sha256: string; sweepAt: number }>>("cleanup:due");
const record = makeFunctionReference<"mutation", any, boolean>("cleanup:recordSweep");
const prepare = makeFunctionReference<"mutation", any, Id<"mediaUploads">>("media:prepare");

test("cleanup resumes bounded version batches and only records a finished sweep", async () => {
  const t = convexTest(schema, modules);
  const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
  const bucketId = await owner.mutation(api.buckets.create, { name: "Test" });
  const mediaId = await owner.mutation(prepare, { bucketId, mimeType: "image/jpeg", size: 3, sha256: "a".repeat(64), operationId: "cleanup_operation_123" });
  process.env.MEDIA_GATEWAY_SECRET = "test-secret";
  try {
    await t.run(async ctx => { await ctx.db.patch(mediaId, { createdAt: Date.now() - 8 * 86400000 }); });
    expect(await t.mutation(retire, { gatewaySecret: "test-secret" })).toBe(1);
    const previous = Date.now() - 2 * 86400000;
    await t.run(async ctx => { await ctx.db.patch(mediaId, { retiredAt: previous, nextSweepAt: previous }); });
    // convex-test IDs aren't URL-safe, so substitute a stable valid ID at the
    // Worker boundary while retaining the real ID for Convex calls.
    const wireId = "abcdefghijklmnop12345678";
    const key = `media/${wireId}/${"a".repeat(64)}`;
    const versions = ["v1", "v2", "v3"];
    const post = async (operation: string, body: Record<string, unknown>): Promise<unknown> => {
      if (operation === "b2_delete_file_version") { versions.splice(versions.indexOf(body.fileId as string), 1); return {}; }
      return { files: versions.slice(0, 2).map(fileId => ({ fileName: key, fileId })), nextFileName: versions.length > 2 ? key : null, nextFileId: versions.length > 2 ? versions[2] : null };
    };
    const ops = {
      retire: () => t.mutation(retire, { gatewaySecret: "test-secret" }),
      due: async () => (await t.query(due, { gatewaySecret: "test-secret" })).map(item => ({ ...item, mediaId: wireId })),
      purge: (target: string) => purgeVersionBatch(post, "1234567890abcdef12345678", target),
      record: (item: { sweepAt: number }, complete: boolean) => t.mutation(record, { gatewaySecret: "test-secret", mediaId, sweepAt: item.sweepAt, complete }),
    };
    expect(await runCleanup(ops)).toMatchObject({ incomplete: 1, swept: 0, failed: 0 });
    expect(versions).toEqual(["v3"]);
    expect(await t.query(due, { gatewaySecret: "test-secret" })).toEqual([]);
    const deferred = await t.run(ctx => ctx.db.get(mediaId));
    expect(deferred?.nextSweepAt).toBeGreaterThan(Date.now());
    expect(deferred?.sweepCount).toBeUndefined();
    expect(await t.mutation(record, { gatewaySecret: "test-secret", mediaId, sweepAt: previous, complete: false })).toBe(false);
    await t.run(ctx => ctx.db.patch(mediaId, { nextSweepAt: Date.now() - 1 }));
    expect(await runCleanup(ops)).toMatchObject({ incomplete: 0, swept: 1, failed: 0 });
    expect(versions).toEqual([]);
    expect(await t.query(due, { gatewaySecret: "test-secret" })).toEqual([]);
  } finally { delete process.env.MEDIA_GATEWAY_SECRET; }
});
