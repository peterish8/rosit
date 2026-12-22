# Soft Physics motion

Motion shows what changed, where an object went, or what the user can do next. Keep controls interactive, support interruption and repeated input, and tie success feedback to persisted state. Static or reduced-motion alternatives preserve all controls and state announcements.

| Priority | Signature moment | Behavior and fallback |
| --- | --- | --- |
| P0 | Dear You envelope | Reveal seal, unfold letter, and settle into the welcome composition. Get started and Skip are available from the first interactive frame. Reduced motion shows the open letter immediately. |
| P0 | Photo Tuck | Lift, emphasize destination, travel, rotate and mask, then settle. Start confirmation after persistence succeeds. Use a static receipt if the destination is offscreen or motion is reduced. |
| P0 | Fullscreen photo expansion | Expand from the source image to the viewer and restore source scroll on return. Support a direct or short transition when the thumbnail is unavailable and an explicit Back control. |
| P1 | Quick Camera review | Settle the new thumbnail into the same stack after the photo is staged. Carry the latest photo into a short review entrance. Reduced motion immediately shows the stack and review image. Keep the shutter and photo count in stable positions. |
| P1 | Memory Whisper | Reveal recorder, show live recording state, then move into the editable note when results are ready. Use elapsed time and a real waveform only while recording. Preserve true processing, failure, and audio-only states. |
| P1 | Life Lately introduction | Reveal the existing cover and begin playback or open the recap on user action. Provide a static, immediately usable cover when motion is reduced. |
| P1 | Digital Postcard opening | Use a wax-seal opening for the local preview and for any future approved recipient experience. Show card content immediately in reduced motion. |
| P2 | Friendship constellation | If shipped, introduce explicitly saved people and links with an optional reveal. Provide a list with equivalent navigation and no ranking, scoring, or inferred relationship quality. |

Start with 80–150 ms press feedback, 180–250 ms selection, 220–300 ms navigation, 300–400 ms photo expansion, and 450–700 ms for Photo Tuck. These are interaction design timings. Measure performance separately in the [performance budget](PERFORMANCE_BUDGET.md).

Use native haptics for meaningful selection, pickup, drop, confirmation, rejection, recording start, and recording stop. Respect device settings and suppress duplicates. Confirm a save once, after persistence, even on rapid taps. Verify physical haptics on a device and motion behavior on a running app.
