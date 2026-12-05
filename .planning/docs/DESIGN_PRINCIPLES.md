# Roshini design principles

Roshini makes it easy to keep a moment and rewarding to revisit it. Cherry Letters gives the app its visual identity, Soft Physics connects motion to state, and the rules below govern how each feature works.

| Rule | Roshini design decision |
| --- | --- |
| 1. Provide value first | Put real capture and a persisted save before optional setup. |
| 2. Disclose progressively | Put rarely used metadata, customization, and sharing options behind a labelled control. |
| 3. Design for convenience | Rank recent buckets in Smart Drop, suggest useful actions in context, and restore interrupted work. |
| 4. Make the next action legible | Use stable navigation, familiar controls, and immediate feedback. |
| 5. Give each screen one primary action | Reserve the prominent Cherry Jam treatment for the current task. |
| 6. Keep controls reachable | Use 48dp minimum touch targets and place common actions within thumb reach. |
| 7. Give content room | Use whitespace to separate sections and keep reading surfaces quiet. |
| 8. Group related information | Keep content and its actions together. Organize settings and filters around user tasks. |
| 9. Design for the moment | Celebrate a kept memory gently. Give unlocking, deletion, and failure clear, calm feedback. |
| 10. Protect readability | Validate actual text, icon, selection, and focus contrast on every supported surface. |
| 11. Keep patterns consistent | Use shared type, spacing, colour, component, and motion tokens. |
| 12. Treat speed as part of the experience | Render local content promptly. Keep slow work off the main thread and measure the result. |
| 13. Design recovery | Cover empty, partial, loading, success, failure, cancel, denial, offline, and lifecycle states as applicable. |
| 14. Name actions plainly | Use Save note, Choose bucket, Unlock, Restore, and Retry. Give expressive copy room in headlines and confirmations. |
| 15. Concentrate delight | Spend motion and illustration effort on the moments defined in the [motion spec](MOTION_SPEC.md). |

## Primary actions and disclosure

| Surface | Primary action | Secondary controls |
| --- | --- | --- |
| Home and Bucket | Add memory | Sorting, cover, and sharing where supported |
| Dear You | Get started, select capture, or Continue, according to the step | Skip or optional privacy setup |
| Little Notes | Save note | More details opens people, tags, and optional metadata. Title is optional; an authored note needs meaningful content. Location and mood appear only when supported. |
| Photo import | Save memory | Recent buckets and optional destination, then supported metadata and import details |
| Voice recorder | Record or Stop according to state | Transcript edits and recording options when relevant |
| Life Lately | Play recap when playable, otherwise Open recap | Scene, audio, and export choices only where supported |
| Digital Postcard | Preview postcard in the editor, Share postcard in the preview | Supported template, audio, and animation options |
| App lock | Unlock | The supported OS credential fallback and help |
| Bucket invitation, if approved | Join bucket | Invitation details and decline |

## Local context and emotional safety

- Suggest a recent or strongly relevant bucket without filing the item automatically. Suggest an existing friend tag when the note matches a known name. Confirm the association with the user.
- Prepare a Life Lately recap locally after a month ends and there are enough eligible memories. Offer a birthday postcard only for an explicitly saved birthday and eligible memories with that person. Treat both outputs as drafts the user can preview.
- Restore interrupted notes, postcard drafts, and import progress. Explain when an expired Android share grant requires the user to select an item again.
- Use explicit tags and preferences for friendship features. Respect hidden people, dates, and memories across prompts, recaps, postcards, and resurfacing. Give deletion clear scope and a recovery path where practical.
- Keep reminders opt-in and free from guilt, streak pressure, or relationship rankings. Core features have no cloud dependency. Track shared buckets, invitations, remote postcards, and sync as separate product decisions in the [roadmap](../ROADMAP.md).

Review each feature against the [quality checklist](UX_QUALITY_CHECKLIST.md) and the [visual specification](../../DESIGN.md).
