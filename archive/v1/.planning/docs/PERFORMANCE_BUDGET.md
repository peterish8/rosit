# Performance budget

These are proposed targets. Phase 01 measures first-save activation and Phase 06 records representative device results. Report measured values with the dataset, build, device, and sample size.

| Interaction | Starting target | Measurement |
| --- | --- | --- |
| Time to first real memory | Under 30 seconds on the shortest Dear You path, subject to user testing | From interactive Welcome to durable save. Record attempts, completion rate, capture mode, picker time, and persistence time. |
| Touch feedback and tab switch | Respond in the next few frames | Record input-to-feedback latency and frame timing. Track content settling separately. |
| Cached bucket opens | Under 200 ms | From tap to the first visible usable bucket content under a documented warm-cache condition. |
| Typical local note save | Under 150 ms | From save tap to durable write and success feedback. State the note size and attachment assumptions. |
| Typical local search | Under 200 ms | From query change to usable results. Record query type, collection size, and whether debounce is included. |
| Photo import | Immediate, accurate progress feedback | Measure feedback latency separately from persistence for single and multiple assets. Include low-storage and partial failures. |
| Home and capture | Usable offline, without a cloud wait | Check launch and core flows in airplane mode with cold and warm data. |
| Recap and postcard | Render a lightweight local preview before export | Separate preview readiness from export completion. Record image count and format. |
| Shared changes, if approved | Show the local change promptly with a truthful pending-sync state | Measure local commit and remote acknowledgment separately. Cover retries and offline operation. |

Run image decoding, hashing, bulk I/O, and export rendering off the main thread where appropriate. Use bounded thumbnails and lazy lists. Load visible content first and show progress when it helps. Allow cancellation where possible and avoid artificial delays for animation.

Compare first run and returning use, representative mid-range devices, and small through large libraries. Record hardware, OS, build type, dataset, cold or warm state, sample count, latency distribution, and frame timing. Use Macrobenchmark and inspect Baseline Profiles in Phase 06. Keep simulated user interactions and actual user timing distinct.
