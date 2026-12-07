# Android update releases

Pushes to `main` run Android validation. The signed-release workflow is manual only because the new Rosit keystore could not be unlocked with the saved password. For the current test line, local debug builds are published to GitHub Releases with a checksum. Keep using the same Windows Android debug keystore for each test update; never copy another app's key or commit signing material.

Build a test APK from PowerShell at the repository root:

```powershell
./gradlew.bat --no-daemon assembleDebug
Get-FileHash app/build/outputs/apk/debug/app-debug.apk -Algorithm SHA256
```

The APK is signed by the local Android debug key at `$env:USERPROFILE\.android\debug.keystore`. Android accepts an update only when its signer matches the installed app. The local debug key is not a production release key and only matches builds signed by this same workstation key. A production release requires a dedicated Rosit key that is known to unlock, has a protected backup, and is used for every production APK.

The latest test configuration targets the development Convex deployment and development media Worker. It is not a production service configuration. The client-facing service origins are embedded in the APK; B2 credentials stay only in the backend Worker. Do not publish B2 keys or Google client secrets.

The app checks the latest GitHub Release from **Settings → App updates** and validates the APK checksum before handing it to Android. Before replacing v1.1 with the new signer, export an encrypted library archive from **Settings → Backup and restore**, save the `.rosit` file and recovery password, install the new test APK fresh, and restore the archive.

`.github/workflows/release.yml` remains available for `workflow_dispatch` after a valid dedicated signing key is configured in GitHub Actions secrets. Configure `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD`, and `ANDROID_KEY_ALIAS`; configure `SHARED_CONVEX_URL` and `SHARED_WORKER_URL` as repository variables only for a release intended to use those origins.
