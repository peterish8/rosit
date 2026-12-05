# Project state

- **Status** · The specifications and legacy HTML walkthrough are checkpointed. Native implementation is underway under the approved product name `rosit`.
- **Current phase** · [00 · Art direction](phases/00-art-direction/PLAN.md).
- **Workspace baseline** · The project contained planning files, the HTML walkthrough, and an ignored `graft` cache. Git was initialized on `main` and the supplied files were checkpointed at `d2f017b`.
- **Toolchain baseline** · Gradle 8.14.3 runs on Android Studio's Java 21 runtime. SDK Platform 36, Android Build Tools 35.0.0, ADB, and a WHPX-capable emulator are installed. No physical device was attached at audit time.
- **Emulator baseline** · The disposable `rosit-api35` AVD reached `sys.boot_completed=1` on Android 15 (API 35), serial `emulator-5578`. The Android 8.0 (API 26) AVD is configured and awaiting its own test run. App runtime evidence is pending.
- **Release signer** · A locally reusable Android signing key is stored outside the checkout with a Windows user-protected credential. No APK has been signed or published.
- **Release destination** · The private `peterish8/rosit` repository is created and configured as `origin`. The account has push access. The first validated source push is pending.
- **Next action** · Compile and smoke test the native baseline, then integrate the Room-backed capture path.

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
