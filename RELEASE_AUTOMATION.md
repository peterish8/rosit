# Android update releases

Every push to `main` runs `.github/workflows/release.yml`. It chooses the next version above the latest GitHub release, builds and signs the release APK, creates a `vX.Y.Z` tag, and publishes `rosit.apk` plus `rosit.apk.sha256`. Settings checks the latest GitHub release and offers that APK when its version code is newer.

The workflow intentionally stops before building if its release credentials or shared service URLs are missing. Configure these repository **Actions secrets**:

- `ANDROID_KEYSTORE_BASE64`: base64 of rosit's dedicated JKS/PKCS12 release keystore.
- `ANDROID_STORE_PASSWORD`
- `ANDROID_KEY_PASSWORD`
- `ANDROID_KEY_ALIAS`

Configure these repository **Actions variables**:

- `SHARED_CONVEX_URL`: HTTPS Convex deployment URL.
- `SHARED_WORKER_URL`: HTTPS media gateway URL backed by the private Backblaze B2 bucket.

For the first test release, these variables currently point to the development Convex deployment and development Worker. This lets the app exercise the existing test backend; it is not a production service configuration. Change both variables to the production deployment before a public production release.

Keep one rosit keystore and use it for every release. Do not use another app's keystore. The original 1.1 signing key is not available in this checkout or in the repository's Actions secrets; using a new dedicated key means Android will reject an in-place update over 1.1. Before removing 1.1, export its encrypted library backup from Settings, save the `.rosit` file and recovery password, then install the new release fresh and restore that backup. Keep a protected copy of the new keystore outside GitHub as well as the Actions secrets. The shared service variables are embedded in the APK, so use only intended client-facing service origins; storage credentials belong only in the backend gateway, never in GitHub variables or the app.

The workflow also supports `workflow_dispatch` to publish the next version after configuration is complete.
