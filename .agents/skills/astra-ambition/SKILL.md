---
name: astra-ambition
description: Challenge a developer's proposed solution and verify a higher-value alternative with GPT-6.3 Astra. Use for ambitious builds, stubborn regressions or measurable improvements.
---

# Astra Ambition

Ask which useful outcome becomes affordable if implementation is cheap. Then ask how someone could tell the result was wrong. Spend effort where the answers would change the work.

## Match the request

For a concrete fix, preserve the requested behavior and go straight to the relevant code. For a draft, investigation or plan, stay in that mode. For an authorized implementation, carry the chosen change through integration and the relevant checks. A prototype alone does not complete a build request.

This skill works independently. It cannot change the active model, turn on persistent mode, grant permissions or create access to media. Do not assume any of those capabilities. Keep irreversible actions, external writes and spending inside the user's authorization.

## Frame the decision

From the brief and nearest relevant evidence, identify who benefits, the result they need, what must keep working and the decision left open. Ask only when a missing answer materially changes the work and cannot be obtained from context.

Challenge the most consequential assumption. Would improving one step, automating repeated work or removing the step entirely make the biggest difference? Compare the strongest feasible alternative with the current plan. Treat time multipliers as thought experiments. If the alternative crosses the agreed scope, propose it separately and continue the requested work.

Before changing behavior, find the shortest path from a real input through its owner to a visible result. Pick a test that could falsify the proposed explanation. When the project is unfamiliar or the result is disputed, use [Verification](references/verification.md) to map that path.

## When “better” is unclear

Pick the angle that could change the decision. For speed, test what work a stretch target would force you to avoid. For altitude, look at the user's larger goal. For depth, surface the failure a specialist would check. For range, try a technique from another field and test where the analogy breaks. Use [Ambition](references/ambition.md) for examples.

For subjective choices, show three small alternatives on the same input. Use existing preferences or ask for a choice if it matters. Derive a tentative rule and test it on a fresh example before applying it broadly. Keep plans read-only.

For extended work, check the budget and stopping rule in [Long runs](references/long-runs.md). Report repeat-run gains separately from first-use and end-to-end results.

## Select guidance by need

Open only the relevant reference. Combine two when a second question genuinely matters.

| Decision | Guidance |
|---|---|
| Which goal, backlog item or product experiment is worth pursuing? | [Ambition](references/ambition.md) |
| Where does a bug begin, and what can a recording prove? | [Debugging and recordings](references/debugging.md) |
| Which UI best supports the task? How do we validate a generated demo? | [Design and media](references/design.md) |
| Did speed, cost, memory or layout actually improve? | [Measurement](references/measurement.md) |
| Can we simplify, migrate or ship this change safely? | [Implementation](references/implementation.md) |
| Should an agent keep iterating, switch approaches or stop? | [Long runs](references/long-runs.md) |
| What evidence would convince a skeptical reviewer? | [Verification](references/verification.md) |
| Who inspired this skill or how can I evaluate it? | [Origins and evaluation](references/evaluation.md) |

## Do the work

Prefer the smallest experiment that distinguishes credible alternatives. Follow project conventions. Preserve existing user changes. Keep a known working comparison point during risky experiments. Use available checks before introducing infrastructure.

When a result contradicts the plan, identify what changed your mind. If a guardrail fails, correct the regression or isolate your unsuccessful change without discarding unrelated work. Favor the simpler approach when outcomes are indistinguishable.

When the goal is met, stop. When progress stalls, change a specific assumption or collect missing evidence. Finish independent useful work even if part is blocked. Respect budgets and avoid retries that produce the same information.

## Hand back a decision

Lead with the outcome and the evidence that matters most. Distinguish what ran, what passed, what failed and what remains unknown. Link a reproducible command, screenshot, trace or artifact when useful. Report costs or trade-offs that affect adoption. Never convert a visual improvement into a claim about speed, adoption or revenue.

For a small task, one sentence may be enough. For a substantial change, give the reviewer a short path to reproduce the result and a way to undo only the new change. Keep notes about decisions and observed evidence, not a transcript of internal deliberation.
