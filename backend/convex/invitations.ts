import { v } from "convex/values";
import { mutation } from "./_generated/server";

export const create = mutation({
  args: { bucketId: v.id("buckets"), tokenHash: v.string() }, returns: v.id("invitations"),
  handler: async (ctx, { bucketId, tokenHash }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new Error("Sign in required");
    const owner = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (owner?.role !== "owner") throw new Error("Access denied");
    if (!/^[a-f0-9]{64}$/.test(tokenHash)) throw new Error("Invalid invite hash");
    if (await ctx.db.query("invitations").withIndex("by_token_hash", q => q.eq("tokenHash", tokenHash)).unique()) throw new Error("Invite already exists");
    return await ctx.db.insert("invitations", { bucketId, tokenHash, createdBy: identity.tokenIdentifier, expiresAt: Date.now() + 7 * 86400000 });
  },
});

export const accept = mutation({
  args: { token: v.string() }, returns: v.id("buckets"),
  handler: async (ctx, { token }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new Error("Sign in required");
    if (!/^[a-f0-9]{64}$/.test(token)) throw new Error("Invalid invitation");
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
    const tokenHash = Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, "0")).join("");
    const invite = await ctx.db.query("invitations").withIndex("by_token_hash", q => q.eq("tokenHash", tokenHash)).unique();
    if (!invite || invite.expiresAt <= Date.now() || invite.usedBy) throw new Error("Invitation unavailable");
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", invite.bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (!member) await ctx.db.insert("members", { bucketId: invite.bucketId, subject: identity.tokenIdentifier, displayName: identity.name?.slice(0, 100), role: "member" });
    await ctx.db.patch(invite._id, { usedBy: identity.tokenIdentifier });
    return invite.bucketId;
  },
});

export const removeMember = mutation({
  args: { bucketId: v.id("buckets"), subject: v.string() }, returns: v.null(),
  handler: async (ctx, { bucketId, subject }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new Error("Sign in required");
    const owner = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (owner?.role !== "owner") throw new Error("Access denied");
    const member = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", bucketId).eq("subject", subject)).unique();
    if (member?.role === "owner") throw new Error("Cannot remove owner");
    if (member) await ctx.db.delete(member._id);
    return null;
  },
});

export const revoke = mutation({
  args: { invitationId: v.id("invitations") }, returns: v.null(),
  handler: async (ctx, { invitationId }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new Error("Sign in required");
    const invite = await ctx.db.get(invitationId);
    if (!invite) throw new Error("Invitation unavailable");
    const owner = await ctx.db.query("members").withIndex("by_bucket_subject", q => q.eq("bucketId", invite.bucketId).eq("subject", identity.tokenIdentifier)).unique();
    if (owner?.role !== "owner") throw new Error("Access denied");
    await ctx.db.delete(invitationId);
    return null;
  },
});
