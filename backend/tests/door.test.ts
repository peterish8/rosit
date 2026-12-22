/// <reference types="vite/client" />
import { pbkdf2Sync } from "node:crypto";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { convexTest } from "convex-test";
import schema from "../convex/schema";
import { api } from "../convex/_generated/api";

const modules = import.meta.glob("../convex/**/*.ts");
const page = { paginationOpts: { numItems: 10, cursor: null } };
const value = (password: string, salt = "test-salt") => `1000:${salt}:${pbkdf2Sync(password, salt, 1000, 32, "sha256").toString("hex")}`;
const who = (t: ReturnType<typeof convexTest>, name: string) => t.withIdentity({ subject: name, issuer: "https://example.test", tokenIdentifier: name });

describe("the shared password", () => {
  beforeEach(() => { process.env.SHARED_PASSWORD = value("made up for tests"); });
  afterEach(() => { delete process.env.SHARED_PASSWORD; vi.useRealTimers(); });

  test("nothing shared answers before the password", async () => {
    const t = convexTest(schema, modules); const alice = who(t, "alice");
    await expect(t.mutation(api.door.open, { password: "made up for tests" })).rejects.toThrow("Sign in required");
    await expect(alice.query(api.buckets.listMine, page)).rejects.toThrow("Password required");
    await expect(alice.mutation(api.buckets.create, { name: "Ours" })).rejects.toThrow("Password required");
    await expect(alice.mutation(api.invitations.accept, { token: "a".repeat(64) })).rejects.toThrow("Password required");
    expect(await alice.mutation(api.door.open, { password: "made up for tests" })).toEqual({ state: "open", seconds: 0 });
    await alice.mutation(api.buckets.create, { name: "Ours" });
    expect((await alice.query(api.buckets.listMine, page)).page).toHaveLength(1);
  });
  test("online letters require sign-in independently of shared access", async () => {
    const t = convexTest(schema, modules);
    await expect(t.query(api.letters.authorize, {})).rejects.toThrow("Sign in required");
    const alice = who(t, "alice");
    await expect(alice.query(api.letters.authorize, {})).resolves.toBeNull();
    await expect(alice.query(api.buckets.listMine, page)).rejects.toThrow("Password required");
  });
  test("one account's pass does not open it for another, or let anyone into a bucket they are not in", async () => {
    const t = convexTest(schema, modules); const alice = who(t, "alice"); const bob = who(t, "bob");
    await alice.mutation(api.door.open, { password: "made up for tests" });
    const bucketId = await alice.mutation(api.buckets.create, { name: "Ours" });
    await expect(bob.query(api.contributions.list, { bucketId, ...page })).rejects.toThrow("Password required");
    await bob.mutation(api.door.open, { password: "made up for tests" });
    await expect(bob.query(api.contributions.list, { bucketId, ...page })).rejects.toThrow("Access denied");
  });
  test("wrong tries are counted and slowed, even for the right password", async () => {
    vi.useFakeTimers({ toFake: ["Date"] });
    const alice = who(convexTest(schema, modules), "alice");
    for (let i = 0; i < 4; i++) expect((await alice.mutation(api.door.open, { password: "no" })).state).toBe("wrong");
    expect(await alice.mutation(api.door.open, { password: "no" })).toEqual({ state: "wait", seconds: 30 });
    expect((await alice.mutation(api.door.open, { password: "made up for tests" })).state).toBe("wait");
    vi.setSystemTime(Date.now() + 31_000);
    expect((await alice.mutation(api.door.open, { password: "made up for tests" })).state).toBe("open");
  });
  test("a new password shuts everyone out again", async () => {
    const alice = who(convexTest(schema, modules), "alice");
    await alice.mutation(api.door.open, { password: "made up for tests" });
    process.env.SHARED_PASSWORD = value("another made up one", "new-salt");
    await expect(alice.query(api.buckets.listMine, page)).rejects.toThrow("Password required");
  });
  test("without a password set, the app is told so", async () => {
    delete process.env.SHARED_PASSWORD;
    expect((await who(convexTest(schema, modules), "alice").mutation(api.door.open, { password: "anything" })).state).toBe("unset");
  });
});
