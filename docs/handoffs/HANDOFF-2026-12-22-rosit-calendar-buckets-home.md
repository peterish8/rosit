# Handoff: Rosit calendar, buckets, and Home browsing · 2026-12-22

This handoff supersedes the unfinished 2.0.1 handoff for the current release work. PR #5 is merged and a signed 2.0.2 candidate exists, but its GitHub release is still a draft. The owner added calendar capture, bucket management, and Home browsing requests after that candidate was built. Do not publish the current draft or APK: they do not contain those requests.

> **Status, later on 2026-12-22:** everything below is built in PR #6, with more that the owner asked for afterwards, including joining and deleting buckets. `CHANGELOG.md` and `docs/decisions.md` are current. Where this file says something is not started, or that bucket deletion was not requested, it is history.

## 1. Read first

Read these files in order before changing code:

1. This handoff: docs/handoffs/HANDOFF-2026-12-22-rosit-calendar-buckets-home.md
2. AGENTS.md
3. docs/ARCHITECTURE.md
4. docs/lessons.md
5. docs/decisions.md
6. DESIGN.md
7. RELEASE_AUTOMATION.md
8. docs/release/VERIFICATION.md
9. docs/handoffs/HANDOFF-2026-12-22-rosit-2.0.1.md for earlier upgrade and device evidence
10. docs/handoffs/STARTER-PROMPT-rosit-2.0.1.md for historical context only. Its old PR #4 and 2.0.1 instructions are superseded.

Do not use archive/v1 as implementation guidance. The shipping app is app/.

## 2. Project context

- Repository: C:/dev/rosit-last-light-release
- Current local branch: codex/rosit-calendar-buckets-home-collage
- Branch base: origin/main at 874d3126efbbc81d9993eb308cad490b78b16b22, merge commit for PR #5.
- The feature branch is local and has no source edits or commits yet. It was created to hold the owner's requests that arrived after PR #5.
- There is one pre-existing untracked .revyl/ folder. Preserve it; never stage or commit it.
- Shipping code is Kotlin/Jetpack Compose in app/, with Room storage and an Android ViewModel architecture. JDK 21 and Android SDK 36 are used here. Production package is com.peterish8.rosit.
- Backend services are Convex and Cloudflare Workers in backend/. PR #5 deployed the updated rosit-letters Worker. Do not redeploy unless the new work changes backend code.

From the repo root in PowerShell, use:

~~~powershell
./gradlew.bat testDebugUnitTest --max-workers=3 --console=plain
./gradlew.bat testReleaseUnitTest lintRelease --max-workers=3 --console=plain
~~~

Only when backend files change, run from backend/:

~~~powershell
npm ci
npm run typecheck
npm test
~~~

## 3. Goal and current status

The owner approved shipping the Deepgram and photo-suggestion work from PR #5, then requested three more product changes for the same next update: selecting any calendar date and creating a memory saved on that date; creating and renaming local buckets; and a Home gesture that moves the current dropdown-like content smoothly and reveals a tidy, unrotated Pinterest-style memory layout whose cards open or expand. The owner also wants long-pressing a Home dropdown item to pin it in the Home header. PR #5 is merged and its Worker is deployed. The new Home, calendar, and bucket work is not implemented or tested. A signed v2.0.2 (22) candidate and release draft exist for the older PR #5 source only, so v2.0.1 (21) is still the latest published release.

## 4. Decisions and approvals

All quotes below are from 2026-12-22.

| Decision | Owner's words | Status |
| --- | --- | --- |
| Deepgram is the first cloud STT provider | “I meant to use Deepgram, so Deepgram will do fastly, right? I mean the STT” and “because it's powered by Deepgram, it actually can be default. Make it default.” | Approved and implemented in PR #5 as the first explicit per-recording cloud action. Do not upload recordings automatically: AGENTS.md and backend/worker/LETTERS.md require an action for each recording. |
| Keep local ML Kit and add optional cloud photo organization | “the cloud worker should have a vision model” that sees a photo and suggests a current bucket or a new one | Approved, implemented in PR #5, and deployed. A live authenticated model response has not been verified. |
| Add date-specific memory creation and local bucket management | “clicking in calender and then properly uploading a memory ... and also in buckets i want to able to change the name ... and create buckets new” | Approved, not implemented. |
| Add Home swipe browse, card opening, and header pinning | “if i swipe down in the home screen ... smoothly go down ... all our memories pintresty like distorted arrangements but not tilts ... click and expand anything ... long press ... show in the home page top header” | Approved, not implemented. Use the implementation defaults in section 12; do not wait for another clarification. |
| Delay Google sign-in repair | “The Google sign-in is after updating the app uses to the Google sign-in.” Earlier the owner said sign-in “you can do later.” | Approved deferral. Do not mix sign-in repair into this release. Explicitly report that authenticated Deepgram and cloud vision flows remain unverified. |
| Finish, merge, and release autonomously | “Autonomously, you code now. No questions from now on.” | Approved. Implement, test, commit, push, open and merge the feature PR after checks pass, then produce and publish the exact verified signed release artifact. Never request passwords or keys in chat. |

## 5. What was done this session

- Created local branch codex/rosit-calendar-buckets-home-collage from origin/main. No application code was edited, and no commit was made.
- Confirmed that .revyl/ is untracked and preserved.
- Re-read the old starter prompt and inspected the older handoff, project guidance, architecture, decisions, lessons, design, and release instructions.
- Confirmed PR #5 is merged and its Android, backend, GitGuardian, and Cubic checks succeeded.
- Confirmed the current v2.0.2 GitHub release is a draft targeted at commit 874d3126efbbc81d9993eb308cad490b78b16b22. It has the old candidate APK and checksum uploaded. It is not latest and must not be published after the new features are added.
- Confirmed the local candidate APK hash against its sidecar file. The candidate path and checksum are recorded in section 6.

## 6. Where everything lives

| Artifact | Purpose / current state |
| --- | --- |
| C:/dev/rosit-last-light-release | Main working checkout for this task. Current branch is codex/rosit-calendar-buckets-home-collage. |
| app/src/main/java/com/peterish8/rosit/v2/Looking.kt | Home and calendar/bucket browsing UI. Home begins near line 96; LookBack begins near line 147. |
| app/src/main/java/com/peterish8/rosit/v2/Stage.kt | Route state, Home photo poses, and spring placement. Home photo poses begin near line 221; Home sheet state near line 310; placement begins near line 339. |
| app/src/main/java/com/peterish8/rosit/v2/CreateModel.kt | Draft creation and media staging. begin() is near line 81. The first image's EXIF takenAt currently replaces the draft eventDate near line 140, so selected calendar dates need an explicit-preservation path. |
| app/src/main/java/com/peterish8/rosit/data/MemoryRepository.kt | Local createBucket() near line 89 and updateBucket() near line 96 already exist. |
| app/src/main/java/com/peterish8/rosit/data/MemoryDao.kt | updateBucket SQL is near line 75. No schema migration is required for a name edit. |
| app/src/main/java/com/peterish8/rosit/v2/Flow.kt | plus() begins normal capture near line 78; keep() returns to the selected calendar day near line 256. |
| app/src/main/java/com/peterish8/rosit/v2/Prefs.kt | Current V2Prefs does not contain Home pinned-memory IDs. Add persistent local pin state without sending IDs or titles to a service. |
| https://github.com/peterish8/rosit/pull/5 | Merged Deepgram and vision implementation. Merge commit 874d3126efbbc81d9993eb308cad490b78b16b22. |
| https://github.com/peterish8/rosit/actions/runs/51090176635 | Successful production signing workflow, publish=false, for the older PR #5 commit. |
| https://github.com/peterish8/rosit/releases/tag/untagged-29f3c3f5bf74e43e4aab | Unpublished v2.0.2 (22) draft with stale candidate assets. Latest release remains https://github.com/peterish8/rosit/releases/tag/v2.0.1. |
| %TEMP%/rosit-2.0.2-51090176635/rosit-production-v2.0.2/rosit.apk | Old signed candidate. SHA-256 f4fc1ce15645432a4e86d5df648c27953cc133d8981d81de5442f29eb55959dd. Do not publish it for the new scope. |
| https://rosit-letters.fitsync-ojt.workers.dev | Production Worker URL. PR #5 deployed version ab79020a-fc34-47ed-8328-670491c53ddd. Authless POST requests to /transcribe and /vision returned 401 as expected; authenticated inference was not tested. |
| Android emulator emulator-5588 | Earlier session installed the old signed 2.0.2 candidate over 2.0.1 using synthetic data. It is not evidence for the new features. Check live device state before reuse. |

## 7. How to work with the artifacts

1. Confirm the branch and preserve unrelated files:

   ~~~powershell
   git status --short --branch
   git log -1 --oneline
   ~~~

2. Implement the approved app work and tests. The selected date must survive normal photo import, including the existing EXIF timestamp behavior. Keep memories local.
3. Run both Gradle commands in section 2. Review the rendered screen-test images in build/shots/ and inspect the Home motion and card layout at narrow width and larger text. If tests need changes, use synthetic data.
4. Commit the feature work without AI attribution, push the codex branch, and open a PR. Do not stage .revyl/ or temporary screenshots. Wait for all required checks and merge once they pass.
5. Before release, inspect and remove the old unpublished draft v2.0.2 and its draft tag if present. The user authorized the release, and replacing this stale unpublished candidate is required. Check gh release delete --help before the cleanup. Never delete the published v2.0.1 release.
6. Confirm app/build.gradle.kts still assigns 2.0.2 and code 22; v2.0.1 (21) remains the latest release. If a published release has appeared, choose a higher version instead.
7. From main, run the release workflow with publish=false as specified in RELEASE_AUTOMATION.md. Download that run's artifact, verify its SHA-256, package, version, non-debuggable flag, production endpoints, and production signer fingerprint. Do not rebuild locally or use publish=true.
8. Install that exact signed APK over an installed published version on a suitable test device with synthetic memories, photos, bucket membership, a draft, and lock state. Verify the data and bucket rename/create behavior. Never uninstall Rosit or clear its data. Inspect the live release updater if a suitable preserved test installation is available.
9. Create a draft release for the final source commit with assets named rosit.apk and rosit.apk.sha256, title rosit 2.0.2 (22), and notes that separate implementation from verified behavior. Publish that exact artifact only after its checks and upgrade smoke pass. Verify the published latest response and downloaded checksum.
10. Update docs/release/VERIFICATION.md with exact source, workflow, artifact hash, upgrade evidence, and gaps. Update lessons.md for genuine new lessons. Google sign-in stays deferred.

The workflow from the previous candidate is 51090176635. Its build and signing steps passed, but its publish step was skipped. It is tied to the old source, not the final feature commit.

## 8. Verified facts

- PR #5 is MERGED at 874d3126efbbc81d9993eb308cad490b78b16b22. Its Android workflow run 51088372021, backend workflow run 51088372001, GitGuardian check, and Cubic review all reported success on GitHub.
- Release workflow run 51090176635 completed successfully on the merge commit. Candidate upload passed; release publication was skipped because publish=false.
- Current GitHub release list shows v2.0.1 (21) as Latest and v2.0.2 (22) as Draft. The v2.0.2 draft targets the pre-feature merge commit.
- The old candidate APK is 62,811,080 bytes. Its locally computed SHA-256 equals the sidecar value f4fc1ce15645432a4e86d5df648c27953cc133d8981d81de5442f29eb55959dd.
- In the source, Home currently shows a featured sentence and a short Lately list. Stage.poses() only places the current featured memory and a height-limited number of recent memories on Home. There is no Home-specific dropdown component or persistent Home pin model in the inspected files.
- The calendar has day selection in Looking.kt, but empty days are not currently selectable there. Flow.plus() starts a draft without passing a date. CreateModel.stage() can replace eventDate with first-photo EXIF time. Preserve an explicitly selected date.
- MemoryRepository.createBucket() and updateBucket() already support local bucket storage. The bucket browsing screen has no standalone create or rename UI yet. Use those existing methods rather than adding a database table.
- The current Home stage and other pieces use Stage/ Motion springs. DESIGN.md asks for pieces to travel and for motion to remain interruptible; use this existing system.
- The earlier session recorded local debug and release unit tests and lint passing for the PR #5 source, with 250 test executions per variant across 10 suites. These results predate the requested features and must not be treated as their verification.
- Earlier synthetic upgrade evidence recorded that the old signed 2.0.2 candidate retained a synthetic memory with three photos, bucket assignment, a draft, and its staged photo over 2.0.1. Repeat this for the final artifact.
- Live authenticated Google sign-in, Deepgram transcription, and cloud vision inference have not been verified. The owner explicitly deferred the Google sign-in repair.

## 9. Known problems and findings

- The current release draft and APK lack all calendar, bucket-management, and Home-browsing requests. They must not be published as the completed update.
- The first photo's EXIF date can override an explicitly chosen calendar date unless the draft records that the user chose a date.
- Empty calendar days do not respond to taps; date-specific create needs an accessible selection path for every displayed day.
- Home only renders recent memories in its current short list. A complete memory collage needs an appropriate scrollable stage layout and lifecycle-aware loading from the existing local library.
- Bucket create exists in the memory filing flow, and repository rename support exists, but the bucket screen has no standalone UI for either action.
- Google sign-in is still a known issue. Authenticated cloud features are not proven end to end and should be listed as limitations.
- .revyl/ is untracked user data. Never stage or remove it.
- The present session did not edit app code or run new app tests.

## 10. Remaining work, prioritised

1. Implement date-selected memory creation. Done means any calendar day can be selected, the regular photo/text capture flow opens, the selected date is stored in MemoryDraft.eventDate, EXIF cannot silently replace it, and Keep returns to the chosen day.
2. Add local bucket management. Done means people can create and rename a bucket from the bucket screen, name validation gives a useful response, existing memberships remain attached after rename, and no remote/shared bucket is altered.
3. Add the Home swipe-down/reveal interaction, clean no-tilt memory collage, card opening, and persistent long-press pinning into the header. Done means all local memories can be browsed in a responsive scroll area, cards use accessible actions, pins survive app restart/update, and reduced motion still gives a clear final state.
4. Add or update focused tests and review generated screen evidence.
5. Run app checks, push and merge the PR, then build, verify, upgrade-test, and publish the final signed 2.0.2 (22) artifact.
6. Record the exact evidence and limitations. Follow up on Google sign-in only after this app update.

## 11. Plan for the next agent

1. Confirm branch codex/rosit-calendar-buckets-home-collage is based on current origin/main, keep .revyl/ untouched, and inspect the draft release. Do not publish it.
2. Trace Flow.plus(), Stage.day, calendar cells in Looking.kt, and CreateModel.begin()/stage(). Add a selected-date creation path with explicit date precedence and tests for adding a photo whose EXIF date differs from the selected date.
3. Add create and rename controls to the local bucket screen. Use MemoryRepository APIs already present. Test that renaming preserves bucket ID and memory links, and that blank or duplicate names are handled cleanly.
4. Define the Home browse states using Stage's existing motion system. Treat the existing featured statement and Lately rows as the dropdown-like panel because no separate Home dropdown exists in source. Add a swipe gesture that moves the panel smoothly and exposes a vertical masonry layout; do not rotate cards. Let every card open the existing memory letter. Long-press a Home memory entry to pin/unpin it in the header; keep pin IDs local and persistent. Cover empty, loading, and many-memory states, accessibility, and reduced motion.
5. Run testDebugUnitTest, testReleaseUnitTest, and lintRelease. Review screenshots and check responsive behavior. Push a PR and wait for checks before merging.
6. Remove the stale unpublished v2.0.2 draft, run release.yml with publish=false on main, verify and upgrade-test that exact signed file, then publish it. Do not include the deferred Google sign-in fix.
7. Update release verification and report checks that passed, failed, and were not possible.

## 12. Open questions

The owner asked for no more questions. Use these defaults:

- “Dropdown-like stuff” refers to the current Home featured sentence and Lately memory rows. Make this panel move down/out of the way on swipe so the remaining Home space can browse memories.
- A tap on any collage card opens that memory's existing letter/detail view; do not build a second memory viewer.
- Long-press a memory entry to pin or unpin it in the Home header. Persist only local memory IDs. Keep a sensible fixed maximum and make the current pin visible and removable.
- All displayed calendar dates, including dates with no existing memory, can be selected. Starting capture from Days uses the selected local calendar date. An explicit selection wins over photo EXIF.
- Create and rename affect local buckets. Bucket deletion was not requested when this was written; the owner approved it later that day.
- Keep 2.0.2 (22) because v2.0.1 (21) is still the latest published release. Replace the stale draft candidate.
- Keep Deepgram first in the one-time cloud action, but preserve the explicit per-recording send action required by the privacy rules. Keep Google sign-in repair for a later update.

## 13. Rules and guardrails

- AGENTS.md: local personal memories remain on device. Never send voice or photos without an explicit user action. Cloud vision receives only one selected resized photo and bounded context; it only suggests. Keep Google sign-in optional and do not log tokens or private content.
- AGENTS.md and RELEASE_AUTOMATION.md: release means the original production signer and production service configuration. Do not publish a debug/test APK. Never uninstall the app or clear its data. Verify package, version, signer, debuggable state, endpoints, and checksum.
- AGENTS.md: preserve unrelated uncommitted files. Do not stage .revyl/, screenshots, or generated exports. Work on a codex branch and use a PR; do not force-push.
- DESIGN.md: preserve Last light, use existing traveling pieces and springs, support reduced motion and accessibility, and do not add tilt to the requested Home memory layout.
- No passwords or keys in chat, repository files, commit messages, or logs. No AI attribution in commits or PRs.
- User authorized code, tests, commits, push, PR, merge, and release. Google sign-in remains deferred. Do not ask questions; use section 12 defaults.

## 14. Continuation instruction

Start by checking the branch and stale draft, then implement the date, bucket, and Home requests as one focused feature PR. Use synthetic data for device checks, protect existing app data, and publish only the exact production-signed artifact built and tested from the final merged source.

## Update 2026-12-26

For current work and permissions, see the [everyday checkpoint and video handoff](HANDOFF-2026-12-26-everyday-video-chat.md).
