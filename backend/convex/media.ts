import { v } from "convex/values";
import { mutation, query } from "./_generated/server";

const allowed = new Set(["image/jpeg", "image/png", "image/webp", "audio/mp4", "audio/mpeg", "audio/ogg", "audio/webm"]);
const maxSize = 20 * 1024 * 1024;

export const prepare = mutation({
  args: { bucketId: v.id("buckets"), mimeType: v.string(), size: v.number(), sha256: v.string(), operationId: v.string() },
  returns: v.id("mediaUploads"),
  handler: async (ctx, args) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new Error("Sign in required");
    const subject = identity.tokenIdentifier;
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", args.bucketId).eq("subject", subject)).unique();
    if (!member) throw new Error("Access denied");
    if (!allowed.has(args.mimeType) || !Number.isSafeInteger(args.size) || args.size < 1 || args.size > maxSize || !/^[a-f0-9]{64}$/.test(args.sha256) || !/^[A-Za-z0-9_-]{16,128}$/.test(args.operationId)) throw new Error("Invalid media");
    const old = await ctx.db.query("mediaUploads").withIndex("by_author_operation", q => q.eq("author", subject).eq("operationId", args.operationId)).unique();
    if (old) {
      if (old.bucketId !== args.bucketId || old.mimeType !== args.mimeType || old.size !== args.size || old.sha256 !== args.sha256) throw new Error("Operation ID conflict");
      return old._id;
    }
    return await ctx.db.insert("mediaUploads", { ...args, author: subject, createdAt: Date.now() });
  },
});

export const authorize = query({
  args: { mediaId: v.id("mediaUploads"), operation: v.union(v.literal("read"), v.literal("write")) },
  returns: v.union(v.null(), v.object({ mimeType: v.string(), size: v.number(), sha256: v.string() })),
  handler: async (ctx, { mediaId, operation }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) return null;
    const media = await ctx.db.get(mediaId);
    if (!media) return null;
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", media.bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!member || (operation === "write" && media.author !== identity.tokenIdentifier) || (operation === "read" && !media.completed)) return null;
    return { mimeType: media.mimeType, size: media.size, sha256: media.sha256 };
  },
});

// Called only by the gateway after the storage service accepts the verified bytes.
export const complete = mutation({
  args: { mediaId: v.id("mediaUploads"), gatewaySecret: v.string() },
  returns: v.null(),
  handler: async (ctx, { mediaId, gatewaySecret }) => {
    const expected = process.env.MEDIA_GATEWAY_SECRET;
    if (!expected || gatewaySecret !== expected) throw new Error("Access denied");
    const identity = await ctx.auth.getUserIdentity();
    const media = await ctx.db.get(mediaId);
    if (!identity || !media || media.author !== identity.tokenIdentifier) throw new Error("Access denied");
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", media.bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!member) throw new Error("Access denied");
    if (!media.completed) await ctx.db.patch(mediaId, { completed: true });
    return null;
  },
});
