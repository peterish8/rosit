/// <reference types="vite/client" />
import { expect, test } from "vitest";
import { convexTest } from "convex-test";
import { makeFunctionReference } from "convex/server";
import schema from "../convex/schema";
import { api } from "../convex/_generated/api";
import { handle } from "../worker/index";

const modules = import.meta.glob("../convex/**/*.ts");

test("gateway checks live membership on upload and every read", async () => {
  const t = convexTest(schema, modules);
  const owner = t.withIdentity({ subject: "owner", issuer: "https://example.test", tokenIdentifier: "owner" });
  const member = t.withIdentity({ subject: "member", issuer: "https://example.test", tokenIdentifier: "member" });
  const outsider = t.withIdentity({ subject: "outsider", issuer: "https://example.test", tokenIdentifier: "outsider" });
  const users = { owner, member, outsider };
  const bucketId = await owner.mutation(api.buckets.create, { name: "Test bucket" });
  const invite = "e".repeat(64);
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(invite));
  const tokenHash = Array.from(new Uint8Array(digest), x => x.toString(16).padStart(2, "0")).join("");
  await owner.mutation(api.invitations.create, { bucketId, tokenHash });
  await member.mutation(api.invitations.accept, { token: invite });
  const prepare = makeFunctionReference<"mutation", any, any>("media:prepare");
  const authorizeRef = makeFunctionReference<"query", any, any>("media:authorize");
  const completeRef = makeFunctionReference<"mutation", any, null>("media:complete");
  const mediaId = await owner.mutation(prepare, { bucketId, mimeType: "image/jpeg", size: 3, sha256: "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", operationId: "test_operation_12345" });
  const objects = new Map<string, ArrayBuffer>();
  const env = { CONVEX_URL: "https://example.test", MEDIA: {
    async put(key: string, data: ArrayBuffer) { objects.set(key, data); return true; },
    async get(key: string) { const data = objects.get(key); return data ? { body: new Response(data).body! } : null; },
  } };
  const authorize = async (token: string, _id: string, operation: "read" | "write") => users[token as keyof typeof users].query(authorizeRef, { mediaId, operation });
  const complete = async (token: string) => { await users[token as keyof typeof users].mutation(completeRef, { mediaId, gatewaySecret: "integration-secret" }); };
  const request = (token: string, method = "GET") => new Request("https://example.test/media/abcdefghijklmnop12345678", { method, headers: { Authorization: `Bearer ${token}`, ...(method === "PUT" ? { "Content-Type": "image/jpeg" } : {}) }, ...(method === "PUT" ? { body: "abc" } : {}) });
  process.env.MEDIA_GATEWAY_SECRET = "integration-secret";
  try {
    expect((await handle(request("outsider", "PUT"), env, authorize, complete)).status).toBe(404);
    expect((await handle(request("owner", "PUT"), env, authorize, complete)).status).toBe(201);
    expect((await handle(request("outsider"), env, authorize, complete)).status).toBe(404);
    const read = await handle(request("member"), env, authorize, complete);
    expect(read.status).toBe(200);
    expect(await read.text()).toBe("abc");
    await owner.mutation(api.invitations.removeMember, { bucketId, subject: "member" });
    expect((await handle(request("member"), env, authorize, complete)).status).toBe(404);
    const nextInvite = "f".repeat(64);
    const nextDigest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(nextInvite));
    const nextHash = Array.from(new Uint8Array(nextDigest), x => x.toString(16).padStart(2, "0")).join("");
    await owner.mutation(api.invitations.create, { bucketId, tokenHash: nextHash });
    await member.mutation(api.invitations.accept, { token: nextInvite });
    const memberMediaId = await member.mutation(prepare, { bucketId, mimeType: "image/jpeg", size: 3, sha256: "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", operationId: "member_operation_12345" });
    const memberAuth = async (_token: string, _id: string, operation: "read" | "write") => member.query(authorizeRef, { mediaId: memberMediaId, operation });
    const removeBeforeCompletion = async () => {
      await owner.mutation(api.invitations.removeMember, { bucketId, subject: "member" });
      await member.mutation(completeRef, { mediaId: memberMediaId, gatewaySecret: "integration-secret" });
    };
    const revokedDuringUpload = await handle(request("member", "PUT"), env, memberAuth, removeBeforeCompletion);
    expect(revokedDuringUpload.status).toBe(404);
    expect(revokedDuringUpload.headers.get("X-Rosit-Error")).toBe("media_not_found");
    const attach = makeFunctionReference<"mutation", any, any>("contributions:addMedia");
    await expect(member.mutation(attach, { mediaId: memberMediaId, operationId: "attach_operation_12345" })).rejects.toThrow("Access denied");
  } finally {
    delete process.env.MEDIA_GATEWAY_SECRET;
  }
});
