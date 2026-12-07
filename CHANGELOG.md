# Changelog

Notable changes to Rosit are recorded here.

## 1.3.1 candidate

- Recovered the original production signer and verified the signed APK in GitHub Actions. The candidate is available as a workflow artifact. Public release is pending authenticated production sharing and cleanup checks.
- Preserved staged media when a save fails, made backup exports consistent with the saved library, and added bounded v2 encrypted archives with continued v1 import support.
- Fixed Android folder recovery, bound shared upload retries to the original Google account, and stopped update downloads when an advertised checksum cannot be verified.
- Kept later orphan sweeps moving when a storage cleanup attempt fails. Surfaced actionable errors from the production Convex deployment.

## 1.3.0

- Shared media responses now include stable error codes and request IDs. The Android client maps them to retry, sign-in, access, and refresh guidance without displaying raw backend details.
- Upload retries recover when Backblaze accepted the object but Convex did not confirm it, avoiding another version write for that retry.
- Backblaze endpoint and region configuration now fail closed when they do not match.
- Scheduled cleanup reports safe stage-level failure reasons and keeps failed work eligible for retry.
- Main branch checks now include Convex and Worker typechecking plus backend tests.
- Test release publishing now follows the local signing method; the signed GitHub Actions workflow is manual until a valid dedicated release key is configured.

## 1.2.0

- Added Google sign-in for shared buckets, encrypted token storage, offline shared-content caching, and local recovery improvements.
