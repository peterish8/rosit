<div align="center">
  <h1>rosit</h1>
  <p><strong>Little things, forever.</strong><br />A private, local-first scrapbook for the moments you want to keep.</p>
  <img src="docs/assets/rosit-readme-cover.svg" alt="A warm paper scrapbook with a handwritten note, a keepsake flower, and a framed photograph" width="100%" />
  <br />
  <a href="https://github.com/peterish8/rosit/actions/workflows/android.yml"><img alt="Android checks" src="https://github.com/peterish8/rosit/actions/workflows/android.yml/badge.svg?branch=main" /></a>
  <a href="https://github.com/peterish8/rosit/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/peterish8/rosit?display_name=tag&sort=semver&color=A8324B" /></a>
  <img alt="Android API 26 and newer" src="https://img.shields.io/badge/Android-API%2026%2B-6A8B70?logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Compose-7F5AA2?logo=kotlin&logoColor=white" />
</div>

---

## Keep the moments that feel like you

rosit is an Android scrapbook for photographs, voice notes, conversations, and everyday memories. Capture first, add names and organization later, then return to the people and moments you want to remember.

<table>
  <tr>
    <td width="33%"><strong>✍️ Save in a breath</strong><br />Write a note, take a photo, record a voice note, or collect something from another app.</td>
    <td width="33%"><strong>🗂️ Find your way back</strong><br />Browse a diary, search your library, and gather memories into colorful Buckets.</td>
    <td width="33%"><strong>🌸 Make a keepsake</strong><br />Turn a favorite photograph into a postcard and revisit meaningful moments.</td>
  </tr>
  <tr>
    <td><strong>🔒 Keep it personal</strong><br />Your library lives in private app storage. Optional lock and encrypted backups help protect access and recovery.</td>
    <td><strong>📁 Bring your library along</strong><br />Choose a folder for rolling encrypted recovery copies, or export a password-protected archive.</td>
    <td><strong>♡ Share by choice</strong><br />Optional shared spaces let invited people contribute memories together.</td>
  </tr>
</table>

## How Rosit stores memories

Most of the app works offline. Shared spaces are optional and use separate online services. This diagram shows where each part goes:

<p align="center">
  <img src="docs/assets/rosit-data-paths.svg" alt="Diagram of Rosit's local library, encrypted folder backups, and optional shared-space services" width="100%" />
</p>

| Path | What happens |
| --- | --- |
| **Your device** | Notes and library records are stored in Room; photos and recordings live in app-private storage. |
| **Your chosen folder** | Rosit writes rolling encrypted recovery copies. After reinstalling, Android requires you to choose the folder again and enter the recovery password to restore. |
| **Shared spaces** | When you share a memory, Google sign-in identifies your account; Convex handles shared data and access, while the media gateway works with a private Backblaze B2 bucket. |

> **Sharing status.** The v1.3.2 prerelease test APK uses development services. Production Convex and the media gateway are deployed, with a scoped Backblaze key configured. Signed two-account sharing and live cleanup checks are still pending.

### Quick Camera from source

From **Add → Camera**, take several photos, then tap **Done** to review them and add an optional caption. On supported devices, **Dictate** adds editable text using on-device speech recognition. **Save memory** keeps the photos and caption together in one private memory. Enable **Settings → Accessibility → Quick Camera shortcut** to add a Rosit tile to Android Quick Settings. With App lock enabled, switching apps keeps the session open until the phone screen turns off or Rosit starts a new process.

See the [Quick Camera design and test notes](.planning/docs/QUICK_CAMERA.md) for candidate evidence.

### Privacy controls from source

In **Settings → Privacy**, choose **Phone screen lock** or a **Rosit PIN** for App lock. The Rosit PIN has four to six digits and is set separately from your phone's credential. Screenshots start blocked. Changing **Allow screenshots** in either direction requires the Rosit PIN. An app screen that is waiting for unlock always stays protected.

### Moving to a fresh install

The original production signer can upgrade v1.0.0 in place. Moving from the test-signed v1.1.0–v1.3.0 builds to the production signer requires a fresh install. Before uninstalling, use **Settings → Backup and restore** to export a `.rosit` archive and verify you can restore it with its recovery password. Folder recovery requires selecting the same folder again after reinstalling.

## Get Rosit

Get the production-signed APK from [Latest release](https://github.com/peterish8/rosit/releases/latest). Versions 1.1.0 through 1.3.2 are test-signed prereleases. See the [release verification notes](docs/release/VERIFICATION.md) for evidence and open checks. To install an APK, allow installs from your browser or file manager when Android prompts you.

The app supports Android 8.0 (API 26) and newer. **Settings → App updates** checks GitHub Releases on request. GitHub Actions builds and verifies the production APK using the original Rosit signing key.

## Build from source

### Requirements

- JDK 21
- Android SDK Platform 36
- Android SDK Build Tools required by the Android Gradle Plugin

The Gradle wrapper is included. From PowerShell on Windows:

```powershell
./gradlew.bat assembleDebug
./gradlew.bat testDebugUnitTest
./gradlew.bat connectedDebugAndroidTest
```

The Android workflow runs lint, JVM tests, release assembly and instrumentation on API 26 and 35 emulators. The shared backend workflow runs typecheck, tests and a production dependency audit. The manual release workflow builds a signed candidate and can publish it after verification.

### Optional shared backend

Debug builds point to the development Convex deployment and development media gateway. Release builds take `SHARED_CONVEX_URL` and `SHARED_WORKER_URL` from the environment or Gradle properties. The media gateway is backed by a private Backblaze B2 bucket; bucket credentials belong on the server and must never be embedded in the Android app.

See [release automation setup](RELEASE_AUTOMATION.md) before changing release configuration.

## Documentation

- [Product requirements (PRD)](docs/PRD.md) · [requirements index](.planning/REQUIREMENTS.md) · [roadmap](.planning/ROADMAP.md)
- [Tech stack](docs/TECH_STACK.md) · [high-level design (HLD)](docs/HLD.md) · [low-level design (LLD)](docs/LLD.md) · [technical requirements (TRD)](docs/TRD.md)
- [Backend operations](backend/README.md) · [release automation](RELEASE_AUTOMATION.md) · [project state](.planning/STATE.md)
- [Design language](DESIGN.md) · [accessibility](.planning/docs/ACCESSIBILITY.md) · [motion](.planning/docs/MOTION_SPEC.md)
- [Current release status and verification](docs/release/VERIFICATION.md#production-audit-2026-12-07)
- [Historical release evidence](docs/release/VERIFICATION.md#earlier-verification-snapshot)
- [Asset provenance](docs/ASSET_PROVENANCE.md)

Rosit is an evolving project. Emulator checks do not replace physical-device, accessibility, or performance validation; current verification notes call out what has and has not been checked.

## Contributing

Bug reports, product feedback, and focused pull requests are welcome. For larger changes, open an issue first so the product and privacy implications can be discussed. Please follow the [design principles](.planning/docs/DESIGN_PRINCIPLES.md) and include the device/API level and reproduction steps with bug reports.

## License

The repository is public, but it does not currently contain a license file. Reuse and redistribution terms have not been declared yet.

<p align="center"><sub>Made for the little things you never want to lose. 🌸</sub></p>

Quick Camera from the swipe-down tile captures up to 20 new photos without a Rosit PIN. Unlock Rosit to browse existing memories. On Samsung, use Edit in the swipe-down panel to add the tile.
