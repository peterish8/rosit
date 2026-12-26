# Choose a better target

## Four ways to reframe a task

Adapted from [Chase AI’s walkthrough of the author’s framework](https://www.youtube.com/watch?v=bs5dZr_g2NU&t=452s). Choose one useful question. Here is the same slow CI pipeline viewed four ways.

| Angle | Ask | Check |
| --- | --- | --- |
| Speed | If ten minutes had to become one, which repeated work could disappear? | Compare clean and cached builds on identical commits. |
| Altitude | Does the developer need the whole build sooner or the first actionable failure sooner? | Time both. Keep required jobs running. |
| Depth | Which input would a build engineer expect to invalidate this cache? | Change a lockfile or compiler flag and compare outputs with a clean build. |
| Range | Could a compiler’s dependency graph identify affected jobs? | Compare its predictions with the full suite on historical changes before trusting it. |

A stretch target is a hypothesis. Never invent an expert who achieved it. If the measured bottleneck is too small, show the limit and propose another path.

## Learn a preference from examples

Adapt [Chase’s sound design exercise](https://www.youtube.com/watch?v=bs5dZr_g2NU&t=550s) to a request like “make CI errors clearer.” Keep the underlying failure, facts and audience fixed. Try a cause-first message, a next-action-first message and a compact diff. Ask which one helps the developer decide what to do next if existing examples do not settle it.

State the likely preference in one sentence. Try it on a second failure with an unknown cause. If the chosen format encourages guessing, preserve uncertainty and revise the rule. Give the user that comparison before a broad rewrite. A preference alone cannot establish faster resolution.

## Challenge the estimate

Start with one real user action. Ask what would change if implementation time approached zero. Explore only the levels that expose a decision.

- 2× — shorten the existing path. Example: cache dependency installation.
- 5× — change the process. Reuse one verified build across test jobs.
- 10× — change the unit of work. Determine affected packages with evidence that dependency changes are covered.
- 100× — question the need. Can a whole class of generated files be derived during packaging instead of updated in every PR?

These are imagination prompts. They predict no speedup. Never silently remove required checks. If an estimate dominates the discussion, ask what would have to be true at one thirtieth of that estimate. Keep contractual, human, safety and operational constraints intact.

Sort the main obstacles into real constraints, inherited assumptions and missing verification. Example: “the client requires offline use” is a constraint. “Every report needs a server” is an assumption. “We have never opened a report offline” is a verification gap. Try opening a representative report without networking before designing a new service.

## Decide what goes first

For a backlog, identify the dependency or uncertainty that blocks the most useful outcomes. Consider review load, integration, support and ongoing operation. Prioritize work that unlocks the next decision. A small diagnostic can outrank a feature that depends on its result.

For a contested design, compare alternatives on one representative task. Agree on the signal, decision threshold, observation period and decision owner before interpreting results. When no target is available, present the observed trade-off rather than inventing a threshold.

For an experimental feature, define a reversible boundary, a review date if relevant, and what would justify keeping, changing or removing it. A local prototype can establish feasibility. A rollout or real customer experiment requires its own authorization. Never imply qualitative observations establish population-level impact.

## Example invocation

`$astra-ambition I want a dashboard for failed jobs. Investigate whether users actually need a dashboard, a notification or a retry action. Use the repository and supplied support notes. Give me one experiment that would distinguish the options. Planning only.`

A useful answer identifies the user's next decision after failure. If the notes cannot establish it, say so. Compare time to identify the failing step, ability to recover and risk of a duplicate run.
