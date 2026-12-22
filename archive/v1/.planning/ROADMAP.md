# rosit roadmap

| Phase | Outcome | Depends on |
| --- | --- | --- |
| [00 · Art direction](phases/00-art-direction/PLAN.md) | Runnable Android baseline and a reviewed Cherry Letters component playground | — |
| [01 · First-run experience](phases/01-first-run-experience/PLAN.md) | Dear You saves a real first memory before optional personalization | 00 |
| [02 · Functional foundation](phases/02-functional-foundation/PLAN.md) | A durable offline library with sharing, search, privacy controls, and backup | 01 |
| [03 · Contextual intelligence](phases/03-contextual-intelligence/PLAN.md) | Relevant prompts and editable voice stories with reliable fallbacks | 02 |
| [04 · Signature craftsmanship](phases/04-signature-craftsmanship/PLAN.md) | Photo Tuck, a shared photo viewer, inline camera, and refined feedback | 03 |
| [05 · Emotional depth](phases/05-emotional-depth/PLAN.md) | Friendship stories, automatic recap drafts, local postcards, and opted-in reminders | 04 |
| [06 · Release engineering](phases/06-release-engineering/PLAN.md) | Verified compatibility, performance, accessibility, CI, and an installable APK | 05 |

## Scope decisions

- Phase 01 uses the production storage path for the first photo and note. Deliver basic voice recording in that slice when supported. Phase 03 adds transcription, the editable Memory Whisper experience, and device-specific recognition fallbacks.
- Phase 01 introduces optional native unlock. Phase 02 extends the same privacy boundary to every private entry point and adds portable backup and restore.
- Android sharing and accessible in-app drop are Phase 02 deliverables. Cross-app drag-and-drop and bucket-specific sharing shortcuts require feasibility evidence before any production commitment.
- Accessibility, privacy, recovery, and tests apply in every phase. Phase 06 verifies these across the completed app and device matrix.
- Local postcard drafting, preview, export, and the Android share sheet fit Phase 05. A local friendship list is the baseline, with a constellation as optional polish.
- Opt-in shared buckets were approved separately. The current scope includes authenticated invitations, member removal and leaving, note and media contributions, and queued retries. Production rollout remains gated on the live sharing checks in the [shared bucket brief](SHARED-BUCKETS-BRIEF.md).

## Phase completion

Check the phase acceptance criteria against persisted data and recovery paths. Use the [25-point review](docs/UX_QUALITY_CHECKLIST.md) for major flows, with the [accessibility rules](docs/ACCESSIBILITY.md) and [performance budget](docs/PERFORMANCE_BUDGET.md). Record compilation, lint, test, and review results. Distinguish source, automated, emulator, physical-device, and measurement evidence. Keep missing evidence visible in [STATE.md](STATE.md).

After each phase, record changes, key decisions, evidence and artifacts, known limitations, and the next priority. Ship an installable debug APK once the build environment supports it.
