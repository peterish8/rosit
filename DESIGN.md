# rosit Design

**Wordmark** `rosit`

**Tagline** Little things, forever.  
**Platform** Mobile-first Android, built with Kotlin and Jetpack Compose.

rosit is a private scrapbook for the photographs, voice notes, conversations, and ordinary moments someone wants to keep. The first minute should feel like opening a letter addressed to you. The hundredth visit should feel like opening a book you have made your own.

## Current design contract · December 2026

This section is the current direction for the next frontend revision. It supersedes conflicting visual examples below; it is a target, not a claim that the current app has been verified. See [the frontend audit and correction plan](docs/ui/FRONTEND-AUDIT-2026-12-07.md) for evidence, priorities and open questions.

**Dreamy, calm, useful.** Give each screen a soft pink paper foundation, one clear purpose and one visual focal point. Carry the welcome's warm atmosphere into the app with a gentle, static rose wash and fine paper grain in light and dark themes. Keep it low contrast behind text and controls; let photos and writing remain clear. Let a person's own memories provide most of the richness. Use cherry as the main accent, sage sparingly, and illustration as a meaningful accent rather than a repeated decoration. Avoid ornamental cards or animation that makes routine work slower.

### Hierarchy and composition

- Give each screen one dominant task action. The persistent Add control is a global shortcut; a contextual action may coexist when it serves a distinct immediate purpose, but two equally prominent controls for the same outcome should not compete. Secondary actions use text or quiet icons and remain labelled and reachable.
- Use a consistent 20dp mobile gutter and the 4dp spacing scale below. Begin with 8–12dp inside a related group, 16–24dp between groups and 24–32dp between sections; adjust for content rather than filling space mechanically. Keep baselines and leading edges consistent. Avoid large empty gaps caused by fixed heights or a decorative hero crowding real content.
- Use one compact screen header pattern with a clear title, optional back and only contextual actions. Reserve large editorial type for an occasional meaningful moment; functional screens and repeated rows should scan quickly. Decorative handwritten type is never the only carrier of essential information.
- Use the shared components for buttons, fields, chips, cards and states. A filled cherry button indicates the screen's main action; use restrained outline or text treatments for alternatives. Keep targets at least 48 × 48dp, including calendar days and icons, with no overlapping hit areas. Labels wrap or reflow at large font scales; never shrink or truncate essential actions to fit a fixed row.
- Inset and scroll content around status bars, navigation bars, keyboards, sheets and cutouts. On narrow screens or large text, reflow side-by-side controls into a vertical layout and allow the entire content and last action to be reached. Keep focus order aligned with reading order.
- Treat empty, loading, populated, error, permission, offline, partial-success and completed states as part of the same design. Explain the state and the next useful action. Never represent a failed search or unavailable media as an empty result.

### Welcome, navigation and content

- Welcome has a native, scalable headline, a short supporting sentence, **Get started**, and optional app lock. The next screen offers **Let’s start**, library restore, and **Skip for now** before capture. Its flower turns slowly while the screen is visible, with a still equivalent for reduced motion. Do not draw fake system status bars. Art is decorative and separate from readable interface text.
- Keep Home, Buckets, Diary and Keepsakes as stable destinations and Add as a capture action. Selection needs a persistent non-colour cue. Preserve each destination's scroll and selection state on return. Give each destination a meaningful empty state without repeating the same flower-and-button template everywhere.
- The writing surface and the user's media take priority over controls. Keep optional title and metadata secondary, and make the selected capture mode's next action obvious. Confirm destructive replacement or draft deletion with accurate scope and recovery language.
- Present settings as scannable, labelled groups. Place detailed privacy explanations with the relevant choice; preserve access to the full explanation. Use real loading and retry states for shared content, updates and media.

### Motion and scrolling

- Motion explains a change, confirms an action or maintains spatial continuity. Press feedback targets 80–150ms; ordinary selection and navigation target 180–300ms. Gesture-driven movement follows the finger and can be interrupted; preserve current state when interrupted. Rare keepsake moments may take longer only when they have a clear purpose and never block the user. These are starting points to measure, not performance claims.
- Scrolling is primarily for reading and finding memories. Preserve native scrolling, momentum, position and accessibility. Use any scroll-linked effect sparingly on a nonessential keepsake cover, never to hide content, trap scrolling or repeatedly animate list rows. No perpetual decorative motion.
- Honour both system and in-app reduced-motion preferences. Keep the same content, actions and outcome with an immediate change or quiet dissolve; do not delay save feedback or hide progress. Verify the result frame by frame and on device before calling it smooth.

### Evidence and acceptance

For each changed flow, review light and dark themes, empty and populated content, small width, 200% text, keyboard and insets, TalkBack, reduced motion and relevant failure states. Capture screenshots and motion recordings on a named build and device. Measure contrast and touch targets; record device performance separately. Keep source review, automated checks, emulator, physical-device and untested evidence distinct. Do not use a successful compile as proof of visual quality or a working flow.

The main product test is simple. Can someone open the app, save a real memory with one primary action after entering or choosing content, and find it again? The first saved memory comes before optional personalization. A name, title, category, person, or bucket can wait.

## Visual direction

**Cherry Letters** is warm editorial design with a few tactile details from physical stationery. Use roughly 70% editorial clarity, 20% scrapbook texture, and 10% illustration as an art-direction heuristic. Navigation, scanning, and writing use a quiet layout. Opening a letter, tucking away a photo, and revisiting a collection can feel physical.

| Uploaded reference, in attachment order | What to carry into rosit |
| --- | --- |
| 1 · Onboarding with a photo mosaic and notification cards | One visual idea, one headline, and one clear action per screen. Dear You uses an original envelope on warm paper. Reminders get their own opt-in moment after the user understands the feature. |
| 2 · `lifelog` photo journal | A calendar and chronological list give different ways into the same memories. Coloured folder silhouettes make Buckets recognizable without a cover photo. Use Cherry Letters typography and controls across both views. |
| 3 · `Memories90` instant prints | A white photo frame, caption space, and a slight rotation make a photo feel handled. Use this treatment for the opening illustration, selected scrapbook spreads, and Photo Tuck. Keep browsing grids aligned and touch targets predictable. |
| 4 · Illustrated paper journal | Grid paper, one strip of tape, and a small hand-drawn mark can organize an export or an empty state. Use quiet writing surfaces in the editor, with the strongest contrast on the note itself. |
| 5 · Photo-led recap | Let one photograph carry a Life Lately cover. Place the title on a surface or a tested scrim. A text-only month can open with an excerpt on paper. |
| 6 · `typo.love` wax-sealed envelopes | Center Dear You around a folded envelope and a single seal. Develop an original cherry wax seal with the six-petal rosit flower. Keep Continue and Skip reachable throughout the reveal. |
| 7 · Handheld friendship letter | Pair a single user-written excerpt with an image in a friendship story or time capsule. Borrow the intimacy of a personal note and the warmth of the printed paper. |
| 8 · Instant photo with pressed leaves | Use a clean photo mat, a paper caption strip, and one small botanical detail in a scrapbook spread. Give the photo and caption separate areas so both remain readable. |

The screenshots and photographs above are design references. Product illustrations, typography, geometry, and motion use rosit's own assets and shared tokens. Track source and license for fonts, icons, illustrations, and any photography used in shipped material. Use the user's own content in their library. Keep sample libraries confined to previews or debug.

## Colour and materials

| Role | Cherry Letters | Midnight Letters |
| --- | --- | --- |
| Canvas | Warm Paper `#FFF8F0` | `#1E181C` |
| Surface | Porcelain `#FFFCF8` | `#2A2026` |
| Soft accent surface | Ballet Pink `#F5DCE3` | `#502936` |
| Primary action and accent | Cherry Jam `#A8324B` | `#F0A9BC` |
| Text on primary fill | Porcelain `#FFFCF8` | Midnight canvas `#1E181C` |
| Main text | Cocoa Ink `#38272E` | `#F5E8E9` |
| Secondary text | Muted Mauve `#76636A` | `#C0AAB3` |
| Subtle divider | Paper Edge `#E7DAD5` | Use a theme-specific divider token |
| Decorative | Rosewater `#EAB8C6`, Sage `#D9E5D2`, Buttercream `#F7E8BB`, Lavender `#E7DDF2`, Dusty Blue `#D9E4EF` | Use richer accents balanced against Midnight surfaces |

- Apply semantic colours through the theme. Reserve the strongest cherry fill for the primary action or selected navigation control. On tinted light cards, use Cocoa Ink where Muted Mauve falls below the text contrast target.
- Use thin, quiet dividers decoratively. Essential outlines, focus indicators, errors, and selections need their own high-contrast tokens and a non-colour cue. Design goal is at least 4.5:1 for normal text and 3:1 for large text or essential UI boundaries.
- Use a quiet paper grain and rose wash on the app background and keep the treatment subordinate to body text, recording controls, and dense lists. Use an occasional low shadow where one paper layer sits over another.
- Preserve photography's colour and original aspect ratio in the viewer. Cropping is a thumbnail or export decision. Make the export crop visible in its preview.

## Type, spacing, and components

| Role | Style |
| --- | --- |
| Wordmark | Fraunces 44sp, 600 at display scale |
| Dear You and editorial display | Fraunces 36sp, 500 |
| Screen title and section | Fraunces 30sp and 22sp, 500 |
| Bucket title | Fraunces 19sp, 500 |
| Note title | DM Sans 17sp, 600 |
| Body and editor | DM Sans 15–16sp, 400 |
| Actions and labels | DM Sans 14–15sp, 600 for actions and 13sp, 500 for labels |
| Metadata | DM Sans 12sp, 500 |
| Decorative handwritten caption | Optional Caveat around 20sp. Use readable body type for essential content. |

Use a 4dp base grid with 4, 8, 12, 16, 20, 24, 32, and 48dp steps. Start with 20dp screen gutters and 24–32dp section gaps. Photo corners are 10–14dp, memory cards 16dp, bucket cards 20dp, and sheet corners 28dp. Primary buttons are about 52dp tall. Interactive targets are at least 48dp, including compact icons.

- **Navigation** follows [the redesign](.planning/docs/REDESIGN.md): Home, Buckets, a raised **Add** button, Diary and Keepsakes, with one Phosphor Duotone icon family and a restrained selected pill. Support system back, insets, and keyboard. Cherry replaces the earlier per-destination pastel navigation colours.
- **Memory cards** use a photo, a text excerpt, or an audio symbol as their leading content. Put title and date in a predictable reading order. Heart, type, and selection states carry accessible labels.
- **Bucket cards** show a user cover or a coloured folder silhouette, a title, and an actual memory count. Keep the grid aligned. Use one selected cover at a time for a given card.
- **Little Keepsakes** includes the six-petal flower, envelope, photo corners, and a small botanical family. Use the flower for welcome, progress, or a few purposeful empty and completion states. Reserve tape, stems, and tilted prints for keepsake compositions.
- Build shared component states in the Compose playground for both themes. Include default, pressed, focused, selected, disabled, loading, empty, error, and success where applicable. Scale with system text settings and bundle a fallback for Tamil characters.

## Dear You

Show one decision at a time with an explicit skip route, back navigation, and resumable progress. Keep the primary action reachable on small screens and when the keyboard is open. The first interactive Welcome to durable save targets under 30 seconds on the shortest path, subject to real user testing. See the [Dear You flow and measurement](.planning/docs/ONBOARDING.md).

| Chapter | Layout and action | What changes |
| --- | --- | --- |
| Welcome | A quiet, original stationery-inspired illustration supports a native, scalable headline. **Get started** is immediately available alongside **Skip for now**, restore and an App lock entry. | Start capture directly or open a usable empty Home. |
| First memory | Offer actual photo import, note writing, and basic voice capture where supported. Keep App lock setup reachable before sensitive capture. | Save real content without requiring a title or organization. Preserve recoverable input on failure. |
| First save | “Your first little memory.” Show the saved photo, note, or recording and **Continue**. | Present confirmation after durable persistence. Resume the same receipt if interrupted after save. |
| Make it yours | Offer one optional interests screen and editable starter buckets. Provide **Skip**. | Update Home and future bucket suggestions. Keep the existing memory where the user saved it. |
| Home | Show the saved memory or a useful empty state and **Add memory**. | Ask for a preferred name, capture preference, and reminders later when relevant. |

Returning launches go to Home or the native unlock gate when enabled. Photo and microphone permissions belong to capture. Reminder permission belongs to reminder setup.

## Core screens and flows

**Quick Camera.** Let the viewfinder fill the available height within a Midnight Letters frame. Use a porcelain shutter, two compact navigation actions and a small stack that reflects the real photo count. Review uses paper-edged prints, an optional editable caption and one Save memory action. The latest print connects capture and review. [Design and acceptance notes](.planning/docs/QUICK_CAMERA.md)

| Surface | Mobile design contract |
| --- | --- |
| Home | Lead with a greeting and one meaningful memory or capture invitation. Follow with a compact bucket section and recent entries. On a populated Home, include at most one contextual question. On an empty Home, show one usable next action. |
| Buckets | Use a two-column folder and cover grid when labels fit, with a single-column fallback. Open an album with its title, a concise action row, and a stable collection grid. A memory can be in several buckets. Distinguish **Remove from bucket**, **Move to trash**, and **Delete permanently**. |
| Diary | Combine the calendar and chronological list with date and type filters. Keep unfinished drafts at the top and offer a direct note entry point without competing with the global Add action. Preserve filter and scroll position when opening an entry or switching tabs. |
| Capture and Smart Drop | Open a compact native sheet with camera, photo picker, note, and voice as available. For incoming photos, show the selection and a quick-save inbox. Include pinned and recent buckets without requiring a choice. For partial imports, say which items saved and which can be retried. |
| Memory detail | Open the title or date, media, caption and story, then management actions. Expand photos into a focused viewer with zoom, dismiss, and an explicit back action. Restore the source scroll position. Use stable imagery and a fallback transition if the source disappears. |
| Search and favourites | Search openable memories by text, transcript, person, tag, and available metadata. Give search a useful empty state and expose favourites without changing the user's buckets. |
| Life Lately | Use one cover or one excerpt for a monthly scrapbook. Combine a few aligned images, captions, and notes on the spread. Preview the exact content before export. Friendship stories, quotes, On This Day, Surprise Me, and time capsules come from eligible real memories. |
| Privacy and preferences | Include lock controls, **What rosit knows**, resurfacing exclusions, reminders, trash, and backup where implemented. Ask before destructive actions. Keep notification text and widgets private by default, and gate every private entry point before content renders. |

## Context and voice

Use the facts the user chose to share. Start with local, deterministic rules. Select a single relevant suggestion after filtering for visibility, hidden people or dates, dismissals, prior answers, and cooldowns. When nothing qualifies, let the Home layout continue without a prompt. Keep controls to edit or reset personalization and allow people to say **Don’t remind me of this**.

**Story Behind the Photo** appears after a successful save when context supports it. Ask one optional question, such as “What’s the little story behind this?” Accept text or voice and preserve the saved entry if the user dismisses the question.

**Memory Whisper** uses visible states for permission, recording, processing, editable result, saving, saved, and recoverable error. Show elapsed time and an audio-reactive waveform only while recording. Keep the original audio or transcript when available. Prefer verified on-device recognition, check English and Tamil support, and provide a text or audio-only path when recognition is unavailable.

Use short, plain prompts and clear operational copy. “Saved to your scrapbook” is confirmation. “This photo couldn’t be saved. Try again.” offers recovery. Reminder copy avoids names, excerpts, and dates tied to a private memory by default. Quiet Companion disables proactive reminders.

## Soft Physics

| Interaction | Proposed behavior |
| --- | --- |
| Press and selection | Button feedback in 80–150 ms. Selection in 180–250 ms with a persistent border or check state. |
| Navigation and viewer | Navigation around 220–300 ms. Expand a thumbnail into its fullscreen destination around 300–400 ms. Let a competing gesture or system back interrupt the transition. |
| Photo Tuck | Lift the selected photo, emphasize the destination, travel to measured bounds, tilt slightly, mask into the bucket, and settle. Start confirmation only after persistence succeeds. Aim for 450–700 ms end to end on the success interaction. If the destination is offscreen, update the state and confirm in place. |
| Envelope and Home reveal | Unfold the letter once. Keep Continue interactive. Reveal saved memories and buckets as a short transition into a functioning Home. |
| Reduced motion and haptics | Use direct state changes or a short dissolve in place of travel, rotation, or overshoot. Use native selection, pickup, drop, confirmation, rejection, and recording haptics only on meaningful events. Honour system preferences and avoid duplicate feedback. |

Animation timings are starting points for device review. Screen readers need a clear focus target and a saved or failed announcement even when visual motion is disabled.

## Design review and delivery

1. **Phase 00** reviews shared tokens, envelope and flower studies, representative cards, and all key states in the playground. Review the approved light and dark pairs with actual rendered text and component boundaries.
2. **Phase 01** verifies both Dear You routes and the first real memory on a running build. Capture evidence of a restart, a save without metadata, and a recoverable failure.
3. **Phases 02–05** review the populated library, import failures, contextual consent and dismissal, interrupted gestures, partial collections, and actual exports. Review basic and enhanced behavior on devices that lack optional features.
4. **Phase 06** checks small and large screens, large fonts, TalkBack, mixed Tamil and English, keyboard, reduced motion, actual haptics, and performance on representative Android hardware.

Use the [25-point review](.planning/docs/UX_QUALITY_CHECKLIST.md), with screenshots or recordings of the running app where available. Record which checks ran on an emulator or physical device, and keep findings visible. The [HTML prototype](rosit-preview.html) reflects the earlier questionnaire flow. The value-first journey above guides Android implementation.

See the [product brief](.planning/PROJECT.md), [requirements index](.planning/REQUIREMENTS.md), and [phased roadmap](.planning/ROADMAP.md) for scope and acceptance criteria.

## 2026-12-06 component colour direction

The owner requested one main colour with multiple shades and at most one additional accent for UI components. Cherry is the main colour family; restrained sage is the secondary utility accent. Use warm neutral surfaces, with accessible contrast and non-colour state cues in both themes. This direction supersedes the per-destination pastel navigation rule in `.planning/docs/REDESIGN.md`. Preserve user-selected bucket colours and postcard artwork as content choices; they do not define the navigation/component palette. Review all component states on device before treating this as verified.
