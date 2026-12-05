# rosit

**Little things, forever.** rosit is a private, local-first scrapbook for photographs, voice notes, conversations, and ordinary moments worth keeping. It is a Kotlin and Jetpack Compose Android app.

## Project status

**[Download APK](https://github.com/peterish8/rosit/releases/latest/download/rosit.apk)** (Android 8.0 or newer). This repository is private, so the link works only when you are signed in to a GitHub account with access.

[Release 1.0.0](https://github.com/peterish8/rosit/releases/tag/v1.0.0) is verified on API 26 and 35 emulators. It has not been run on a physical device; see the [release verification record](docs/release/VERIFICATION.md) for open checks.

## Build and checks

Requirements: JDK 21, Android SDK Platform 36, and the Android SDK Build Tools required by the Android Gradle Plugin. The Gradle wrapper is included.

```powershell
./gradlew.bat clean lint test assembleRelease
./gradlew.bat connectedDebugAndroidTest
```

On Windows, the local SDK is normally `%LOCALAPPDATA%\Android\Sdk`; CI uses hosted Ubuntu runners. The GitHub Actions workflow runs lint, unit tests, release assembly, and instrumentation on x86_64 emulators for API 26 and 35. `assembleRelease` currently produces an unsigned APK; signing and published release verification are separate steps.

## Product and engineering notes

- [Product brief](.planning/PROJECT.md), [requirements](.planning/REQUIREMENTS.md), and [roadmap](.planning/ROADMAP.md)
- [Visual specification](DESIGN.md) and [design principles](.planning/docs/DESIGN_PRINCIPLES.md)
- [Accessibility](.planning/docs/ACCESSIBILITY.md), [motion](.planning/docs/MOTION_SPEC.md), and [performance budget](.planning/docs/PERFORMANCE_BUDGET.md)
- [Release verification record](docs/release/VERIFICATION.md)

Core memories are designed to remain local. Optional platform capabilities and unmeasured design targets are documented as such; see the phase plans and release verification record for current evidence and limitations.
