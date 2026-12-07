# Changelog

Notable changes to Rosit are recorded here.

## 1.3.0

- Shared media responses now include stable error codes and request IDs. The Android client maps them to retry, sign-in, access, and refresh guidance without displaying raw backend details.
- Upload retries recover when Backblaze accepted the object but Convex did not confirm it, avoiding another version write for that retry.
- Backblaze endpoint and region configuration now fail closed when they do not match.
- Scheduled cleanup reports safe stage-level failure reasons and keeps failed work eligible for retry.
- Main branch checks now include Convex and Worker typechecking plus backend tests.
- Test release publishing now follows the local signing method; the signed GitHub Actions workflow is manual until a valid dedicated release key is configured.

## 1.2.0

- Added Google sign-in for shared buckets, encrypted token storage, offline shared-content caching, and local recovery improvements.
