import { v } from "convex/values";
import { mutation, query } from "./_generated/server";

// Pending uploads remain retryable for seven days. Retirement blocks further
// access; the separate grace period is for requests already in flight.
const retention = 7 * 86400000;
const grace = 86400000;
const retryDelay = 3600000;
const batch = 50;
function requireGateway(secret: string) {
  const expected = process.env.MEDIA_GATEWAY_SECRET;
  if (!expected || secret !== expected) throw new Error("Access denied");
}

export const retireExpired = mutation({
  args: { gatewaySecret: v.string() }, returns: v.number(),
  handler: async (ctx, { gatewaySecret }) => {
    requireGateway(gatewaySecret);
    const now = Date.now();
    const candidates = await ctx.db.query("mediaUploads").withIndex("by_retirement_candidate", q =>
      q.eq("completed", undefined).eq("retiredAt", undefined).eq("attached", undefined).eq("completedAt", undefined).lt("createdAt", now - retention),
    ).take(batch);
    for (const media of candidates) await ctx.db.patch(media._id, { retiredAt: now, nextSweepAt: now + grace });
    // Completed files that never made it into a contribution are also orphaned.
    // Check the contribution index before retirement to protect legacy records
    // created before the attached flag was introduced. Both checks and patches
    // are transactional with addMedia.
    const completed = await ctx.db.query("mediaUploads").withIndex("by_retirement_candidate", q =>
      q.eq("completed", true).eq("retiredAt", undefined).eq("attached", undefined).lt("completedAt", now - retention),
    ).take(batch);
    let retired = candidates.length;
    for (const media of completed) {
      const reference = await ctx.db.query("contributions").withIndex("by_media", q => q.eq("mediaKey", media._id)).first();
      if (reference) await ctx.db.patch(media._id, { attached: true });
      else if ((media.completedAt ?? media.createdAt) < now - retention) { await ctx.db.patch(media._id, { retiredAt: now, nextSweepAt: now + grace }); retired++; }
      else if (media.completedAt === undefined) await ctx.db.patch(media._id, { completedAt: media.createdAt });
    }
    return retired;
  },
});

export const due = query({
  args: { gatewaySecret: v.string() },
  returns: v.array(v.object({ mediaId: v.id("mediaUploads"), sha256: v.string(), sweepAt: v.number() })),
  handler: async (ctx, { gatewaySecret }) => {
    requireGateway(gatewaySecret);
    const candidates = await ctx.db.query("mediaUploads").withIndex("by_next_sweep", q =>
      q.gt("nextSweepAt", 0).lte("nextSweepAt", Date.now()),
    ).take(batch);
    const checked = await Promise.all(candidates.map(async media => {
      if (media.attached || media.retiredAt === undefined || media.retiredAt > Date.now() - grace || media.nextSweepAt === undefined) return null;
      const reference = await ctx.db.query("contributions").withIndex("by_media", q => q.eq("mediaKey", media._id)).first();
      return reference ? null : { mediaId: media._id, sha256: media.sha256, sweepAt: media.nextSweepAt };
    }));
    return checked.filter((media): media is NonNullable<typeof media> => media !== null);
  },
});

/** Rotate unfinished sweeps behind the other due work and retain completed tombstones. */
export const recordSweep = mutation({
  args: { gatewaySecret: v.string(), mediaId: v.id("mediaUploads"), sweepAt: v.number(), complete: v.optional(v.boolean()) }, returns: v.boolean(),
  handler: async (ctx, { gatewaySecret, mediaId, sweepAt, complete = true }) => {
    requireGateway(gatewaySecret);
    const media = await ctx.db.get(mediaId);
    const now = Date.now();
    if (!media || media.retiredAt === undefined || media.retiredAt > now - grace || media.nextSweepAt !== sweepAt || sweepAt > now || media.attached) return false;
    const reference = await ctx.db.query("contributions").withIndex("by_media", q => q.eq("mediaKey", mediaId)).first();
    if (reference) return false;
    if (!complete) {
      await ctx.db.patch(mediaId, { nextSweepAt: now + retryDelay });
      return true;
    }
    const count = (media.sweepCount ?? 0) + 1;
    await ctx.db.patch(mediaId, { sweepCount: count, nextSweepAt: count >= 7 ? undefined : now + grace });
    return true;
  },
});
