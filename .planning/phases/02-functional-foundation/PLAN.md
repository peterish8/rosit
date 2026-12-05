# Phase 02 · Functional foundation

**Requires** 01  
**Covers** LIB-01, LIB-02, LIB-03

## Work

1. Evolve Room with migrations for memories, assets, many-to-many buckets, people and tags, and drafts. Distinguish event date from creation and modification timestamps. Preserve originals through staged writes and transactional metadata, stream SHA-256 for exact duplicates, reconcile interrupted writes, and clean up only unreferenced media. Bound thumbnail caches and run file I/O off the main thread.
2. Complete Home, Buckets, Timeline, and Notes. Give the note editor an optional title, body, and Save note, with metadata under More details and recoverable autosave. Add bucket management and covers, calendar and filters, favourites, and local full-text search. Preserve scroll and filters. Provide distinct remove-from-bucket, trash, restore, and permanent-delete actions.
3. Implement Smart Drop via Android single and multiple share intents. Validate content and grants, copy before temporary access expires, and show recently used buckets, pinned options, and quick-save inbox. Offer relevant suggestions without auto-filing. Restore completed items and recoverable import progress, and ask for re-selection where grants expired. Return to the originating experience. Add in-app drag-and-drop with a tap equivalent and evaluate cross-app drop and sharesheet shortcuts on representative devices.
4. Extend the native lock shell to private share and deep-link routes and expose a common gate for future widget and notification routes. Configure backup exclusions. Implement portable authenticated encrypted backup and validated restore with independent recovery credentials. Document the boundary between OS-protected storage and independently encrypted data.

## Acceptance

- The library works offline. A memory can belong to multiple buckets with one underlying asset, and removing it from a bucket preserves other memberships.
- Verify unchanged user data across Room migrations. Cover duplicate and corrupt files, revoked URIs, low storage, interrupted imports, repeated shares, and partial multi-file failures. Confirm success feedback follows persistence and that a retry leaves already committed items intact.
- The lock gates each available private route. A valid portable backup restores successfully, while corrupted backups, wrong recovery credentials, key invalidation, and cancelled restore leave existing data intact.
