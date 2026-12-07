# Android update releases

Every push to `main` runs `.github/workflows/release.yml`. It chooses the next version above the latest GitHub release, builds and signs the release APK, creates a `vX.Y.Z` tag, and publishes `rosit.apk` plus `rosit.apk.sha256`. Settings checks the latest GitHub release and offers that APK when its version code is newer.

The workflow intentionally stops before building if its release credentials or shared service URLs are missing. Configure these repository **Actions secrets**:

- `ANDROID_KEYSTORE_BASE64`: base64 of the JKS/PKCS12 keystore that signed the existing installed release.
- `ANDROID_STORE_PASSWORD`
- `ANDROID_KEY_PASSWORD`
- `ANDROID_KEY_ALIAS`

Configure these repository **Actions variables**:

- `SHARED_CONVEX_URL`: HTTPS Convex deployment URL.
- `SHARED_WORKER_URL`: HTTPS media gateway URL backed by the private Backblaze B2 bucket.

For the first test release, these variables currently point to the development Convex deployment and development Worker. This lets the app exercise the existing test backend; it is not a production service configuration. Change both variables to the production deployment before a public production release.

The signing key must match the certificate of the installed app or Android will reject the update. Do not generate a replacement key for an existing installation. The shared service variables are embedded in the APK, so use only intended client-facing service origins; storage credentials belong only in the backend gateway, never in GitHub variables or the app.

The workflow also supports `workflow_dispatch` to publish the next version after configuration is complete.
