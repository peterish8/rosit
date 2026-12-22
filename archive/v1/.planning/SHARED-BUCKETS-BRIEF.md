# Shared buckets

Approved on 2026-12-06 as opt-in collaboration for notes, photos and voice recordings. A personal bucket and a shared bucket have separate storage and permissions. The app uploads only content the user explicitly contributes.

## Current flow

1. Sign in with Google, then create a shared bucket or accept an invitation code.
2. The owner generates an invite. Convex stores its hash and allows one acceptance within seven days.
3. Members can read contributions and add notes, photos or voice files. Android keeps pending items in private storage and retries work when the network returns. Expired sessions require sign-in again with the account that queued the upload.
4. Owners can remove members. Non-owners can leave. The backend denies subsequent membership-gated requests when access is removed. Cached snapshots may still be available offline, and the app cannot recall content already copied.

The Android UI supports listing members, loading more results, sharing invite codes, progress and retry states. The source does not implement ownership transfer, account deletion, attached-media deletion, or a live subscription client. Keep those separate from production readiness for the current scope.

## Implemented design

- Credential Manager obtains Google ID tokens. Convex verifies Google identity directly and handles membership, invites, contributions and upload reservations.
- The Worker checks current membership through Convex, streams reads and verifies uploads with a private B2 backend. Access is through the Worker. Scoped storage credentials remain on the server.
- Stable operation IDs support retries. Shared metadata snapshots are scoped by Google subject and show an offline notice when served from cache. Local-only data remains separate from the collaboration queue.
- Gateway cleanup retires incomplete or unattached uploads. See the [low-level design](../docs/LLD.md) for limits, timing and retries.

The original planning discussion considered a Firebase token exchange plus Analytics, Crashlytics and App Check. The implementation uses direct Google OIDC and ships without the Firebase SDK integrations or App Check enforcement.

## Production gates

- Production Convex and the Worker are deployed with a separate private, encrypted B2 bucket. The Worker has its bucket-scoped credential and rejects requests without authentication.
- Verify the production APK’s Google OAuth certificate registration and sign-in. Use two independently authenticated accounts to check invites, note and media contributions, playback, access revocation, retries, offline fallback and signing-account changes.
- Verify a scheduled cleanup run with disposable synthetic data. Keep B2 smoke evidence and an end-to-end scheduled result distinct.
- Verify app lock and accessibility on a physical device. Record actual results in the [release evidence](../docs/release/VERIFICATION.md).

[Product requirements](../docs/PRD.md) · [High-level design](../docs/HLD.md) · [Backend operations](../backend/README.md)
