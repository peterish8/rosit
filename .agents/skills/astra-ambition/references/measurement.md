# Measurement and comparisons

## First use, repeat use and total time

[Chase AI’s 315× example](https://www.youtube.com/watch?v=bs5dZr_g2NU&t=214s) concerned preparing the same 55 clips again. It is a reported result for one step, never a target to assume for a whole render.

1. Measure the full action and the expensive step separately. For a cache, pair clean runs with clean runs and repeat runs with repeat runs. Keep input, versions and machine fixed.
2. Change one input that should invalidate the result. Compare output against a fresh run. Reject stale, incomplete or lower-quality output.
3. Use separate comparison files for each condition. Report absolute times, sample counts and trade-offs. Label unmeasured conditions. If a step accounts for 20% of serial latency, even eliminating it leaves 80% of the wait.

Choose a metric tied to the goal. Record the baseline before edits. Match the environment, fixture, revision apart from the intended change, cache state, operation and units. Keep a separate measurement for each device size, dataset or workload. If the comparison is invalid, explain why and rerun under matched conditions where feasible.

| Goal | Observable | Protect |
|---|---|---|
| Faster search | Last keystroke to correct visible result | Stale results never win |
| Less scrolling | Lead position relative to viewport at scroll zero | Interactive tool stays reachable |
| Faster build | Elapsed time until required jobs finish | Same test set and failure handling |
| Lower API cost | Billable usage per successful task | Correctness on a held-out fixture |
| Lower memory | Peak under a fixed workload plus idle recovery | Same outputs after repeated use |

For timings, warm up consistently, alternate order where possible, preserve raw samples and report variation. Do not mix cold and warm runs. For a deterministic layout observation, a single matched pair can describe that viewport. Avoid significance claims from medians. Missing measurements are unknown, never zero.

## Optional local calculator

Use the bundled scripts/compare.py relative to this skill's folder. It reads a local JSON file, prints a descriptive comparison and writes nothing. No network or dependencies beyond Python 3.9 or newer. Run `python scripts/compare.py <PATH_TO_MEASUREMENTS_JSON>` from the skill folder, or pass the absolute script path.

A historical example from an article layout test follows.

```json
{
  "metric": "Top of the article lead",
  "unit": "CSS px",
  "direction": "lower",
  "conditions": "Edge, 390 x 844, fonts loaded, scroll zero, same copy",
  "pairs": [[997.125, 600.125]],
  "guardrail": "Tool opens and closes, desktop lead stays at 477.390625 px",
  "guardrail_result": "passed"
}
```

The signed change is −397 CSS pixels. This is a position change. It establishes neither faster page loading nor increased engagement.

Use lower or higher for direction. A guardrail can be passed, failed or unknown. If multiple guardrails matter, report passed only when all passed. The calculator cannot run those checks. Failed means reject. Unknown means unverified. Review means only that the median moved in the requested direction with a reported pass. Inspect the sample spread and decision threshold separately. Percentage change uses the baseline median and is omitted for a nonpositive baseline or negative samples. Ignore percentages for metrics without a meaningful zero.

An exit code of zero means the calculation succeeded. Read the decision field separately.
