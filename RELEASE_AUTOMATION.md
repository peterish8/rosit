# Android update releases

Pushes to `main` run Android validation. Run **Publish Android update** manually from `main` to build and inspect a production candidate. Enable **Publish the verified production APK to GitHub Releases** after checking the candidate on a device and verifying the production backend.

Use [Latest release](https://github.com/peterish8/rosit/releases/latest) for the current stable build. See the [release verification record](docs/release/VERIFICATION.md) for past signing evidence and outstanding checks. Before publishing Quick Camera, verify successful spoken dictation on a physical phone and check that an in-place production-signed upgrade preserves the seeded library and its unfinished drafts.

Build a test APK from PowerShell at the repository root:

```powershell
./gradlew.bat --no-daemon assembleDebug
Get-FileHash app/build/outputs/apk/debug/app-debug.apk -Algorithm SHA256
```

The test APK is signed by the local Android debug key at `$env:USERPROFILE\.android\debug.keystore`. GitHub releases 1.1.0 through 1.3.0 use that test certificate. The original production key signs v1.0.0 and the production update line. Android requires the installed version and its update to share a signer.

The test build targets development Convex and media Worker deployments. The build embeds the public origins. Keep the B2 application key in the Worker and configure a dedicated private bucket for production.

The app checks the latest GitHub Release from **Settings → App updates**, verifies the published checksum if advertised, and checks the APK signer before opening Android’s installer. To move from the 1.1–1.3 test line to the production signer, export an encrypted library archive from **Settings → Backup and restore**. Keep the `.rosit` file and recovery password, and verify that the archive restores on a spare device before uninstalling the test build.

`.github/workflows/release.yml` reads `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD`, and `ANDROID_KEY_ALIAS` from Actions secrets. It verifies the resulting APK against the `ANDROID_SIGNER_SHA256` repository variable. Set `SHARED_CONVEX_URL` and `SHARED_WORKER_URL` to the production origins, and register the production certificate SHA-1 for the Android OAuth client in the same Google project as the configured web client. Before publication, check sign-in, membership changes, photo and voice playback, the storage cleanup schedule, and an install or upgrade from the resulting APK.
