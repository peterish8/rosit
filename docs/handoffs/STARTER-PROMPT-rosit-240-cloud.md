Copy everything below the line.

---

Continue Rosit 2.4.0 in repository `peterish8/rosit`, branch `codex/rosit-stories-2-4`, using draft PR https://github.com/peterish8/rosit/pull/40. Read `docs/handoffs/HANDOFF-2026-12-28-rosit-240-cloud.md`, then `AGENTS.md`, `DESIGN.md`, `docs/ARCHITECTURE.md`, `docs/lessons.md`, `docs/decisions.md`, `RELEASE_AUTOMATION.md` and `docs/release/VERIFICATION.md`. Do not rely on earlier chat or assume access to a Windows worktree.

The owner authorized polishing the implemented recovery, story and local suggestion features, finishing and publishing 2.4.0, and deferring other features to a later release. Never uninstall the app or clear data. Preserve all existing changes and follow the privacy, branch, migration and release rules in `AGENTS.md`.

1. Inspect the latest branch/PR and verify its actual checks. First fix the unresolved startup recovery ordering and recent-WAV race described in the handoff; test attachment, missing target, cancellation and active recording safety. Preserve all data.
2. Verify the new story and suggestion changes, including the final separate video slide, and address real PR review findings in scope. Run focused tests and inspect screen images. Never describe a still poster as playing video.
3. Run full debug and release unit suites and `lintRelease` on final source, update docs, commit and push intended work, wait for PR CI and address real failures. Recheck the latest release/version. Mark the PR ready and merge after gates pass.
4. Follow `RELEASE_AUTOMATION.md`: build with `publish=false` on main, check all artifacts, test that exact production-signed candidate as an upgrade from the published release with synthetic memory, draft, bucket and lock, and publish those same files only if all gates pass. If a real upgrade test cannot be run, stop publication and report the blocker; do not waive it.

Ask once only for a genuinely blocking decision; otherwise use the handoff defaults. Give concise progress updates and finish with changes, test results, remaining limitations and PR/release links.
