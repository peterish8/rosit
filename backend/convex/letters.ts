import { ConvexError, v } from "convex/values";
import { query } from "./_generated/server";

export const authorize = query({
  args: {},
  returns: v.null(),
  handler: async (ctx) => {
    if (!await ctx.auth.getUserIdentity()) throw new ConvexError("Sign in required");
    return null;
  },
});
