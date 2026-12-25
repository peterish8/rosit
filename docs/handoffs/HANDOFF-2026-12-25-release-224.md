# Handoff 2026-12-25: finish releasing Rosit 2.2.4 (29)

**Finished 2026-12-25: v2.2.4 is published, tagged and recorded. Nothing below needs doing.**

2.2.4 is merged and the server is deployed, but **it is not released or tagged yet**. The only blocker found, extra native libraries in the all-phones APK, is fixed and verified in PR 22, which is waiting for checks.

## 1. Read first

1. This file
2. `AGENTS.md` (project rules), `CLAUDE.md`
3. `docs/lessons.md`, `docs/decisions.md`, `RELEASE_AUTOMATION.md`, `docs/release/VERIFICATION.md`
4. Older history: `docs/handoffs/HANDOFF-2026-12-25-moments-release.md`

## 2. Project context

- Android scrapbook app, Kotlin and Compose, single `:app` module; Convex backend and two Cloudflare Workers in `backend/`.
- Work folder: `C:\dev\rosit-last-light-release` (a git worktree). Public repo `peterish8/rosit`.
- Branch now: `codex/release-abis`, from `origin/main` at `84c718a`.
- Local build and test (Git Bash):

```bash
export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot" ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
./gradlew.bat testDebugUnitTest --max-workers=2 --console=plain -I "$TEMP/rosit-test.gradle"
./gradlew.bat assembleRelease -PperPhone=true --max-workers=2 --console=plain -I "$TEMP/rosit-test.gradle"
```

`$TEMP/rosit-test.gradle` is a local memory-limit init script from the session; drop `-I` if it is gone. Backend: `cd backend; npm run typecheck; npm test`. A background command can report exit 0 although the build failed: look for the `BUILD` line.

## 3. Goal and status

Publish and tag 2.2.4 (29), then record it. Latest public release is still v2.2.3. `main` holds PR 19 (feature), PR 20 (faster CI) and PR 21 (restyle and chat fixes).

## 4. Decisions and approvals (2026-12-25)

| Decision | Owner's words | Status |
|---|---|---|
| Merge, release and tag | "if al good then merge relaes tags do!" | approved |
| Skip the emulator upgrade test | "no need test on emulator and stuffs just check after the build properly publish and relases and tags proeprly do!" | approved; release notes must say it |
| Version 2.2.4, not 2.3.0 | earlier in the session | approved |
| Checkpoint, handoff, continue | "do a checkpoint commit and then handoff ... and then continue doing!" | approved |

Authorised: commit, push, PR, merge, the server deploys the release needs, release build, publish, tag, release record.
Not authorised: force-push, deleting user data or GitHub caches, new paid or outside services.

## 5. Done this session

- PR 21 merged: restyle goes online first and reports failure; Google sign-in renewed; chat redesign; three review-bot fixes (removed widget stays empty, diary greeting, default sky marked).
- PR 20 merged: Android checks split into parallel debug and release jobs. Code-change PR time about 6m 10s to 6m 20s, earlier runs 7 to 12 min (different changes, so approximate).
- Deployed Convex production (`https://blessed-mockingbird-316.convex.cloud`, new chat indexes) and the `rosit-letters` Worker (version `4206e69d`). The media Worker did not change and was not deployed.
- CI cache audit (owner's request): no emulator snapshot caching on `main`; nothing changed. Caches total 10.7 GB, about the limit, mostly Gradle transforms and dependencies on `main`.

## 6. Where things are

| Thing | Where |
|---|---|
| Fix PR | https://github.com/peterish8/rosit/pull/22, branch `codex/release-abis`, head `e9b3471` |
| Release workflow | `.github/workflows/release.yml` (manual, input `publish`) |
| Failed release run | https://github.com/peterish8/rosit/actions/runs/51748820197 |
| Drafted release notes | section 7 below |
| CI worktree (finished) | `C:\dev\rosit-faster-ci` |

## 7. How to finish

Done already: the APK fix (verified with `:app:mergeReleaseNativeLibs`, only `arm64-v8a` and `armeabi-v7a`), the lesson, a CI decision, a rule in `AGENTS.md`, and PR 22. A full local `assembleRelease` crashes the Gradle daemon (low memory), so do not rely on it; the release workflow checks the APKs.

1. `gh pr checks 22`, read any review comments, then `gh pr merge 22 --merge`.
2. Nothing else to edit before the release build.
3. `gh workflow run release.yml --ref main -f publish=false`, wait.
4. Download the artifact into a new empty folder. Check `sha256sum -c *.sha256`, `aapt dump badging` (package `com.peterish8.rosit`, version 2.2.4 / 29, not debuggable) and `apksigner verify --print-certs` (SHA-256 must equal the repo variable `ANDROID_SIGNER_SHA256`).
5. Run the two health checks from the workflow's "Publish GitHub release" step (Convex answers "Sign in required"; the media Worker answers 401 `authentication_required`).
6. `gh release create v2.2.4 <the six files> --draft --target <built commit> --title "rosit 2.2.4 (29)" --notes-file <notes>`, compare GitHub's asset digests with the local ones, then `gh release edit v2.2.4 --draft=false --latest`.
7. Add a "2.2.4 production release" section at the top of `docs/release/VERIFICATION.md` (same shape as 2.2.3, say the upgrade was not tested), through another PR.

Release notes (no mention of the shared feature):

```markdown
**New**

- Restyling a memory (Diary, Text, Facts) now rewrites it online when writing online is on, and says why when it cannot. Before, it often gave your own words back.
- When your Google sign-in has run out, Rosit asks for it again instead of quietly writing less.
- A second home-screen widget, for photos.
- Settings keeps Faster screens and Small touches together under Screen and touch. Try vibration lets you check it.

**Not tested**

- The update from 2.2.3 was not tried on any phone, real or virtual, before release. There is no database change. Do not uninstall the old app.
- A real phone, camera and microphone.
- Online restyling on a signed-in phone.
- The photo widget on a home screen.

To share Rosit with someone, send `rosit.apk`. It works on any phone with Android 8 or newer.
```

## 8. Verified facts

- `app/build.gradle.kts:83` splits include only `arm64-v8a` and `armeabi-v7a` plus universal; line 94-96 excludes unwanted `lib/*` folders for release.
- The failed run's message: `***.apk holds code for: arm64-v8a armeabi armeabi-v7a mips mips64`. Excluding the three folders removed them from the merged native libraries; that they come from JNA under `dev.convex:android-convexmobile` is inferred from the dependency.
- No Room schema or `RositDatabase.kt` change between v2.2.3 and `main`.
- Release tests passed on `84c718a` in the `main` Android checks run and in the release rerun.

## 9. Known problems

- The unit-test JVM sometimes aborts (`JniConstants: Class not found: java/nio/FloatBuffer` or `LongBuffer`, exit 134). Seen in the first release run and twice in the `main` debug job on `84c718a` (run 51748461792, still red). Pull request runs and local runs passed. Cause unknown. Rerun the release workflow if it hits; worth its own fix later.
- Local debug tests once ran out of memory while drawing screens; a rerun alone passed.
- Not tested: online restyle on a signed release phone, two real accounts, private media, camera, launcher widget, reconnection, Convex usage.

## 10. Remaining work

1. Merge PR 22.
2. Release and tag v2.2.4. Done: public, marked latest, six files, checksums match.
3. Record it in VERIFICATION.md. Done: PR merged.
4. Later, separate PRs: the flaky test abort; the architecture plan (`writing/` and `account/` packages, split the large v2 files, delete `backend/convex/devCleanupProbe.ts` and `backend/tests/live-worker-cleanup-probe.mjs`).

## 11. Open questions

- None blocking.

## 12. Rules that matter here

From `AGENTS.md`: never uninstall the app or clear its data; no secrets, names or email addresses in Git or logs; feature branch and pull request, no force-push; no AI attribution or co-author lines; leave other uncommitted files alone (`.revyl/`, `hs_err*`, `replay_pid*`, older handoffs); signing key and package never change; publish the same files that were built and checked; release notes say what was not tested.

## 13. Continue

Check `gh pr view 22`, `gh run list` and `gh release list` first, then continue at the first unfinished step of section 7. Tell the owner plainly when v2.2.4 is public and that they update from Settings, Updates, without uninstalling.
