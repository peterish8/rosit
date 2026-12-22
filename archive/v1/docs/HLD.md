# rosit high-level design

rosit has a local Android library and a separate opt-in collaboration path. Personal captures remain usable without the backend or a Google account.

```mermaid
flowchart LR
    User[Android user] --> UI[Compose navigation and screens]
    UI --> Local[Local library and capture]
    Local --> Room[Room records and drafts]
    Local --> Files[App-private photos and audio]
    Room --> Archive[Encrypted archive]
    Files --> Archive
    Archive --> Folder[User-selected Android folder or file]
    UI --> Shared[Shared buckets]
    Shared --> Google[Google Credential Manager sign-in]
    Shared --> Convex[Convex membership and metadata]
    Shared --> Worker[Cloudflare media gateway]
    Worker --> Convex
    Worker --> B2[Private Backblaze B2]
    UI --> Releases[GitHub Releases and Android installer]
```

| Area | Ownership and data flow |
| --- | --- |
| Android UI | Compose, navigation, lifecycle state and device entry points. The app lock gates private routes when enabled. |
| Personal library | Repository code commits Room records and coordinates staged files. Media bytes live in app-private storage. Local rules drive suggestions and eligibility for keepsakes. |
| Portable recovery | The backup module captures a consistent local snapshot and encrypts the archive. Android’s Storage Access Framework grants file or folder access. WorkManager schedules rolling folder backups. |
| Shared identity | Android obtains a Google ID token through Credential Manager. Convex verifies it and uses the verified identity for membership and authorship. Android holds the short-lived token in Keystore-protected storage. |
| Shared metadata | Convex stores buckets, participants, hashed invites, contributions, quotas, and upload state. Android explicitly queries the backend and keeps bounded metadata snapshots and pending operations locally. |
| Shared media | The Worker checks current membership through Convex, verifies upload size and digest, and reads or writes private B2 objects. There are no public object URLs. The Worker also processes orphan cleanup. |
| Distribution | The APK and checksum are GitHub release assets. A manual production workflow signs, verifies and uploads a candidate. Publication is an explicit workflow option with backend reachability checks. |

Android’s explicit online routes include shared buckets and update checks. Memory Whisper can use the installed speech service if an on-device recognizer is unavailable. Archive export through a user-selected provider follows that provider’s storage behavior.

Debug builds use development cloud origins. Release builds use configured origins. Production Convex and the media gateway are deployed with a scoped credential for private B2 storage. The services rejected anonymous requests. Authenticated sharing and scheduled cleanup still need live validation.

[Low-level design](LLD.md) · [Platform stack](TECH_STACK.md) · [Production evidence](release/VERIFICATION.md#production-audit-2026-12-07)
