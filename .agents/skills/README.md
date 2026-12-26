# Rosit skill guide

Start with [FBX](fbx/SKILL.md) and [Astra Ambition](astra-ambition/SKILL.md). Use the [implementation plan](../../docs/plans/everyday-video-chat.md) as the checklist. Choose one observable outcome per change and one failure that would disprove it. Record what actually happened.

Each name maps to `.agents/skills/<name>/SKILL.md`. Read that file and resolve references relative to its folder. No global installation is required. Skills do not grant permissions, change the active model or override [project rules](../../AGENTS.md).

| Phase | Skills | Evidence to collect |
| --- | --- | --- |
| 0. Baseline | fbx-define, fbx-inspect, fbx-benchmark | A repeatable journey, screenshots and measurements |
| 1. Sharing | fbx-investigate, fbx-behave, fbx-verify | Reproduce the mixed-media failure and inspect fake transport payloads through retries |
| 2. Import | fbx-architect, fbx-refactor | Trace ownership from picker to private storage, cleanup and recovery |
| 3. Playback | fbx-feel, fbx-optimize | Verify feedback, seeking and player release on lock |
| 4. Conversation | fbx-research, fbx-craft | Compare layouts with the same data and keyboard state |
| 5. Motion | fbx-parity, fbx-polish | Compare intermediate frames, focus and final positions at each motion setting |
| 6. Integration | fbx-verify, fbx-benchmark | Reproduce the full journey and report passes, failures and gaps |

For longer work, fbx-orchestrate helps sequence changes. Use fbx-eval to compare workflows when relevant. Reserve fbx-ship for separately authorized release work. Do not delegate, publish or deploy based on a skill alone.

## Sources and maintenance

The 18 FBX folders come from [mugiwaraluffy56/skills at efb5624](https://github.com/mugiwaraluffy56/skills/tree/efb5624d0590605c6698431b14b5743574051c81/skills). Retain the [MIT license](FBX-LICENSE) when updating. Astra Ambition comes from the owner-provided installation. Its supporting documentation omits personal identifiers. The entry point, agent configuration and calculator are unchanged.

Review changes to scripts before running them. Use synthetic data. Run the Python helpers from the corresponding skill folder as described in their own documentation.
