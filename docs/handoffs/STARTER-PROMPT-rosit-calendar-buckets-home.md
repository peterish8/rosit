Copy everything below the line.

---

You are continuing Rosit, a private Android memory app. Work in C:/dev/rosit-last-light-release on branch codex/rosit-calendar-buckets-home-collage (or a new codex/ branch from the current main if it has moved). Finish the approved calendar capture, bucket create/rename, and Home swipe collage/pinning work, then test, merge, and publish the exact signed next update. Do not rely on earlier conversations.

Read these first, in order:
1. docs/handoffs/HANDOFF-2026-12-22-rosit-calendar-buckets-home.md
2. AGENTS.md
3. docs/ARCHITECTURE.md
4. docs/lessons.md
5. docs/decisions.md
6. DESIGN.md
7. RELEASE_AUTOMATION.md
8. docs/release/VERIFICATION.md
9. docs/handoffs/HANDOFF-2026-12-22-rosit-2.0.1.md for previous upgrade evidence

The owner said: “No questions from now on” and authorized autonomous coding, tests, push, merge, and release. Implement:
1. Every visible calendar day can be selected to start a regular Rosit memory. Save the chosen day as eventDate even when the first photo has a different EXIF date.
2. Create and rename local buckets from the bucket area. Keep existing memory memberships intact.
3. Swipe down on Home to smoothly move the current featured/recent panel and reveal a tidy, no-tilt, Pinterest-style memory layout. Every card opens the existing memory detail. Long-press a memory entry to pin/unpin it in the Home header, stored locally across restarts.
4. Test these paths and inspect screen evidence, including reduced motion and text scaling.

PR #5 is already merged at 874d3126efbbc81d9993eb308cad490b78b16b22. Its Deepgram-first per-recording transcription option and authenticated optional Worker vision suggestion are deployed. v2.0.1 (21) is the current latest stable. A draft v2.0.2 (22) candidate exists but contains only the older PR #5 changes; it must not be published. Remove or replace that draft only as needed to publish the final candidate.

Keep Google sign-in repair deferred until after this update. Do not ask for passwords or keys. Deepgram must still require explicit per-recording consent, as required by the project privacy rules.

Work order:
1. Check branch, source, PR/release state, and preserve .revyl/ untracked.
2. Implement the three approved feature areas with focused tests. Use existing Stage springs and local repository methods.
3. Run ./gradlew.bat testDebugUnitTest --max-workers=3 --console=plain and ./gradlew.bat testReleaseUnitTest lintRelease --max-workers=3 --console=plain. Review build/shots/.
4. Commit without AI attribution, push, open a PR, wait for checks, and merge when they pass.
5. Confirm v2.0.1 is still latest. Run release.yml on main with publish=false. Verify package, version, production endpoints, original production signer, non-debuggable status, and checksum.
6. Install the exact candidate over a published version with synthetic memory, photo, draft, bucket, and lock data. Never uninstall or clear data. Verify new feature behavior.
7. Publish that same tested artifact under the version in app/build.gradle.kts (2.0.2 (22) when this was written; check the published releases first), verify latest-release metadata and public checksum, and update docs/release/VERIFICATION.md with exact evidence and limitations.

No user questions are needed; apply the defaults in section 12 of the handoff. Give concise progress updates and report what passed, failed, and was not verified.
