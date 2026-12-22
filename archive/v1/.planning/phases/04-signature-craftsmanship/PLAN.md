# Phase 04 · Signature craftsmanship

**Requires** 03  
**Covers** CFT-01, CFT-02

Use the [Soft Physics motion spec](../../docs/MOTION_SPEC.md) for the priority order, timings, and accessible fallbacks.

## Work

1. Build Photo Tuck in independent steps. Lift the photo, emphasize the destination, translate to measured bounds, scale and rotate, mask into the bucket, and settle with a spring. Trigger confirmation only after successful persistence. Support an inline failure state and repeated capture.
2. Build shared-element expansion from thumbnail to fullscreen. Support pinch zoom, pan, dismiss, and system back. Restore the original scroll position and fall back gracefully when the source thumbnail has disappeared. Add gesture-driven album transitions with accessible controls.
3. Add inline CameraX capture and route its output through the existing persistence path. Handle permission denial, previews, rotation, backgrounding, and release of camera resources when leaving.
4. Refine Dear You motion, Little Keepsakes illustrations, empty states, and Memory Whisper. Drive the waveform from actual recorded audio. Use semantic native haptics for meaningful events and respect system preferences.

## Acceptance

- Photo Tuck and the shared viewer work with rapid input, cancellation, reduced motion, and unavailable source elements. Storage errors display recovery without success feedback.
- Inline capture survives supported rotation and navigation, releases its resources, and saves through the same path as imports.
- Review before-and-after interactions on a running build. Verify haptic behavior on a physical Android device and document device-specific limitations.
