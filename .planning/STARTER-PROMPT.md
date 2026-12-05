# Roshini end-to-end execution prompt

Paste the following into a coding session opened at the Roshini project root. Fill in the GitHub destination if it is not already configured. Choose `public` only if you want to publish the repository and APK publicly.

---

Use the **code2030** skill. Read its `SKILL.md` and apply its delivery and verification guidance. Build, test, and release the complete Roshini Android app through Phases 00–06. Work autonomously through implementation, verification, fixes, and publication. Keep going until the completion criteria below are met or you hit a concrete blocker that requires my access or decision.

- **GitHub destination** `<OWNER>/<REPO>` or the existing verified project remote.
- **Visibility for a new repository** `<public|private>`. Preserve visibility for an existing repository.
- **Distribution** Signed Android APK attached to a versioned GitHub Release, with a direct download link. A public release must download without a GitHub login. A private release only needs to work for an authorized signed-in account.

## Establish the baseline

1. Read `AGENTS.md`, `DESIGN.md`, `.planning/PROJECT.md`, `.planning/REQUIREMENTS.md`, `.planning/ROADMAP.md`, `.planning/STATE.md`, all phase plans, and the UX specs in `.planning/docs/`. The current written specs govern Android behavior. The HTML walkthrough shows an earlier onboarding design.
2. Inspect the actual working directory, instructions, Git state, remote, Android SDK, JDK, Gradle, emulator or device, and GitHub access. Preserve existing work. If this is still a greenfield checkout, initialize Git and a buildable native Kotlin and Compose app with a pinned Gradle wrapper and the project’s chosen SDK baseline. Use device-capability checks for optional Android features.
3. Check the GitHub owner, repository, and visibility before any push or publication. Create the named repository if authorized and absent. If the destination, visibility for a new repository, account access, or durable signing access is missing, keep doing independent local work and ask once for what is needed. Use the available private credential flow for secrets. Keep credentials, signing keys, local SDK paths, test media, and private data outside source control, logs, and release artifacts. Verify which files are staged before the first push.

## Implement the whole app in verified slices

Follow the roadmap’s dependencies. Leave the app runnable after each slice, keep a focused commit history, and update the planning state and evidence as work progresses.

| Phase | Outcome to deliver |
| --- | --- |
| 00 · Art direction | Runnable baseline, Cherry Letters and Midnight Letters, shared components, and debug playground |
| 01 · First-run experience | Welcome → real capture → durable save receipt → optional personalization → Home. Include Skip and optional native app lock available before capture. |
| 02 · Functional foundation | Offline buckets, photo import, Smart Drop, notes, timeline, search, favourites, trash, route locking, and encrypted portable backup and restore |
| 03 · Contextual intelligence | Explainable local suggestions, Story Behind the Photo, and editable Memory Whisper with unsupported-device fallbacks |
| 04 · Signature craftsmanship | Photo Tuck, fullscreen viewer, album gestures, inline camera, and accessible motion and haptics |
| 05 · Emotional depth | Eligible local recaps, friendship stories, quotes, resurfacing, time capsules, local postcards and exports, and scoped opt-in reminders and widgets |
| 06 · Release engineering | Accessibility, security, instrumentation, compatibility, performance, CI, and a signed release verified from GitHub |

Implement approved roadmap requirements and acceptance criteria. Document feasibility results for conditional capabilities. Follow the roadmap boundary for collaboration, cloud sync, and remote delivery. Keep capture local-first, optional metadata out of the critical path, and lock enabled private data before rendering. Preserve recoverable drafts and imports across errors and interruption. Include both themes, real empty and failure states, TalkBack labels, large text, reduced motion, and the applicable 25-point UX review.

## Test the final revision and artifact

1. Run the project’s Gradle checks for build, lint, unit tests, Room migrations, and Compose or Android instrumentation. Set up hosted CI for repeatable builds and tests. Tie required checks to the exact final revision that will be tagged. Diagnose failures, fix in scope, and rerun affected checks after the last edit. Record commands, results, device or emulator, and any skipped checks.
2. Exercise the normal Android UI on an emulator or device. Start with fresh data, save a real photo or note through Dear You, reopen it from Home after relaunch, and exercise the skip path. Verify import, search, bucket membership, notes, voice or fallback, trash and restore, lock, backup and restore, and offline behavior. Cover failure and retry, denied permissions, interruption or process death, and recovery. Use disposable fixtures. Run phase-specific checks for the later features through their actual entry points.
3. Test minimum and representative newer Android versions where available. Audit accessibility on a running build. Measure first-save activation and the performance budgets with the prescribed evidence. Report hardware-only checks and actual user timing separately. If device access is missing for a required gate, identify it explicitly and keep the affected gate open.
4. Review the final diff and CI results against the requirements ledger. Build the signed release from the final source revision and verify package ID, version name and code, signer certificate, and SHA-256. Use a stable release signer. If a prior APK exists, test upgrading over it with app data retained. Clean-install the final signed APK and run an actual save and reopen smoke test. Keep a debug APK identified as a test artifact if release signing is blocked.

## Publish and verify GitHub delivery

1. Push the verified source to the authorized GitHub repository using its existing branch rules. If a protected branch requires a PR, follow its required checks and merge process. Recheck the final merged revision. Never bypass checks, overwrite tags, or force-push to make a release fit.
2. Choose the next version using project conventions and the remote tag history. Confirm the Gradle version matches. Create and push a versioned tag such as `v1.0.0` at the verified commit. Build or retrieve the signed APK produced from that exact commit. Keep a stable local copy named `roshini.apk` and record its absolute path and SHA-256.
3. Create a draft GitHub Release against the verified tag. Attach the installable `roshini.apk` and a SHA-256 checksum file as release assets. Include tested Android versions, key changes, install instructions, and material limitations. Verify the draft’s commit and APK bytes before publishing. For a stable release, mark the actual versioned release as latest and keep the filename `roshini.apk` consistent. Preserve earlier releases and assets for rollback.
4. Verify the actual **versioned** and **latest** download links after publishing, following redirects. On a public repository, test without credentials. On a private repository, verify through an authorized user context and explain the access requirement. Download the asset into a fresh location. Confirm it is an APK, compare its SHA-256 with the tested local artifact, verify the signature and version again, and use the downloaded APK for an install smoke check. The direct URL should start the APK download instead of taking the user to the release page. Verify that latest resolves to this exact APK before sharing that link.

   - Versioned asset template `https://github.com/<OWNER>/<REPO>/releases/download/<TAG>/roshini.apk`
   - Latest asset template `https://github.com/<OWNER>/<REPO>/releases/latest/download/roshini.apk`
   - Release page template `https://github.com/<OWNER>/<REPO>/releases/tag/<TAG>`

5. Put the verified **Download APK** link in the README and release notes as appropriate. Use the latest link in the README and the exact version in the release notes. If the download link is added in a later README-only commit, keep the APK tag on the exact source revision used to build it.

Work through recoverable build, CI, signing, or upload failures within scope. If two attempts provide no new evidence, switch to diagnosis with a discriminating check. Keep the last verified state and release metadata so a new session can resume. A Git tag, passing CI, an APK file on disk, and a downloadable release are separate checks.

## Final delivery

Return these with actual values and clickable links.

- **Download APK** · Verified direct versioned link, plus a verified latest link for a stable release.
- **Local APK** · Absolute path to the tested signed APK.
- **GitHub repository and release** · Repository link, release page, tag, and source commit SHA.
- **APK identity** · Package ID, version, version code, signer fingerprint, and file SHA-256.
- **Verification** · Final CI result, automated checks, emulator or device results, and downloaded-APK installation and smoke result.
- **Open items** · Any material verification gap or blocker, exact impact, and what is needed to close it.

Complete delivery requires the scoped app to pass its release gates and the published download to match the verified, installable APK. If access or a required check is blocked, give the last verified artifact and state what remains pending. Leave unpublished links out of the download section.
