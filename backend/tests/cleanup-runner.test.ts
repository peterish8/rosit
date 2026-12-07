import { expect, test, vi } from "vitest";
import { runCleanup } from "../worker/cleanup-runner";

const candidate = (id: string) => ({ mediaId: id, sha256: "a".repeat(64), sweepAt: 123 });

test("records only complete purges, isolates failures, and bounds work", async () => {
  const items = Array.from({ length: 12 }, (_, i) => candidate(`abcdefghijklmnop${i.toString().padStart(2, "0")}`));
  const record = vi.fn(async (_item: { mediaId: string; sha256: string; sweepAt: number }, _complete: boolean) => true);
  const purge = vi.fn(async (key: string) => {
    if (key.includes("abcdefghijklmnop00")) return { deleted: 2, complete: false };
    if (key.includes("abcdefghijklmnop01")) throw new Error("storage unavailable");
    return { deleted: 1, complete: true };
  });
  expect(await runCleanup({ retire: async () => 3, due: async () => items, purge, record })).toEqual({ retired: 3, swept: 8, incomplete: 1, failed: 1 });
  expect(purge).toHaveBeenCalledTimes(10);
  expect(record).toHaveBeenCalledTimes(10);
  expect(record).toHaveBeenCalledWith(items[0], false);
  expect(record).toHaveBeenCalledWith(items[1], false);
  expect(record).toHaveBeenCalledWith(items[2], true);
});

test("malformed candidates cannot reach object deletion", async () => {
  const purge = vi.fn(async () => ({ deleted: 0, complete: true }));
  const record = vi.fn(async () => true);
  const result = await runCleanup({ retire: async () => 0, due: async () => [{ ...candidate("../wrong"), sha256: "bad" }], purge, record });
  expect(result.failed).toBe(1);
  expect(purge).not.toHaveBeenCalled();
  expect(record).not.toHaveBeenCalled();
});

test("reports a safe stage when the retirement or due-queue service fails", async () => {
  const reasons: string[] = [];
  const retirement = await runCleanup({
    retire: async () => { throw new Error("secret Convex detail"); },
    due: async () => [], purge: async () => ({ deleted: 0, complete: true }), record: async () => true,
    reportFailure: reason => reasons.push(reason),
  });
  expect(retirement).toEqual({ retired: 0, swept: 0, incomplete: 0, failed: 1 });
  expect(reasons).toEqual(["retirement_unavailable"]);

  const queue = await runCleanup({
    retire: async () => 2,
    due: async () => { throw new Error("account or storage details"); },
    purge: async () => ({ deleted: 0, complete: true }), record: async () => true,
    reportFailure: reason => reasons.push(reason),
  });
  expect(queue).toEqual({ retired: 2, swept: 0, incomplete: 0, failed: 1 });
  expect(reasons).toEqual(["retirement_unavailable", "queue_unavailable"]);
});
