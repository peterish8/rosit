# Release verification record

This record distinguishes source review, automated checks, emulator runs, physical-device checks, performance measurements, and release delivery. Update it against the exact revision being assessed. Do not infer a passing check from source presence or from another revision.

## Current status

| Gate | Evidence | Result |
| --- | --- | --- |
| Build, lint, unit tests, release assembly | [Hosted run](https://github.com/peterish8/rosit/actions/runs/47538189273) on `dc85f01` | Passed |
| Instrumentation, API 26 x86_64 | [Hosted run](https://github.com/peterish8/rosit/actions/runs/47538189273) | 5 passed |
| Instrumentation, API 35 x86_64 | [Hosted run](https://github.com/peterish8/rosit/actions/runs/47538189273) | 5 passed |
| Room migration coverage | Instrumentation test and Room schema history | Room 5→6 passed on the candidate API 35 emulator. Earlier migration paths still need validation. |
| 25-point UX review | `.planning/docs/UX_QUALITY_CHECKLIST.md` | Partial candidate review below |
| Accessibility on running build | Emulator/device evidence | Home at 150% text and dark mode passed on the candidate API 35 emulator. Full TalkBack and mixed-language traversal are open. |
| Performance budget | Device, dataset, build, sample count, latency/frame timing | Pending measurement |
| Signed APK, signer, checksum, install smoke | v1.0.0 asset | Passed on API 26 and 35 emulators |
| App updates card and release read | v1.1.0 asset | Check reached GitHub and read the published release. Download, checksum, signer and installer were not exercised; the release key could not be unlocked here and GitHub's unnamed rate limit refused the next check. |
| Physical device | Device and OS details | Not run |

## Check record

For each run, record the commit, exact command or workflow URL, outcome, and any skipped work.

| Date | Commit | Environment | Command / workflow | Outcome and notes |
| --- | --- | --- | --- | --- |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | Windows, JDK 21, Android SDK 36 | `gradlew.bat --console=plain --max-workers=2 lint test assembleDebug assembleDebugAndroidTest assembleRelease` | Passed. 38 debug and 38 release unit-test executions. Debug, test, and unsigned minified release APKs assembled. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 35 emulator, x86_64 | `adb shell am instrument -w -r com.peterish8.rosit.test/androidx.test.runner.AndroidJUnitRunner` | 5 passed. Covers Room 5→6, playground theme switch, onboarding skip, first written memory and receipt after restart, and resolving a stored photo. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 35 emulator, debug APK with disposable data | ADB UI actions and screenshot review | Note save, receipt recovery, Home reopen, Trash restore, and Home at 150% text with dark mode passed. Home showed one primary capture control. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 26 emulator, x86_64 | `adb shell am instrument -w -r com.peterish8.rosit.test/androidx.test.runner.AndroidJUnitRunner` | The same 5 tests passed. |
| 2026-12-05 | `1ec176fffe8d27090954e64702cbd26880c47a48` | API 26 emulator, temporary device credential | Android credential UI via ADB | Cancelling kept Welcome and Home gated. The valid OS credential unlocked the app. Temporary credential and app data were cleared afterward. |
| 2026-12-05 | `dc85f01` | Windows, JDK 21 | `gradlew.bat clean lint test assembleDebug assembleDebugAndroidTest assembleRelease` | Passed. 82 unit-test executions, 0 failures. Lint: 0 errors, 44 warnings, 5 hints. |
| 2026-12-05 | `dc85f01` | API 26 and 35 emulators, signed release APK | Clean install, scripted save, restart, reopen | Passed on both. |
| 2026-12-05 | `dc85f01` | API 35 emulator, APK downloaded from the release | SHA-256, signer, version, clean install, same smoke | Passed. |
| 2026-12-05 | `5ce3e6b` | Windows, JDK 21 | `gradlew :app:testDebugUnitTest --tests com.peterish8.rosit.features.updates.*` | Passed. Version order, release names, checksum parsing, notes, sizes, dates, file digest, release JSON and HTTPS-only asset rules. |
| 2026-12-05 | `5ce3e6b` | Windows, JDK 21 | `gradlew :app:testDebugUnitTest :app:lintDebug` | Passed. 57 unit-test executions, 0 failures; lint 0 errors, 64 warnings, 7 hints. |
| 2026-12-05 | `5ce3e6b` | Windows, JDK 21 | `gradlew :app:assembleRelease` and test-signer `apksigner` | Built minified release, signed for install, checksum `c624d0cd697244977e7f71369325d49c81061fff50d60481911558222f5ba8af`, published as `v1.1.0`. |
| 2026-12-05 | `5ce3e6b` | API 26 emulator, v1.1.0 release APK over the debug build | Settings → App updates, hold to sort, remove from bucket, trash and restore | Card showed 1.1.0 (2); the check reached GitHub and said up to date. Hold to sort, remove from a bucket, trash and restore passed. |
| 2026-12-05 | `5ce3e6b` | API 26 emulator, second update check | Settings → App updates → Check again | GitHub's unnamed rate limit refused the request; the card said "GitHub is busy on this network". Download, checksum, signer and installer paths were not exercised. |

## UX and accessibility review

Use one row per major flow and attach evidence. Score the 25 applicable checklist items as passed, failed, or awaiting evidence. Report the passed count, applicable count, and any inapplicable items with a reason. Keep source-only findings separate from automated semantics checks and observed TalkBack behavior.

| Flow | Build and device | Passed / applicable | Findings and evidence gaps |
| --- | --- | --- | --- |
| Dear You to durable save | Candidate debug, API 35 emulator | 6 / 25, 0 inapplicable | Observed passes 1, 2, 3, 4, 15, 20. Permission, error, assistive, locale, and hardware paths still need evidence. |
| Skip to usable Home | Candidate debug, API 35 emulator | 5 / 25, 0 inapplicable | Observed passes 1, 2, 3, 7, 12. Instrumentation found all four destinations and the empty Home capture action. |
| Capture/import and retry | Candidate debug, API 35 emulator | 2 / 25, 0 inapplicable | Automated passes 15 and 20 for a note and stored photo. Real cross-app shares, partial retries, and picker denial need an independent runtime pass. |
| Notes, search, and revisit | Candidate debug, API 35 emulator | 6 / 25, 0 inapplicable | Observed passes 1, 2, 3, 4, 15, 24. The note reopened after two restarts. Trash confirmed the action and provided recovery. Search coverage is at the repository level. |
| Lock, backup, and restore | Candidate debug and JVM tests | 2 / 25, 0 inapplicable | Automated passes 15 and 22 for encrypted backup round trip and invalid credentials. Native unlock, idle relock, and the complete UI restore route await device execution. |
| Keepsakes and reminders | Candidate source and JVM tests | 0 / 25, 0 inapplicable | Eligibility and exclusions have automated coverage. Export sharing, notification permission and taps, widget, and background recap behavior await runtime evidence. |

## Performance record

Measure on a named device with build type, OS, dataset/library size, cold or warm state, sample count, median and tail latency, and frame timing where applicable. Targets in `.planning/docs/PERFORMANCE_BUDGET.md` are hypotheses until measured.

| Interaction | Device / OS / build | Dataset and state | Samples | Measurement | Target | Result |
| --- | --- | --- | --- | --- | --- | --- |
| First durable save | API 35 x86_64 emulator, candidate debug | Clean app data, one typed note | 1 | 24.7 s from Welcome screenshot to durable receipt screenshot, including ADB and UI dump time | <30 seconds shortest path | Scripted sample only. Human activation and persistence latency are unmeasured. |
| Cached bucket open | | | | | <200 ms | Pending |
| Typical note save | | | | | <150 ms | Pending |
| Local search | | | | | <200 ms | Pending |
| Import / photo view | | | | | Responsive progress / frame timing | Pending |

## Release artifact record

Fill these fields only after testing the artifact built from the selected source commit. Never put signing credentials or key material in this document.

- Source commit: `dc85f013b8f48c5482e76dbae9a7777dc259e99a` (tag `v1.0.0`)
- Package ID: `com.peterish8.rosit`
- Version name and code: 1.0.0 (1)
- Artifact path or release URL: https://github.com/peterish8/rosit/releases/tag/v1.0.0
- APK SHA-256: `0b79b8b951c6cbd0c9cd1253f1c4e23f7b0935f01ca393187fb91b96c7c550f3`
- Signer certificate SHA-256: `68d6c0aa366ce74dfa88391486bd945462f791f17398584c94b251748c4b30f2`
- Install/upgrade and save/reopen smoke: clean install passed. No earlier release exists, so upgrade is untested.
- Downloaded asset matches tested APK: yes. After the repository was made public, anonymous requests to the versioned and latest links returned the APK with the same SHA-256.
- Open limitations: no physical device; TalkBack, performance budgets and the 25-point UX review are incomplete; notifications, widget, background recaps, export sharing, cross-app drop and pre-v5 Room migrations are unverified.
