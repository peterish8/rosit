# rosit low-level design

## Android source map

| Package | Primary responsibilities |
| --- | --- |
| `ui` | `RositRoot` and `LockGate` govern navigation and access. The editor and library ViewModels coordinate capture, persistence and reads. `ShareActivity` handles Smart Drop. |
| `data` | `MemoryRepository` coordinates Room and media writes. `PrivateMediaStore` stages, promotes and reconciles files. `EncryptedBackup`, `BackupArchive` and `LibraryFolderBackup` own portable recovery. |
| `features` | Sharing, updates, local suggestions and speech, camera and photo viewing, and keepsakes. |
| `design` | Reusable Cherry Letters components, typography, tokens, haptics and motion. |

[Android source](../app/src/main/java/com/peterish8/rosit) · [Manifest](../app/src/main/AndroidManifest.xml)

## Local memory and archive

Room schema v7 includes memories, assets, buckets, people, tags, join tables, drafts, save receipts, import batches and items, settings, and account-scoped shared cache. Migrations are defined from 1→2 through 6→7. The released-APK upgrade smoke and migration tests provide separate evidence.

1. Capture or import stages a file in private storage and computes its SHA-256. Asset records deduplicate by digest.
2. `MemoryRepository` coordinates media promotion and a Room transaction. It retains the staged files until commit. A stable client save ID identifies the receipt so a repeated save can resolve to an existing result.
3. Export snapshots the library and copies referenced media into an archive. The v2 envelope uses password-derived AES-GCM with bounded records and an authenticated terminator. The reader still supports v1 archives.
4. Restore verifies the archive and its media references before committing rows. It can merge or replace the library. Rollback removes newly installed files only when the database transaction did not commit. Folder recovery reuses the archive and keeps up to three managed copies after a successful write.

[Room schema and migrations](../app/src/main/java/com/peterish8/rosit/data/RositDatabase.kt) · [Portable archive implementation](../app/src/main/java/com/peterish8/rosit/data/BackupArchive.kt) · [Folder recovery](../app/src/main/java/com/peterish8/rosit/data/LibraryFolderBackup.kt)

## Shared identity, metadata and upload state

- `SharedAccount` obtains Google ID tokens; `GoogleSessionStore` protects them with Android Keystore and checks the expected Google subject for each caller. The background queue can wait for network access. Expired sessions need interactive sign-in.
- `SharedService` calls typed operations through `SharedBackend` over Convex HTTP JSON. The service provides cursor-based pages. The Room cache keys each snapshot by account and lookup key and stores at most 30 items per snapshot.
- The owner can create invitations and remove members. Non-owners can leave. Invitation acceptance is explicit; the server stores a hash, expires invitations after seven days, and limits them to one acceptance. Convex derives authorship from the verified identity.
- The app saves selected notes or files in app-private storage and schedules WorkManager. Stable operation IDs bind retries to the selected content and account.

```mermaid
sequenceDiagram
    participant A as Android upload worker
    participant C as Convex
    participant G as Media gateway
    participant B as Private B2
    A->>C: media:prepare with bucket, type, size, SHA-256 and operation ID
    C-->>A: Media ID
    A->>G: PUT /media/{mediaId} with Google bearer token
    G->>C: media:authorize
    G->>B: Store verified bytes
    G->>C: media:complete with gateway secret
    G-->>A: Upload accepted
    A->>C: contributions:addMedia with operation ID
```

Shared media is limited to 20 MiB per file, 100 new reservations per bucket per UTC day, and 512 MiB reserved per bucket per UTC day. Idempotent retries reuse their original reservation. The Worker serves `GET /media/{mediaId}` only after a current membership check. An upload stored before a lost confirmation can be recovered through the B2 HEAD path; concurrent first uploads may still create identical B2 object versions.

The scheduled handler retires incomplete and unattached reservations after seven days and waits another 24 hours before sweeping versions. It processes at most 10 candidates per trigger. Failed and incomplete sweeps are deferred by one hour; completed sweeps can repeat daily up to seven times. The Wrangler configuration declares a 15-minute schedule.

[Convex tables and indexes](../backend/convex/schema.ts) · [Media gateway](../backend/worker/index.ts) · [Cleanup rules](../backend/convex/cleanup.ts) · [Worker cleanup loop](../backend/worker/cleanup-runner.ts)

## Updates

The Settings updater reads the latest published GitHub release on request. It downloads to app cache, checks the size when available and validates the advertised checksum, then compares package ID, newer version code and signing certificate. A dedicated FileProvider hands the verified file to Android’s installer. A different signing certificate requires a fresh install and backup recovery.

[Updater implementation](../app/src/main/java/com/peterish8/rosit/features/updates/AppUpdates.kt) · [Release workflow](../.github/workflows/release.yml)
