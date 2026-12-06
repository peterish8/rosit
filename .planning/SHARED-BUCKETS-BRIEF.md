# Shared buckets: collaboration implementation brief

Requested 2026-12-06. The owner explicitly requested multi-person shared buckets with photo, text and voice contributions, using Convex and Cloudflare Workers. This is a new, opt-in cloud capability: existing private memories and local buckets must remain local unless the owner explicitly chooses to share them. The existing project documents describing update-check-only networking must be updated when collaboration is actually integrated.

## Product flow

Create a shared bucket or explicitly share selected content; explain that selected content will be uploaded and visible to its members. Invite multiple people, show pending and accepted participants, allow them to add photos, notes and voice recordings and display author, upload status and reliable errors. Support revocation and leaving; the exact identity and invitation model is pending the owner's answer. Never silently upload a private bucket or expose a shared item's existence outside its authorized members. Existing app lock must protect shared content locally too.

## Architecture direction

Convex owns durable membership, invitation state, shared bucket metadata, contribution metadata and change subscriptions. Cloudflare Workers provide the requested edge-facing integration, subject to a concrete, justified responsibility and independently verified authentication. Choose private file storage and media access only after evaluating revocation, upload limits and access guarantees. Do not expose long-lived bearer media URLs as if they were revocable private access. Authenticate and authorize every bucket operation and media request server-side; do not trust client-supplied user IDs. Avoid a second database or duplicate real-time system.

Keep a local Room cache and durable upload queue for selected shared items. Distinguish pending, uploading, synced, failed and access-revoked states. Use stable operation IDs and idempotent retries; guard concurrent edits and explain conflicts. Protect against expired permissions, lost network, partial uploads, process death, duplicate submissions and member removal mid-upload. Enforce file size, type, membership and quotas on the server, and clean up orphaned uploads. Never promise end-to-end encryption without a designed and tested key-sharing and recovery protocol.

## Decisions and prerequisites

- The join/authentication choice is pending. It determines contributor identity, account recovery, invite link risks, revocation and Android login integration.
- Identify authorized Convex and Cloudflare development resources without creating or deploying production infrastructure implicitly; configure secrets through the appropriate private mechanism.
- Define roles, ownership transfer, removal and deletion semantics, invite expiry/reuse, retention, encryption and media access before shipping.
- Ensure the UI explicitly distinguishes personal local content from shared cloud content and explains upload, member access and network use.

## Verification gates

Use at least two independently authenticated test users and two devices or emulators against a non-production environment. Verify invitation acceptance, unauthorized reads/writes/media access, membership revocation, simultaneous contributions, photo/note/audio upload and playback, duplicate-safe retry, offline/reconnect, process death, removal mid-upload, delete/leave behavior and privacy of local-only memories. Check real device media and lock behavior, schema and backend tests, Android accessibility and existing regression suite. Record what is actually deployed and tested separately from source or mock tests.

Reference: https://docs.convex.dev/client/android/overview and https://docs.convex.dev/file-storage/serve-files. Cloudflare Workers responsibilities and security details require current official documentation before implementation.

## Owner decision: authenticated invitations

On 2026-12-06 the owner chose **sign in and accept an invite**. Bucket membership must be bound to a verified identity, with invite acceptance explicit and author attribution based on server-verified identity. Require membership checks for every metadata and media operation; owner-controlled revocation must prevent future authorized requests, while clearly acknowledging that copies already downloaded cannot be recalled. The identity provider, sign-in UX and deployment configuration still require implementation and verification.

Convex's Android client is documented at https://docs.convex.dev/client/android/overview. Cloudflare documents that R2 presigned URLs are bearer credentials usable until expiry: https://developers.cloudflare.com/r2/api/s3/presigned-urls/. If immediate revocation of subsequent media requests is required, prefer a Worker that checks current membership on each request rather than promising instant revocation of already-issued URLs.

The Convex app connector returned a reauthentication error during initial discovery. No deployment, credentials or backend resources were created.

## Owner decision: Google sign-in through Firebase Authentication

The owner requested a new Firebase project and Firebase Authentication with Google sign-in. Android should use Credential Manager to obtain a Google credential and exchange it with Firebase Auth; sign-in is required only for collaboration. Firebase ID tokens must be refreshed and verified by the backend, including issuer, audience, signature and expiry. Configure and test Convex's supported custom JWT/OIDC integration against the actual Firebase tokens; the Worker must independently validate Firebase identity and check current bucket membership server-side. Never use a client-supplied UID as proof. Exact SDK integration and token refresh require a working end-to-end test.

Firebase project's Android package, SHA-1/SHA-256 signing fingerprints, OAuth web client ID, app configuration and Google provider setup must correspond to the actual debug and release signing keys. Firebase project rosit-shared-memories and its Android app com.peterish8.rosit were created; authentication and SDKs are not yet configured. Sign-out, cancellation, account switching and revoked/expired sessions must preserve local-only content and lock shared cached content appropriately.

Sources: https://firebase.google.com/docs/auth/android/google-signin and https://docs.convex.dev/auth/advanced/custom-jwt.

## Owner decision: Firebase services

The owner explicitly authorized Firebase Authentication with Google sign-in, Firebase Analytics, Firebase Crashlytics and Firebase App Check. These are new networked services and change the previous no-analytics/update-only policy. Revise product privacy disclosures and settings to accurately describe actual collection when implemented. Sign-in remains optional for the personal local library. Provide clear collection controls and make analytics/crash collection default behavior and consent appropriate to the product and applicable requirements; do not assume consent from this engineering authorization.

Do not send memory text, titles, photos, recordings, private bucket names, invitation tokens, email addresses, Firebase ID tokens or other content in analytics event parameters, crash custom keys or logs. Audit automatic SDK collection separately; disable or configure it until the intended privacy behavior is implemented and verified. Firebase Analytics requires its own project configuration and actual reporting verification. Crashlytics needs a test crash on a non-production build and report inspection. Configure App Check with a supported Android attestation provider and development strategy; token verification and enforcement must be added to the actual Convex/Worker endpoints, with rollout and failure behavior tested. App Check does not replace user authentication or per-bucket authorization.

Firebase project and Android app registration exist; no Firebase SDK services have been integrated or verified yet. Do not describe the project as offline-only or claim no analytics after SDKs/networking are enabled; reconcile PROJECT.md, Settings disclosures, README and privacy documentation with the final implementation.

## Cloud setup status

Cloudflare Wrangler OAuth is authenticated. A Convex project `cosmicgenius01/rosit-shared-buckets` was created; no deployment or backend code exists yet. The owner requested Cloudflare agent setup; 24 Cloudflare skills were installed globally. An existing Cloudflare MCP entry is disabled; Wrangler remains available. Do not claim shared buckets work until implementation, authorization and end-to-end tests succeed.
