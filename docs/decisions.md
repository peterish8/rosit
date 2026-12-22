# Decisions

Choices someone could undo by accident, with the reason. Newest first. Replace a decision by adding a new one that names it.

## 2026-12-22

### Shared buckets sit behind one secret password, checked by the server
**Decided:** the shared page opens only after Google sign-in and a password, asked for every time. `backend/convex/door.ts` checks it against a PBKDF2 hash in the `SHARED_PASSWORD` deployment variable, slows repeated wrong tries, and every shared function refuses an account that has not given the current password. The app shows one small "Private" icon and names the feature nowhere else.
**Why:** the owner wants only the people who know the password to reach shared buckets. A check inside the app could be read out of the APK or skipped, so the server decides. The icon hides the feature; the server protects it.
**Changes if:** each bucket needs its own password, or the owner wants the feature public again.

### One way to open Rosit at a time
**Decided:** Settings, "Open Rosit with", offers a Rosit PIN, the phone's own lock, or no lock. Changing it needs the lock that guards Rosit now. Allow screenshots always needs the Rosit PIN as well.
**Why:** the owner asked for exactly one choice. The screenshot rule was already in `AGENTS.md` and 2.0.0 did not meet it.
**Changes if:** the owner wants two locks at once.

### Photos of a memory play by themselves until someone touches them
**Decided:** in the small and the full view, each photo drifts closer for 5.5 seconds and fades into the next, in a loop. A swipe takes over; the reel goes on from that photo after 15 seconds without a touch. Reduced motion turns it off. The numbers are `STAY` and `REST` in `rosit-v2/app/src/main/java/com/peterish8/rosit/v2/Stage.kt`.
**Why:** the owner asked for a show reel beside the diary. This is an approved exception to "avoid perpetual decorative motion" in `AGENTS.md`.
**Changes if:** it costs too much battery or drops frames on a real phone.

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
