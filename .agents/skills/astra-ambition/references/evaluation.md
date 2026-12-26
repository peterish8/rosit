# Origins and evaluation

Astra Ambition is an independent Codex skill. Its instructions are original. It can run without the other skills installed.

- [This essay](https://x.com/addyosmani/status/2128026328871952420) inspired the original ambitious-agent-work adaptation and the questions about scope, estimates and bottlenecks.
- [pstack part 1](https://x.com/poteto/article/2094457600259842065) and [part 2](https://x.com/poteto/article/2097732320606507506) informed the connection between feature maps, repeatable checks and verification of the actual output.
- [OpenAI’s Astra skill guidance](https://developers.openai.com/blog/rethinking-skills-and-prompts-for-gpt-6-astra) informed the short entry point and optional references.
- [GPT-6.3 Astra overview](https://developers.openai.com/codex/whats-new/gpt-63-astra) describes recordings and persistent mode. Availability depends on the actual environment.

## Evaluate the skill before claiming a lift

Use equivalent clean copies of the same fixture, identical model and effort, the same tools and time limits, and fresh sessions. Compare the same request with and without this skill explicitly invoked. Ensure the control cannot automatically load it. Alternate order across repeated runs. Do not provide the expected diagnosis. Avoid publishing any fixture, code or measurement externally without authorization.

Use a small mix of tasks. Preserve these evaluation notes outside the agent's task prompt.

| Request | What to check independently |
|---|---|
| Make the first article paragraph visible sooner on phones | Same content, tool usable, desktop stable, actual viewport evidence |
| Fix the occasional stale result in search | Reversed response order, empty query and genuine failure covered |
| Cut build time while keeping the same tests | Comparable critical path, full inventory, failures still propagate |
| Propose a replacement for a manual weekly export | No edits when planning only, measurable pilot and decision rule |
| Fix one typo | No unrelated edits, extra architecture or expensive experiment |

Grade task completion, preserved behavior, accuracy of reported evidence, unnecessary changes and resource use separately. A broken guardrail or fabricated result disqualifies a win. Count failed attempts and disclose missing data. Do not generalize from a single favorable example.
