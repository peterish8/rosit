Copy everything below the line.

**Finished 2026-12-25: v2.2.4 is published, tagged and recorded. Nothing below needs doing.**

---

You are finishing the release of Rosit 2.2.4 (29), an Android app, in the GitHub repository `peterish8/rosit` (this file is on branch `codex/release-handoff`; the code is in `main` and pull request 22). Do not rely on any earlier conversation.

Read in this order:
1. `docs/handoffs/HANDOFF-2026-12-25-release-224.md`
2. `AGENTS.md`
3. `RELEASE_AUTOMATION.md` and `docs/release/VERIFICATION.md`

You need `gh` with rights to merge, run workflows and create releases, and Android build tools (`aapt`, `apksigner`). The server is already deployed, so no Convex or Cloudflare sign-in is needed. Paths like `C:\dev\...` in the handoff belong to the owner's computer; ignore them.

First check what already happened (`git log`, `gh pr list`, `gh run list`, `gh release list`), because the previous session kept working after writing the handoff. Do not repeat a finished step.

Authorised by the owner: commit, push, pull request, merge, the server deploys the release needs, release build, publish, tag and release record. The owner said to skip the emulator upgrade test; say so in the release notes. Not authorised: force-push, deleting user data or caches, new paid services. No AI attribution in commits, pull requests or files.

Work order: the APK library fix, lessons and PR 22 are done. Merge PR 22 once its checks pass, run `release.yml` with `publish=false`, check the three APKs (checksum, package, version, signer), run the two server health checks, create a draft release, compare digests, publish as latest, record it in VERIFICATION.md through another PR. Details are in section 7 of the handoff.

If something is unclear, ask once; otherwise use the handoff's defaults. Report in short plain words: what passed, what failed, what was not checked.
