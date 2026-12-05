# Project state

- **Status** · The specifications and legacy HTML walkthrough are checkpointed. Native implementation is underway under the approved product name `rosit`.
- **Current phase** · [00 · Art direction](phases/00-art-direction/PLAN.md).
- **Workspace baseline** · The project contained planning files, the HTML walkthrough, and an ignored `graft` cache. Git was initialized on `main` and the supplied files were checkpointed at `d2f017b`.
- **Toolchain baseline** · Windows has Android Studio's Java 21 runtime, standalone ADB, and Hyper-V. The SDK and emulator files were missing at audit time. No connected Android device was visible in ADB. SDK installation is underway.
- **Release destination** · `peterish8/rosit` is absent under the verified GitHub account. Creation awaits the repository visibility decision.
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
