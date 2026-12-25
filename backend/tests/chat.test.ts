/// <reference types="vite/client" />
import { expect, test, vi } from "vitest";
import { convexTest } from "convex-test";
import schema from "../convex/schema";
import { api } from "../convex/_generated/api";

const modules = import.meta.glob("../convex/**/*.ts");
async function setup() {
  const t = convexTest(schema, modules);
  const user = (subject: string) => t.withIdentity({ subject, tokenIdentifier: subject });
  const first = user("one"), second = user("two");
  const bucketId = await first.mutation(api.buckets.create, { name: "Test" });
  await t.run(ctx => ctx.db.insert("members", { bucketId, subject: "two", role: "member" }));
  const base = { bucketId, link: crypto.randomUUID(), operationId: crypto.randomUUID(), post: true,
    expected: 0, title: "Trip", day: 123, body: "note", story: "letter", transcript: "words", files: [], photos: 0 };
  const file = async (mimeType: string, completed = true) => {
    const id = await first.mutation(api.media.prepare, { chat: true, bucketId, mimeType, size: 120,
      operationId: crypto.randomUUID(), sha256: "a".repeat(64) });
    if (completed) await t.run(ctx => ctx.db.patch(id, { completed: true, completedAt: Date.now() }));
    return id;
  };
  return { t, first, second, outsider: user("outside"), bucketId, base, file };
}

test("five live rows, bounded catch-up, retry once, reject conflicts and revoked readers", async () => {
  const { first, second, outsider, bucketId } = await setup();
  const args = { bucketId, operationId: crypto.randomUUID(), text: "hello" };
  expect(await first.mutation(api.chat.send, args)).toBe(1);
  expect(await first.mutation(api.chat.send, args)).toBe(1);
  await expect(first.mutation(api.chat.send, { ...args, text: "changed" })).rejects.toThrow("conflict");
  await expect(first.mutation(api.chat.send, { ...args, text: " ".repeat(9) })).rejects.toThrow("Invalid");
  await expect(first.mutation(api.chat.send, { ...args, text: "a".repeat(501) })).rejects.toThrow("Invalid");
  for (let i = 0; i < 39; i++) await second.mutation(api.chat.send, { ...args, operationId: crypto.randomUUID() });
  const head = await first.query(api.chat.messages, { bucketId });
  expect(head.map(m => m.seq)).toEqual([40,39,38,37,36]);
  expect(head[0].mine).toBe(false);
  expect(await first.query(api.chat.messages, { bucketId, before: 36 })).toHaveLength(30);
  expect(await first.query(api.chat.messages, { bucketId, before: 36, after: 32 })).toHaveLength(3);
  await expect(outsider.query(api.chat.messages, { bucketId })).rejects.toThrow("Access denied");
  await second.mutation(api.invitations.leave, { bucketId });
  await expect(second.mutation(api.chat.send, args)).rejects.toThrow("Access denied");
  await expect(second.query(api.chat.messages, { bucketId })).rejects.toThrow("Access denied");
});

test("both members own independent live cards, with no copied text or extra messages on edit", async () => {
  const { first, second, bucketId, base, outsider } = await setup();
  for (const [owner, reader] of [[first,second], [second,first]]) {
    expect(await owner.mutation(api.chat.publish, base)).toBe(1);
    expect(await owner.mutation(api.chat.publish, base)).toBe(1);
    const cardId = (await reader.query(api.chat.messages, { bucketId }))[0].card!;
    const key = { bucketId, cardId };
    await expect(outsider.query(api.chat.read, key)).rejects.toThrow("Access denied");
    const preview = await reader.query(api.chat.preview, key);
    expect(preview).not.toHaveProperty("body");
    expect(preview).toMatchObject({ mine: false, title: "Trip" });
    const edit = { ...base, post: false, operationId: crypto.randomUUID(), expected: 1, title: "New", story: "Updated" };
    await owner.mutation(api.chat.publish, edit);
    await expect(owner.mutation(api.chat.publish, { ...edit, operationId: crypto.randomUUID() })).rejects.toThrow("conflict");
    expect(await reader.query(api.chat.preview, key)).toMatchObject({ title: "New", revision: 2 });
    expect(await reader.query(api.chat.read, key)).toMatchObject({ story: "Updated", transcript: "words" });
  }
  expect(await first.query(api.chat.messages, { bucketId })).toHaveLength(2);
});

test("atomic media switch, isolation, unshare and rejection of delayed retries", async () => {
  const { first, second, bucketId, base, file } = await setup();
  const photo = await file("image/jpeg"), voice = await file("audio/wav"), cover = await file("image/jpeg");
  const read = (mediaId: typeof photo) => second.query(api.media.authorize, { mediaId, operation: "read" });
  expect(await read(photo)).toBeNull();
  await expect(first.mutation(api.contributions.addMedia, { mediaId: photo, operationId: crypto.randomUUID() })).rejects.toThrow();
  const initial = { ...base, photos: 1, cover, files: [photo, voice] };
  await expect(second.mutation(api.chat.publish, initial)).rejects.toThrow();
  await first.mutation(api.chat.publish, initial);
  const cardId = (await second.query(api.chat.messages, { bucketId }))[0].card!;
  const key = { bucketId, cardId };
  const edit = { ...initial, expected: 1, post: false, operationId: crypto.randomUUID() };
  await expect(first.mutation(api.chat.publish, { ...edit, files: [await file("image/jpeg", false), voice] })).rejects.toThrow();
  expect(await read(photo)).toBeTruthy();
  const replacement = await file("image/png");
  await first.mutation(api.chat.publish, { ...edit, cover: await file("image/jpeg"), files: [replacement, voice] });
  expect(await read(photo)).toBeNull();
  expect(await read(cover)).toBeNull();
  expect(await read(voice)).toBeTruthy();
  await second.mutation(api.chat.unshare, { bucketId, link: base.link });
  expect(await second.query(api.chat.read, key)).toMatchObject({ files: [replacement, voice] });
  await first.mutation(api.chat.unshare, { bucketId, link: base.link });
  expect(await read(voice)).toBeNull();
  expect(await read(replacement)).toBeNull();
  expect(await second.query(api.chat.preview, key)).toEqual({ removed: true });
  await expect(second.query(api.chat.read, key)).rejects.toThrow();
  await expect(first.mutation(api.chat.publish, initial)).rejects.toThrow("no longer shared");
  // Another phone of the same owner is told this one memory is gone, not that its access is.
  await expect(first.mutation(api.chat.label, { bucketId, link: base.link, expected: 2, post: false,
    operationId: crypto.randomUUID(), title: "Late", day: 1 })).rejects.toThrow("no longer shared");
});

test("metadata-only edits and repeat posts preserve one shared detail", async () => {
  const { t, first, second, bucketId, base } = await setup();
  await first.mutation(api.chat.publish, base);
  const args = { bucketId, link: base.link, expected: 1, post: true, operationId: crypto.randomUUID(),
    day: 345, title: "Renamed" };
  await expect(second.mutation(api.chat.label, args)).rejects.toThrow();
  await first.mutation(api.chat.label, args);
  await first.mutation(api.chat.label, args);
  const rows = await second.query(api.chat.messages, { bucketId });
  expect(rows).toHaveLength(2);
  expect(rows[0].card).toEqual(rows[1].card);
  const key = { bucketId, cardId: rows[0].card! };
  expect(await second.query(api.chat.preview, key)).toMatchObject({ title: "Renamed", day: 345 });
  expect(await second.query(api.chat.read, key)).toMatchObject({ story: base.story, revision: 2 });
  expect(await t.run(ctx => ctx.db.query("chatDetails").collect())).toHaveLength(1);
});

test("membership never substitutes for the password", async () => {
  const { first, bucketId, base } = await setup();
  vi.stubEnv("SHARED_PASSWORD", crypto.randomUUID());
  try {
    await expect(first.query(api.chat.messages, { bucketId })).rejects.toThrow("Password required");
    await expect(first.mutation(api.chat.publish, base)).rejects.toThrow("Password required");
  } finally { vi.unstubAllEnvs(); }
});

test("moments: own photos only, one reaction each, removal sticks, members see history", async () => {
  const { first, second, outsider, bucketId, file } = await setup();
  const photo = await file("image/jpeg");
  const args = { bucketId, operationId: crypto.randomUUID(), photo, caption: "look" };
  await expect(second.mutation(api.chat.sendPhoto, args)).rejects.toThrow("Invalid attachment");
  await expect(first.mutation(api.chat.sendPhoto, { ...args, photo: await file("audio/wav") })).rejects.toThrow("Invalid");
  expect(await first.mutation(api.chat.sendPhoto, args)).toBe(1);
  expect(await first.mutation(api.chat.sendPhoto, args)).toBe(1);
  await first.mutation(api.chat.send, { bucketId, operationId: crypto.randomUUID(), text: "words" });
  expect(await second.query(api.media.authorize, { mediaId: photo, operation: "read" })).toBeTruthy();
  expect(await second.query(api.chat.moments, { bucketId })).toMatchObject([{ seq: 1, text: "look", photo, mine: false }]);
  await expect(outsider.query(api.chat.moments, { bucketId })).rejects.toThrow("Access denied");
  const react = (emoji: string) => second.mutation(api.chat.react, { bucketId, seq: 1, emoji });
  await react("❤️"); await react("🔥");
  expect((await first.query(api.chat.moments, { bucketId }))[0].reactions).toEqual([{ emoji: "🔥", mine: false }]);
  await react("🔥");
  expect((await first.query(api.chat.moments, { bucketId }))[0].reactions).toEqual([]);
  await expect(react("x")).rejects.toThrow("Invalid");
  const words = await first.mutation(api.chat.send, { bucketId, operationId: "words-only-operation", text: "hi" });
  await expect(second.mutation(api.chat.react, { bucketId, seq: words, emoji: "❤️" })).rejects.toThrow("Invalid");
  await expect(second.mutation(api.chat.removePhoto, { bucketId, seq: 1 })).rejects.toThrow("Access denied");
  await first.mutation(api.chat.removePhoto, { bucketId, seq: 1 });
  expect(await second.query(api.media.authorize, { mediaId: photo, operation: "read" })).toBeNull();
  expect(await first.mutation(api.chat.sendPhoto, args)).toBe(1);
  expect((await second.query(api.chat.moments, { bucketId }))[0].photo).toBeUndefined();
});
