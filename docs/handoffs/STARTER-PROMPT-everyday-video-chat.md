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
5. Report progress per phase with files changed, evidence, failures and untested cases. Keep changes local for review. No version bump, push, merge, deploy, publish or live account changes without explicit approval.
