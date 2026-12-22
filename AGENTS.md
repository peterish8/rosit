# rosit project guidance

- Follow [the product brief](.planning/PROJECT.md), [the visual specification](DESIGN.md), and [the roadmap](.planning/ROADMAP.md) for the current Android scope.
- Implement [Dear You](.planning/docs/ONBOARDING.md) as value-first capture. Keep Skip and optional native privacy protection available early. Place personalization after the first durable save or in relevant later contexts.
- Apply the [15 design principles](.planning/docs/DESIGN_PRINCIPLES.md). Give each screen one clear primary action, keep functional labels direct, and disclose optional details in context.
- Use the [accessibility rules](.planning/docs/ACCESSIBILITY.md), [motion spec](.planning/docs/MOTION_SPEC.md), and [performance budget](.planning/docs/PERFORMANCE_BUDGET.md). Treat targets as hypotheses until measured on a running build.
- Run the [25-point UX review](.planning/docs/UX_QUALITY_CHECKLIST.md) for major flows. Record failures and evidence gaps, fix the highest-impact findings first, and distinguish source, automated, emulator, physical-device, and performance evidence.
- Keep core memory features local-first. See the roadmap for collaboration ideas that require separate product and privacy approval.

## Release and update safety

- When asked for the real app, release, update, APK, or version bump, default to a **production-signed, non-debuggable release** configured with the production Convex and Worker origins. A debug APK, test key, development backend, or locally assembled unsigned APK is not the real release. Never substitute one because it is easier to build.
- Use the original production signing key via the GitHub Actions release workflow. Verify the APK package, version name and code, certificate SHA-256 against the configured production signer, non-debuggable status, and production service configuration. Do not print secrets. The APK and checksum assets must be named `rosit.apk` and `rosit.apk.sha256`; the release title must include the version code and the `v<version>` tag must identify the actual source revision. Verify the latest-release response and uploaded checksums after publication.
- Build and inspect a candidate before publication. Run the relevant automated checks and check production backend reachability. Verify Google sign-in, two-account sharing, upload and playback, and the Settings updater on a suitable device whenever available; state explicitly what was not verified. A successful compile does not prove those flows work. Follow [release automation](RELEASE_AUTOMATION.md) and [verification evidence](docs/release/VERIFICATION.md).
- Never mark a debug/test APK as the latest stable release or present it as a production update. Test APKs need an explicit request, a clearly labeled prerelease, development-service disclosure, and a version that cannot be confused with a production release.
- Android upgrades require the installed and new APK signing certificates to match. Warn when moving between test and production signers; preserve the library, offer encrypted backup and restore, and never uninstall an existing app or clear its data to make a test pass. Do not claim an updater or migration works until it has been exercised.
- Version codes must increase relative to existing builds. Check actual remote tags and releases before choosing a version. Release notes must distinguish changes from verified outcomes and known limitations. Never claim sign-in, sync, media, privacy, or performance works solely because code was changed.

## Product and craft

- Keep [Quick Camera](.planning/docs/QUICK_CAMERA.md) camera-first. The shutter stages each photo in the same local draft. Review, optional on-device dictation, and explicit Save produce one memory. Gate the Android Quick Settings tile on its opt-in preference. The tile opens a private, capture-only activity without a Rosit PIN prompt, with up to 20 new photos and a caption. Keep library and existing drafts behind App lock. Preserve Android device unlock when the phone is locked. Do not bind extra permissions or claim a universal hardware-button shortcut.
- App lock begins locked on a new process and ends an unlocked session on screen-off. Ordinary app switching preserves the unlocked session and current draft. Keep OS unlock protection on Quick Settings launches from the lock screen.
- Keep the **Allow screenshots** setting independent of App lock. Both directions require the separate Rosit PIN, and the lock screen and PIN dialogs always use secure windows. Preserve the selected unlock method across updates. Never log, back up, or export PIN material.

- Shared buckets stay behind the server-checked shared password in `backend/convex/door.ts`. Every new shared function calls `requirePass`. Do not name the feature in ordinary screens or release notes, and never put the password or its hash in the app, Git, logs, or chat.
- Personal memories remain on device unless someone explicitly selects content for sharing. Keep Google sign-in optional and scoped to shared buckets and online letters; do not log tokens, private content, credentials, or sensitive user data. Respect the existing backend approval and separation of development and production.
- Keep onboarding immersive, uncluttered, and useful: show the app rather than a miniature phone inside the screen, keep Get started, Skip, restore, and optional app lock reachable, and lead to a first real save before personalization. Keep explanatory copy truthful and concise.
- Use Cherry Letters: warm paper, cherry shades, readable editorial type, and restrained scrapbook details. Prefer compact pill controls where appropriate while keeping at least 48 dp touch targets, system text scaling, focus states, both themes, and legibility. Do not hide functional labels or remove accessibility to make a layout fit.
- Motion should communicate an action or meaningful transition. Keep controls responsive and motion interruptible; honor reduced motion and use a static equivalent. Confirm a save only after persistence. Avoid perpetual decorative motion, excessive effects, layout shifts, and duplicate feedback.
- For meaningful UI work, inspect real rendered screens and states at small widths and large text, including errors, loading, empty, and success states. Record emulator, physical-device, TalkBack, reduced-motion, and performance evidence separately; do not present unperformed checks as passed.
- Preserve unrelated uncommitted files and user data. Avoid AI attribution or co-author bylines in commits, pull requests, issues, and project files. Do not publish or make external changes unless authorized by the user's current task or prior instructions.

## Before you call it done

From the incidents in [docs/lessons.md](docs/lessons.md). Current choices are in [docs/decisions.md](docs/decisions.md); in `rosit-v2`, Last light replaces the Cherry Letters rules above.

- **UI built from an approved prototype:** compare each screen and its motion with the prototype frame by frame before calling it finished.
- **App lock or screenshot changes in `rosit-v2`:** test with the Rosit PIN, with the phone's lock, and with no PIN set. While app lock is on, making a new PIN never counts as permission. Extend `GuardScreensTest`.
- **Links and intents to an exported activity:** they may open a screen, but must not start the microphone or camera without a proof Rosit made itself (see `NightCall.placed`).
- **Before running `release.yml`:** run `testReleaseUnitTest` in `rosit-v2`, not only `testDebugUnitTest`.
- **Evidence for `rosit-v2`:** cite the `release.yml` run. `android.yml` builds only the root app.
