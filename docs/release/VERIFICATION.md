# Release verification record

This record distinguishes source review, automated checks, emulator runs, physical-device checks, performance measurements, and release delivery. Update it against the exact revision being assessed. Do not infer a passing check from source presence or from another revision.

## Current status

| Gate | Evidence | Result |
| --- | --- | --- |
| Build, lint, unit tests, release assembly | GitHub Actions `Android checks` | Pending first hosted run |
| Instrumentation, API 26 x86_64 | GitHub Actions `Android checks` | Pending first hosted run |
| Instrumentation, API 35 x86_64 | GitHub Actions `Android checks` | Pending first hosted run |
| Room migration coverage | Instrumentation test and Room schema history | Pending test implementation and run |
| 25-point UX review | `.planning/docs/UX_QUALITY_CHECKLIST.md` | Pending review of integrated routes |
| Accessibility on running build | Emulator/device evidence | Pending |
| Performance budget | Device, dataset, build, sample count, latency/frame timing | Pending measurement |
| Signed APK, signer, checksum, install smoke | Release artifact | Not verified; CI assembly is unsigned |
| Physical device | Device and OS details | Not run |

## Check record

For each run, record the commit, exact command or workflow URL, outcome, and any skipped work.

| Date | Commit | Environment | Command / workflow | Outcome and notes |
| --- | --- | --- | --- | --- |
| _Not run_ | | | | |

## UX and accessibility review

Use one row per major flow and attach evidence. Score the 25 applicable checklist items as passed, failed, or awaiting evidence. Report the passed count, applicable count, and any inapplicable items with a reason. Keep source-only findings separate from automated semantics checks and observed TalkBack behavior.

| Flow | Build and device | Passed / applicable | Findings and evidence gaps |
| --- | --- | --- | --- |
| Dear You to durable save | | | |
| Skip to usable Home | | | |
| Capture/import and retry | | | |
| Notes, search, and revisit | | | |
| Lock, backup, and restore | | | |
| Keepsakes and reminders | | | |

## Performance record

Measure on a named device with build type, OS, dataset/library size, cold or warm state, sample count, median and tail latency, and frame timing where applicable. Targets in `.planning/docs/PERFORMANCE_BUDGET.md` are hypotheses until measured.

| Interaction | Device / OS / build | Dataset and state | Samples | Measurement | Target | Result |
| --- | --- | --- | --- | --- | --- | --- |
| First durable save | | | | | <30 seconds shortest path | Pending |
| Cached bucket open | | | | | <200 ms | Pending |
| Typical note save | | | | | <150 ms | Pending |
| Local search | | | | | <200 ms | Pending |
| Import / photo view | | | | | Responsive progress / frame timing | Pending |

## Release artifact record

Fill these fields only after testing the artifact built from the selected source commit. Never put signing credentials or key material in this document.

- Source commit:
- Package ID:
- Version name and code:
- Artifact path or release URL:
- APK SHA-256:
- Signer certificate SHA-256:
- Install/upgrade and save/reopen smoke:
- Downloaded asset matches tested APK:
- Open limitations:
