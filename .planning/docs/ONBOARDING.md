# Dear You onboarding

**Owning phase** [01 · First-run experience](../phases/01-first-run-experience/PLAN.md)

**Journey** Welcome → first real memory → confirmed save → optional personalization → Home.

| Step | What the user sees and can do | State and branching |
| --- | --- | --- |
| Welcome | “Some moments deserve to stay.” A bundled welcome reel with **Get started**, **Restore a library from a folder**, **Set up App lock**, and **Skip for now**. | Get started opens capture. Skip opens Home with **Add memory**. Reduced motion uses a still poster. |
| First memory | “Let’s keep a little moment.” Choose **Add photo**, **Write a note**, or **Record audio** where supported. The selected capture surface owns its primary Save action. | Save real content with no required title, bucket, or personal information. Request OS access only when required for the chosen mode. Skip goes to Home. |
| Save confirmation | “Your first little memory.” Show the saved photo, excerpt, or playable recording and a **Continue** action. | Enter this state after durable save. Persist the saved memory ID and receipt state so a restart or retry never creates a duplicate. |
| Make it yours | Ask what the user would like to remember more often. Offer editable starter buckets and **Skip**. | Apply choices to Home and bucket suggestions. Leave the saved memory where it is unless the user explicitly moves it or adds it to a bucket. |
| Home | Show the real memory or an empty capture invitation, with **Add memory** as the primary action. | Offer preferred name, capture preference, and reminders later, in relevant contexts. Provide Skip or dismissal and controls to change preferences. |

## Privacy and recovery

- Keep native app lock setup available before import or capture, from both Welcome and the capture entry point. Explain OS unlock, let users continue without enabling it, and handle unavailable credentials or cancellation without blocking capture. An enabled lock gates any private screen before rendering.
- Preserve onboarding progress and recoverable capture drafts. After process death, resume capture or show the existing save receipt, according to persisted state. Preserve drafts on recoverable failure. If access to a selected URI expired, ask for that item again and keep any previously saved items.
- Folder recovery opens Android’s folder picker. The user selects the backup location again after a reinstall and enters the recovery password. After a successful restore, the library is available from Home.
- Record permission denial and provide a clear alternative, such as writing a note or choosing a photo. Keep back behavior predictable and support TalkBack, large text, and reduced motion.

## Activation measure

Measure from the first interactive Welcome to the first durably saved real memory. The shortest supported path targets **under 30 seconds**, subject to testing with users. Include user interaction and picker time in elapsed time. Report them separately from processing time for diagnosis. Record the mode, attempts, completion time, device and build context. Report the skip route separately. A demo entry, draft, or animation is outside the activation count.
