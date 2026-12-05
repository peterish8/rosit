# Phase 01 · First-run experience

**Requires** 00  
**Covers** RUN-01, RUN-02

## Work

1. Follow the [Dear You flow](../../docs/ONBOARDING.md). Open with the illustrated envelope and “Some moments deserve to stay.” Keep Get started, Skip, and the optional App lock entry available without waiting for motion.
2. Open real capture immediately. Offer Android Photo Picker, short notes, and basic local voice recording on supported devices. Request permissions in context and offer a usable fallback. Use Room, DataStore, and private media storage on the production path that Phase 02 extends.
3. Keep optional OS-backed app lock reachable before capture. Handle unsupported or unenrolled devices and cancellation. Gate private content before rendering when lock is enabled.
4. Show the saved memory after durable persistence. Store progress, drafts, and the save receipt so a retry or relaunch restores the right state without duplicating a memory.
5. Offer optional interests and editable starter buckets after the save, then reveal Home. Skipping opens a useful Home immediately. Learn preferred name, capture preference, and reminders later in relevant contexts.

## Acceptance

- A fresh install reaches capture without a questionnaire or skips to a usable Home. Optional interests visibly affect starter buckets and future suggestions without refiling the first memory.
- A real photo or note survives relaunch and can be reopened from Home. Saving works with no title or bucket. Recoverable failures retain input, and interruption immediately after commit shows the existing receipt.
- The full journey works with large fonts, TalkBack, and reduced motion. Measure elapsed time from interactive Welcome to first durable save against the under-30-second shortest-path target and time the skip route separately.
- Supported native unlock succeeds, while cancellation and unsupported devices resolve without showing locked content.
