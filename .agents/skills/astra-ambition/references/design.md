# Compare interfaces and inspect rendered media

## Prototype to settle a choice

Identify a user task and the state that proves completion. Compare genuinely different ways to perform it. Two alternatives are often sufficient. Keep the same data, permissions, device size and starting point. Respect an explicitly chosen direction.

For example, a deployment issue might be easier to find using either a chronological log or a failures-first view. Include one older failure followed by a successful retry. Ask which design makes the current status and prior error discoverable. Measure actions or observed task completion when available. Label preference judgments as such.

Keep prototypes isolated and cheap. If a decision is delegated, integrate the winner using existing tokens, components and navigation. When the user requests approval before integration, stop at that boundary.

## Inspect the interaction

Check the rendered surface, including loading, empty, success and failure states that the change affects. Check focus order, visible focus, escape or dismissal and keyboard activation. For motion, test interruption, repeated activation and reduced motion. For overlays, inspect scrolling and pointer access behind the overlay.

When visual evidence is requested, capture the same viewport, content, zoom, theme and scroll offset. Wait for fonts and relevant assets. Inspect the rendered capture for clipping. Keep unmodified captures separate from labels or comparison layouts.

## Generate and review demos

When asked for a release demo, use a real sanitized workflow. Mark simulated data. Match the recording's input, transition and result to the product. Render a representative segment before an expensive export. Inspect the exported file at playback speed and around transition boundaries. If audio matters, listen for drift or abrupt cuts. Verify output dimensions, duration and playback independently of the editing preview.

## Example invocation

`$astra-ambition Compare two ways to complete <TASK> in <FEATURE>. Use the same fixtures and our visual language. Test a narrow viewport, keyboard use and interruption. Integrate the simpler option if it meets <CRITERION>.`
