# Rosit: guide for every agent

Rosit is a private Android memory scrapbook. You pick a photo and talk; Rosit writes a "Dear Diary" letter and keeps it on the phone. It is a personal gift app with a handful of users, and their memories are on their phones, so losing data is the worst thing a change can do.

This file is the shared source of rules. `CLAUDE.md` imports it.

## Repository skills

For the everyday workflow, video and chat plan, use [FBX](.agents/skills/fbx/SKILL.md) and [Astra Ambition](.agents/skills/astra-ambition/SKILL.md). The [phase guide](.agents/skills/README.md) maps each step to specialist skills. Read these files directly when skill discovery is unavailable. Project privacy and release rules still apply.

## Read before you change anything

1. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): how the code is built and where each thing lives
2. [docs/lessons.md](docs/lessons.md): what went wrong before, and the rule from each
3. [docs/decisions.md](docs/decisions.md): choices that must not be undone by accident
4. The newest file in [docs/handoffs](docs/handoffs): what is unfinished right now
5. For screens, [DESIGN.md](DESIGN.md). For the server, [backend/README.md](backend/README.md). For a release, [RELEASE_AUTOMATION.md](RELEASE_AUTOMATION.md) and [docs/release/VERIFICATION.md](docs/release/VERIFICATION.md)

## Where things are

| Path | What it is |
|---|---|
| `app/` | The app that ships (2.x, "Last light") |
| `backend/convex/` | Accounts, shared data and access rules |
| `backend/worker/` | Two Cloudflare Workers: private media, and online letters |
| `docs/` | Everything written about the current app |
| `archive/v1/` | The 1.x app and its documents. Read-only history. Do not build, edit or copy its rules |

## Commands

JDK 17 or 21 and Android SDK 36. From the repository root in PowerShell:

```powershell
./gradlew.bat testDebugUnitTest --max-workers=3 --console=plain
./gradlew.bat testReleaseUnitTest lintRelease --max-workers=3 --console=plain
```

One test: add `--tests "*LookingScreensTest.reel"`. Screen tests save pictures in `build/shots/`; look at them. A cold build takes minutes, so do not give it a short time limit.

From `backend/`: `npm ci`, `npm run typecheck`, `npm test`.

## Data and privacy

- Memories stay on the phone unless the owner chooses to send something. A save is confirmed only after it is stored. Draft first, slow work after.
- Never uninstall the app or clear its data, not even to make a test pass. Database changes are migrations that only add. Raise the version in `RositDatabase.kt`, commit the new schema file, and test the upgrade.
- App lock starts locked in a new process and locks when the screen turns off. While it is locked, no memory or draft is loaded. Switching apps keeps the session open.
- One way to open Rosit at a time: a Rosit PIN, the phone's lock, or none. Changing it needs the lock that is on now. **Allow screenshots** is separate and needs the Rosit PIN in both directions. Lock and PIN screens are always secure windows.
- The Quick Camera tile takes up to 20 new photos and a caption without a Rosit PIN. It never reads existing memories or drafts, and the phone's own lock still applies.
- A link or intent may open a screen. It must not start the microphone or camera without a proof Rosit made itself (`NightCall.placed`).
- Speech and writing happen on the phone first. Downloads start only on a tap. Words go online only if the owner turned that on, and a recording only when they ask for that one. Deepgram is the first cloud transcription provider; Groq is its fallback. AI is free-tier only, and OpenRouter stays off until its zero data retention is confirmed.
- ML Kit labels photos on the phone to suggest a bucket. Cloud vision is a separate, explicit action: send one resized photo, bucket names and recent memory titles. The response is only a suggestion; the app applies it locally when the owner keeps the memory. Never send the library or voice recording for photo sorting.
- Google sign-in is optional. It serves online letters, one-time transcription, cloud photo suggestions and shared buckets.
- Shared buckets sit behind the server-checked password in `backend/convex/door.ts`. Every new shared function calls `requirePass`. Do not name the feature in ordinary screens, the README or release notes.
- Never put passwords, hashes, keys, tokens, PINs or private content in the app, Git, logs or chat. This repository is public: no personal names or email addresses either.

## Screens

- Last light in [DESIGN.md](DESIGN.md) is the approved design. Match it. Do not reinterpret it.
- Screens do not replace each other; their pieces travel. Say where a piece belongs in `Stage.kt` and let the springs move it.
- Touch targets are at least 48 dp. Support large text, screen readers and reduced motion. Look at loading, empty, error and full states.
- Write short, plain words. Say what happened and what to do next.
- If something the phone needs is missing, name it and offer to get it.

## Releases

- "The app", "an update" or "a release" means the production-signed build from `.github/workflows/release.yml`. A debug or test build is never published as an update.
- The signing key and `com.peterish8.rosit` never change. The version code goes up every time. Check the published releases before choosing one.
- Run the workflow with `publish=false`, test that exact file as an upgrade over the published version, then publish that same file.
- Deploy server changes before an app that needs them. Published versions must keep working meanwhile, unless a decision says otherwise.
- Release notes say what changed and what was not tested.

## Working here

- Work on a `codex/` or feature branch and merge through a pull request. No force-push.
- Leave other people's uncommitted files alone. Do not commit `.revyl`, temporary screenshots or HTML exports.
- No AI attribution or co-author lines in commits, pull requests or files.
- Publish, deploy or change outside services only when the owner's current or earlier instructions allow it.
- On hosted test phones use made-up data and no personal sign-in, and end the session when done.

## Before you call it done

- **When changing Diary, Text or Facts:** Run “Rewrite after an edit” in [journal acceptance](docs/plans/journal-acceptance.md). Check cache reuse for unchanged words and regeneration after one character changes. See the [saved-letter lesson](docs/lessons.md#2026-12-27).

- Compare finished screens and motion with the approved design, not with your memory of it.
- After lock or screenshot changes, test with the PIN, with the phone's lock and with no PIN. Extend `GuardScreensTest`.
- Run `testReleaseUnitTest` as well as `testDebugUnitTest` before starting the release workflow.
- **After adding a library with native code:** build with `./gradlew.bat assembleRelease -PperPhone=true` and list each APK's `lib/` folders; only `arm64-v8a` and `armeabi-v7a` may be there.
- Wait for the state you need, not for the call that asked for it to return.
- Say what passed, what failed and what was not checked. A build that compiles proves only that it compiles.
- Write new mistakes in `docs/lessons.md`, new choices in `docs/decisions.md`, and update `docs/ARCHITECTURE.md` when the structure changes.
