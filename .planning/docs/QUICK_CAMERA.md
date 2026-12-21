# Quick Camera

## Interaction

- **Add → Camera** opens the viewfinder. **Settings → Accessibility → Quick Camera shortcut** opts into the Android tile. The tile takes the same private route and asks Android to unlock the phone if necessary.
- The shutter adds a JPEG to the current draft. The thumbnail stack and count reflect the accepted photos. **Done** opens review, where the latest photo is selected. Tap another print to inspect it or use its labeled remove action.
- Type a caption or dictate with the installed on-device recognizer where available. Recognition starts only after tapping **Dictate** and granting microphone permission. The final result appends to editable text.
- **Save memory** commits one memory with all the staged photos. Closing capture keeps a recoverable draft. Ordinary app switching keeps the unlocked session. Turning the screen off or restarting the process ends it.

## References and lessons

- [Instagram Instants camera](https://about.fb.com/news/2026/05/instants-share-in-the-moment/) makes the viewfinder the destination and the shutter the dominant action. Rosit applies that hierarchy to its private multi-photo draft and review flow.
- The [Daylight layered tile reference](https://in.pinterest.com/pin/1145392117761933143/) suggests using a visibly layered edge to communicate a group. The [editorial photography reference](https://in.pinterest.com/pin/293015519476713532/) gives one photograph the strongest hierarchy. Rosit uses its own paper, cherry and plum tokens for the stack and selected print.
- [Material motion](https://m3.material.io/styles/motion/transitions/applying-transitions) informed the brief thumbnail settle and transition into review. Keep the camera ready between shots and disable these motions when reduced motion is on. Durability and state announcements are independent of animation.
- A Quick Settings tile is an Android entry point. Verify manufacturer-specific button gestures on the intended hardware before adding one to the product contract.
- Share the normal draft, attachment, and Room save path. The tile preference is additive. The change requires no Room schema revision, media relocation, or library reset.

## Acceptance checks

| Check | Evidence required |
| --- | --- |
| First camera access | Request permission on entry. Denial displays a recovery message. Existing gallery capture remains reachable from Add. |
| Multi-photo save | Take three photos continuously, see the count reach three, review all three, save a caption, and reopen one memory with all photos. |
| Shortcut | Enable and add the tile, open another app, then use the tile to reach the viewfinder. Disable the preference and verify the tile stops launching. |
| App lock | With a device credential and App lock enabled, leave and return with the same draft. Turn the phone screen off, resume and verify that authentication is required. |
| Accessibility | Check 48 dp targets, TalkBack traversal and photo counts, large text, reduced motion, caption fallback, and save or permission errors. |
| Update preservation | Use two production-signed revisions on the same test device. Seed a library with notes, photos, a bucket, and a draft before updating. Confirm each survives before publishing. |

Candidate evidence belongs in the review notes. Production upgrade evidence belongs in [release verification](../../docs/release/VERIFICATION.md).

## Candidate review · December 21, 2026

- The debug APK builds and all 74 JVM tests passed. Revyl ran the candidate on an Android 14 Pixel 7 emulator using its numbered test-camera feed. The test used synthetic photos and a synthetic caption.
- The in-app entry captured three distinct shots. Review exposed three selectable thumbnails. Saving with a typed caption opened a single memory showing **1 of 3** and the caption.
- Settings added the Android tile through the system prompt. Opening the tile from YouTube returned to the live viewfinder. Turning the preference off marked the tile unavailable, and tapping it left Quick Settings open.
- The Settings label initially sat outside the actionable switch. The final candidate makes the whole labeled row toggleable. A tap on the label turned it on, and the Revyl hierarchy showed a clickable, checked row containing the label.
- The refined candidate was installed over the earlier debug candidate with the same package and no data reset. The original three-photo memory still showed its caption and three-photo count. Diary also reopened a pre-existing unfinished draft with its staged photo.
- The emulator exposed **Dictate**, but its recognizer returned an error. The caption field remained editable and saving worked through the typing fallback. Positive recognition of spoken audio still needs a device with a working on-device language model.
- At 200% text with Android animations disabled, the camera and one-photo review retained their major actions and the Save button was reachable at the bottom. The standard-size pass also removed one selected photo and saved precisely the remaining two.
- The emulator's device PIN enabled App lock. Rosit returned from YouTube to Settings without another prompt and requested the PIN again after a real process restart. Physical screen-off behavior, end-to-end TalkBack, and camera or motion performance remain unmeasured.
- Use `rosit://home` when tooling must open the main debug activity. The debug APK has a second launcher for the design playground, so package-only launching can land on the wrong surface.
- Final Revyl build `quick-camera-review-3` has APK SHA-256 `ca05e9f8411d2e54f86a7287be83574d8ed2cd1f25fffeba95e9801984bd95b`. The local renders and hierarchy dumps are in `.revyl/quick-camera-review/`.

### 25-point review

**9 / 24 applicable verified, 1 inapplicable.** Passed on the exercised path: 1, 3, 4, 5, 7, 12, 15, 17, 24. Item 23 is inapplicable because the flow offers no suggestions. Remaining items have partial or pending evidence. In particular, the large-text check covers English on one emulator, and the speech error path does not establish positive recognition. The [full checklist](UX_QUALITY_CHECKLIST.md) defines the acceptance for those items.

## Capture-only review

The tile opens a fresh capture without loading existing memories or drafts. Save up to 20 photos with a caption. The caption field appears above the preview and returns to the top on focus. Unlock Rosit to browse the library. On Samsung, add the tile from Edit in the swipe-down panel.
