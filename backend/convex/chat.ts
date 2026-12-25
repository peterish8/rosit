import { ConvexError, v } from "convex/values";
import { mutation, query, type MutationCtx, type QueryCtx } from "./_generated/server";
import type { Doc, Id } from "./_generated/dataModel";
import { requirePass } from "./door";

const bucketId = v.id("buckets");
const cardId = v.id("chatCards");
const media = v.id("mediaUploads");
const valid = /^[A-Za-z0-9_-]{16,128}$/;

async function member(ctx: QueryCtx, bucket: Id<"buckets">) {
  const user = await ctx.auth.getUserIdentity();
  if (!user) throw new ConvexError("Sign in required");
  const author = user.tokenIdentifier;
  await requirePass(ctx, author);
  const access = await ctx.db.query("members").withIndex("by_bucket_subject",
    q => q.eq("bucketId", bucket).eq("subject", author)).unique();
  if (!access) throw new ConvexError("Access denied");
  return author;
}

function thread(ctx: QueryCtx, bucket: Id<"buckets">, before: number) {
  return ctx.db.query("chatMessages").withIndex("by_thread",
    q => q.eq("bucketId", bucket).lt("seq", before)).order("desc");
}

// Reading the last indexed row in the transaction serializes simultaneous sends.
async function append(ctx: MutationCtx, bucket: Id<"buckets">, author: string,
  operationId: string, content: { text: string } | { cardId: Id<"chatCards"> } |
    { text: string; moment: true; photo: Id<"mediaUploads"> }) {
  if (!valid.test(operationId)) throw new ConvexError("Invalid operation");
  const prior = await ctx.db.query("chatMessages").withIndex("by_operation",
    q => q.eq("author", author).eq("operationId", operationId)).unique();
  if (prior) {
    // A removed photo keeps its row, so a late retry can not bring it back.
    const gone = prior.moment && !prior.photo;
    const same = "text" in content
      ? prior.text === content.text && prior.photo === ("photo" in content ? content.photo : undefined)
      : prior.cardId === content.cardId;
    if (prior.bucketId !== bucket || !gone && !same)
      throw new ConvexError("Operation ID conflict");
    return prior.seq;
  }
  const last = await thread(ctx, bucket, Number.MAX_SAFE_INTEGER).first();
  const seq = (last?.seq ?? 0) + 1;
  await ctx.db.insert("chatMessages", { bucketId: bucket, author, operationId, seq, ...content });
  return seq;
}

export const send = mutation({
  args: { bucketId, operationId: v.string(), text: v.string() },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const text = a.text.trim();
    if (!text || text.length > 500) throw new ConvexError("Invalid message");
    return append(ctx, a.bucketId, author, a.operationId, { text });
  },
});

export const messages = query({
  args: { bucketId, before: v.optional(v.number()), after: v.optional(v.number()) },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const rows = await ctx.db.query("chatMessages").withIndex("by_thread", q =>
      q.eq("bucketId", a.bucketId).gt("seq", a.after ?? 0).lt("seq", a.before ?? Number.MAX_SAFE_INTEGER)
    ).order("desc").take(a.before === undefined ? 5 : 30);
    return rows.map(m => row(m, author));
  },
});

const row = (m: Doc<"chatMessages">, me: string) => ({ seq: m.seq, mine: m.author === me, text: m.text, card: m.cardId,
  op: m.author === me ? m.operationId : undefined, moment: m.moment, photo: m.photo,
  reactions: m.reactions?.map(r => ({ emoji: r.emoji, mine: r.by === me })) });

/** A photo taken for this bucket, with a few words under it. Its bytes are already in private storage. */
export const sendPhoto = mutation({
  args: { bucketId, operationId: v.string(), photo: media, caption: v.string() },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const text = a.caption.trim();
    if (text.length > 120) throw new ConvexError("Invalid message");
    const upload = await ctx.db.get(a.photo);
    const sent = await ctx.db.query("chatMessages").withIndex("by_operation",
      q => q.eq("author", author).eq("operationId", a.operationId)).unique();
    if (!sent) {
      if (!upload?.chat || upload.author !== author || upload.bucketId !== a.bucketId || upload.retiredAt !== undefined ||
          !upload.completed || upload.attached || !upload.mimeType.startsWith("image/")) throw new ConvexError("Invalid attachment");
      await ctx.db.patch(a.photo, { attached: true });
    }
    return append(ctx, a.bucketId, author, a.operationId, { text, moment: true, photo: a.photo });
  },
});

export const moments = query({
  args: { bucketId, before: v.optional(v.number()) },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const rows = await ctx.db.query("chatMessages").withIndex("by_moment", q =>
      q.eq("bucketId", a.bucketId).eq("moment", true).lt("seq", a.before ?? Number.MAX_SAFE_INTEGER)).order("desc").take(30);
    return rows.map(m => row(m, author));
  },
});

const at = (ctx: QueryCtx, bucket: Id<"buckets">, seq: number) =>
  ctx.db.query("chatMessages").withIndex("by_thread", q => q.eq("bucketId", bucket).eq("seq", seq)).unique();

/** One reaction each. The same one again takes it back. */
export const react = mutation({
  args: { bucketId, seq: v.number(), emoji: v.string() },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    if (!["❤️", "😂", "😮", "🥺", "🔥"].includes(a.emoji)) throw new ConvexError("Invalid reaction");
    const message = await at(ctx, a.bucketId, a.seq);
    if (!message?.photo) throw new ConvexError("Invalid reaction");
    const mine = message.reactions?.find(r => r.by === author)?.emoji;
    const others = (message.reactions ?? []).filter(r => r.by !== author);
    await ctx.db.patch(message._id, { reactions: mine === a.emoji ? others : [...others, { by: author, emoji: a.emoji }] });
  },
});

export const removePhoto = mutation({
  args: { bucketId, seq: v.number() },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const message = await at(ctx, a.bucketId, a.seq);
    if (!message?.photo) return;
    if (message.author !== author) throw new ConvexError("Access denied");
    await retire(ctx, message.photo);
    await ctx.db.patch(message._id, { photo: undefined, text: "", reactions: undefined });
  },
});

export const preview = query({
  args: { bucketId, cardId },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const card = await ctx.db.get(a.cardId);
    if (!card || card.bucketId !== a.bucketId) throw new ConvexError("Access denied");
    if (card.removed) return { removed: true };
    const { title, day, cover, photos, voices, revision } = card;
    return { title, day, cover, photos, voices, revision, mine: author === card.author,
      link: author === card.author ? card.link : undefined };
  },
});

async function details(ctx: QueryCtx, id: Id<"chatCards">) {
  return ctx.db.query("chatDetails").withIndex("by_card", q => q.eq("cardId", id)).unique();
}

export const read = query({
  args: { bucketId, cardId },
  handler: async (ctx, a) => {
    await member(ctx, a.bucketId);
    const card = await ctx.db.get(a.cardId);
    if (!card || card.removed || card.bucketId !== a.bucketId) throw new ConvexError("Access denied");
    const detail = await details(ctx, a.cardId);
    if (!detail) throw new ConvexError("Access denied");
    return { ...detail, revision: card.revision };
  },
});

// Changing the label or re-posting the same card never reads the long diary text.
export const label = mutation({
  args: { bucketId, operationId: v.string(), link: v.string(), expected: v.number(),
    title: v.string(), day: v.number(), post: v.boolean() },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    if (!valid.test(a.operationId) || !Number.isSafeInteger(a.day) || a.title.length > 1024)
      throw new ConvexError("Invalid memory");
    const card = await ctx.db.query("chatCards").withIndex("by_link",
      q => q.eq("bucketId", a.bucketId).eq("author", author).eq("link", a.link)).unique();
    if (!card) throw new ConvexError("Access denied");
    if (card.removed) throw new ConvexError("Memory no longer shared");
    if (card.operationId === a.operationId) return card.revision;
    if (card.revision !== a.expected) throw new ConvexError("Operation ID conflict");
    const revision = card.revision + 1;
    await ctx.db.patch(card._id, { title: a.title, day: a.day, revision, operationId: a.operationId });
    if (a.post) await append(ctx, a.bucketId, author, a.operationId, { cardId: card._id });
    return revision;
  },
});

export const publish = mutation({
  args: { bucketId, operationId: v.string(), link: v.string(), expected: v.number(), post: v.boolean(),
    title: v.string(), day: v.number(), cover: v.optional(media), files: v.array(media),
    photos: v.number(), body: v.string(), story: v.string(), transcript: v.string() },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const { bucketId, operationId, link, title, day, cover, files, photos, body, story, transcript } = a;
    if (!valid.test(operationId) || !valid.test(link) || !Number.isSafeInteger(day) ||
        title.length > 1024 || body.length + story.length + transcript.length > 180000 ||
        files.length > 32 || !Number.isInteger(photos) || photos < 0 || photos > files.length ||
        (!!cover !== (photos > 0))) throw new ConvexError("Invalid memory");
    const old = await ctx.db.query("chatCards").withIndex("by_link",
      q => q.eq("bucketId", bucketId).eq("author", author).eq("link", link)).unique();
    if (old?.removed) throw new ConvexError("Memory no longer shared");
    if (old?.operationId === operationId) return old.revision;
    if ((old?.revision ?? 0) !== a.expected || (!old && !a.post)) throw new ConvexError("Operation ID conflict");
    const revision = a.expected + 1;
    const card = { bucketId, author, link, revision, operationId, title, day, cover, photos,
      voices: files.length - photos, removed: false };
    const id = old?._id ?? await ctx.db.insert("chatCards", card);
    const previous = old && await details(ctx, id);
    const prior = new Set([...(previous?.files ?? []), ...(old?.cover ? [old.cover] : [])]);
    const next = cover ? [...files, cover] : files;
    if (new Set(next).size !== next.length) throw new ConvexError("Invalid attachments");
    for (const [i, key] of next.entries()) {
      if (prior.has(key) && (key === old?.cover ? key === cover :
          (previous!.files.indexOf(key) < old!.photos) === (i < photos) && key !== cover)) continue;
      const upload = await ctx.db.get(key);
      if (!upload?.chat || upload.author !== author || upload.bucketId !== bucketId ||
          upload.retiredAt !== undefined || !upload.completed || upload.attached ||
          upload.mimeType.startsWith("image/") !== (i < photos || key === cover) ||
          (key === cover && upload.size > 256000)) throw new ConvexError("Invalid attachment");
      await ctx.db.patch(key, { attached: true, cardId: id });
    }
    for (const key of prior) if (!next.includes(key)) await retire(ctx, key);
    const data = { cardId: id, body, story, transcript, files };
    if (!previous) await ctx.db.insert("chatDetails", data);
    else if (previous.body !== body || previous.story !== story || previous.transcript !== transcript ||
      JSON.stringify(previous.files) !== JSON.stringify(files)) await ctx.db.replace(previous._id, data);
    if (old) await ctx.db.replace(id, card);
    if (a.post) await append(ctx, bucketId, author, operationId, { cardId: id });
    return revision;
  },
});

async function retire(ctx: MutationCtx, key: Id<"mediaUploads">) {
  const now = Date.now();
  await ctx.db.patch(key, { attached: false, retiredAt: now, nextSweepAt: now + 86400000 });
}

export const unshare = mutation({
  args: { bucketId, link: v.string() },
  handler: async (ctx, a) => {
    const author = await member(ctx, a.bucketId);
    const card = await ctx.db.query("chatCards").withIndex("by_link",
      q => q.eq("bucketId", a.bucketId).eq("author", author).eq("link", a.link)).unique();
    if (!card || card.removed) return;
    const data = await details(ctx, card._id);
    if (data) {
      for (const key of data.files) await retire(ctx, key);
      await ctx.db.delete(data._id);
    }
    if (card.cover) await retire(ctx, card.cover);
    await ctx.db.patch(card._id, { removed: true, title: "", day: 0, cover: undefined, voices: 0, photos: 0 });
  },
});
