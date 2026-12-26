# Decide whether another iteration is worth it

## Extended sessions

If the user already has persistent mode available and enabled, use the same safeguards as a normal session. Set a target, an effort limit and a correctness check. After each attempt record what changed, the measured result, and the next question. Recheck the best candidate from a clean starting point where feasible. Stop at the target, budget, or when no new discriminating test remains. If interrupted, report what ran and what is pending. Never promise unattended work or change modes on the user’s behalf.

Astra's persistent mode is useful when feedback can change the next attempt, such as simulation results, a failing fixture, or a measurable rendering difference. It may use substantially more tokens. Respect the selected mode. Do not recommend more time for a missing permission, a missing dataset or a settled decision.

## Define the stopping rule

Identify the success condition, protected behavior, available time or cost limits and the decision the user retains. Use the user's budget. If none is given, start with a bounded local experiment. Ask before committing to a substantial new external expense. Do not promise background execution when the environment cannot provide it.

## Keep the best verified result

Save enough state to compare attempts. A small table is useful for long runs.

| Candidate | Changed assumption | Observed result | Guardrail | Decision |
|---|---|---|---|---|
| Original | Baseline | 4 local requests | Correct rows | Reference |
| A | Batch reads | 1 request | Missing last row | Reject |
| B | Batch plus pagination | 2 requests | Rows match | Keep for review |

Illustrative data only. The fastest broken option loses. If a candidate improves the mean but makes an important tail case worse, show the trade-off.

Continue while a specific new observation can change the decision. At a plateau, try a different mechanism or stop with the best verified candidate. Do not keep polishing after meeting the brief. A long-running task does not imply permission for parallel agents, external changes or wider scope.

## Resume safely

For work crossing sessions, record the goal, current revision, relevant local edits, best evidence, rejected approach and next discriminating check. Keep it in the project's existing handoff location if one is requested. Avoid adding permanent process files by default. On resume, confirm that the relevant inputs and revision still match.

## Example invocation

`$astra-ambition Improve <METRIC> on <WORKLOAD>. Keep <GUARDRAIL> and stay inside <BUDGET>. Retain the best verified result. Stop at <TARGET> or when another attempt would repeat the same experiment.`
