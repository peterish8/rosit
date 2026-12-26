Copy everything below the line.

---

Continue Rosit in the root of https://github.com/peterish8/rosit on codex/rosit-everyday. Make local videos work in memories, keep video out of chat while sharing the other photos, then improve chat spacing, controls and motion. Do not assume access to prior conversations.

Read these files in order before editing.

1. docs/handoffs/HANDOFF-2026-12-26-everyday-video-chat.md
2. AGENTS.md
3. docs/ARCHITECTURE.md
4. docs/lessons.md
5. docs/decisions.md
6. DESIGN.md
7. docs/plans/everyday-video-chat.md in full, including the test matrix and backlog.
8. docs/handoffs/HANDOFF-2026-12-22-rosit-calendar-buckets-home.md for historical context only.

Verify that cc90f5eb3e1609aa178c0a0c7e5d385cbf03726c is an ancestor of HEAD. Use section 7 of the handoff to check out the latest feature branch directly from GitHub. Make sure docs/plans/everyday-video-chat.md is present. Preserve the checkpoint work, execute phases 0 through 6 in order and report the proposed follow-ups separately.

The owner authorised implementation and testing. Preserve Last Light and existing functionality. Use $fbx and $astra-ambition from this checkout. Read .agents/skills/README.md, .agents/skills/fbx/SKILL.md and .agents/skills/astra-ambition/SKILL.md first. Follow the phase guide to select specialist skills. If slash commands or skill discovery are unavailable, read the same files and their relative references directly. No global installation is needed. Work through real user journeys, try to break each one with synthetic data, and verify the rendered results. Follow the handoff defaults for open questions. Ask once only if a consequential choice remains blocked.

1. Start with failing mixed-media tests. Prove video never enters the remote payload, cover, hashes, size limits or retry queue. Preserve supported photos in order, text and voice. Address mislabeled MP4s and video-only cases.
2. Implement private import, draft recovery, playback, saved-memory editing and backup round trips. Verify lock, lifecycle, low storage, duplicate and corrupt input behavior.
3. Redesign the conversation using the research links and acceptance checks in the handoff. Preserve focus, reading position, camera, attachments and accessibility. Inspect screenshots and intermediate animation frames.
4. Run focused tests after each step. Finish with debug and release unit suites, release lint and debug assembly from section 7. Exercise synthetic device scenarios where possible. Update project docs. Never uninstall or clear data.
5. The owner authorizes you to commit and push after every phase, then open one pull request for the complete implementation. Follow the workflow below without asking again.

## After every phase, including phases 0 and 6

- Run the phase checks, inspect the result and fix regressions. Record concise, reproducible evidence in docs/plans/everyday-video-chat.md, including baseline measurements for phase 0 and final results for phase 6. Keep private content, logs and generated captures out of Git.
- Stage only that phase's work. Review the staged diff, run `git diff --cached --check`, and commit with the phase number and outcome. Push with `git push origin HEAD:refs/heads/codex/rosit-everyday` before starting the next phase. Never force-push.
- Compare `git rev-parse HEAD` with `git ls-remote origin refs/heads/codex/rosit-everyday`. Report the verified commit, tests, failures and remaining gaps. If blocked, report the precise issue and preserve the work. Do not mark an incomplete phase as passed.

## One pull request after all phases pass

- After phases 0–6 are implemented and tested, verify the final pushed revision, review the complete diff against current origin/main and confirm the phase 6 checks passed. Resolve failures and rerun affected checks before opening the PR. A blocked required check must be resolved first.
- Open one ready-for-review GitHub PR in peterish8/rosit from codex/rosit-everyday into main. If a PR already exists for that branch pair, update it instead of creating a duplicate. Include the user-visible changes, phase commits, test results, safe visual evidence, privacy checks and any remaining limitations. Do not include private data or attribution lines.
- Return the PR URL. Monitor CI, fix failures on the same branch, push the fixes and report the final checks. Leave the PR open for review. No auto-merge, merge, version bump, deployment, publication or live account changes.
