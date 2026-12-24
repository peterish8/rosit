import { ConvexError, v } from "convex/values";
import { mutation, query } from "./_generated/server";
import { requirePass } from "./door";
import { paginationOptsValidator } from "convex/server";

export const addNote = mutation({
  args: { bucketId: v.id("buckets"), text: v.string(), operationId: v.string() },
  returns: v.id("contributions"),
  handler: async (ctx, { bucketId, text, operationId }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    await requirePass(ctx, identity.tokenIdentifier);
    const subject = identity.tokenIdentifier;
    const membership = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", bucketId).eq("subject", subject)).unique();
    if (!membership) throw new ConvexError("Access denied");
    const clean = text.trim();
    if (!clean || clean.length > 10000 || !/^[A-Za-z0-9_-]{16,128}$/.test(operationId)) throw new ConvexError("Invalid contribution");
    const previous = await ctx.db.query("contributions").withIndex("by_author_operation", q => q.eq("author", subject).eq("operationId", operationId)).unique();
    if (previous) {
      if (previous.bucketId !== bucketId || previous.kind !== "note" || previous.text !== clean) throw new ConvexError("Operation ID conflict");
      return previous._id;
    }
    return await ctx.db.insert("contributions", { bucketId, author: subject, kind: "note", text: clean, operationId, createdAt: Date.now() });
  },
});

export const list = query({
  args: { bucketId: v.id("buckets"), paginationOpts: paginationOptsValidator },
  handler: async (ctx, { bucketId, paginationOpts }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    await requirePass(ctx, identity.tokenIdentifier);
    const membership = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!membership) throw new ConvexError("Access denied");
    return await ctx.db.query("contributions").withIndex("by_bucket", q => q.eq("bucketId", bucketId)).order("desc").paginate(paginationOpts);
  },
});

// Call after a successful gateway upload. A missing object remains unavailable at the gateway.
export const addMedia = mutation({
  args: { mediaId: v.id("mediaUploads"), text: v.optional(v.string()), operationId: v.string() },
  returns: v.id("contributions"),
  handler: async (ctx, { mediaId, text, operationId }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    await requirePass(ctx, identity.tokenIdentifier);
    const media = await ctx.db.get(mediaId);
    if (!media || media.chat || media.retiredAt !== undefined || media.author !== identity.tokenIdentifier) throw new ConvexError("Access denied");
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", media.bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!member) throw new ConvexError("Access denied");
    if (!media.completed) throw new ConvexError("Upload incomplete");
    const clean = text?.trim() || undefined;
    if ((clean && clean.length > 10000) || !/^[A-Za-z0-9_-]{16,128}$/.test(operationId)) throw new ConvexError("Invalid contribution");
    const kind = media.mimeType.startsWith("image/") ? "photo" as const : "voice" as const;
    const previous = await ctx.db.query("contributions").withIndex("by_author_operation", q => q.eq("author", identity.tokenIdentifier).eq("operationId", operationId)).unique();
    if (previous) {
      if (previous.bucketId !== media.bucketId || previous.kind !== kind || previous.mediaKey !== mediaId || previous.text !== clean) throw new ConvexError("Operation ID conflict");
      if (!media.attached) await ctx.db.patch(mediaId, { attached: true });
      return previous._id;
    }
    const id = await ctx.db.insert("contributions", { bucketId: media.bucketId, author: identity.tokenIdentifier, kind, mediaKey: mediaId, text: clean, operationId, createdAt: Date.now() });
    await ctx.db.patch(mediaId, { attached: true });
    return id;
  },
});
