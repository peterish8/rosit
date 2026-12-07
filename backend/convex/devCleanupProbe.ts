// TEMPORARY development-only probe. Remove and redeploy after the live test.
import { internalMutation, internalQuery } from "./_generated/server";
import { v } from "convex/values";

const args = { marker: v.string(), mediaId: v.optional(v.id("mediaUploads")), bucketId: v.optional(v.id("buckets")), sha256: v.optional(v.string()) };
function identity(marker: string) {
  if (process.env.ROSIT_ENABLE_DEV_CLEANUP_PROBE !== "1") throw new Error("Development cleanup probe is disabled");
  if (!/^[a-f0-9]{32}$/.test(marker)) throw new Error("Invalid test marker");
  return `cleanup-test:${marker}`;
}
export const setup = internalMutation({ args, handler: async (ctx, input) => {
  const owner = identity(input.marker);
  if (!input.sha256 || !/^[a-f0-9]{64}$/.test(input.sha256)) throw new Error("Invalid test digest");
  const bucketId = await ctx.db.insert("buckets", { name: "Disposable cleanup test", owner, createdAt: Date.now() });
  const mediaId = await ctx.db.insert("mediaUploads", { bucketId, author: owner, mimeType: "image/jpeg", size: 25, sha256: input.sha256, operationId: input.marker, createdAt: Date.now() - 10 * 86400000, retiredAt: Date.now(), nextSweepAt: Date.now() + 2 * 86400000 });
  return { bucketId, mediaId };
} });
export const arm = internalMutation({ args, handler: async (ctx, input) => {
  const owner = identity(input.marker);
  if (!input.mediaId || !input.bucketId) throw new Error("Missing test IDs");
  const media = await ctx.db.get(input.mediaId); const bucket = await ctx.db.get(input.bucketId);
  if (!media || !bucket || media.author !== owner || bucket.owner !== owner || media.bucketId !== bucket._id || bucket.name !== "Disposable cleanup test") throw new Error("Test data mismatch");
  await ctx.db.patch(media._id, { retiredAt: Date.now() - 2 * 86400000, nextSweepAt: Date.now() - 86400000 });
  return null;
} });
export const status = internalQuery({ args, handler: async (ctx, input) => {
  const owner = identity(input.marker);
  if (!input.mediaId || !input.bucketId) throw new Error("Missing test IDs");
  const media = await ctx.db.get(input.mediaId); const bucket = await ctx.db.get(input.bucketId);
  if (!media || !bucket || media.author !== owner || bucket.owner !== owner || media.bucketId !== bucket._id) throw new Error("Test data mismatch");
  return { sweepCount: media.sweepCount ?? 0 };
} });
export const teardown = internalMutation({ args, handler: async (ctx, input) => {
  const owner = identity(input.marker);
  if (!input.mediaId || !input.bucketId) throw new Error("Missing test IDs");
  const media = await ctx.db.get(input.mediaId); const bucket = await ctx.db.get(input.bucketId);
  if (!media || !bucket || media.author !== owner || bucket.owner !== owner || media.bucketId !== bucket._id || bucket.name !== "Disposable cleanup test") throw new Error("Test data mismatch");
  await ctx.db.delete(media._id); await ctx.db.delete(bucket._id); return null;
} });
