# rosit

**Wordmark** `rosit`

**Tagline** Little things, forever.

rosit is a private Android scrapbook for photographs, notes, voice memories, and the people and stories behind them. Someone should be able to save a real memory in seconds and organize it when they have time. The app gradually adapts to preferences they share and memories they choose to save.

## Product direction

- **Cherry Letters** uses editorial typography, warm paper, cherry accents, and the Midnight Letters dark theme.
- **Dear You** opens like a personal letter and takes the user straight to real capture. After the first durable save, optional interests shape starter buckets. Learn greetings and capture preferences progressively.
- **Little Keepsakes** is the original illustration family, anchored by a six-petal flower.
- **Soft Physics** connects visible feedback to actions. Motion is interruptible, respects reduced motion, and confirms saves only after persistence succeeds.
- The four primary destinations are Home, Buckets, Diary, and Keepsakes. The centre Add action opens quick capture for camera, photo import, voice, and notes as those capabilities ship.

## Product constraints

- Core personal capture, browsing, search, and organization work offline and do not require an account. Sharing is a separate opt-in capability under development and requires Google sign-in.
- Personal memories remain on the device unless the user explicitly selects content for a shared bucket. Shared content and membership metadata use direct Google ID-token authentication with Convex, a Cloudflare Worker as the private media gateway, and private Backblaze storage. The app also checks its public GitHub release for updates when requested. Sharing is not yet enabled in a release build.
- A title, person, tag, and bucket are optional at save time. Personal libraries contain the user's real content. Demo fixtures belong in debug builds and previews.
- Use contextual platform permissions. Private content stays out of logs, default lock-screen previews, and widgets unless explicitly enabled. Hidden content is excluded from resurfacing and suggestions.
- Use deterministic local rules for personalization first. Optional device models require capability checks and a demonstrated benefit. Off-device speech processing requires disclosure and explicit consent, subject to the initial release constraint above.
- Never silently modify, delete, or upload a memory. Suggestions must be explainable, dismissible, and grounded in saved content or explicit preferences.

## Delivery baseline

Native Kotlin and Jetpack Compose with a customized Material 3 theme. Use Navigation Compose, immutable ViewModel state, coroutines, Room, DataStore, and app-private media files. Phase 0 will validate toolchain versions and API 26 as the proposed minimum. Add platform integrations as their phases need them.

The first implementation milestone is **Welcome → save a real memory → confirmed save → optional personalization → reopen the memory from Home**. Capture begins before profile questions. Keep Skip and optional native lock setup reachable from the start.

## UX planning documents

- [Design principles](docs/DESIGN_PRINCIPLES.md) and [25-point feature review](docs/UX_QUALITY_CHECKLIST.md)
- [Dear You onboarding](docs/ONBOARDING.md) and [Soft Physics motion](docs/MOTION_SPEC.md)
- [Accessibility and contrast](docs/ACCESSIBILITY.md) and [performance budget](docs/PERFORMANCE_BUDGET.md)
- [Roadmap](ROADMAP.md) and [requirements](REQUIREMENTS.md) for phase assignments and acceptance

The original engineering brief is the supplied `pasted-text.txt`. The later 15-rule UX brief governs the first-run sequence, disclosure, functional labels, and performance verification.
