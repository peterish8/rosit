# Rosit journal follow-up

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
