# rosit

**Little things, forever.** rosit is a private, local-first scrapbook for photographs, voice notes, conversations, and ordinary moments worth keeping. It is a Kotlin and Jetpack Compose Android app.

## Project status

Release engineering is in progress. This repository does not yet provide a verified downloadable APK. The release checklist records what has and has not been tested; passing source checks alone does not establish an installable release.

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
