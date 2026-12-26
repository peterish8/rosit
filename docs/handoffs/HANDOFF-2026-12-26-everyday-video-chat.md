# Rosit everyday checkpoint and local video work

## 1. Read first

1. This document, [the starter prompt](STARTER-PROMPT-everyday-video-chat.md) and [the full phase plan](../plans/everyday-video-chat.md).
2. [AGENTS.md](../../AGENTS.md), [architecture](../ARCHITECTURE.md), [lessons](../lessons.md) and [decisions](../decisions.md), especially the December 26 entries.
3. [Last Light design](../../DESIGN.md). Compare actual screenshots with it.
4. [Previous tracked handoff](HANDOFF-2026-12-22-rosit-calendar-buckets-home.md) for background only. Its release permissions applied to that work. Later local handoffs were untracked and are unnecessary for this task.
5. Read backend/README.md before investigating server behavior. No server change is planned.

## 2. Project context

Rosit is a private Android scrapbook built with Kotlin, Compose, Room and app-private files. The shipping source is app/. Work in the checkout of https://github.com/peterish8/rosit on branch `codex/rosit-everyday`. Use JDK 17 or 21, Android SDK 36 and the Gradle wrapper. The defaults in app/build.gradle.kts are 2.2.6 (31). Leave them unchanged. Section 7 has the commands.

The base is `aac152fc019f8455026a4fe724bef21d89d5154f`. The implementation checkpoint is `cc90f5eb3e1609aa178c0a0c7e5d385cbf03726c`. The original handoff is f0131db. Use the latest feature branch tip for the complete plan. Verify ancestry before editing.

## 3. Goal and current status

Make memories easier to capture, resume, find and revisit. The checkpoint implements the everyday changes below. The immediate next work is local video import and playback, safe sharing of the rest of a mixed memory, then chat layout and animation. Only investigation and design direction are complete for those requests. The conversation draft change is already in the checkpoint.

## 4. Decisions and approvals

All requests below were received on 2026-12-26.

| Status | User wording | Scope |
| --- | --- | --- |
| Approved | “use the fbx skills and start implementing all these phases properly one by one” and “use [$astra-ambition]” | Work through user journeys, verify outcomes and keep the existing visual system. |
| Approved | “view vid in memory” and “it shld alone skip and other photos of the same memory will be coming” | Keep video local. Include the remaining supported material when sharing. |
| Rejected | “no proper spacing and btns positioning” | Rework current chat controls and rhythm. Preserve existing actions. |
| Approved | “pls web search chat animatiosn and ui ux” | Research was started. See section 6. |
| Presented | Separate attachment action and camera changing to Send | A candidate design. Validate it on screen. |
| Approved | “Make a checkpoint commit” and “Commit the handoff too” | Checkpoint and handoff committed. Continue implementation and tests. |
| Approved | “push the branch to github too” and “ur entire plan detailedly” | Push the checkpoint, handoff and plan to the feature branch. No merge, release, deploy or account changes. |
| Approved | “commits and pushes after each phase and opens a pr once everything is properly implemented and tested” | Follow the [starter workflow](STARTER-PROMPT-everyday-video-chat.md). Commit and push each phase to codex/rosit-everyday. After all phases pass, open one PR into main and leave it open for review. |
| Open | Video-only sharing, clip limits and supported formats | Use section 12 defaults. |

## 5. What was done this session

Paths in this section start under `app/src/main/java/com/peterish8/rosit/`.

- **Capture**. v2/Stage.kt, Layers.kt, Making.kt and Flow.kt reuse the moving Talk and Write controls before photo selection. Photos can also be kept on their own. v2/App.kt and app/src/main/AndroidManifest.xml accept plain text into an editable draft after unlock. A shared URL is text. It is never fetched automatically.
- **Continuity**. v2/CreateModel.kt groups text history into up to 30 undo steps per draft. Keep waits for storage. Flow takes date and bucket context from navigation because animated state can lag. v2/Rooms.kt separates Continue from the draft count and adds search filters, Today and settings search through v2/FindSettings.kt.
- **Review**. v2/AppModel.kt and Stage.kt use the same Home eligibility rules across swipes. v2/Looking.kt, LetterPanel.kt and Tape.kt add rotation exclusion, slideshow controls, session playback positions, speed, ten-second skips, cover choice and reordering. data/MemoryDao.kt and MemoryRepository.kt change link positions transactionally with stale-order checks.
- **Portability**. data/EncryptedBackup.kt previews the archive before writes. App.kt exports readable letter text through the system document chooser. It omits the recording and hidden transcript.
- **Conversations**. features/sharing/SharedBucketsScreen.kt and LiveChat.kt retain unsent words per thread within the account session. No permanent draft storage.
- **Evidence**. Updated v2/LastLightTest.kt, ScreensTest.kt and TouchScreensTest.kt under app/src/test/java/com/peterish8/rosit/, plus the three project docs in section 1. No backend, schema or signing change.

## 6. Where everything lives

| Artifact | How to use it |
| --- | --- |
| `git show --stat cc90f5e` | Inventory of the 24 checkpoint files. Use `git diff aac152f cc90f5e -- app/src` for exact code. |
| `build/shots/` | Regenerate with screen tests. Inspect capture-choices, only-photo, continue-home, filter-photos, find-setting, listen-controls and order-photos PNGs. Compare chat-evening, chat-large-still, chat-going-in, chat-empty and chat-failed before editing. |
| `app/build/test-results/test{Debug,Release}UnitTest/` and `app/build/reports/lint-results-release.txt` | Local generated evidence. Rebuild on the new machine. |
| [GitHub branch](https://github.com/peterish8/rosit/tree/codex/rosit-everyday) | Contains the code, handoff, starter and full implementation plan. |
| Repository skills | [Phase guide](../../.agents/skills/README.md), [FBX](../../.agents/skills/fbx/SKILL.md) and [Astra Ambition](../../.agents/skills/astra-ambition/SKILL.md). All 19 skills and their supporting files are in the checkout. |
| Design research | [Compose list animations](https://developer.android.com/develop/ui/compose/lists#item-animations) for stable keys and placement, [keyboard insets](https://developer.android.com/develop/ui/compose/system/insets-ui) for IME movement, [Stream message lists](https://getstream.io/chat/docs/sdk/android/compose/message-components/message-list/) for sender groups and scroll behavior. Use existing Compose components. |

## 7. How to work with the artifacts

For a fresh workspace use the following commands.

```sh
git clone --branch codex/rosit-everyday https://github.com/peterish8/rosit.git
cd rosit
```

In an existing checkout, preserve unrelated work. Fetch the feature ref with `git fetch origin refs/heads/codex/rosit-everyday:refs/remotes/origin/codex/rosit-everyday`. Switch to the branch or create it with `git switch --track origin/codex/rosit-everyday`. Fast-forward an older local copy with `git merge --ff-only origin/codex/rosit-everyday`. Fetch missing history if the checkout is shallow. Verify the plan and checkpoint are present.

```sh
git status --short --branch
git merge-base --is-ancestor cc90f5eb3e1609aa178c0a0c7e5d385cbf03726c HEAD
git log -2 --oneline
./gradlew :app:testDebugUnitTest --tests '*ChatTest' --tests '*ChatScreenTest' --max-workers=2 --console=plain
./gradlew testDebugUnitTest testReleaseUnitTest lintRelease --continue --max-workers=2 --console=plain
./gradlew :app:assembleDebug --max-workers=2 --console=plain
git diff --check
```

On Windows use ./gradlew.bat. Allow cold builds to finish. Use a synthetic device profile for debug smoke tests. Wait for actual rendered controls and final storage state. Never uninstall or clear data. Check the XML for skipped cases even after a successful build.

## 8. Verified facts

- Final combined Gradle run before the checkpoint succeeded in 11m 33s. Each variant reported 116 tests, 115 passed, one skipped, zero failures and zero errors. features/meaning/MeaningTest.kt:40-41 needs the rosit.models property for sameAsMeasured. Release lint reported 0 errors, 92 warnings and 10 hints. No claim that every warning predates this work.
- At cc90f5e, v2/Flow.kt:90 and :345 handle capture and Keep. v2/CreateModel.kt:276 and :356 own Undo and storage. v2/Rooms.kt:411 defines filters. data/MemoryRepository.kt:92 validates order. data/EncryptedBackup.kt:107 starts preview.
- features/sharing/SharedBucketsScreen.kt:207 supplies the draft state. LiveChat.kt:322 already has a reverse list, sequence keys and animateItem. The composer at :404 has two adjacent icon actions and a separate animated Send. Preserve the existing focus behavior.
- data/PrivateMediaStore.kt:23-49 accepts image and audio only. The default ceiling at :113 is 100 MiB per file. At :134 the MP4 brand alone can produce audio/mp4. A container brand cannot establish that a file is audio-only.
- features/sharing/ChatSync.kt:60-75 includes all hashes and rejects unsupported assets. At :174-197 a pending operation or metadata-only change can bypass later validation. Inspect these paths before changing the sharing contract.

## 9. Known problems and findings

- A video mislabeled as audio could enter voice handling. Treat this as a risk found in source. No leak was reproduced. Reject ambiguous tracks on the voice path and test restored or previously staged media too.
- The Windows emulator process exited during UI hierarchy capture. Launch was observed but external text ingestion and return were not verified end to end. This is insufficient evidence of an app crash. Retry on a stable emulator or test phone using synthetic data.
- No live two-account sync, real playback, TalkBack, physical camera, production upgrade or performance benchmark was verified in this checkpoint. Backup preview cannot prove a successful restore.

## 10. Remaining work, prioritised

1. Protect the chat boundary first. A mixed memory must send every eligible photo in order and zero video data. Video-only changes must not cause a new upload.
2. Add local clips across draft, saved memory and recovery. A user can add, preview, keep, reopen and play each video while offline.
3. Improve chat layout and motion. Typing, sending, catching up and reading history must work comfortably with the keyboard and large text.
4. Recheck existing journeys on a device. Later ideas include linked chapters, captions, timed transcripts, guided phone transfer and stronger offline retry feedback. Treat these as backlog pending prioritisation.

## 11. Plan for the next agent

1. **Write failing sharing tests first.** In features/sharing/ChatTest.kt cover interleaved photos, video, voice, identical hashes, oversized videos, unsupported types and video-only inputs. Define one shared selection of eligible assets in ChatSync.kt. Exclude videos before deduplication, size and count validation, preview, both fingerprints, thumbnail choice, upload and retry. Keep unrelated unsupported types blocked. Test a fake transport for exact file IDs and absence of video bytes, hashes and thumbnails. Check metadata-only edits, lost acknowledgements and removal of the last shareable item. Avoid leaving a stale remote photo when the local memory becomes video-only.
2. **Add explicit local import.** In data/PrivateMediaStore.kt validate tracks, dimensions and duration on the private staged copy off the UI thread. Reject empty, corrupt, unsupported and oversized input with cleanup. In v2/App.kt and Flow.kt use the system video picker and verify the destination ID, lock and route again on return. Keep Quick Camera unchanged. In CreateModel.kt serialize additions, preserve chosen photos, handle duplicates, partial failures, cancellation and pending Keep. In AppModel.kt and MemoryRepository.kt keep video counts independent of photo limits. Check save, reload, bin, undo and encrypted backup round trip with synthetic media. Prefer existing generic asset links.
3. **Build playback.** Surface clips on the picker, draft, saved letter and Edit menu in Making.kt, Looking.kt and LetterPanel.kt. Expose a Videos filter in Rooms.kt. Use a local player with explicit Play, Pause, seeking, replay, next clip and accessible errors. Stop audio on lock, navigation, background or disposal. Test muted clips, rotation, portrait and landscape, missing files and competing voice playback. Never send frames to photo tools or use a public file URL.
4. **Polish the conversation.** In LiveChat.kt make MemoryPicker state that videos stay on the phone. Show the actual included photo count. Separate the attachment target from the field and transition camera to Send while keeping the text field mounted. Retain camera access while composing through an accessible action. Group bubbles by sender, distinguish queued rows, and offer jump to latest while reading older messages. Animate new arrivals once, keep history stationary on pagination and respect reduced motion via ms(). Use existing Last Light glass, typography, springs and at least 48 dp touch targets. Preserve Moments, drawing, reactions, menu, invites and thread switching.
5. **Prove each step.** Extend ChatScreenTest.kt and the v2 screen tests. Capture empty, connecting, error, queued, incoming, outgoing, multiline, large text, keyboard, short display and reduced-motion states. Inspect intermediate frames and final alignment. Exercise repeated taps, interrupted import, offline reconnect and account separation. Rerun section 7, compare screenshots, update decisions, lessons and architecture for actual changes, and report gaps. No version bump or release step for this task.

## 12. Open questions

- For a new share with only clips, explain that videos stay on this phone and offer to add photos or words. Preserve intentional written content and recordings. Avoid posting an empty generated title.
- Start with the existing 100 MiB limit per clip. Disclose it before import. Support multiple clips and verify device compatibility. Do not silently truncate, transcode or add a paid dependency.
- Use session-only playback and explicit play by default. Keep external video intents and in-app video recording out of the first pass unless requested.

## 13. Rules and guardrails

Follow AGENTS.md and DESIGN.md. Keep private data behind the lock, persist drafts first, and confirm saves only after storage. Never start camera or microphone from an untrusted intent. Never clear data, change signing, expose private features in ordinary screens or release notes, or include personal data or secrets in fixtures, logs or Git. Leave archive/v1 alone. Database changes require additive migrations, committed schemas and upgrade tests. Use a feature branch and PR review. Never force-push. Leave .revyl, crash logs, temporary captures and unrelated handoffs alone. No attribution lines. External actions require current approval.

## 14. Continuation instruction

Confirm the checkpoint and reproduce the mixed-media validation failure in a test. Implement the sharing guard first, then local playback and the chat redesign in independently verifiable steps. Report what was observed separately from what remains untested.
