# Shared buckets: preliminary UX review

Review date: 2026-12-07. Build: local uncommitted debug build on `62f4a2b` plus sharing work. Device: API 35 emulator, no signed-in Google account, empty personal library. Evidence: entry-flow instrumentation test and visual inspection of the signed-out shared-buckets screen. No physical-device, TalkBack, performance, or signed-in end-to-end evidence was collected.

Full-flow score: **0 / 24 verified; 1 inapplicable**. This is a preliminary evidence audit, not a judgment that all unchecked items fail. Checklist item 23 (suggestions) is inapplicable because this flow has no suggestions. Items 1–22 and 24–25 remain unverified for the complete flow; the entry screen alone shows a single primary action, clear local-versus-shared disclosure, and a readable Cherry Letters layout at the emulator's default size.

- **P0:** No real account has completed the app-to-Worker-to-Backblaze upload and subsequent authorized read. The emulator currently has no Google account.
- **P0:** A release must not use the development services or ship before production configuration, signing, update-install verification, and the remaining security and reliability gates.
- **P1:** Orphan and older B2 file-version cleanup, deletion and durable shared-content cache remain incomplete. A member removed while an upload is in flight can leave an inaccessible object behind.
- **P1:** Signed-in create/join/invite/member removal, queued upload recovery, access revocation, photo viewing, audio playback, lock behavior, and process death need runtime verification.
- **P1:** The failed-upload local-copy removal control is implemented but needs signed-in runtime verification; its copy explicitly says that remote partial objects are not removed.
- **P2:** Check dark mode, narrow windows, large type, Tamil text, TalkBack, reduced motion, keyboard, and the context and wording of errors across the entire signed-in flow.
- **Evidence gap:** Measure latency and frame timing on a representative device and complete the 25-point review against the final release candidate.
