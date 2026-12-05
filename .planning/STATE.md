# Project state

- **Status** · The specifications and legacy HTML walkthrough are checkpointed. Native implementation is underway under the approved product name `rosit`.
- **Current phases** · [00 · Art direction](phases/00-art-direction/PLAN.md) awaits build and emulator verification. [01 · First-run experience](phases/01-first-run-experience/PLAN.md) and [02 · Functional foundation](phases/02-functional-foundation/PLAN.md) are being integrated. [03 · Contextual intelligence](phases/03-contextual-intelligence/PLAN.md) and [04 · Signature craftsmanship](phases/04-signature-craftsmanship/PLAN.md) have started as separate feature modules.
- **Workspace baseline** · The project contained planning files, the HTML walkthrough, and an ignored `graft` cache. Git was initialized on `main` and the supplied files were checkpointed at `d2f017b`.
- **Toolchain baseline** · Gradle 8.14.3 runs on Android Studio's Java 21 runtime. SDK Platform 36, Android Build Tools 35.0.0, ADB, and a WHPX-capable emulator are installed. No physical device was attached at audit time.
- **Emulator baseline** · The disposable `rosit-api35` AVD reached `sys.boot_completed=1` on Android 15 (API 35), serial `emulator-5578`. The Android 8.0 (API 26) AVD is configured and awaiting its own test run. App runtime evidence is pending.
- **Release signer** · A locally reusable Android signing key is stored outside the checkout with a Windows user-protected credential. No APK has been signed or published.
- **Release destination** · The private `peterish8/rosit` repository is created and configured as `origin`. The account has push access. The first validated source push is pending.
- **Storage implementation** · Room v6, durable save receipts, draft recovery, private media staging, inbound share URI validation, and authenticated portable backup are in the workspace. The v6 Room schema has been generated.
- **Intermediate build evidence** · A debug APK exists with package `com.peterish8.rosit`, version `1.0.0` (1), and minimum API 26. The current seven Gradle unit test reports record 34 passes, including 9 keepsake rules and 2 keepsake storage tests. These results do not cover the finished navigation and release configuration.
- **Feature integration** · The Keepsakes route is registered in the gated app shell. The current debug build packages the camera and notification permissions. Runtime checks for these routes, shared-element expansion, album gestures, backup/restore of resurfacing exclusions, and physical-device validation are open.
- **Hosted checks** · The workflow defines build, lint, unit tests and release assembly, plus API 26 and 35 instrumentation. All five pinned action manifests resolve from their referenced GitHub commits. The workflow still needs an actual run on the pushed source.
- **Next action** · Generate and check the Room v6 schema, run the build and tests, and verify Dear You, app lock, Smart Drop, and persistence through the normal app entry points.

## Open validations

| Validation | Phase |
| --- | --- |
| Android toolchain, API 26 baseline, and emulator or device availability | 00 |
| Dear You time to first durable memory, under-30-second target on the shortest path, and a separately timed skip path | 01 |
| Share URI lifetimes, cross-app drop, and sharesheet shortcut feasibility | 02 |
| On-device speech availability, English and Tamil, recognition hints, and audio capture compatibility | 03 |
| Physical haptic feedback, camera lifecycle, and gesture behavior | 04 |
| Device matrix, 25-point UX review evidence, performance budget measurements, and APK installation | 06 |

## Evidence

The phase plans follow the original product brief and the 15-rule UX update. The current HTML walkthrough reflects the previous onboarding sequence. Android build, test, device, activation, and release evidence are pending.
