# Handoff: Rosit 2.0.1 (21), 2026-12-22

The code for 2.0.1 is written and committed. **The app in its current state has never been compiled or tested on this computer.** The backend tests pass. The next agent tests it, fixes what breaks, builds it, and releases it.

This repository is public. Keep names, email addresses, passwords and keys out of commits, pull requests and release notes.

## 1. Read first

1. This file
2. `AGENTS.md`: every rule. `CLAUDE.md` imports it
3. `docs/ARCHITECTURE.md`: how the app and server are built, and where things live
4. `docs/lessons.md`: what went wrong before
5. `docs/decisions.md`: choices not to undo
6. `DESIGN.md`: how screens look and move
7. `RELEASE_AUTOMATION.md`, and `docs/release/VERIFICATION.md` section "2.0.0 production release"
8. `backend/README.md` and `backend/convex/door.ts`

`docs/README.md` lists every document. Do not take rules, design or code from `archive/v1/`; it is the old app.

## 2. Project context

- Rosit is a private Android memory scrapbook: photos, voice, and letters written as "Dear Diary". It is a personal gift app, used by the owner and a few people close to them.
- Work in `C:/dev/rosit-last-light-release`, branch `codex/hear-the-call`. It is pushed to GitHub. The base is `main` at `b9af2f3`.
- The Rosit folder under `Desktop/apps` is another checkout with unrelated uncommitted work. Do not stage, merge or clean anything there.
- The app is `app/` at the repository root. It was in `rosit-v2/` until this handoff. The 1.x app is archived in `archive/v1/`.
- Stack: Kotlin 2.2.20, AGP 8.11.0, Gradle 8.14.3, Compose, Room, WorkManager, Robolectric 4.16. minSdk 26, target 36. The backend is Convex plus Cloudflare Workers.
- Package `com.peterish8.rosit`. Debug builds add `.v2test`.

App checks, in PowerShell from the repository root:

```powershell
$env:JAVA_HOME=(Get-Item ~/.gradle/jdks/eclipse_adoptium-17-amd64-windows.2).FullName; $env:ANDROID_HOME="$env:LOCALAPPDATA/Android/Sdk"
```
```powershell
./gradlew.bat testDebugUnitTest --max-workers=3 --console=plain
```
```powershell
./gradlew.bat testReleaseUnitTest lintRelease --max-workers=3 --console=plain
```

Add `--tests "*LookingScreensTest.reel"` to run one test. A cold build takes several minutes, so do not put a short time limit on it. Screen tests write pictures to `build/shots/`. They can use real photos through the environment variable `ORG_GRADLE_PROJECT_rosit.photos` (a folder of jpg files).

Backend checks, from `backend/`: `npm ci`, `npm run typecheck`, `npm test`, `npm audit --omit=dev`.

## 3. Goal and status

The owner has 2.0.0 (20) installed and wants the features below as an in-app update, with no data lost. All of them are written. Version defaults in `app/build.gradle.kts` are 2.0.1 and 21. The branch is pushed. Nothing is deployed or published.

## 4. Decisions and approvals

All dated 2026-12-22.

| Decision | The owner's words | Status |
|---|---|---|
| Next agent tests, builds and publishes | "the testing part and building part all those u stop and detailed handoff i will do with my chatgpt astra model" | Approved |
| Speech to words in the call | "make that work pls" (spelling fixed) | Approved |
| One lock choice: PIN, phone lock, or none | "any one u must choose if u dont want any of them then disabel" | Approved |
| Update control inside Settings | "in settings itself a compoent to update the app" | Approved |
| Swipe up returns the photo; again opens the diary, even if short | "swipe down to up shld revert it" | Approved |
| Photo reel in both views, 15 second pause | "wait 15 sec and then start slide show continue from that photo" | Approved |
| Shared buckets behind a secret password and a tiny icon | "then only it wil open itself ! full secured" | Approved |
| Server-side check, asked every time, slow after five wrong tries | Chosen by the previous agent to meet "full secured" | Not yet shown to the owner |
| 2.0.0 loses shared buckets once the password is set | Consequence of the server check | Not yet shown to the owner |

Earlier the owner approved merging, bumping and publishing this app without being asked again. Setting the shared password is the owner's own step.

## 5. What was done

App paths are under `app/src/main/java/com/peterish8/rosit/`.

- **Speech** (`v2/Hearing.kt`, `Voice.kt`, `CreateModel.kt`, `Flow.kt`, `Making.kt`): the finished recording is read by ML Kit speech recognition on the phone (Android 12 and later). A missing pack is offered for download. New since the last device run: `Flow.hear()` waits for the pack to be ready, so accepting Google's prompt should be enough.
- **Open Rosit with** (`v2/Rooms.kt`, `OpeningPage` and `PrivacyPage`): three choices, one active. Changing needs the current lock. Allow screenshots needs the Rosit PIN in both directions.
- **Update card** (`v2/Rooms.kt`, `UpdateCard`): in Settings above "Nightly call". One button goes from check to download to install.
- **Memory swipes** (`v2/Looking.kt`, `v2/Stage.kt` `drag`, `release`, `grab`): down opens the photo, up puts it back, up again opens the letter. One pull does one thing: the photo opens only if the letter was at rest when the finger came down.
- **Photo reel** (`v2/Stage.kt` `play`, `turn`, `swapped`, `STAY`, `REST`; drawing in `v2/Layers.kt`): 5.5 seconds each, slow zoom, fade, loop. Off with reduced motion.
- **Shared password, server** (`backend/convex/door.ts`, table `passes` in `schema.ts`): `door:open` returns `open`, `wrong`, `wait` or `unset`. Every function in `buckets.ts`, `invitations.ts`, `contributions.ts` and `media.ts` refuses an account without the current password. `_generated/api.d.ts` was edited by hand; let Convex regenerate it.
- **Shared password, app** (`features/sharing/SharedDoor.kt`): sign in, password, then the existing shared screen. The password is not stored. Leaving the page, or the screen turning off, closes it. The page is a secure window.
- **Hidden entry** (`v2/Rooms.kt` about line 246): a 14 dp lock icon at the very bottom of Settings with a 48 dp touch area, read aloud as "Private". The three "Shared buckets" rows are gone. The online-letters switch now opens a plain Google sign-in dialog.

## 6. Where everything lives

| Item | Place |
|---|---|
| Branch and pull request | `codex/hear-the-call`, https://github.com/peterish8/rosit/pull/4 |
| Speech commit | `aeba101` |
| Password helper, run by the owner | `backend/scripts/shared-password.mjs` |
| New tests | `backend/tests/door.test.ts`, `app/src/test/java/com/peterish8/rosit/v2/DoorTest.kt`, and new cases in `ScreensTest.kt` with `FakeKeys.kt` |
| Published 2.0.0 | https://github.com/peterish8/rosit/releases/tag/v2.0.0 |
| Release workflow | `.github/workflows/release.yml` |
| Revyl app | id `7cb3549b-7227-46d7-92ae-f076ca233f71`; signed 2.0.0 is build `03ac9819-000b-421d-9d53-7a664a60bc68` |
| Test-only Revyl build | `speech-test-1` feeds a sound file instead of the microphone. Never publish it |

## 7. Release steps

1. The pull request is open: https://github.com/peterish8/rosit/pull/4. Fix what its checks find, then merge. "Android checks" now lints, tests and assembles the app that ships.
2. Deploy the backend to production Convex (`npx convex deploy` from `backend/`) **before** the app is published. With `SHARED_PASSWORD` unset this changes nothing for 2.0.0.
3. `gh workflow run release.yml --ref main -f publish=false`. It took about 6 to 8 minutes last time. Download the artifact.
4. Check the checksum, package, version 2.0.1 (21), and signer SHA-256 `68d6c0aa366ce74dfa88391486bd945462f791f17398584c94b251748c4b30f2`.
5. Install the public 2.0.0, add made-up memories, a draft, a bucket and a lock, then upgrade to this APK. Everything must still be there. Do not uninstall or clear data.
6. Publish that same file: `gh release create v2.0.1 rosit.apk rosit.apk.sha256 -R peterish8/rosit --target <sha> --title "rosit 2.0.1 (21)" --notes-file <file> --draft`, then `gh release edit v2.0.1 -R peterish8/rosit --draft=false --latest`. Never use `publish=true`; it builds a different file.
7. Download the public file and compare its hash. Update 2.0.0 through Settings once. If Play Protect asks for a scan, wait for it.
8. The owner runs `node scripts/shared-password.mjs` from `backend/` in their own terminal and pastes the printed line into `SHARED_PASSWORD` in the production Convex dashboard. Never ask for the password in chat.
9. Record results in `docs/release/VERIFICATION.md`.

Release notes appear inside the app. They must not mention shared buckets, the icon or a password.

## 8. Test evidence so far

| Check | Result | On what code |
|---|---|---|
| `MakingScreensTest`: `callWithoutTheSpeechPack`, `callHeardFromTheRecording`, `calling` | Passed | Before the wait added to `hear()` |
| `GuardScreensTest`, all lock tests | Passed | Before the reel and password work |
| `RoomsScreensTest` lock, noon, settings; `LookingScreensTest.looking` | Passed | Before the reel and password work |
| `LookingScreensTest.reel` | **Failed**: "It waits" | The test compared against a photo that had not changed yet. The helper `seen()` is corrected, not rerun |
| `LookingScreensTest.swipesOnALetter` | **Failed**: last step opened the photo | Fixed with `grab()`, not rerun |
| Speech on a hosted Pixel 7, Android 14, using a sound file | Letter written, two words misheard, second tap needed | Before the wait added to `hear()` |
| Backend typecheck and all backend tests, including `door.test.ts` | Passed on GitHub | `6bd71bc` |
| `DoorTest` | Not confirmed; see "Android checks" on the pull request | |
| Full app tests, release tests, lint, build | Never run locally on this state. "Android checks" on the pull request runs them; read that result first | |

Convex support for PBKDF2 in mutations was read in its public runtime source (`crates/webcrypto/src/pbkdf2.rs`), which also caps the work. 600,000 rounds is under that cap. It has not been run on a deployment.

## 9. Known problems and risks

- The app moved from `rosit-v2/` to the repository root in this handoff. The workflows were changed to match.
- Compile errors are likely in code written without a build, most of all `SharedDoor.kt`, `Rooms.kt` and `Looking.kt`.
- One swipe up right after closing the photo did nothing when it began at 80% of the screen height; it worked from 75%. The cause was not found. The letter's drag area now stays active while the photo is open, which may fix it. If the test still fails, look at the `l-meta` piece and `LocalLive` in `v2/Kit.kt`.
- Keeping that drag area active means it must not react under the open photo. Check pinch and sideways swipes in the full view.
- If someone refuses Google's speech download, "Getting the speech pack" stays for about 20 seconds before the message appears.
- `wrong` in `passes` is per Google account. Someone with many accounts gets five tries on each, so the password must be long. The helper requires 12 characters.
- Pressing Home keeps the shared page open until the screen turns off or the page is left.
- Uploads already waiting when the password changes will fail until it is given again. They stay on the phone.
- Not seen by eye: the lock page, update card, reel, password page and icon.
- Not tried at all: a real microphone, Tamil or mixed speech (Tamil has no pack), real Google sign-in, two-account sharing, a physical phone.

## 10. Remaining work, in order

1. Everything compiles, and app and backend tests pass, including release tests and lint.
2. The new screens are looked at, at 390 dp width and at large text.
3. The signed upgrade keeps all data.
4. 2.0.1 is public, and 2.0.0 finds and installs it through Settings.
5. The owner sets the password, and two accounts can share. The app stays shut without it.

## 11. Plan

1. Run the backend checks. Fix failures.
2. Run `testDebugUnitTest`. Fix compile errors, then `reel` and `swipesOnALetter`. If a test and the owner's words disagree, the owner's words win.
3. Look at the pictures in `build/shots/`. Add one of the password page and one of the bottom of Settings.
4. Run `testReleaseUnitTest lintRelease`.
5. On a device: a call with the speech pack missing; each lock choice; the four swipes; the reel for at least 40 seconds in both views, with a swipe and a 15 second wait; the update card.
6. On a development Convex deployment with a made-up password: refused before the password, refused when wrong, slowed after five, opened when right, refused again after a change.
7. Follow section 7.

## 12. Open questions

| Question | Default |
|---|---|
| Ask for the password every time? | Yes |
| Is the bottom of Settings the right place for the icon? | Keep it |
| Close the shared page when leaving the app too? | No; the photo picker and Google sign-in also leave the app |
| Set the password before or after everyone updates? | After both people have 2.0.1 |

## 13. Rules

- From `AGENTS.md`: keep the original signing key, never uninstall or clear data, never ship a debug build as an update, no AI attribution in commits or pull requests, and say what was not verified.
- Never commit secrets, `.revyl`, temporary screenshots or HTML exports. AI keys stay in Worker secrets.
- No paid AI. OpenRouter stays off. No audio leaves the phone unless the owner asks for that one recording.
- No personal sign-in on hosted devices. Use made-up names and data. End device sessions promptly.
- No force-push. No sign-in bypass.

## 14. Continue

Start with the backend and app tests on the committed state, because nothing here has been compiled. Fix, look at the screens, then follow the release steps in order. Report each check as passed, failed or not run.

## Update — 2026-12-22

> Superseded: the 2.0.2 candidate described here was replaced by PR #6. See `CHANGELOG.md` and `docs/release/VERIFICATION.md`.

The 2.0.1 work continued after this handoff. PR #5 merged the Deepgram-first explicit transcription action and optional Worker photo suggestion at 874d3126efbbc81d9993eb308cad490b78b16b22. A v2.0.2 (22) signed candidate and GitHub draft now exist, but v2.0.1 (21) remains the latest published release. The owner subsequently approved calendar-date capture, local bucket create/rename, and Home swipe collage/pinning. Those features are not implemented yet, and the existing draft candidate must not be published for them. Continue from docs/handoffs/HANDOFF-2026-12-22-rosit-calendar-buckets-home.md.
