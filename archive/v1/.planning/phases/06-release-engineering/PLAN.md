# Phase 06 · Release engineering

**Requires** 05  
**Covers** REL-01, REL-02

## Work

1. Run repository, migration, integration, Compose UI, and lifecycle tests. Cover first launch, skip and resume, real persistence, import, voice fallback, lock gating, search, trash, and encrypted backup restore. Use deterministic providers in tests and verify release builds exclude debug bypasses and demo data.
2. Review privacy and accessibility across flows. Confirm TalkBack traversal, focus, contrast, keyboard and back behavior, large fonts, minimum targets, reduced motion, and long or mixed Tamil and English text. Test permissions, locked entry points, credential changes, and authenticated backup failures.
3. Measure startup, large-library scrolling, album navigation, and photo viewing with Macrobenchmark and frame timing. Verify the [performance budget](../../docs/PERFORMANCE_BUDGET.md) for cached bucket opens, note saves, imports, and local search. Verify Baseline Profiles and check resource release, storage pressure, and compatibility on representative devices.
4. Set up GitHub Actions for build, lint, and tests. Produce and install a debug APK and prepare release packaging with approved signing credentials when available.
5. Complete README and AGENTS.md. Update docs covering product, design and references, onboarding, motion, illustration, architecture, privacy, intelligence, testing, craftsmanship, and roadmap. Record commands, device matrix, artifacts, limitations, and release risks.

## Acceptance

- Build, lint, tests, and CI results are recorded. Complete the [25-point UX review](../../docs/UX_QUALITY_CHECKLIST.md) for major flows. Document which scenarios were inspected in source, automated, exercised on an emulator, or verified on a physical device.
- An installable APK is verified with a clean install and the main Dear You-to-memory flow. Capture screenshots or recordings of completed interactions when available.
- Publish measured performance results with device and build context. Document release signing or verification gaps and any open defects before marking the phase complete.
