# Making a release

The order matters. Each step protects memories already on people's phones.

1. **Merge to `main`.** "Android checks" and "Shared backend checks" must pass. Merging publishes nothing.
2. **Choose the version.** `appVersionCode` and `appVersionName` in `app/build.gradle.kts` must be higher than the [latest release](https://github.com/peterish8/rosit/releases/latest). Otherwise the workflow picks the next number itself.
3. **Deploy the server first** if the app needs it. Published versions must keep working.
4. **Build:** `gh workflow run release.yml --ref main -f publish=false`. It lints, tests, builds and signs, then stores three files as an artifact, each with its `.sha256`:
   - `rosit.apk`: works on every phone. This is the one to share, and the only one 2.1.1 and older know.
   - `rosit-arm64-v8a.apk`: small, for newer phones.
   - `rosit-armeabi-v7a.apk`: small, for older phones.

   From 2.2.0 the app picks the small one for its phone. All three belong in every release.
5. **Check all three files:** checksum, package `com.peterish8.rosit`, version, and signer SHA-256 `68d6c0aa366ce74dfa88391486bd945462f791f17398584c94b251748c4b30f2`.
6. **Test the upgrade.** Install the published version, add made-up memories, a draft, a bucket and a lock, then install this file over it. Nothing may be missing.
7. **Publish those same files,** from the folder that holds only them:

   ```powershell
   gh release create v<version> (Get-ChildItem rosit*.apk*).FullName -R peterish8/rosit --target <commit> --title "rosit <version> (<code>)" --notes-file <file> --draft
   ```
   ```powershell
   gh release edit v<version> -R peterish8/rosit --draft=false --latest
   ```

8. **Check what people get.** Download the public file, compare the checksum, and update once through Settings.
9. **Write it down** in [docs/release/VERIFICATION.md](docs/release/VERIFICATION.md), including what was not tested.

Do not run the workflow with `publish=true`. It builds a new file, which would not be the one you tested.

Release notes are shown inside the app. Follow the notes rule for shared features in [AGENTS.md](AGENTS.md).

## What the workflow needs

- Secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD`, `ANDROID_KEY_ALIAS`
- Variables: `ANDROID_SIGNER_SHA256`, `SHARED_CONVEX_URL`, `SHARED_WORKER_URL` (production addresses)

It stops if one is missing, if the addresses are development ones, or if the signer, version or package is wrong. Google sign-in also needs the production certificate's SHA-1 registered for the Android OAuth client.

## Old test versions

1.1.0 to 1.3.2 were signed with a test key. Android refuses to update them to the production app. Export an encrypted backup, check that it restores, and only then reinstall.
