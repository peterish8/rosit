# Find the shortest credible proof

Build a small feature map when you need it. One line is often sufficient.

`Entry action → code that owns the decision → observable effect → way to reproduce → risk to adjacent behavior`

Example: mobile reader opens article → sidebar display rule → lead position and tool visibility → browser test at fixed viewport → desktop navigation must remain sticky.

Use existing CLI commands, fixtures, test IDs and logs to reach the feature. Read the actual command definition before relying on a check name. When verification is a recurring bottleneck, suggest or build a narrow local command within scope. Avoid introducing a framework just to test a single change.

## Match the evidence to the claim

| Claim | Evidence to seek | What it cannot establish |
|---|---|---|
| The bug is fixed | Reproduction fails on the original behavior and succeeds after, with the same fixture | All neighboring flows work |
| A CLI is usable | Invoke the real entry point on disposable inputs. Check output, exit code and resulting files | A remote write succeeded |
| A download works | Fetch the actual URL, inspect archive entries and compare expected bytes | The reader installed it successfully |
| An API saves data | Exercise the route against an isolated store, then read it back independently | Production availability |
| A page is live | Load the public URL and verify a distinct marker plus the changed interaction | All caches worldwide are fresh |
| A UI looks correct | Inspect the actual target sizes and states, including keyboard use | User preference or retention |

## Try to disprove the fix

Pick the most plausible false positive. A cached page might show an older release, a stub might bypass the changed branch, or a success message might appear before persistence. Choose one independent observation that would expose that failure. Avoid reusing the implementation itself to compute expected results.

For a review, inspect the risky diff first. Challenge feedback against reachable code and tests before changing anything. Report a material issue with its trigger, consequence, evidence and proposed check. Distinguish confirmed defects from open questions.

## Hand-off examples

- “The import now rejects duplicate rows. The same three-row fixture created a duplicate before the patch and returns two records after it. Remote sync was unavailable.”
- “The unit suite passed. The device camera permission flow remains unverified because the emulator has no camera.”

Keep evidence free of credentials and private records. A missing run is an unknown, never a pass.
