# Rosit journal follow-up

## Where to resume · 2026-12-28

[2.3.2 (34)](https://github.com/peterish8/rosit/releases/tag/v2.3.2) shipped from `f162ec4`. The owner waived the signed upgrade run for that release only. The earlier local starter predates publication. Check current main, latest release, [decisions](../decisions.md) and local changes before branching. Preserve unrelated work.

**First task:** Reproduce interrupted Add recording using a synthetic kept memory. Write the recovery test in A before changing storage. If it passes, record evidence and move to the next unproven case. Finish A and B before extending imports. C through E connect the gallery to stories. F covers existing controls. G is optional. Keep each change independently reviewable.

The numbered list below summarizes scope. The implementation guide follows the test commands. “Finish” identifies a known gap. “Verify” means exercise existing behavior first. Proposed designs are starting points. Check existing storage and state transitions before adding tables, workers or screens.

The journal, calendar, local suggestions, stories and saved-letter rewrites merged in [PR #36](https://github.com/peterish8/rosit/pull/36), commit `f4b29b76998004f81cddf5ad9b0a3b4cff5ea579`. Keep the top-right calendar button, the month reveal above the reading panel, one visible thought at a time, and the white button with a soft highlight. [Journal acceptance checks](../plans/journal-acceptance.md) give the behavior expected at each boundary. Check [release verification](../release/VERIFICATION.md) for the current production version and evidence.

## Features to finish

1. **Gallery sources and collection proposals.** The current scan looks at permitted recent photos while Suggested is open. Finish per-album controls and review and removal of individual photo exclusions. Add multi-day or trip proposals from the permitted gallery. Keep the proposed collection editable and import media only after approval. Saved-library weekly, monthly and themed collections already exist. Reconcile accepted suggestions against the saved library so that the same event is not repeatedly offered.
2. **Capture recovery.** Keep the intended journal date through calls, process death and time-zone changes. Verify how an interrupted additional recording is recovered and reattached to its original memory. Complete per-photo capture metadata and per-recording intervals. Cover a revoked microphone, a partially written recording, a failed import and a storage failure before reporting a save.
3. **Story and media ownership.** Verify reference behavior when a collection or chapter is edited across trash expiry, a restore or a concurrent library change. Finish recovery for unsaved story edits and explicit review of proposed additions to kept stories. Verify themed collection identity when a bucket ID is remapped during restore.
4. **Optional background analysis.** The current implementation is foreground-only and opt-in. A background mode needs its own explicit consent, a revocable and bounded queue, and a check that it only reads permitted gallery data while locked. Evaluate optional image embeddings only if a matched workload shows better suggestions. Keep the existing local baseline usable without a download.
5. **Remaining memory controls.** Verify photo order and cover restoration after Undo, video-only viewing when a poster is missing, and signed-in chat display names online and offline. The client falls back to the saved bucket name if the server omits the peer label. Check the production backend before claiming the label works online.

## Verification to finish

- Replay the seeded library on two device classes. Check large font sizes, TalkBack, reduced motion, interrupted calendar reveal and restored selection, gallery grants and revocation, nightly microphone privacy, and real voice and video playback.
- Exercise process death before and after save, denied or partial gallery access, a revoked grant while an analysis is running, a wrong or interrupted backup restore, and safe retries of competing imports. Host tests cover a repeated restore with conflicting identifiers and retention of shared media. The populated Revyl walkthrough reached fixture download and stopped before app restore.
- Measure initial and incremental indexing, cache size, battery, memory, and visible frame timing on matched inputs. The universal debug APK grew by roughly 1.53 MB compared with the controls-only debug build. Use the release record for signed APK sizes and avoid comparing a signed release build with a debug baseline.

## Test library and commands

Run `./gradlew.bat :app:testDebugUnitTest --tests "*JournalSampleLibraryTest" --max-workers=1 --console=plain` on the host to produce `build/shots/rosit-two-month-sample.rosit`. Restore it into the isolated debug app using the synthetic password `sample-library`. The archive has 65 thoughts, 20 ordinary memories, 3 drafts, a collection, and a chapter.

Run `testDebugUnitTest`, `testReleaseUnitTest`, and `lintRelease` with one Gradle worker on Windows. Start a release through the workflow in [RELEASE_AUTOMATION.md](../../RELEASE_AUTOMATION.md) and verify the exact signed candidate over the current published APK. Preserve the local handoffs and existing work, and keep synthetic test assets out of the production APK.

## Implementation guide

Source paths below start at `app/src/main/java/com/peterish8/rosit/`. Tests are under `app/src/test/`.

### A. Capture, interruption and truthful dates

Finish per-recording intervals and individual photo capture metadata. Verify recovery in `v2/NightCall.kt`, `v2/CreateModel.kt`, `v2/Voice.kt`, `data/Journal.kt` and `data/MemoryRepository.kt`.

1. Keep a memory with text and audio. Start Add recording, interrupt before processing, unlock and resume. Persist the target, operation identity and staged file before slow processing. Reconcile with the existing draft and save receipt. Attach new audio and transcript exactly once without replacing earlier audio or the edited letter. If the target was trashed, retain a recoverable draft and offer a choice. Never attach to the next open memory.
2. Repeat with two quick taps, storage full, microphone revoked, a truncated file and failed transcription. Recover playable audio and typed words where possible. Acknowledge a save only after durable commit. Kill the process immediately before commit and after commit but before acknowledgement. Retry must yield exactly one addition.
3. Answer a legitimate call before midnight with an existing draft. Offer continue or a separate thought. Finish after midnight and change time zone before reopening. Both routes preserve the intended day. A missed, expired or replayed call creates nothing and starts no microphone. Gallery work cannot delay the call. Offer independent memories after review only when ready and easy to skip.
4. Preserve the local journal date separately from creation, recording start/end, modification and each photo's capture instant. Retain the original offset where known. Missing metadata stays unknown. Tap the time label for details. A typed entry about two days ago shows the intended day and actual creation time without a recording label. Test an old backup and a daylight-saving transition.

### B. Storage, migration and restore

Verify ownership in `data/PrivateMediaStore.kt`, `data/MemoryDao.kt`, `data/RositDatabase.kt`, `data/BackupArchive.kt` and `data/EncryptedBackup.kt`. Extend `LastLightTest.kt` with synthetic records.

- Reference one photo from a draft, journal and ordinary memory. Link the day and memory to a collection and chapter. Remove links, delete a story, expire trash and run cleanup during import. Reopen each survivor and read the bytes. Reclaim media only when the final valid owner and pending operation are gone.
- Restore twice into a nonempty library with conflicting IDs. Check each link destination, cover, order, original words, recording intervals and themed bucket identity. A remapped bucket must never resolve to the unrelated local bucket with the old ID. Wrong password, cancellation and partial import must leave existing records readable and allow safe retry.
- For new fields inspect the current Room version, add a forward migration, export the schema under `app/schemas/` and test upgrading from the published schema. Exercise an older encrypted backup and a new round trip. Never convert old memories into journals automatically. Exclude analysis caches and model weights from backups.

### C. Photo access and suggestion controls

Finish album selection and individual exclusions in `v2/Prefs.kt`, `data/RositPreferences.kt`, `v2/SuggestedPage.kt` and `v2/SuggestionIndex.kt`.

1. Keep suggestions off by default. Distinguish opt-in from Android permission. Explain partial access and let people change albums. Favor camera photos and filter likely screenshots, receipts, documents and downloads conservatively. Writing and manual selection still work without broad access.
2. Audit switches for day photos, incidents, weekly and monthly groups. Put album scope, dismissed groups, excluded photos and clearing derived data under advanced controls. Later postpones, dismissal hides a group, exclusion removes a photo from future automatic proposals. Offer Undo and individual restoration. Keep explicit choices separate from disposable caches.
3. Start a scan and revoke access, deselect an album, dismiss a group, lock the app or disable suggestions before the result arrives. Recheck permission, scope and generation before writes and display. Ignore stale completions. Preserve kept content and drafts. Test no grant, selected photos only, full access and a missing source file.

### D. From the gallery to a thought or memory

Finish saved-library reconciliation and multi-day gallery proposals. Verify ranking and imports in `v2/SuggestionIndex.kt`, `v2/SuggestedPage.kt`, `v2/StoryGroups.kt` and `SuggestionRulesTest.kt`.

| Synthetic input | Expected result |
| --- | --- |
| Morning walk, afternoon meal and evening burst | Day review samples different times in reliable capture order. Each incident stays within one outing. |
| Similar cafés on separate days, duplicates and misleading download times | A common label alone never joins outings. Prefer fewer confident groups when time is uncertain. |
| Dismissed event with one image added or removed, changed dates, restart or fresh index | Exercise existing overlap rules. Two distinct matching fingerprints across dates hide the same event. One shared image must not hide a different outing. Journal dismissals remain date-specific. |
| Several related days plus unrelated photos | Offer an editable trip or theme with a short reason. Omit weak groups. Use grounded local titles without guessing people, places or feelings. |
| Already kept photos plus a new photo | Reconcile after unlock. Avoid offering the kept event again. Offer meaningful additions for review. Preserve a separate whole-day reflection opportunity. |

Show a few editable proposals. Use references until acceptance or explicit draft save. Leaving review creates no drafts. Route Talk, Write and photos-only into existing capture. Race two imports, delete a source mid-copy and retry after restart. Confirm one durable result per operation and no false success. Return to the originating day with the new thought selected. Ordinary memories belong in Memories.

### E. Collections and life chapters

Finish recoverable edits and review of additions. Saved-content groups already exist. Reuse `v2/Stories.kt`, `v2/StoryGroups.kt` and `StoryGroupsTest.kt`.

- Use a stable period or theme identity. Recompute after a late import and show the difference. Let the owner select additions, skip or cancel. Preserve the chosen title, cover, order, dates and reflection. Repeated acceptance must not duplicate links.
- Change a cover, reorder items and type a reflection. Interrupt before saving. Reopen to resume or discard. If an item was deleted elsewhere, identify the missing item and preserve the rest. Test overlapping edits against the newest saved revision.
- Create a chapter with a journal day, memory and collection. Verify timeline order, explicit membership, closing and reopening. A new entry inside its date range must not join automatically. Remove the chapter and read the original items again. Repeat after B's restore.

### F. Reading, writing and remaining controls

Verify in `v2/JournalPage.kt`, `v2/Stage.kt`, `v2/Retell.kt`, `v2/Looking.kt` and `v2/Player.kt`. Follow [Last Light](../../DESIGN.md).

- Start from Home with no entry, a draft, then three thoughts. Keep pinned memories and ordinary creation reachable. The circular top-right calendar reveals the month above the moving reading panel. Back closes it first. Selecting a date closes it. Preserve date, thought and reading position across details, tabs and rotation. Test a second tap mid-animation and gestures over a photo reel. Provide tap alternatives, 48 dp targets, large text, TalkBack and reduced motion.
- Keep a letter that contradicts its transcript. Request Diary, Text and Facts and inspect the input with a synthetic writer. Returning to the same style and unchanged words reuses the in-session result. Edit one character and save. A fresh request must use the edit. Finish an older request last and ensure it cannot overwrite the new version. Swipe or tap to compare. Only explicit Keep replaces the letter. Reopen and check original words. Repeat with typed-only and empty memories.
- Remove a cover photo and Undo. Check order and cover after restart. Open video-only content without a poster, return to words and verify playback stops. Check a pair conversation online and offline with synthetic accounts. Confirm server support before claiming peer labels work. Preserve fallback name and conversation identity.

### G. Optional processing and performance

Keep foreground-only as the default. Measure the same synthetic gallery cold, warm, after adding one photo, after edits and after deletion. Include thousands of items and a 30-day expiry boundary. Compare equal build types and devices. Record inference count, CPU, peak memory, battery, cache bytes, Home and scroll frame times and all three APK sizes. Brief targets are roughly 300 ms for cached opening, under 10 MB typical index storage and under 0.5 MB initial APK growth. These are unverified targets.

- Reuse thumbnails, lightweight fingerprints, local labels and one bounded worker. Track MediaStore changes where supported and reconcile older devices. Invalidate changed sources or model versions and recompute affected groups only. A warm unchanged run should perform no new image inference. Never send automatic suggestions to cloud vision.
- Background analysis requires independent consent and a restricted gallery-only index. Use cancellable WorkManager jobs without private inputs or exact alarms. While locked, never load the private library. Reconcile only after unlocking. Exercise Doze, force-stop, revoked permission, stale jobs and disablement. Keep notifications generic.
- Consider optional embeddings only after comparing false merges, missed groups and resource costs against the same labeled sample. Check license and runtime compatibility. Require an explicit download and retain the offline baseline without weights.

## How to close each task

1. Add the expected outcome to [journal acceptance](../plans/journal-acceptance.md). Reproduce with synthetic input, capture the failure and test the smallest fix. Run the focused suite first, then the complete checks.

```powershell
./gradlew.bat testDebugUnitTest --tests "*SuggestionRulesTest" --max-workers=1 --console=plain
./gradlew.bat testDebugUnitTest testReleaseUnitTest lintRelease --max-workers=1 --console=plain
```

2. For UI or device work record the installed build, Android version, fixture counts after restore, actual taps and before/after state. Confirm persistence after reopening. A fixture download or a Home screenshot alone proves no journal behavior. Use synthetic data only, end hosted sessions and never clear user data.
3. Update this handoff with the task letter, revision, tests passed or skipped, device evidence, unresolved cases and next reproducible step. Keep unverified cases open. For future releases follow the release guide and document the exact signed upgrade separately.
