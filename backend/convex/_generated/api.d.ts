/* eslint-disable */
/**
 * Generated `api` utility.
 *
 * THIS CODE IS AUTOMATICALLY GENERATED.
 *
 * To regenerate, run `npx convex dev`.
 * @module
 */

import type * as buckets from "../buckets.js";
import type * as chat from "../chat.js";
import type * as cleanup from "../cleanup.js";
import type * as contributions from "../contributions.js";
import type * as devCleanupProbe from "../devCleanupProbe.js";
import type * as door from "../door.js";
import type * as invitations from "../invitations.js";
import type * as letters from "../letters.js";
import type * as media from "../media.js";

import type {
  ApiFromModules,
  FilterApi,
  FunctionReference,
} from "convex/server";

declare const fullApi: ApiFromModules<{
  buckets: typeof buckets;
  chat: typeof chat;
  cleanup: typeof cleanup;
  contributions: typeof contributions;
  devCleanupProbe: typeof devCleanupProbe;
  door: typeof door;
  invitations: typeof invitations;
  letters: typeof letters;
  media: typeof media;
}>;

/**
 * A utility for referencing Convex functions in your app's public API.
 *
 * Usage:
 * ```js
 * const myFunctionReference = api.myModule.myFunction;
 * ```
 */
export declare const api: FilterApi<
  typeof fullApi,
  FunctionReference<any, "public">
>;

/**
 * A utility for referencing Convex functions in your app's internal API.
 *
 * Usage:
 * ```js
 * const myFunctionReference = internal.myModule.myFunction;
 * ```
 */
export declare const internal: FilterApi<
  typeof fullApi,
  FunctionReference<any, "internal">
>;

export declare const components: {};
