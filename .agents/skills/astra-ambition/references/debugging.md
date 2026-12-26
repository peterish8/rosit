# Debug a real failure

Start with expected behavior and the first observable mismatch. Reproduce using the smallest realistic input. Preserve the failure before editing. If a reproduction is expensive or intermittent, record the conditions and run count.

## Use Astra's media understanding when available

Inspect the original recording only when authorized. Prefer a short sanitized clip with a few seconds on either side. For audio-dependent issues, preserve the audio and note any potential recording delay. If playback is unavailable, use available traces, stills or a transcript. Say which evidence was available.

Locate the earliest relevant input, expected outcome, divergence and recovery. Revisit the narrow interval at higher temporal detail if supported. Give approximate times unless the source justifies precision. A sound can confirm that a cue played. It cannot confirm that data committed. Cross-check client and server clocks before correlating events.

## Distinguish causes

Example: a new profile name appears, then the old name flashes back.

- A late network response would make the result depend on completion order. Force two controlled responses to finish in reverse order.
- A local cache reset could still reproduce with the network held idle. Trace the state owner or subscription across remounts.
- If neither occurs, inspect identity changes and rendering. Avoid adding arbitrary delays to hide the flash.

Observe the earliest invalid transition. Fix the owner of that transition. A guard belongs where the incoming state is legitimately optional. Do not mask invalid internal state just to silence an exception.

Run the same sequence after the fix and exercise one adjacent case, such as a genuine failed save. For flaky failures, use comparable repetitions and disclose the failure count. A single clean run cannot establish that the race has disappeared.

## Example invocation

`$astra-ambition Watch <SANITIZED_CLIP>. Expected behavior is <EXPECTED_RESULT>. Trace the earliest mismatch in this repo, reproduce it locally, fix the cause if confirmed and show the same sequence afterward. No external writes.`
