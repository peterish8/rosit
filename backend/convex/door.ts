import { ConvexError, v } from "convex/values";
import { mutation, type MutationCtx, type QueryCtx } from "./_generated/server";

/**
 * One secret password stands in front of everything shared. Only its salted hash exists, in the
 * SHARED_PASSWORD deployment variable as "rounds:salt:hash" (PBKDF2) (see scripts/shared-password.mjs), never in the
 * app, the database or the repository. While the variable is missing the app stays shut, and the
 * functions keep their membership rules, so the backend can be deployed before the password is set.
 */
const FREE_TRIES = 5;
const FIRST_WAIT_MS = 30_000;
const LONGEST_WAIT_MS = 60 * 60_000;

const secret = () => process.env.SHARED_PASSWORD?.trim() || null;

async function digest(text: string) {
  const bytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2, "0")).join("");
}
/** Slow on purpose, so a leaked hash can not be guessed quickly. Keep in step with scripts/shared-password.mjs. */
async function slow(password: string, salt: string, rounds: number) {
  const text = new TextEncoder();
  const key = await crypto.subtle.importKey("raw", text.encode(password), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-256", salt: text.encode(salt), iterations: rounds }, key, 256);
  return Array.from(new Uint8Array(bits), b => b.toString(16).padStart(2, "0")).join("");
}
function same(a: string, b: string) {
  let difference = a.length ^ b.length;
  for (let i = 0; i < a.length; i++) difference |= a.charCodeAt(i) ^ b.charCodeAt(i % Math.max(1, b.length));
  return difference === 0;
}

/** Whether this account has given the password that is set now. A new password shuts everyone out again. */
export async function hasPass(ctx: QueryCtx | MutationCtx, subject: string) {
  const now = secret();
  if (!now) return true;
  const pass = await ctx.db.query("passes").withIndex("by_subject", q => q.eq("subject", subject)).unique();
  return pass?.opened !== undefined && pass.opened === await digest(now);
}
export async function requirePass(ctx: QueryCtx | MutationCtx, subject: string) {
  if (!await hasPass(ctx, subject)) throw new ConvexError("Password required");
}

export const open = mutation({
  args: { password: v.string() },
  returns: v.object({ state: v.union(v.literal("open"), v.literal("wrong"), v.literal("wait"), v.literal("unset")), seconds: v.number() }),
  handler: async (ctx, { password }) => {
    const identity = await ctx.auth.getUserIdentity();
    if (!identity) throw new ConvexError("Sign in required");
    const now = secret();
    if (!now) return { state: "unset" as const, seconds: 0 };
    const subject = identity.tokenIdentifier;
    const pass = await ctx.db.query("passes").withIndex("by_subject", q => q.eq("subject", subject)).unique();
    const left = (pass?.waitUntil ?? 0) - Date.now();
    if (left > 0) return { state: "wait" as const, seconds: Math.ceil(left / 1000) };

    const [rounds, salt, hash] = now.split(":");
    if (!/^[1-9]\d{0,6}$/.test(rounds) || !salt || !/^[a-f0-9]{64}$/.test(hash ?? "")) throw new ConvexError("Shared password is not configured correctly");
    const right = password.length <= 200 && same(await slow(password, salt, Number(rounds)), hash);
    // Answers instead of throwing: a thrown error would roll back the count of wrong tries.
    if (right) {
      const next = { subject, opened: await digest(now), wrong: 0, waitUntil: 0 };
      if (pass) await ctx.db.patch(pass._id, next); else await ctx.db.insert("passes", next);
      return { state: "open" as const, seconds: 0 };
    }
    const wrong = (pass?.wrong ?? 0) + 1;
    const wait = wrong < FREE_TRIES ? 0 : Math.min(LONGEST_WAIT_MS, FIRST_WAIT_MS * 2 ** Math.min(wrong - FREE_TRIES, 10));
    const next = { subject, wrong, waitUntil: wait ? Date.now() + wait : 0 };
    if (pass) await ctx.db.patch(pass._id, next); else await ctx.db.insert("passes", next);
    return wait ? { state: "wait" as const, seconds: Math.ceil(wait / 1000) } : { state: "wrong" as const, seconds: 0 };
  },
});
