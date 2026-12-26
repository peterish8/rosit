# Rosit everyday workflows, private video and chat

Read the [handoff](../handoffs/HANDOFF-2026-12-26-everyday-video-chat.md) for setup, test commands, source references and permissions. The [starter prompt](../handoffs/STARTER-PROMPT-everyday-video-chat.md) is the entry point for a fresh session. All paths below are relative to app/src/main/java/com/peterish8/rosit/ unless otherwise stated.

Follow the [starter workflow](../handoffs/STARTER-PROMPT-everyday-video-chat.md) throughout phases 0–6. Record evidence, commit and push each phase to codex/rosit-everyday before moving on. Open one PR into main after the complete implementation passes verification. Leave it open for review. The follow-up roadmap is outside this PR.

## What success looks like

Someone picks two photos and a short video, writes a sentence, leaves halfway through and returns tomorrow. The draft still has all three items in the intended memory. They keep it, reopen it offline, play the clip, then share the memory. Before confirming, they can see that two photos and their words will go to the conversation and the video stays on their phone. The recipient sees the two photos in order, without a broken tile. Replacing the private clip changes nothing in the conversation.

The same person can type a reply one-handed, attach a memory without losing the draft, read earlier messages while a new one arrives, return to the latest reply, and recover from disconnection without duplicating a send. They can do this with reduced motion, a large font or a screen reader.

Use this journey as the final walkthrough. The phases below are a proposed implementation sequence. The user specified the outcome and existing design. Clip limits, exact controls and animation treatments are defaults to validate.

## Phase 0 — Preserve and measure the checkpoint

Start at the latest tip of codex/rosit-everyday. Confirm cc90f5e is an ancestor. Record the actual HEAD, SDK, emulator, dimensions, font scale and motion setting used. Keep each subsequent change independently testable. Do not undo unrelated work.

The following improvements are implemented at the checkpoint. Verify them on the current checkout before replacing any behavior.

| Journey | Existing behavior to retain | Regression check |
| --- | --- | --- |
| Start a memory | Direct Talk and Write, photo-only Keep, editable external text | Cancel permissions, decline the microphone, share a URL while locked, try a second intent during a save. No automatic recording, network fetch or duplicate memory. |
| Return to context | Creation from a day or bucket preserves its origin. Home offers Open after save. | Start on a past date and in a bucket separately. Close, reopen, edit and save. Confirm the stored date, membership and destination. |
| Resume | Continue opens the latest draft. The count opens the list. Text has up to 30 grouped undo steps. | Switch between drafts, reopen after process recreation, undo then type again. Persist words and media, isolate history and clear redo after new edits. |
| Find | Photo, voice, writing, unfiled, bucket and month filters. Settings searches public controls. | Combine filters with text and meaning results. Clear from an empty result. Check Today and date editing. Private destinations must stay undiscoverable. |
| Home | First suggestion and later swipes use the same exclusion rules. | Exclude one item, cycle all suggestions, then open it explicitly. Check empty, single, pinned and all-excluded libraries. |
| Look and listen | Cover selection, reorder with Undo, slideshow pause and stepping, voice resume, ten-second jumps and speed | Try a stale Undo after adding media. Confirm no link disappears. Clamp seek at both ends, switch memories, and stop on lock. |
| Move and recover | Encrypted backup preview and plain text export | Wrong password, corrupt archive, cancelled destination and low space. Preview writes no restored data. Export omits recordings and hidden transcript. |
| Conversation continuity | Unsent text survives switching threads in the same protected session | Type different words in two threads. Switch back, send once, switch account and leave the protected area. No cross-thread or cross-account text. |

Capture baseline images from build/shots/ outside Git. Prioritize chat-evening, chat-empty, chat-connecting, chat-failed and chat-large-still. Record whether the keyboard hides controls and how many actions it takes to attach a memory, send and return to the latest message. Compare the same fixtures after phase 5. Prior green unit tests do not establish device behavior.

## Phase 1 — Make sharing safe before accepting any video

**Owners in source** are features/sharing/ChatSync.kt, LiveChat.kt, the existing media access layer and corresponding ChatTest.kt and ChatScreenTest.kt under app/src/test. Read the backend contract to understand existing limits. Keep the protocol unchanged.

1. Add a test reproducing the rejection of a valid photo plus a video. Add a second proving the current content key changes on a clip edit. Capture those failures before fixing them.
2. Define a single view of the memory that may be shared. Exclude video before deduplication, byte and count checks, selection of the first photo, preview counts, fingerprinting, attachment ordering and upload. Keep supported photos in their original relative order and preserve existing voice and text handling. Reject unknown types with a useful message. Do not relax existing size or text limits.
3. Inspect actual tracks for ambiguous media. An MP4 container can hold video and sound even when labeled audio. Treat inconsistent or unreadable media conservatively. Protect legacy or restored files as well as new imports. Never pass video frames to the thumbnailer, photo sorting, cloud vision, voice transcription, a chat widget or upload code.
4. Use the same selection for contentKey, the detail key, shareBlock and the final transport. Check metadata-only updates and pending operations before their early returns. Preserve operation IDs when replaying a legitimate lost acknowledgement. Do not silently replay a stale, unsafe payload. Test cached file mappings and deletion while offline.
5. At confirmation show the eligible photo count and the sentence “Videos stay on this phone.” Keep existing disclosures about recordings, photo metadata, words and future edits. With no eligible content, explain how to add a photo or words. Stay in the picker with a clear way back. Never create an empty remote card from an automatic title.
6. Treat removing the last shareable asset from an existing link separately from starting a new share. If intentional words remain, synchronize them and remove stale attachments. Otherwise use the established unshare path with clear pending status and retry. Preserve the local memory. Never present a remote deletion as complete until acknowledged.

### Required sharing tests

| Synthetic input or event | Expected observation |
| --- | --- |
| A photo, clip, B photo, voice | A then B plus the recording. A supplies the cover. No video bytes, filename, frame, hash or count crosses the boundary. |
| Clip first, duplicate A, B, many oversized clips | A and B once each. Only eligible items count toward server limits. Oversized eligible photos still fail normally. |
| Video only, or clip and generated title | No file reads for upload, no request, clear explanation. |
| Clip with intentional diary text | Share the words after confirmation, without a media placeholder. |
| Replace, reorder or remove only clips | Stable share fingerprints and zero additional remote writes. |
| Misdeclared MP4, inaccessible descriptor, unsupported type | No video reaches the voice path. A confirmed clip can be omitted. Unverified content fails safely. |
| Reconnect after timeout or lost acknowledgement | One logical post, correct operation and file IDs, no duplicated message or newly exposed media. |
| Remove a shared photo, trash memory or switch account while queued | No orphaned remote photo after sync, no action under another identity. Verify visible pending and failure states. |

Use a fake transport recording requests with synthetic fixtures. Verify actual bytes selected and calls made, not just UI labels. Record any real two-account behavior that remains unverified.

## Phase 2 — Import and persist local clips

**Entry points.** Follow the existing picker launchers in v2/App.kt and routing in Flow.kt. Offer Add video in normal capture, draft review and the saved letter Edit menu. Use Android's video picker with multiple selection. Keep photo choice, Talk and Write accessible. Leave Quick Camera and the call flow unchanged. No new broad media permission, background camera capture or automatic downloads.

**Destination.** Bind each launch to the intended draft or saved memory ID. Recheck route, lock, account where relevant and destination existence on return. Cancellation leaves the screen and selection intact. If the destination changed or was deleted, show a recoverable message after unlock. Never attach to whichever memory happens to be open. Preserve the selected day, bucket and already selected photos.

**Staging.** Extend data/PrivateMediaStore.kt with explicit video handling. Copy once in bounded chunks on an IO dispatcher into private staging. Enforce the existing 100 MiB per-file default against bytes read, even for a provider with no size. Inspect the staged file descriptor for video tracks, dimensions, orientation, duration and playback compatibility. Support silent video. Release metadata readers and descriptors on every exit. Reject empty, truncated and unsupported files, clean partial copies, and name the remedy in plain language.

**Drafts.** In CreateModel.kt serialize imports, track pending work before copying and persist each successful item. Dedupe against the destination by content. Do not put clips in the photo selection map that Flow.hand reconciles. Prevent double Keep and accidental loss when leaving during import. Show how many succeeded and why another failed. Keep successful items available for review. Restoring a draft must recover the private files even after the picker grant expires.

**Saved memories.** Map videos independently in AppModel.kt. Audit MemoryRepository.addMedia, promotion, hash reuse, bin, permanent deletion, orphan cleanup and backup restoration. Photo limits and cover ordering must continue to count only photos. Removing a link from one memory must preserve files used by another. Prefer the existing generic media links. Require migration tests and a committed schema if a schema change proves necessary.

**Exit check.** Test duplicate selections, revoked access, provider cancellation, low storage, size at the limit and one byte beyond it, partial batch failure, a full photo allowance plus a clip, rapid taps and recreation while the picker is open. Restore an encrypted backup into an isolated synthetic test database. Compare file hashes, ordering and actual playback. Never restore over a personal library.

## Phase 3 — Review, play and manage clips

1. In Making.kt and Looking.kt provide an easily found video count and preview. If a memory has only video, give it a meaningful local poster or a playable fallback. Keep the first photo as the cover when photos exist. In LetterPanel.kt offer Add video and removal with Undo. Add Videos to Rooms.MemoryFilters and test combinations with date, bucket and text.
2. Use the existing stage and sheet patterns to open a local viewer. Keep the source position and selected item when returning. Fit portrait, landscape and rotated clips without stretching or cropping controls. Show position among clips, elapsed time, duration, Play/Pause, a seek control, replay and an obvious close action. Give previous and next explicit accessible targets.
3. Start paused. Prepare only the active clip and bound poster decoding. Coordinate with Tape so voice and video never compete. Pause on interruption or loss of audio focus. Release on lock, background, disposal and item changes. Ignore late callbacks for an old file. Never resume sound merely because the screen reappears.
4. Handle preparing, prepared, playing, paused, ended, missing file, unsupported decoder and retry states. A failed clip must leave the rest of the memory readable. Keep captions and controls clear of system insets. Protect the viewer with the same secure-window behavior as the letter.
5. Exercise seeking while paused, replay at the end, rapid clip switching, rotation, screen off, headphones removed, back during preparation and process recreation. Check a long clip on a constrained device. Verify that repeated opens release player resources and never continue audio behind the lock.

## Phase 4 — Rebuild the conversation layout around the reply

Keep the Last Light sky, Hanken Grotesk, existing icons, frosted surfaces and one clear white primary action. Avoid a separate chat theme. Start with the following layout hypotheses on the 390-unit stage and adjust against screenshots.

| Region | Proposed behavior | How to judge it |
| --- | --- | --- |
| Header | Keep Back, a readable thread name, Moments and options. Reserve room for actions before sizing the title. | Long names truncate cleanly. No button overlaps. Connection status never covers navigation. |
| Timeline | Keep stable sequence keys and reverse layout. Start around 16 dp outer margins, 4 dp within a sender group and 12 dp between groups. Use compact inner corners within a run and a clear final corner. | Sender changes are easy to follow. Wide cards, emoji, long URLs and single words remain readable. |
| Media and cards | Reserve aspect ratio while loading. Keep captions and retry within the same bubble. Let a tap open the content and Back return to the same place. | No jumping timeline, blank video slot, accidental duplicate upload or unreadable text over media. |
| Composer | Put a separate 48 dp attachment action beside a rounded multiline field. Keep the input mounted. Use the trailing position for Camera when blank and Send when meaningful words exist. Keep Camera reachable through attachments while typing. | One-thumb access, visible cursor, preserved selection and keyboard. Whitespace cannot send. At large text, give the field its own row. |
| Delivery | Distinguish pending, retryable failure and acknowledged states using words as well as appearance. Clear only the accepted portion of a draft. | A slow send preserves newer typing. Retry does not duplicate. If the server has no read receipts, do not invent them. |
| Empty and error states | Offer one useful next action for an empty thread, waiting connection, expired sign-in, offline state or lone member. | Actions explain recovery, preserve the draft and keep the timeline usable. |

Maintain the existing 500-character contract. Make the limit understandable near the boundary and handle long pasted text visibly. Verify keyboard open and closed, position changes, display cutouts, navigation insets and a narrow split-screen window. Use 48 dp minimum hit targets, meaningful semantics and predictable focus order. Check TalkBack descriptions for sender, attachment, action and delivery state.

## Phase 5 — Choreograph motion and scroll behavior

LiveChat.kt already uses animateItem. Diagnose why movement is easy to miss before adding another animation layer. Avoid running placement, entry and screen transitions on the same axis at once.

| Event | Motion and state contract |
| --- | --- |
| Open thread and return | Carry the selected conversation into the header using existing transition patterns. Restore that thread's reading position. Avoid replaying the entire list entrance. |
| First meaningful character or clearing input | Crossfade and gently scale the trailing action in a fixed slot. Reverse immediately if the user deletes text. The field, cursor and keyboard stay put. |
| Multiline growth | Grow the composer upward while preserving the bottom inset. Respect the line cap and scroll within the field thereafter. |
| Send and acknowledgement | Show one pending bubble immediately after durable queue acceptance. Settle it into its final position and update status in place. Reconcile local and remote identities without a second entrance. |
| New incoming message | Follow the newest row only when already reading the latest messages. While reading history, preserve the visible anchor and show a reachable jump-to-latest action. Count only genuinely new messages if a count is shown. |
| Load earlier messages | Preserve the first visible key and offset. History must not animate as new mail. Test initial load, page boundaries, retry and reconnect with overlapping pages. |
| Open attachment, photo or reaction | Use one reversible transition. Return focus to the invoking control. Preserve drafts through dismissal, cancellation and back gestures. |
| Reduced motion and Faster screens | Drive timed changes through ms() or Motion.trip. Faster screens uses the same curve at half duration. Reduced motion goes straight to the final state. Avoid navigation haptics and repeated feedback on recomposition. |

Capture frames before, midway through and after a transition. Test reversing it halfway, typing during delivery and receiving several messages while the keyboard moves. Check that accessibility focus does not jump to each remote message. Compare regular and reduced-motion final layouts.

Design references from the initial research are [Compose list animations](https://developer.android.com/develop/ui/compose/lists#item-animations), [Android IME insets](https://developer.android.com/develop/ui/compose/system/insets-ui) and [Stream's message-list guidance](https://getstream.io/chat/docs/sdk/android/compose/message-components/message-list/). Apply the behavior using Rosit's components. No new messaging SDK is required.

## Phase 6 — Prove the complete journey

- Run the focused tests after each phase and the full commands in the handoff at integration. Check debug and release XML counts, skips, lint deltas and debug assembly. Preserve tests for drawing, reactions, invites, camera cancellation, protected entry, account isolation and existing backup compatibility.
- Inspect a small phone, the standard stage, a wider window, landscape, large text, TalkBack, default motion, Faster screens and reduced motion. Check different sky times for contrast. Exercise both empty and long threads, single and many clips, and offline recovery.
- Use synthetic local fixtures. Run the opening walkthrough with network unavailable, then use fake transport to inspect what would leave the phone. Verify the recipient view has the correct count and cover. Use real test accounts only with authorization. Report unavailable hardware or credentials as unverified.
- Compare the same long conversation and media-heavy library before and after. Record list position, frame timing, peak memory and player release behavior where tools allow. Investigate full-resolution decode, repeated metadata reads, layout thrashing and duplicate media requests. Do not claim speed gains without measurements.
- Update docs/ARCHITECTURE.md, docs/decisions.md and docs/lessons.md for actual implementation changes. For each phase report files changed, commands run, results, observed screens, remaining risks and the next action. Keep generated screenshots and private fixtures outside Git. No release, version change or service deployment is part of this plan.

## Follow-up roadmap for prioritisation

These are proposals after the verified video and conversation work. They are not present in the checkpoint. Keep each independently useful and optional.

1. **Recovery and offline clarity.** Consolidate pending, failed and retryable work where users encounter it. Explain what is already safe on the phone. Let users retry one item without repeating completed uploads. Test reboot, expired sign-in, lost acknowledgement and account changes.
2. **External capture continuity.** Recheck text and image handoff from other apps after unlock. Explore returning to the originating app after a confirmed save. Protect a draft or recording already underway. Cover cancellation, duplicate intents and process recreation before expanding accepted inputs.
3. **Captions and linked chapters.** Start with optional local captions keyed to stable media links. Preserve captions on reorder and restore. Explore manually linking related memories into chapters with explicit ordering and removal that leaves originals intact. Define backup and privacy behavior before any new storage or sharing.
4. **Listening and transcripts.** Where genuine word or segment timing exists, let tapping a transcript segment seek the recording and highlight the active passage. Keep plain text usable without timing. Never fabricate timing or upload a recording automatically. Test edits, missing timing, variable speed and large text.
5. **Guided phone transfer.** Guide the owner through creating an encrypted backup, verifying it, moving it and checking restored counts and playable samples on a separate device. Explain the difference between a successful preview and completed restore. Preserve the source phone throughout interruption or failure.
6. **Larger library testing.** Generate synthetic libraries of increasing size. Measure cold start, search latency, scrolling, restore time and storage pressure. Change indexing, caching or pagination only after identifying a bottleneck. Repeat the same dataset and accessibility checks after each improvement.

## Progress record

### Phase 0, baseline (27 December 2026, IST)

- Checkpoint: `a3c07aa` on `codex/rosit-everyday`, with `cc90f5e` as an ancestor. `main` was one commit ahead (release notes only).
- GitHub Actions "Android checks" on the checkpoint: debug unit and screen tests with `assembleDebug` passed; release unit tests, lint and assembly passed. These runs are the baseline that later phases are compared with. The logs do not print test counts. The last written count is 116 tests, 115 passed and 1 skipped (`MeaningTest` needs the model files), lint 0 errors.
- Present in source and covered by the screen tests above: direct Talk and Write, photo-only Keep, day and bucket origin, draft undo, search filters, Home rotation exclusions, cover and order, voice controls, backup preview and text export.
- Not run: an emulator or phone. The work was done in a container with no Android SDK, so SDK, screen size, font scale and motion settings on a device are unrecorded, and the manual regression checks in the table above are still open.

### Phase 1, safe mixed-media sharing

- One selection (`features/sharing/Shareable.kt`) decides what may leave. The confirmation says how many photos, recordings and words will go, and that videos stay on the phone.
- A video-only memory, or one with only an automatic title, sends nothing and says why. Removing the last shareable item from a shared card unshares it.
- A send that was waiting for a lost reply is replayed with the same operation ID after videos are stripped from it.
- The bucket's "Add photo or voice file" path checks tracks too.
- Tests: `MediaBytesTest`, `ShareableTest`, `ChatBoundaryTest` with a transport that records every call and byte, on synthetic fixtures in `app/src/test/resources/media/`.
- Not verified: a real two-account share.

### Phase 2, import and storage

- `PrivateMediaStore.stageVideo` copies and checks a clip. The photo path refuses anything with a video track. `CreateModel.addVideos` adds clips one at a time, bound to the draft that asked; `AppModel.addVideos` does the same for a kept memory. A failed clip does not remove the ones that worked.
- Clips do not count towards the 20 photo limit.
- Tests: `VideoImportTest` (silent and WebM clips, wrong types, the size limit and one byte over, a clip beside 20 photos).
- The system picker entry points are in the Phase 3 commit.
- Not verified: a real picker, revoked access, low storage, a backup of a large library on a phone.

### Phase 3, playback and management

- Entry points: "From your phone" takes photos and videos; "Add video" on the review page; "Add videos" in a letter's Edit menu; counts and "Watch" buttons on the pick, how, review and letter screens; a play mark on pictures with a clip; a Videos search filter.
- `Player.kt`: play, pause, seek, elapsed and total time, previous and next, replay, remove with Undo, a retry state for a clip that cannot be played, and a screen reader value on the seek bar.
- A video-only memory is shown by a still of its clip when the phone can make one.
- Tests: `VideoScreensTest` opens, closes, removes, restores and filters. Robolectric has no decoder, so playback, stills, rotation, audio focus and headphone removal are not verified and need a phone.

### Phase 4, conversation layout

- Groups are 12 dp apart and 4 dp within a run, with inner corners closed up.
- The composer is an attachment button, a rounded field and one trailing control (camera, then send). A count appears from 450 of 500 characters, and a long paste is cut and says so.
- Cards with photos and photo moments hold their room while loading.
- Delivery is stated in words.
- Not verified: keyboard, split screen, cutouts and TalkBack on a device.

### Phase 5, motion and scrolling

- A new message rises from its sender's side once. History, earlier pages and a sent form of a waiting message do not replay. Camera and send cross-fade in one place. A reaction pops in.
- The list follows new messages only when the newest is in view. Otherwise a "Latest" or "N new" button brings you down, and your place is kept.
- All timed motion goes through `ms()`, so reduced motion is instant and Faster screens is half as long.
- Not verified: frame timing and feel on a device.

### Phase 5, one experience

- The video viewer rises in and leaves on a spring, keeps the screen on while a clip plays, clears the phone's own buttons, and closes when its clip is taken out, so Undo can be reached. A clip that does not play still lets you go to the next one.
- A sent message keeps its place when it is acknowledged. New rows are followed only from the newest one. Notes, reactions and pages come and go with the same timing as the rest, and a page that is leaving takes no more taps.
- Every choice chip is 48 dp high. The play button of a video-only letter sits in the visible picture on short phones and goes with it.
- Tests: `VideoScreensTest.theViewerRisesInAndCanTurnRoundHalfway`, `ChatScreenTest.aNewMessageComesIntoViewOnlyForSomeoneAtTheLatest`.
- Not verified: written without an Android SDK. The Kotlin was type-checked against the desktop build of Compose, but the app was not built, run or seen. The checks on the pull request are the first build.

### Screen review

- The screens were drawn by the screen tests with synthetic pictures at 390 by 844 and looked at. Fixed from what they showed: a video button lying on the review page's photos, weak video buttons over the sun, an empty viewer while a clip opens, the video pill showing through the letter's menu, chat messages cut off under the title, and the floating bar reading as part of a tile in "Everything you kept".
- With large text the message field has its own row, with the buttons under it, as Phase 4 asks.
- Not seen: playback pictures (no decoder off a phone), Android's own menus and dialogs, and anything on a device.

### One look inside a chat

- A shared memory, a photo sent in the chat and a file under "Notes and files" open on the app's own letter page: the photo travels there from its card, swipe down for full screen, swipe up to read, the same voice bar and glass menu. The old page with its list of buttons and the media dialog are gone.
- Choosing a memory is the app's search page. Every question uses the app's own sheet, every menu its glass, and Moments is a wall like the one on Home.
- Tests: `ChatScreenTest` opens, reads, listens to, stops, loses and is refused a shared copy, locks over one, restores a saved route, chooses a memory, and opens one with large text and reduced motion. The "Notes and files" route is not driven.
- Not verified: two real accounts, a slow connection, sound, TalkBack and the feel of the photo's travel on a phone.
