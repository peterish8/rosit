# Rosit 2.4: cloud release handoff

## Read first

1. This handoff and `AGENTS.md` at the repository root. Follow the latter if any summary here is incomplete.
2. `DESIGN.md`, `docs/ARCHITECTURE.md`, `docs/lessons.md`, `docs/decisions.md`, `RELEASE_AUTOMATION.md`, and `docs/release/VERIFICATION.md`.
3. Inspect [PR #40](https://github.com/peterish8/rosit/pull/40), its actual latest head, CI and review comments. Read the current code and tests below; do not assume a passing check on an earlier SHA covers the current head.
4. The earlier handoffs and planning files in the Windows worktree are untracked and are not included in this branch. This document carries the actionable context a cloud checkout needs. If the local worktree is available, the earlier files are `docs/handoffs/HANDOFF-2026-12-28-recording-stories-stop.md` and `docs/handoffs/HANDOFF-2026-12-28-recovery-stories-continuation.md`.

## Project context and goal

Rosit is a private Android Kotlin/Compose memory scrapbook. Users' memories live on their phones, so avoiding data loss is the first priority. The repository is `peterish8/rosit`, branch `codex/rosit-stories-2-4`, with [draft PR #40](https://github.com/peterish8/rosit/pull/40) against `main`. The Windows worktree is `C:/dev/rosit-stories-2-4`; a cloud worker should use its own checkout of that branch. The separate dirty `C:/dev/rosit-last-light-release` worktree must not be modified.

The user wants the already implemented 2.4 recording recovery, collections/story reader and local suggestion controls polished, tested and published; other unfinished features can wait for a later version. This is not yet release-ready: the startup recovery ordering issue below is unresolved, and the latest work needs full tests and CI.

## Decisions and authority

| Date | Decision or instruction | Status |
| --- | --- | --- |
| 2026-12-28 | User: “polish it using fbx … complete those features neatly … pubish the version other features we can do in next version now” | Authorized: finish the scoped features, commit, push, update PR, merge after checks, and publish only after the repository release gates. |
| 2026-12-28 | Shelf: names and counts on the sky with small overlapping photos, no glass cards. Open collection: warm bucket-style background and photo tiles. Player: photo over letter, existing gestures and springs, no story/reading toggle. | Approved design; retain. |
| Earlier instruction | Prioritize interrupted additional-recording recovery; never publish an unsafe or unverified APK. Revyl is not required. | Still applies. |
| 2026-12-28 | “handoff work to a cloud agent like … detail-handoff” | Current instruction. This handoff and the starter prompt are intended for the cloud worker. |

No approval is needed for ordinary fixes, checks, PR updates or the previously requested publication. A signed candidate upgrade over the published app is required by `RELEASE_AUTOMATION.md`; do not infer that the user waived it. If the cloud environment cannot run an appropriate emulator or access an existing test device, finish independent work and report that concrete blocker rather than publishing without the gate.

## Work and evidence

- Commit `8e58594` includes Room 12→13 with nullable recording target and exported schema, recovery UI, backup remapping, story/player and suggestion changes, docs, and version `2.4.0` code `35`. The last published release checked was [2.3.2 (34)](https://github.com/peterish8/rosit/releases/tag/v2.3.2); recheck before release.
- Additional recording now stores its target before microphone start, and target/draft validation and attachment happen transactionally. Short valid interrupted WAV fragments are kept. Capture startup checks request, route and synchronous lock epoch. Focused host tests covered short audio, retry, remap, trash, navigation and lock transitions.
- `bfc3126` is a work-in-progress continuation: targeted drafts resumed through `Flow.rejoin()` get the same attach/separate choice as drafts opened normally; cancel and a missing target's “Leave it in Drafts” preserve the draft; asynchronous open/actions are guarded against navigation and lock changes. Six focused screen cases passed before handoff. It also resolves story slides to individual owning memories, adds a separate video slide, and makes suggestion exclusion/snapshot writes atomic, matching linear, cache quality bounded, and scans count all rows. Suggestion rules passed 15 tests. The final separate-video-slide adjustment made after the first story test was **not rerun**, and the complete continuation has **not** had a full suite.
- Previous full debug and release unit suites passed 188 each, one skipped, and lint passed on an earlier uncommitted source before the last safety additions. PR head `8e58594` passed [Android PR checks](https://github.com/peterish8/rosit/actions/runs/52357728862) (debug and release lint/assembly), but this does not cover `bfc3126` or later changes. A later local full run was stopped before completion for review fixes. An earlier recovery UI test failure was traced to advancing Compose time rather than waiting for actual microphone callbacks; the test was corrected and passed focused runs.
- The shelf/collection/player host screenshots were inspected; the collection navigation pill had obscured the lower row and was hidden on detail. Video playback remains in the existing memory viewer and is labeled accordingly. Device motion, physical microphone and video, TalkBack, gallery permission races, and exact signed upgrade remain unverified.
- A reviewer suggested a 20-photo cap blocked audio attachment. That specific claim is false for the new call: `MemoryRepository.addMedia` defaults `most` to `Int.MAX_VALUE`, and `CreateModel.attachRecording` does not pass a 20-photo cap. Do not repeat it without a reproduction.

## Critical unfinished recovery work

1. `app/src/main/java/com/peterish8/rosit/v2/App.kt:120` calls asynchronous `AppModel.open()` and immediately resumes the draft and calls `Flow.rejoin()`. `AppModel.open()` does not populate `library` until after startup `recoverVoices()`. A restored draft can be prompted before the library or its audio is available, falsely reporting a missing target or recording. Make startup wait for successful library/recovery readiness before restoring and prompting. Preserve cancellation on lock and keep a usable error/retry path on storage failure. Add a deterministic integration regression that covers delayed library/recovery readiness.
2. `CreateModel.kt` `recoverVoices()` skips WAV files modified in the last 60 seconds. Immediate process restart may see the draft before the recent raw WAV has been staged. Find a safe distinction between an active recorder and a dead process, or another safe bounded recovery mechanism; never repair, move, or delete a file still being recorded. Test immediate restart and partial WAVs. The work was not started before handoff.
3. The current `Flow.rejoin()` has a last-minute `!c.state.recording` guard, added to avoid showing a recovery prompt over an active capture. This exact final adjustment was not tested. Verify it with a real flow test.
4. Review `MemoryRepository.addMedia` failure/promotion cleanup and the PR review's delayed callback concerns; retain draft and staged audio on all failure paths. Do not delete recoverable owner data to make a test pass.

## Story and suggestion follow-up

- Check `StoryGroups.storySlides` and its new tests on the actual final source. The last change creates normal still slides with `hasVideo=false` plus a distinct video slide for a mixed photo/video memory; a video-only slide routes to the existing memory viewer. Verify navigation and words for nested collections, missing members, and a mixed journal day. The PR review also raises potential synthetic shelf key mismatch, decode failure stalling autoplay, and eager grid composition. Reproduce and fix material defects in the shipped scope; defer unrelated features.
- `SuggestedPage.kt` now stores exclusions and snapshot records in one preference edit and uses indexed matching. `SuggestionIndex.kt` bounds scanned rows and rejects invalid cached quality. Test partial permission, revocation or lock during scanning where feasible, and confirm clearing analysis preserves user choices. No physical gallery or permission-race walkthrough has been performed.
- PR #40 has a Cubic review with additional findings on `8e58594`. Read each against the final source rather than assuming it is true or false. Do not silently ignore a genuine data-loss or privacy issue. The user approved deferring unrelated features, not shipping known corruption or accidental microphone access.

## Artifacts and commands

| Artifact | Purpose |
| --- | --- |
| [PR #40](https://github.com/peterish8/rosit/pull/40) | Draft PR. Check head, review and CI after every push. |
| `app/schemas/com.peterish8.rosit.data.RositDatabase/13.json` | Exported Room schema; migrate and upgrade without deleting old data. |
| `docs/handoffs/STARTER-PROMPT-rosit-240-cloud.md` | Copyable cloud kickoff. |
| `build/shots/` | Local host screenshots; generated, not committed. Inspect matching fresh screenshots. |
| `RELEASE_AUTOMATION.md` | Exact signed artifact, upgrade and publish sequence. |

Use JDK 21 and Android SDK 36. On Windows set `JAVA_HOME` to the installed JDK 21 and `ANDROID_HOME` to the Android SDK. From the root, run focused tests and then:

```powershell
./gradlew.bat testDebugUnitTest testReleaseUnitTest lintRelease --max-workers=1 --console=plain
```

On Linux use `./gradlew` with the same tasks and worker limit. Tests can take many minutes; wait for the state and retain actual logs. When changing Diary, Text or Facts, execute the rewrite-after-edit requirement in `docs/plans/journal-acceptance.md`. Inspect test screenshots if screens change. Do not claim full-suite success based on a previous revision.

The local Windows emulator `Rosit232_Upgrade` was booted with `-no-snapshot-save` and currently has published 2.3.2/code 34, a synthetic saved memory, draft, empty bucket and Rosit lock. Its temporary synthetic lock value is stored only on that machine, not in Git or the prompt. The cloud worker cannot assume access to that running emulator or its files. The emulator may lose the fixture on shutdown; inspect its state without clearing or uninstalling anything. A separate isolated emulator/device with synthetic data can be used if available. Never write a PIN or personal data into the PR, logs or handoff.

## Release sequence

1. Complete and verify the critical recovery issues and user-facing corrections. Update docs and release notes truthfully; use `git diff --check`, commit intended files, and push the existing feature branch. Do not commit temporary screenshots, `.revyl`, unrelated files, or private data. No force-push, AI attribution or co-author lines.
2. Run focused and full debug/release unit tests and `lintRelease` on final source. Follow [PR #40](https://github.com/peterish8/rosit/pull/40) CI on the exact current SHA, resolve actual failures and review findings, then mark ready and merge through the PR as authorized. Backend is unchanged from its last passing [main check](https://github.com/peterish8/rosit/actions/runs/52148010510); verify current diff and required jobs.
3. Verify main's checks and latest release again. Run `.github/workflows/release.yml` on `main` with `publish=false` as in `RELEASE_AUTOMATION.md`. Check all three signed APKs, checksums, version and signer against the guide. Never run `publish=true`.
4. Install the **exact** signed candidate as an in-place update over published 2.3.2 on an isolated emulator with a saved memory, draft, bucket and lock; confirm each survives. Do not uninstall or clear app data. If no suitable device is available, stop publication and report the missing gate.
5. Publish the **same** tested APKs and checksums only after gates pass, then download and compare the published artifact, exercise updater where feasible, and update `docs/release/VERIFICATION.md` with exact evidence and limitations. Report PR, CI and release links.

## Open questions and defaults

- Integrated inline video and other unimplemented roadmap features: defer to the next release; use the explicit existing memory viewer for videos in 2.4.
- If a scoped test exposes a data-loss or privacy problem, fix it before shipping. Ask the user only for a genuinely blocking product decision; never silently waive the signed upgrade or other explicit project rule.
- A cloud environment may lack the local synthetic test fixture, signing permissions, GitHub access or an emulator. Check what is actually available; do not claim a task, artifact or device test ran when it did not.

## Continuation instruction

Start from the current remote branch and draft PR, read the files listed above, and inspect `git status`, the latest SHA and CI. Fix the startup recovery race first, then verify the scoped story and suggestion fixes and perform the release sequence. Keep progress updates short and report pass, fail and unverified separately.
