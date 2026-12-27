import { ConvexError, v } from "convex/values";
import { mutation, query } from "./_generated/server";
import { requirePass } from "./door";
import { paginationOptsValidator } from "convex/server";

export const create = mutation({
  args: { name: v.string(), operationId: v.optional(v.string()) }, returns: v.id("buckets"),
  handler: async (ctx, { name, operationId }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    await requirePass(ctx, identity.tokenIdentifier);
    const clean = name.trim();
    if (!clean || clean.length > 80) throw new ConvexError("Invalid bucket name");
    if (operationId !== undefined) {
      if (!/^[A-Za-z0-9_-]{16,128}$/.test(operationId)) throw new ConvexError("Invalid operation ID");
      const previous = await ctx.db.query("buckets").withIndex("by_owner_operation", q => q.eq("owner", identity.tokenIdentifier).eq("operationId", operationId)).unique();
      if (previous) {
        if (previous.name !== clean) throw new ConvexError("Operation ID conflict");
        return previous._id;
      }
    }
    const bucketId = await ctx.db.insert("buckets", { name: clean, owner: identity.tokenIdentifier, createdAt: Date.now(), ...(operationId === undefined ? {} : { operationId }) });
    await ctx.db.insert("members", { bucketId, subject: identity.tokenIdentifier, displayName: identity.name?.slice(0, 100), role: "owner" });
    return bucketId;
  },
});

export const listMine = query({
  args: { paginationOpts: paginationOptsValidator },
  handler: async (ctx, { paginationOpts }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    await requirePass(ctx, identity.tokenIdentifier);
    const memberships = await ctx.db.query("members").withIndex("by_subject", q => q.eq("subject", identity.tokenIdentifier)).paginate(paginationOpts);
    const page = await Promise.all(memberships.page.map(async m => {
      // A third member makes this a group. Never return a roster with the list.
      const members = await ctx.db.query("members")
        .withIndex("by_bucket_subject", q => q.eq("bucketId", m.bucketId)).take(3);
      const peer = members.length === 2
        ? members.find(other => other.subject !== identity.tokenIdentifier)?.displayName?.trim()
        : undefined;
      return { role: m.role, bucket: await ctx.db.get(m.bucketId), ...(peer ? { peer } : {}) };
    }));
    return { ...memberships, page };
  },
});

export const listMembers = query({
  args: { bucketId: v.id("buckets"), paginationOpts: paginationOptsValidator },
  handler: async (ctx, { bucketId, paginationOpts }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    await requirePass(ctx, identity.tokenIdentifier);
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!member) throw new ConvexError("Access denied");
    const result = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", bucketId)).paginate(paginationOpts);
    return { ...result, page: result.page.map(m => ({ subject: m.subject, displayName: m.displayName ?? "Member", role: m.role })) };
  },
});
