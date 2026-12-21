# rosit product requirements

rosit is a private Android scrapbook for people who want to keep everyday photos, notes, and recordings. The first useful outcome is a real memory saved and reopened from Home. Browsing, organizing, and recovering the personal library must work without a rosit account.

| Area | User outcome | Acceptance |
| --- | --- | --- |
| First run | Capture something meaningful before setting up a profile | Dear You offers real capture, Skip, optional App lock, and folder recovery. Confirm a first save only after persistence. Keep interests and starter buckets optional. |
| Personal library | Collect and find memories offline | Capture notes, photos and voice. Receive supported shares through Smart Drop. Browse Home and Diary, search, organize into local Buckets, and recover items from Trash. Titles, people, tags, and bucket assignment are optional. |
| Quick Camera | Keep several views of one moment without leaving the camera | Open from Add or the opt-in Android Quick Settings tile. Capture multiple shots, review them, add an optional caption, and save one private memory. Use on-device dictation when supported and keep typing available. |
| Privacy and recovery | Control who can open the app and recover the library on a new installation | Offer native App lock, manual password-protected export and import, and rolling copies in a chosen Android folder. Explain merge or replacement before restore, and request the folder grant again after reinstall. |
| Revisit | Return to relevant moments on the user’s terms | Ground suggestions in saved data and preferences. Respect resurfacing exclusions, provide a typed fallback for speech, and keep reminders opt-in. |
| Keepsakes | Create something from the personal library | Offer local stories, postcards, recap drafts, capsules, and other keepsakes as available. Share a rendered export through Android’s share sheet at the user’s request. |
| Shared buckets | Invite people to contribute notes, photos, and recordings | Keep sharing opt-in. Require Google sign-in and explicit invite acceptance, enforce membership on the server, and communicate pending, failed, and offline states. Owner removals stop future authorized requests. Copies already held by members remain outside rosit’s control. |
| Updates | Install a compatible APK with a clear recovery route | Show the installed build in Settings. Check for updates when requested, verify the candidate before opening Android’s installer, and explain how to move between signing lines. |

Home, Buckets, Diary, and Keepsakes are the primary destinations. The center Add action opens capture. Feature acceptance uses the existing requirement IDs and phase plans. [Requirements index](../.planning/REQUIREMENTS.md) · [Roadmap](../.planning/ROADMAP.md)

## Privacy expectations

- Personal memories stay in app-private storage. Export, keepsake sharing, folder backup, and cloud contribution each require a user action. Folder providers may sync the user’s encrypted copy under their own settings.
- Memory Whisper prefers an on-device recognizer when available. Its optional device-service fallback may process speech off-device. The editable text route remains available.
- Quick Camera only uses on-device speech recognition. With App lock enabled, app switching preserves the current session. Screen-off or a new app process ends it. App lock can use the device's credential or a separate four- to six-digit Rosit PIN.
- Screen capture starts blocked in private windows. The Rosit PIN authorizes changes to the screenshot preference. PIN confirmation and locked screens remain secure.
- Shared buckets use a separate cloud library. Offline shared snapshots may outlive a remote membership change until the app reconnects. Shared content does not have end-to-end encryption.

## Availability and launch acceptance

- Personal capture and recovery are implemented. Device and provider coverage is documented separately from automated checks.
- Shared buckets are implemented and the production backend is deployed. A signed 1.3.1 candidate exists. Production publication depends on a two-account sign-in and sharing test and live cleanup verification.
- The shortest first-save path targets under 30 seconds. Complete physical-device, TalkBack, and performance measurements before claiming those targets are met.

[Launch evidence](release/VERIFICATION.md#production-audit-2026-12-07) · [Sharing scope and launch gates](../.planning/SHARED-BUCKETS-BRIEF.md) · [UX checklist](../.planning/docs/UX_QUALITY_CHECKLIST.md)
