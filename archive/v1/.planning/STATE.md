# Project state

- **Public release** · [v1.3.7 (11)](https://github.com/peterish8/rosit/releases/tag/v1.3.7) was the latest stable release checked on December 21, 2026.
- **Quick Camera candidate** · The working tree has a debug-only candidate for review. See [design, lessons, and acceptance evidence](docs/QUICK_CAMERA.md). Production update and signed library-preservation checks are separate release steps.
- **Historical signing audit** · [1.3.1 (5)](https://github.com/peterish8/rosit/actions/runs/47808538656) used the original v1.0.0 signer. The audit verified same-signer upgrade and encrypted backup transfer from a v1.3.0 test installation.
- **Production backend** · Convex and the media Worker are deployed. The Worker has a scoped key for the private encrypted B2 bucket. Anonymous requests were rejected. Authenticated storage and scheduled cleanup still need live validation.
- **Open release gates** · Signed Google sign-in, two-account sharing, live cleanup, physical-device accessibility and performance.

## Open validations

| Validation | Phase |
| --- | --- |
| Dear You time to first durable memory, under-30-second target on the shortest path, and a separately timed skip path | 01 |
| Share URI lifetimes, cross-app drop, and sharesheet shortcut feasibility | 02 |
| On-device speech availability, English and Tamil, recognition hints, and audio capture compatibility | 03 |
| Physical haptic feedback, camera lifecycle, and gesture behavior | 04 |
| Device matrix, 25-point UX review evidence, performance budget measurements | 06 |

## Evidence

See the [release verification record](../docs/release/VERIFICATION.md). The HTML walkthrough still reflects the previous onboarding sequence.
