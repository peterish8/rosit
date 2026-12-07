/// <reference types="vite/client" />
import { describe, expect, test } from "vitest";
import { convexTest } from "convex-test";
import schema from "../convex/schema";
import { api } from "../convex/_generated/api";

const modules = import.meta.glob("../convex/**/*.ts");

describe("bucket authentication and isolation", () => {
  test("rejects anonymous bucket creation and listing", async () => {
    const t = convexTest(schema, modules);
    await expect(t.mutation(api.buckets.create, { name: "Private" })).rejects.toThrow("Sign in required");
    await expect(t.query(api.buckets.listMine, { paginationOpts: { numItems: 10, cursor: null } })).rejects.toThrow("Sign in required");
  });
  test("only lists memberships belonging to the signed-in identity", async () => {
    const t = convexTest(schema, modules);
    const alice = t.withIdentity({ subject: "alice", issuer: "https://example.test", tokenIdentifier: "alice" });
    const bob = t.withIdentity({ subject: "bob", issuer: "https://example.test", tokenIdentifier: "bob" });
    await alice.mutation(api.buckets.create, { name: "Alice's memories" });
    const a = await alice.query(api.buckets.listMine, { paginationOpts: { numItems: 10, cursor: null } });
    const b = await bob.query(api.buckets.listMine, { paginationOpts: { numItems: 10, cursor: null } });
    expect(a.page).toHaveLength(1);
    expect(b.page).toHaveLength(0);
  });
  test("rejects empty and oversized names", async () => {
    const t = convexTest(schema, modules).withIdentity({ subject: "alice", issuer: "https://example.test", tokenIdentifier: "alice" });
    await expect(t.mutation(api.buckets.create, { name: "   " })).rejects.toThrow("Invalid bucket name");
    await expect(t.mutation(api.buckets.create, { name: "x".repeat(81) })).rejects.toThrow("Invalid bucket name");
  });
  test("retries bucket creation without duplicates or cross-user collisions", async () => {
    const t = convexTest(schema, modules);
    const alice = t.withIdentity({ subject: "alice", issuer: "https://example.test", tokenIdentifier: "alice" });
    const bob = t.withIdentity({ subject: "bob", issuer: "https://example.test", tokenIdentifier: "bob" });
    const args = { name: "  Family  ", operationId: "bucket_operation_12345" };
    const id = await alice.mutation(api.buckets.create, args);
    expect(await alice.mutation(api.buckets.create, args)).toEqual(id);
    await expect(alice.mutation(api.buckets.create, { ...args, name: "Other" })).rejects.toThrow("Operation ID conflict");
    expect(await bob.mutation(api.buckets.create, args)).not.toEqual(id);
    expect((await alice.query(api.buckets.listMine, { paginationOpts: { numItems: 10, cursor: null } })).page).toHaveLength(1);
  });
  test("simultaneous retries converge on one bucket", async () => {
    const t = convexTest(schema, modules).withIdentity({ subject: "alice", issuer: "https://example.test", tokenIdentifier: "alice" });
    const args = { name: "Together", operationId: "concurrent_create_12345" };
    const ids = await Promise.all(Array.from({ length: 4 }, () => t.mutation(api.buckets.create, args)));
    expect(new Set(ids).size).toBe(1);
    expect((await t.query(api.buckets.listMine, { paginationOpts: { numItems: 10, cursor: null } })).page).toHaveLength(1);
  });
});

describe("shared notes", () => {
  test("enforces membership and makes retries idempotent", async () => {
    const t = convexTest(schema, modules);
    const alice = t.withIdentity({ subject: "alice", issuer: "https://example.test", tokenIdentifier: "alice" });
    const bob = t.withIdentity({ subject: "bob", issuer: "https://example.test", tokenIdentifier: "bob" });
    const bucketId = await alice.mutation(api.buckets.create, { name: "Private" });
    const args = { bucketId, text: "A memory", operationId: "operation_123456789" };
    await expect(bob.mutation(api.contributions.addNote, args)).rejects.toThrow("Access denied");
    await expect(bob.query(api.contributions.list, { bucketId, paginationOpts: { numItems: 10, cursor: null } })).rejects.toThrow("Access denied");
    const first = await alice.mutation(api.contributions.addNote, args);
    expect(await alice.mutation(api.contributions.addNote, args)).toEqual(first);
    await expect(alice.mutation(api.contributions.addNote, { ...args, text: "Changed" })).rejects.toThrow("Operation ID conflict");
    const page = await alice.query(api.contributions.list, { bucketId, paginationOpts: { numItems: 10, cursor: null } });
    expect(page.page).toHaveLength(1);
  });
});

describe("invitations and revocation", () => {
  test("only owners invite; invites are single use; removed members lose access", async () => {
    const t = convexTest(schema, modules);
    const alice = t.withIdentity({ subject: "alice", issuer: "https://example.test", tokenIdentifier: "alice" });
    const bob = t.withIdentity({ subject: "bob", issuer: "https://example.test", tokenIdentifier: "bob" });
    const eve = t.withIdentity({ subject: "eve", issuer: "https://example.test", tokenIdentifier: "eve" });
    const bucketId = await alice.mutation(api.buckets.create, { name: "Together" });
    const token = "a".repeat(64);
    const bytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
    const tokenHash = Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2, "0")).join("");
    await expect(bob.mutation(api.invitations.create, { bucketId, tokenHash })).rejects.toThrow("Access denied");
    const invitationId = await alice.mutation(api.invitations.create, { bucketId, tokenHash });
    expect(await alice.mutation(api.invitations.create, { bucketId, tokenHash })).toEqual(invitationId);
    expect(await bob.mutation(api.invitations.accept, { token })).toEqual(bucketId);
    expect(await bob.mutation(api.invitations.accept, { token })).toEqual(bucketId);
    await expect(alice.mutation(api.invitations.create, { bucketId, tokenHash })).rejects.toThrow("Invite already exists");
    await expect(eve.mutation(api.invitations.accept, { token })).rejects.toThrow("Invitation unavailable");
    const page = { bucketId, paginationOpts: { numItems: 10, cursor: null } };
    await bob.query(api.contributions.list, page);
    await expect(bob.mutation(api.invitations.removeMember, { bucketId, subject: "alice" })).rejects.toThrow("Access denied");
    await alice.mutation(api.invitations.removeMember, { bucketId, subject: "bob" });
    await expect(bob.query(api.contributions.list, page)).rejects.toThrow("Access denied");
    await expect(bob.mutation(api.invitations.accept, { token })).rejects.toThrow("Invitation unavailable");
  });
});

describe("invitation safety", () => {
  test("an owner can revoke an invitation and outsiders cannot", async () => {
    const t = convexTest(schema, modules);
    const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
    const outsider = t.withIdentity({ subject: "outsider", issuer: "https://example.test", tokenIdentifier: "outsider" });
    const bucketId = await owner.mutation(api.buckets.create, { name: "Family" });
    const token = "b".repeat(64);
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
    const tokenHash = Array.from(new Uint8Array(digest), x => x.toString(16).padStart(2, "0")).join("");
    const invitationId = await owner.mutation(api.invitations.create, { bucketId, tokenHash });
    await expect(outsider.mutation(api.invitations.revoke, { invitationId })).rejects.toThrow("Access denied");
    await owner.mutation(api.invitations.revoke, { invitationId });
    await expect(outsider.mutation(api.invitations.accept, { token })).rejects.toThrow("Invitation unavailable");
  });
});

test("members may leave, but owners cannot leave their own bucket", async () => {
  const t = convexTest(schema, modules);
  const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
  const member = t.withIdentity({ subject: "member", issuer: "https://example.test", tokenIdentifier: "member" });
  const bucketId = await owner.mutation(api.buckets.create, { name: "Family" });
  const token = "9".repeat(64);
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
  const tokenHash = Array.from(new Uint8Array(digest), x => x.toString(16).padStart(2, "0")).join("");
  await owner.mutation(api.invitations.create, { bucketId, tokenHash });
  await member.mutation(api.invitations.accept, { token });
  await expect(owner.mutation(api.invitations.leave, { bucketId })).rejects.toThrow("Owner cannot leave");
  await member.mutation(api.invitations.leave, { bucketId });
  await member.mutation(api.invitations.leave, { bucketId });
  await expect(member.query(api.contributions.list, { bucketId, paginationOpts: { numItems: 10, cursor: null } })).rejects.toThrow("Access denied");
  await expect(member.mutation(api.invitations.accept, { token })).rejects.toThrow("Invitation unavailable");
});

import { makeFunctionReference } from "convex/server";

describe("shared media authorization", () => {
  const prepare = makeFunctionReference<"mutation", { bucketId: any; mimeType: string; size: number; sha256: string; operationId: string }, any>("media:prepare");
  const authorize = makeFunctionReference<"query", { mediaId: any; operation: "read" | "write" }, { mimeType: string; size: number; sha256: string } | null>("media:authorize");
  test("applies a bucket upload quota without charging retries", async () => {
    const t = convexTest(schema, modules);
    const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
    const bucketId = await owner.mutation(api.buckets.create, { name: "Shared" });
    const args = { bucketId, mimeType: "image/jpeg", size: 120, sha256: "a".repeat(64), operationId: "upload_operation_123" };
    const id = await owner.mutation(prepare, args);
    await t.run(async ctx => {
      const limit = await ctx.db.query("uploadLimits").withIndex("by_bucket_day", q => q.eq("bucketId", bucketId).eq("day", Math.floor(Date.now() / 86400000))).unique();
      if (!limit) throw new Error("Missing quota record");
      await ctx.db.patch(limit._id, { count: 100 });
    });
    expect(await owner.mutation(prepare, args)).toEqual(id);
    await expect(owner.mutation(prepare, { ...args, operationId: "another_operation_123" })).rejects.toThrow("Daily shared upload limit reached");
  });
  test("checks membership for every access and rejects unsafe uploads", async () => {
    const t = convexTest(schema, modules);
    const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
    const member = t.withIdentity({ subject: "member", issuer: "https://example.test", tokenIdentifier: "member" });
    const outsider = t.withIdentity({ subject: "outsider", issuer: "https://example.test", tokenIdentifier: "outsider" });
    const bucketId = await owner.mutation(api.buckets.create, { name: "Shared" });
    const token = "c".repeat(64);
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
    const tokenHash = Array.from(new Uint8Array(digest), x => x.toString(16).padStart(2, "0")).join("");
    await owner.mutation(api.invitations.create, { bucketId, tokenHash });
    await member.mutation(api.invitations.accept, { token });
    const args = { bucketId, mimeType: "image/jpeg", size: 120, sha256: "a".repeat(64), operationId: "upload_operation_123" };
    await expect(outsider.mutation(prepare, args)).rejects.toThrow("Access denied");
    await expect(owner.mutation(prepare, { ...args, mimeType: "text/html" })).rejects.toThrow("Invalid media");
    await expect(owner.mutation(prepare, { ...args, size: 21 * 1024 * 1024 })).rejects.toThrow("Invalid media");
    const mediaId = await owner.mutation(prepare, args);
    expect(await owner.mutation(prepare, args)).toEqual(mediaId);
    await expect(owner.mutation(prepare, { ...args, size: 121 })).rejects.toThrow("Operation ID conflict");
    expect(await member.query(authorize, { mediaId, operation: "read" })).toBeNull();
    process.env.MEDIA_GATEWAY_SECRET = "test-gateway-secret";
    const complete = makeFunctionReference<"mutation", { mediaId: any; gatewaySecret: string }, null>("media:complete");
    try {
      await owner.mutation(complete, { mediaId, gatewaySecret: "test-gateway-secret" });
    } finally {
      delete process.env.MEDIA_GATEWAY_SECRET;
    }
    expect(await member.query(authorize, { mediaId, operation: "read" })).toEqual({ mimeType: "image/jpeg", size: 120, sha256: "a".repeat(64), completed: true });
    expect(await member.query(authorize, { mediaId, operation: "write" })).toBeNull();
    expect(await outsider.query(authorize, { mediaId, operation: "read" })).toBeNull();
    await owner.mutation(api.invitations.removeMember, { bucketId, subject: "member" });
    expect(await member.query(authorize, { mediaId, operation: "read" })).toBeNull();
  });
});

describe("media contribution", () => {
  test("only the member who reserved media may attach it, and retries are idempotent", async () => {
    const t = convexTest(schema, modules);
    const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
    const stranger = t.withIdentity({ subject: "stranger", issuer: "https://example.test", tokenIdentifier: "stranger" });
    const bucketId = await owner.mutation(api.buckets.create, { name: "Photos" });
    const prepare = makeFunctionReference<"mutation", { bucketId: any; mimeType: string; size: number; sha256: string; operationId: string }, any>("media:prepare");
    const attach = makeFunctionReference<"mutation", { mediaId: any; text?: string; operationId: string }, any>("contributions:addMedia");
    const mediaId = await owner.mutation(prepare, { bucketId, mimeType: "image/jpeg", size: 3, sha256: "a".repeat(64), operationId: "prepare_operation_123" });
    const args = { mediaId, text: "  Hello  ", operationId: "attach_operation_123" };
    await expect(stranger.mutation(attach, args)).rejects.toThrow("Access denied");
    await expect(owner.mutation(attach, args)).rejects.toThrow("Upload incomplete");
    process.env.MEDIA_GATEWAY_SECRET = "test-gateway-secret";
    const complete = makeFunctionReference<"mutation", { mediaId: any; gatewaySecret: string }, null>("media:complete");
    await expect(owner.mutation(complete, { mediaId, gatewaySecret: "wrong" })).rejects.toThrow("Access denied");
    await owner.mutation(complete, { mediaId, gatewaySecret: "test-gateway-secret" });
    delete process.env.MEDIA_GATEWAY_SECRET;
    const first = await owner.mutation(attach, args);
    expect(await owner.mutation(attach, args)).toEqual(first);
    await expect(owner.mutation(attach, { ...args, text: "Different" })).rejects.toThrow("Operation ID conflict");
    const page = await owner.query(api.contributions.list, { bucketId, paginationOpts: { numItems: 10, cursor: null } });
    expect(page.page[0]).toMatchObject({ kind: "photo", text: "Hello", mediaKey: mediaId });
  });
});

describe("member list privacy", () => {
  test("only current members can see participants", async () => {
    const t = convexTest(schema, modules);
    const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner", name: "Alex" });
    const member = t.withIdentity({ subject: "member", issuer: "https://example.test", tokenIdentifier: "member", name: "Sam" });
    const outsider = t.withIdentity({ subject: "outsider", issuer: "https://example.test", tokenIdentifier: "outsider" });
    const bucketId = await owner.mutation(api.buckets.create, { name: "Us" });
    const token = "d".repeat(64);
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
    const tokenHash = Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, "0")).join("");
    await owner.mutation(api.invitations.create, { bucketId, tokenHash });
    await member.mutation(api.invitations.accept, { token });
    const list = makeFunctionReference<"query", { bucketId: any; paginationOpts: { numItems: number; cursor: null } }, any>("buckets:listMembers");
    const args = { bucketId, paginationOpts: { numItems: 10, cursor: null } };
    await expect(outsider.query(list, args)).rejects.toThrow("Access denied");
    const result = await member.query(list, args);
    expect(result.page).toEqual(expect.arrayContaining([expect.objectContaining({ displayName: "Alex", role: "owner" }), expect.objectContaining({ displayName: "Sam", role: "member" })]));
    await owner.mutation(api.invitations.removeMember, { bucketId, subject: "member" });
    await expect(member.query(list, args)).rejects.toThrow("Access denied");
  });
});
