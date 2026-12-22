# Decisions

Choices someone could undo by accident, with the reason. Newest first. Replace a decision by adding a new one that names it.

## 2026-12-22

### rosit-v2 is the app that ships
**Decided:** 2.0.0 (20) and later are built from `rosit-v2/` by `.github/workflows/release.yml`. The root `app/` stays as the 1.x source. The application id `com.peterish8.rosit` and the original signing key do not change.
**Why:** the owner asked for a fresh start in a new folder, with no data lost on phones that already have Rosit.
**Changes if:** the root app is removed, or v2 moves to the root.

### Last light is the design of rosit-v2
**Decided:** v2 follows the approved "Last light" prototype: a sky that follows the phone's clock, photos that travel between screens, and the same controls and motion. The clock time is not written on Home.
**Why:** the owner chose it from three directions and asked for the same screens and motion natively.
**Changes if:** the owner approves another direction.
**Supersedes:** Cherry Letters in `DESIGN.md` and `AGENTS.md`, for `rosit-v2` only. The root app keeps it.

### Online letters are opt-in, free and fall back to the phone
**Decided:** letters try Cloudflare Workers AI, then Groq if "Let others help if that fails" is on in Settings (off by default), then a plain letter on the phone. Speech tries Groq, then Deepgram. OpenRouter stays off until its zero data retention is confirmed. Keys are Worker secrets only.
**Why:** the owner wants free providers with fallbacks, and memories stay private unless someone chooses to send words. Details are in `backend/worker/LETTERS.md`.
**Changes if:** a free tier ends, or OpenRouter's retention setting is confirmed on the account.
**Supersedes:** the "Implementation status" note in `rosit-v2/docs/BACKEND_PLAN.md` that Groq and cloud speech are not enabled.

### Publish the exact file that was tested
**Decided:** run `release.yml` with `publish=false`, test that APK as an upgrade, then attach the same file to the GitHub release.
**Why:** `publish=true` builds again, so the published file would not be the tested one.
**Changes if:** the workflow can publish an earlier run's artifact.
