# rosit technical requirements

| ID | Requirement | Verification |
| --- | --- | --- |
| TR-01 | Support Android API 26 and newer. Use SDK 36 for compilation and targeting, JDK 21 in CI and JVM target 17. | Run build and lint. Run instrumentation on API 26 and 35. Review release tooling against the Gradle configuration. |
| TR-02 | Keep personal capture, organization and search available offline. Commit before showing a save receipt and retain staged media for retry. | JVM repository tests and emulator capture, reopen and upgrade checks. |
| TR-03 | Preserve Room data on supported schema upgrades. Recover personal records, drafts and media from portable password-protected archives. | Room migration tests, archive v1/v2 fixtures, signed APK upgrade, and folder-provider restore after a fresh install. |
| TR-04 | Gate private UI when App lock is enabled. Request camera, microphone, notifications and folder access in context. | Verify denial and picker return. Check that switching apps retains the session and screen-off or a new process requires authentication. |
| TR-05 | Require verified identity and current membership for shared data and media. Keep B2 credentials and the gateway secret server-side. Keep account-scoped cached content and upload work separate. | Backend integration cases and a signed two-account test that covers join, revocation, expiry, account switch and offline/reconnect. |
| TR-06 | Bound shared upload size, daily reservations, and orphan sweeps. Use stable operation IDs and validate body digest before gateway completion. | Backend typecheck, quota and retry tests, plus live two-account transfers and a scheduled synthetic cleanup. |
| TR-07 | Build a minified, non-debuggable APK with the original production signer. Validate package ID and version; distribute a SHA-256 checksum with the APK. | GitHub Actions candidate build, signing certificate and checksum inspection, and same-signer upgrade. Exercise the Settings updater before release. |
| TR-08 | Give users accessible labels, focus order, reduced motion, and useful recovery. Measure the existing performance budgets. | Review the 25-point checklist, run TalkBack and large-text checks on device, and record data size, latency and frame timing. |

## Configuration

| Surface | Inputs |
| --- | --- |
| Android release build | `SHARED_CONVEX_URL` and `SHARED_WORKER_URL`, or Gradle properties `sharedConvexUrl` and `sharedWorkerUrl`. Both must be present to enable shared buckets. Google credential audience is supplied by `GOOGLE_WEB_CLIENT_ID` or `googleWebClientId`, with a repository default. |
| Cloudflare Worker | `CONVEX_URL`, `B2_ENDPOINT`, `B2_BUCKET`, `B2_REGION`; secrets `B2_KEY_ID`, `B2_APPLICATION_KEY`, and `MEDIA_GATEWAY_SECRET`. Use a bucket-scoped key. |
| Convex | Google issuer and web client audience in the auth configuration. The `MEDIA_GATEWAY_SECRET` must match the Worker for upload completion and orphan sweeps. |
| GitHub Actions production release | Original keystore and credentials in Actions secrets; expected signer digest and production origins in Actions variables. |

## Verification commands

From the repository root on Windows with JDK 21 and the Android SDK installed:

```powershell
./gradlew.bat :app:lintRelease :app:testReleaseUnitTest :app:assembleRelease
./gradlew.bat :app:connectedDebugAndroidTest
```

From `backend`:

```sh
npm ci
npm run typecheck
npm test
npm audit --omit=dev
```

A local release assembly can be unsigned. Before shipping online sharing, verify the signed candidate against production with two independently authenticated users, verify scheduled cleanup, and record physical-device checks separately from emulator or source evidence.

[Release setup](../RELEASE_AUTOMATION.md) · [Backend operations](../backend/README.md) · [Release verification](release/VERIFICATION.md) · [Performance budget](../.planning/docs/PERFORMANCE_BUDGET.md)
