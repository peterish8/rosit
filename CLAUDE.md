# Claude instructions for Rosit

@AGENTS.md

`AGENTS.md` above holds every project rule; keep rules there, not here. Then read `docs/ARCHITECTURE.md`, `docs/lessons.md`, `docs/decisions.md` and the newest file in `docs/handoffs/` before changing code.

- When the owner asks for the app or an update, they mean the production-signed release. Never hand over a debug build in its place.
- `archive/v1/` is history. If a search lands there, look for the same thing in `app/`.
- Commits and pull requests carry no AI attribution.
