type Candidate = { mediaId: string; sha256: string; sweepAt: number };
type Operations = {
  retire(): Promise<number>;
  due(): Promise<Candidate[]>;
  purge(key: string): Promise<{ deleted: number; complete: boolean }>;
  record(candidate: Candidate, complete: boolean): Promise<boolean>;
  reportFailure?(reason: string): void;
};

const candidateFailureReasons = new Map([
  ["Invalid cleanup target", "invalid_target"],
  ["Invalid cleanup configuration", "storage_configuration"],
  ["Storage authorization failed", "storage_authorization"],
  ["Unexpected storage authorization", "storage_authorization_response"],
  ["Invalid storage API origin", "storage_origin"],
  ["Storage cleanup request failed", "storage_request"],
  ["Invalid storage cleanup response", "storage_response"],
  ["Invalid version listing", "version_listing"],
  ["Invalid version cursor", "version_cursor"],
  ["Invalid file version", "version_record"],
  ["Too many versions to clean safely", "version_limit"],
]);

function failureReason(error: unknown): string {
  return candidateFailureReasons.get(error instanceof Error ? error.message : "") ?? "unexpected_candidate_failure";
}

/** Bounded per-trigger work. Failed and incomplete purges rejoin the queue after a delay. */
export async function runCleanup(ops: Operations): Promise<{ retired: number; swept: number; incomplete: number; failed: number }> {
  const report = (reason: string) => ops.reportFailure?.(reason);
  let retired: number;
  try {
    retired = await ops.retire();
    if (!Number.isSafeInteger(retired) || retired < 0) throw new Error("Invalid retirement result");
  } catch {
    report("retirement_unavailable");
    return { retired: 0, swept: 0, incomplete: 0, failed: 1 };
  }
  let due: Candidate[];
  try {
    due = await ops.due();
    if (!Array.isArray(due)) throw new Error("Invalid cleanup queue");
  } catch {
    report("queue_unavailable");
    return { retired, swept: 0, incomplete: 0, failed: 1 };
  }
  let swept = 0, incomplete = 0, failed = 0;
  for (const candidate of due.slice(0, 10)) {
    if (!/^[A-Za-z0-9]{16,128}$/.test(candidate.mediaId) || !/^[a-f0-9]{64}$/.test(candidate.sha256) || !Number.isSafeInteger(candidate.sweepAt)) {
      failed++;
      report("invalid_candidate");
      continue;
    }
    let complete = false;
    try {
      const result = await ops.purge(`media/${candidate.mediaId}/${candidate.sha256}`);
      complete = result.complete;
      if (!complete) incomplete++;
    } catch (error) {
      failed++;
      report(failureReason(error));
    }
    try {
      if (await ops.record(candidate, complete) && complete) swept++;
    } catch {
      failed++;
      report("record_unavailable");
    }
  }
  return { retired, swept, incomplete, failed };
}
