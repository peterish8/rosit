import { ConvexError, v } from "convex/values";
import { mutation, query } from "./_generated/server";
import { hasPass, requirePass } from "./door";

const allowed = new Set(["image/jpeg", "image/png", "image/webp", "audio/mp4", "audio/mpeg", "audio/ogg", "audio/webm"]);
const maxSize = 20 * 1024 * 1024;
const dailyCount = 100;
const dailyBytes = 512 * 1024 * 1024;

export const prepare = mutation({
  args: { chat: v.optional(v.boolean()), bucketId: v.id("buckets"), mimeType: v.string(), size: v.number(), sha256: v.string(), operationId: v.string() },
  returns: v.id("mediaUploads"),
  handler: async (ctx, args) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    await requirePass(ctx, identity.tokenIdentifier);
    const subject = identity.tokenIdentifier;
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", args.bucketId).eq("subject", subject)).unique();
    if (!member) throw new ConvexError("Access denied");
    if ((!allowed.has(args.mimeType) && !(args.chat && ["audio/wav", "audio/flac", "image/heif", "image/gif"].includes(args.mimeType))) || !Number.isSafeInteger(args.size) || args.size < 1 || args.size > maxSize || !/^[a-f0-9]{64}$/.test(args.sha256) || !/^[A-Za-z0-9_-]{16,128}$/.test(args.operationId)) throw new ConvexError("Invalid media");
    const old = await ctx.db.query("mediaUploads").withIndex("by_author_operation", q => q.eq("author", subject).eq("operationId", args.operationId)).unique();
    if (old) {
      if (old.chat !== args.chat || old.bucketId !== args.bucketId || old.mimeType !== args.mimeType || old.size !== args.size || old.sha256 !== args.sha256) throw new ConvexError("Operation ID conflict");
      if (old.retiredAt !== undefined) throw new ConvexError("Upload expired; choose the file again");
      return old._id;
    }
    // Reservations consume quota even when abandoned, limiting repeated failed
    // uploads. Idempotent retries are returned above and do not consume it again.
    const day = Math.floor(Date.now() / 86400000);
    const limit = await ctx.db.query("uploadLimits").withIndex("by_bucket_day", q => q.eq("bucketId", args.bucketId).eq("day", day)).unique();
    if ((limit?.count ?? 0) >= dailyCount || (limit?.bytes ?? 0) + args.size > dailyBytes) throw new ConvexError("Daily shared upload limit reached");
    if (limit) await ctx.db.patch(limit._id, { count: limit.count + 1, bytes: limit.bytes + args.size });
    else await ctx.db.insert("uploadLimits", { bucketId: args.bucketId, day, count: 1, bytes: args.size });
    return await ctx.db.insert("mediaUploads", { ...args, author: subject, createdAt: Date.now() });
  },
});

export const authorize = query({
  args: { mediaId: v.id("mediaUploads"), operation: v.union(v.literal("read"), v.literal("write")) },
  returns: v.union(v.null(), v.object({ mimeType: v.string(), size: v.number(), sha256: v.string(), completed: v.boolean() })),
  handler: async (ctx, { mediaId, operation }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity || !await hasPass(ctx, identity.tokenIdentifier)) return null;
    const media = await ctx.db.get(mediaId);
    if (!media || media.retiredAt !== undefined) return null;
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", media.bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!member || (operation === "write" && media.author !== identity.tokenIdentifier) || (operation === "read" && (!media.completed || (media.chat && !media.attached)))) return null;
    return { mimeType: media.mimeType, size: media.size, sha256: media.sha256, completed: media.completed === true };
  },
});

// Called only by the gateway after the storage service accepts the verified bytes.
export const complete = mutation({
  args: { mediaId: v.id("mediaUploads"), gatewaySecret: v.string() },
  returns: v.null(),
  handler: async (ctx, { mediaId, gatewaySecret }) => {
    const expected = process.env.MEDIA_GATEWAY_SECRET;
    if (!expected || gatewaySecret !== expected) throw new ConvexError("Access denied");
    const identity = await ctx.auth.getUserIdentity();
    const media = await ctx.db.get(mediaId);
    if (!identity || !media || media.retiredAt !== undefined || media.author !== identity.tokenIdentifier || !await hasPass(ctx, identity.tokenIdentifier)) throw new ConvexError("Access denied");
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", media.bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!member) throw new ConvexError("Access denied");
    if (!media.completed) await ctx.db.patch(mediaId, { completed: true, completedAt: Date.now() });
    return null;
  },
});
