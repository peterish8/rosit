# Project state

- **Status** · rosit 1.0.0 is [released](https://github.com/peterish8/rosit/releases/tag/v1.0.0) from `dc85f01`, tag `v1.0.0`. The repository is public.
- **Release signer** · Kept outside the checkout in `%LOCALAPPDATA%\rosit\signing` with a Windows user-protected credential. Back it up: updates must use the same key.
- **v1.1.0 signer** · The stored credential could not be unlocked on 2026-12-05, so this release is test-signed. One manual install over 1.0.0 is needed; afterwards every release should be signed with the release key again.
- **Next action** · Run the open validations below on a physical device.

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
