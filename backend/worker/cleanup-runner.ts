type Candidate = { mediaId: string; sha256: string; sweepAt: number };
type Operations = {
  retire(): Promise<number>;
  due(): Promise<Candidate[]>;
  purge(key: string): Promise<{ deleted: number; complete: boolean }>;
  record(candidate: Candidate): Promise<boolean>;
  reportFailure?(reason: string): void;
};

/** Bounded per-trigger work. A failed or incomplete purge stays due for retry. */
export async function runCleanup(ops: Operations): Promise<{ retired: number; swept: number; incomplete: number; failed: number }> {
  const retired = await ops.retire();
  const due = await ops.due();
  let swept = 0, incomplete = 0, failed = 0;
  for (const candidate of due.slice(0, 10)) {
    try {
      if (!/^[A-Za-z0-9]{16,128}$/.test(candidate.mediaId) || !/^[a-f0-9]{64}$/.test(candidate.sha256) || !Number.isSafeInteger(candidate.sweepAt)) throw new Error("Invalid cleanup candidate");
      const result = await ops.purge(`media/${candidate.mediaId}/${candidate.sha256}`);
      if (!result.complete) { incomplete++; continue; }
      if (await ops.record(candidate)) swept++;
    } catch (error) {
      failed++;
      const allowed = new Set(["Invalid cleanup candidate", "Invalid cleanup target", "Invalid cleanup configuration", "Storage authorization failed", "Unexpected storage authorization", "Invalid storage API origin", "Storage cleanup request failed", "Invalid version listing", "Invalid version cursor", "Invalid file version"]);
      ops.reportFailure?.(error instanceof Error && allowed.has(error.message) ? error.message : "Unexpected cleanup error");
    }
  }
  return { retired, swept, incomplete, failed };
}
