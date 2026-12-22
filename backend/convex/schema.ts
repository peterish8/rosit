import { defineSchema, defineTable } from "convex/server";
import { v } from "convex/values";

export default defineSchema({
  buckets: defineTable({ name: v.string(), owner: v.string(), createdAt: v.number(), operationId: v.optional(v.string()) })
    .index("by_owner", ["owner"]).index("by_owner_operation", ["owner", "operationId"]),
  members: defineTable({ bucketId: v.id("buckets"), subject: v.string(), displayName: v.optional(v.string()), role: v.union(v.literal("owner"), v.literal("member")) })
    .index("by_bucket_subject", ["bucketId", "subject"]).index("by_subject", ["subject"]),
  passes: defineTable({ subject: v.string(), opened: v.optional(v.string()), wrong: v.number(), waitUntil: v.number() })
    .index("by_subject", ["subject"]),
  invitations: defineTable({ bucketId: v.id("buckets"), tokenHash: v.string(), expiresAt: v.number(), createdBy: v.string(), usedBy: v.optional(v.string()) })
    .index("by_token_hash", ["tokenHash"]),
  contributions: defineTable({ bucketId: v.id("buckets"), author: v.string(), kind: v.union(v.literal("note"), v.literal("photo"), v.literal("voice")), text: v.optional(v.string()), mediaKey: v.optional(v.string()), operationId: v.string(), createdAt: v.number() })
    .index("by_bucket", ["bucketId"]).index("by_author_operation", ["author", "operationId"]).index("by_media", ["mediaKey"]),
  mediaUploads: defineTable({ bucketId: v.id("buckets"), author: v.string(), mimeType: v.string(), size: v.number(), sha256: v.string(), completed: v.optional(v.boolean()), completedAt: v.optional(v.number()), attached: v.optional(v.boolean()), operationId: v.string(), createdAt: v.number(), retiredAt: v.optional(v.number()), nextSweepAt: v.optional(v.number()), sweepCount: v.optional(v.number()) })
    .index("by_author_operation", ["author", "operationId"]).index("by_bucket", ["bucketId"])
    .index("by_retirement_candidate", ["completed", "retiredAt", "attached", "completedAt", "createdAt"]).index("by_next_sweep", ["nextSweepAt"]),
  uploadLimits: defineTable({ bucketId: v.id("buckets"), day: v.number(), count: v.number(), bytes: v.number() })
    .index("by_bucket_day", ["bucketId", "day"]),
});
