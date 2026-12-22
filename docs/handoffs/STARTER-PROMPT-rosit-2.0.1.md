Copy everything below the line.

---

You are taking over Rosit, a private Android memory app. Work in `C:/dev/rosit-last-light-release` on branch `codex/hear-the-call`. The goal is to test, fix, build and publish version 2.0.1 (21) so that phones with 2.0.0 receive it through Settings with no data lost.

Read these first, in order, and do not rely on earlier conversations:
1. `docs/handoffs/HANDOFF-2026-12-22-rosit-2.0.1.md`: what is unfinished
2. `AGENTS.md`: every rule
3. `docs/ARCHITECTURE.md`: how the code is built
4. `docs/lessons.md` and `docs/decisions.md`: past mistakes and choices
5. `DESIGN.md`: how it should look and move
6. `RELEASE_AUTOMATION.md` and `docs/release/VERIFICATION.md`: how to release and what counts as evidence

The app is in `app/`. `archive/v1/` is the old 1.x app: do not build, edit or follow it.

The features are written and committed, and pull request 4 is open. The backend tests pass. The app has not been compiled locally, so read the "Android checks" result on the pull request first. Do not redesign them. You may fix bugs, commit, push, open and merge the pull request, deploy the backend, and publish the signed release. The owner alone sets the shared password. Never ask for it, or for any key, in chat.

Work in this order:
1. In `backend/`: `npm ci`, `npm run typecheck`, `npm test`. Fix failures.
2. In the repository root: `testDebugUnitTest`, then `testReleaseUnitTest lintRelease`. Fix compile errors first, then `reel` and `swipesOnALetter`.
3. Look at the new screens, then try the features on a test device with made-up data (handoff section 11).
4. Push your fixes to pull request 4 and merge it once checks pass.
5. Deploy the backend to production, with `SHARED_PASSWORD` still unset.
6. Run the release workflow with `publish=false`. Verify the file, test the upgrade from 2.0.0, and publish that exact file (handoff section 7).
7. Update once through Settings, add anything new to `docs/lessons.md` and `docs/decisions.md`, record the evidence in `docs/release/VERIFICATION.md`, then give the owner the password steps.

Never ship a debug build, change the signing key, uninstall the app or clear its data. Release notes must not mention shared buckets, a password or the hidden icon. The repository is public, so keep personal information out of it. No AI attribution in commits.

For open questions, use the defaults in handoff section 12, and tell the owner once that 2.0.0 loses shared buckets when the password is set. Report in short, plain messages: what passed, what failed, and what you could not check.
