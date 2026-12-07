/// <reference types="vite/client" />
import { expect, test } from "vitest";
import { convexTest } from "convex-test";
import { makeFunctionReference } from "convex/server";
import schema from "../convex/schema";
import { api } from "../convex/_generated/api";
import type { Id } from "../convex/_generated/dataModel";

const modules = import.meta.glob("../convex/**/*.ts");
const retire = makeFunctionReference<"mutation", { gatewaySecret: string }, number>("cleanup:retireExpired");
const due = makeFunctionReference<"query", { gatewaySecret: string }, Array<{ mediaId: string; sha256: string; sweepAt: number }>>("cleanup:due");
const recordSweep = makeFunctionReference<"mutation", { gatewaySecret: string; mediaId: any; sweepAt: number }, boolean>("cleanup:recordSweep");
const prepare = makeFunctionReference<"mutation", any, any>("media:prepare");
const authorize = makeFunctionReference<"query", any, any>("media:authorize");
const complete = makeFunctionReference<"mutation", any, null>("media:complete");

test("retirement blocks stale uploads, preserves completed files, and enforces a grace period", async () => {
  const t = convexTest(schema, modules);
  const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
  const bucketId = await owner.mutation(api.buckets.create, { name: "Family" });
  const args = { bucketId, mimeType: "image/jpeg", size: 3, sha256: "a".repeat(64), operationId: "retirement_test_12345" };
  const old = await owner.mutation(prepare, args) as Id<"mediaUploads">;
  const saved = await owner.mutation(prepare, { ...args, operationId: "completed_test_12345" });
  const orphan = await owner.mutation(prepare, { ...args, operationId: "orphan_test_12345678" });
  const legacy = await owner.mutation(prepare, { ...args, operationId: "legacy_test_12345678" });
  process.env.MEDIA_GATEWAY_SECRET = "test-secret";
  try {
    await owner.mutation(complete, { mediaId: saved, gatewaySecret: "test-secret" });
    await owner.mutation(complete, { mediaId: orphan, gatewaySecret: "test-secret" });
    await owner.mutation(complete, { mediaId: legacy, gatewaySecret: "test-secret" });
    const attach = makeFunctionReference<"mutation", any, any>("contributions:addMedia");
    await owner.mutation(attach, { mediaId: legacy, operationId: "legacy_attach_123456" });
    await t.run(async ctx => {
      await ctx.db.patch(old, { createdAt: Date.now() - 8 * 86400000 });
      await ctx.db.patch(saved, { createdAt: Date.now() - 8 * 86400000 });
      await ctx.db.patch(orphan, { createdAt: Date.now() - 8 * 86400000, completedAt: Date.now() - 8 * 86400000 });
      await ctx.db.patch(legacy, { createdAt: Date.now() - 8 * 86400000, completedAt: undefined, attached: undefined });
    });
    await expect(t.mutation(retire, { gatewaySecret: "wrong" })).rejects.toThrow("Access denied");
    expect(await t.mutation(retire, { gatewaySecret: "test-secret" })).toBe(2);
    expect(await t.mutation(retire, { gatewaySecret: "test-secret" })).toBe(0);
    expect(await owner.query(authorize, { mediaId: old, operation: "write" })).toBeNull();
    await expect(owner.mutation(prepare, args)).rejects.toThrow("Upload expired");
    await expect(owner.mutation(complete, { mediaId: old, gatewaySecret: "test-secret" })).rejects.toThrow("Access denied");
    expect(await owner.query(authorize, { mediaId: saved, operation: "read" })).not.toBeNull();
    expect(await owner.query(authorize, { mediaId: legacy, operation: "read" })).not.toBeNull();
    expect(await owner.query(authorize, { mediaId: orphan, operation: "read" })).toBeNull();
    expect(await t.query(due, { gatewaySecret: "test-secret" })).toEqual([]);
    const sweepAt = Date.now() - 86400000;
    await t.run(async ctx => { await ctx.db.patch(old, { retiredAt: Date.now() - 2 * 86400000, nextSweepAt: sweepAt }); await ctx.db.patch(orphan, { retiredAt: Date.now() - 2 * 86400000, nextSweepAt: sweepAt }); });
    expect(await t.query(due, { gatewaySecret: "test-secret" })).toEqual(expect.arrayContaining([{ mediaId: old, sha256: args.sha256, sweepAt }, { mediaId: orphan, sha256: args.sha256, sweepAt }]));
    await expect(t.mutation(recordSweep, { gatewaySecret: "wrong", mediaId: old, sweepAt })).rejects.toThrow("Access denied");
    expect(await t.mutation(recordSweep, { gatewaySecret: "test-secret", mediaId: old, sweepAt })).toBe(true);
    expect(await t.mutation(recordSweep, { gatewaySecret: "test-secret", mediaId: old, sweepAt })).toBe(false);
    expect((await t.query(due, { gatewaySecret: "test-secret" })).map(x => x.mediaId)).not.toContain(old);
    for (let i = 0; i < 6; i++) {
      await t.run(async ctx => { await ctx.db.patch(old, { nextSweepAt: sweepAt }); });
      expect(await t.mutation(recordSweep, { gatewaySecret: "test-secret", mediaId: old, sweepAt })).toBe(true);
    }
    const tombstone = await t.run(async ctx => await ctx.db.get(old));
    expect(tombstone).toMatchObject({ sweepCount: 7 });
    expect(tombstone?.nextSweepAt).toBeUndefined();
  } finally { delete process.env.MEDIA_GATEWAY_SECRET; }
});

test("concurrent attachment and retirement never retire an attached file", async () => {
  const t = convexTest(schema, modules);
  const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
  const bucketId = await owner.mutation(api.buckets.create, { name: "Race" });
  const mediaId = await owner.mutation(prepare, { bucketId, mimeType: "image/jpeg", size: 3, sha256: "b".repeat(64), operationId: "race_upload_12345678" }) as Id<"mediaUploads">;
  process.env.MEDIA_GATEWAY_SECRET = "test-secret";
  try {
    await owner.mutation(complete, { mediaId, gatewaySecret: "test-secret" });
    await t.run(async ctx => { await ctx.db.patch(mediaId, { createdAt: Date.now() - 8 * 86400000, completedAt: Date.now() - 8 * 86400000 }); });
    const attach = makeFunctionReference<"mutation", any, any>("contributions:addMedia");
    await Promise.allSettled([
      t.mutation(retire, { gatewaySecret: "test-secret" }),
      owner.mutation(attach, { mediaId, operationId: "race_attach_12345678" }),
    ]);
    const state = await t.run(async ctx => ({ media: await ctx.db.get(mediaId), contributions: await ctx.db.query("contributions").withIndex("by_media", q => q.eq("mediaKey", mediaId)).collect() }));
    expect(state.media).not.toBeNull();
    if (state.contributions.length) expect(state.media?.retiredAt).toBeUndefined();
    else expect(state.media?.retiredAt).toBeDefined();
  } finally { delete process.env.MEDIA_GATEWAY_SECRET; }
});
