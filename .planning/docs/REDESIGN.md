# Redesign: "a little place you can't get lost in"

Owner request (2026-12-05): navigation is hard to understand, icons are a mismatched mix, layout and
button alignment feel cluttered. Make it neat, cute, simple, memorable. Long-press memories to file them
into buckets. Many cute, colourful postcard styles. A cute info button that explains each place.
Cinematic motion, in a cute voice. This document overrides DESIGN.md and the "Primary actions" table where
they disagree. Update DESIGN.md to match when done. Local-first, lock gating, accessibility, reduced
motion, both themes, large text and Tamil fallback rules all still apply.

## Rules that make it simple

1. One primary action per screen. At most one filled cherry button visible.
2. Every place is reachable from the bottom bar or one tap from it. Every icon has a visible text label,
   except Back, Search, Settings (gear), Info, Close, Favourite (heart) and More (three dots), which have content descriptions.
3. One icon family everywhere: Phosphor **Duotone** (MIT, pin a version, record it in
   docs/ASSET_PROVENANCE.md), converted to vector drawables. No mixing regular and fill sets, no emoji.
4. Each destination owns one pastel colour, used for its nav pill, header sticker and tiles:
   Home = Ballet Pink, Buckets = Buttercream, Diary = Sage, Keepsakes = Lavender. Search/Settings = Dusty Blue.
   Provide dark-theme variants with 4.5:1 text contrast.
5. Same layout skeleton on every screen: header (sticker icon, title, info button, at most one or two other
   icon actions) → content with 20dp gutters and 24dp section gaps → primary action in thumb reach.
6. Buttons: full width when alone; equal-width pair in a row when two; never a stack of more than two
   outline buttons (use a tile grid or list rows instead).

## Navigation

Bottom bar, five slots: **Home · Buckets · (+) · Diary · Keepsakes**.

- Centre `+` is a raised round cherry button, content description **"Add memory"**, labelled "Add".
- **Diary** merges Timeline and Notes: calendar/list switch, filter chips (All, Photos, Notes, Voice,
  Favourites), unfinished note drafts as a card at the top. Remove the separate Notes tab.
- **Keepsakes** becomes a destination (was a buried button on Home).
- Settings is a gear icon in the Home header. Trash, backup, hidden-from-resurfacing, reminders and
  "What rosit knows" are grouped list rows in Settings.
- Capture sheet: 2x2 colourful tiles (Photo, Note, Voice, Camera) each with icon, name, one short line.

## Info bubble

`RositInfoButton(topic)` in every top-level and feature header: a round "?" sticker. Tapping opens a cute
card (flower sticker, title, one friendly sentence, 2–4 rows of icon + "what it does", button "Got it").
All copy lives in one file. Topics: Home, Buckets, BucketDetail, Diary, Keepsakes, Postcards, Capsules,
LifeLately, Stories, Quotes, Settings, MemoryDetail. Copy must only describe things that work.

## Hold to sort (long press)

On every memory list (Home, Diary, bucket detail, search): long press enters selection mode with a
haptic; tap toggles more. A bar replaces the bottom nav: **Put in bucket · Favourite · Move to trash**,
plus "Remove from bucket" inside a bucket. Header shows "N selected" and Close; system Back exits.
"Put in bucket" opens a sheet of colourful bucket tiles with checkmarks (several allowed, partial state
shown) and "New bucket". Confirm only after persistence succeeds, then a small petal burst from the chosen
bucket. Provide a TalkBack custom action "Select" so long press is not the only route. Trash asks first.
Show a one-time dismissible hint: "Hold a memory to sort it into buckets".
Long press on a bucket tile offers Edit, Pin and Delete.

## Screens

- **Home**: "rosit" wordmark, info, search, gear. Greeting. One large featured memory (instant-photo
  frame for photos, paper card for text/voice). Horizontal bucket shelf. "Recent" as a two-column
  scrapbook grid. No second "Add memory" button when populated (the centre + does it). Empty state: one
  illustration, one line, one button.
- **Buckets**: two-column coloured folder tiles with counts; last tile is "New bucket".
- **Memory detail** (owner request, also the page shown right after saving a new memory): top bar with
  Back on the left and **three dots** (content description "More options") on the right, nothing else.
  Then the pictures as a cute swipeable pager (instant-photo frame, page dots and "2 of 5", tap for the
  fullscreen viewer, which also swipes), then title, then description and story. Voice shows a cute player
  card; a text-only note shows a paper card. No stack of buttons under the content. The three-dot menu is a
  cute bottom sheet of icon+label rows and holds **all** actions: Edit, Put in bucket, Favourite, Make a
  postcard, Tell the story, Don't remind me of this, Move to trash (last, asks first). After the first
  render a saved new memory must show its photos here before any optional prompt covers them; the story
  question and Photo Tuck appear as a small dismissible card below the content, not on top of it.
  Several photos on one memory must all be saved and all be swipeable.
- **Keepsakes hub**: two-column colourful tiles with icon and one-line description, grouped "Make"
  (Postcards, Time capsules, Life Lately) and "Revisit" (Surprise me as a wide hero tile, On This Day,
  Friend stories, Things They Said).
- **Settings**: grouped cards with icon rows.

## Postcards

At least 14 styles, procedurally drawn on the existing Android Canvas exporter (no downloaded art),
each clearly different in colour AND layout: Letter, Polaroid, Scrapbook (keep these enum names, they are
persisted), plus Strawberry Milk (gingham), Sunny Day (sunburst), Mint Soda (stripes and bubbles),
Lavender Dream (clouds and stars), Blueberry Night (dark sky), Peach Picnic (scalloped frame),
Airmail (striped border, stamp), Confetti Party (birthday), Cherry Blossom (petals),
Film Strip, Heart Frame, Sticker Bomb or similar. Text must stay readable on every style; handle no photo,
one photo, several photos, long and Tamil text. Preview shows the exact exported bitmap.
Style picker: horizontally scrolling thumbnail previews with names and a selected check. The postcard
flow is: pick memory → pick style (live preview) → add a message → Share. "Postcard" on a memory goes
straight to the style step.

## Cute cinematic motion

Persistent object: the six-petal rosit flower. Press squish (0.96 scale, ~100ms) on tiles and buttons;
nav pill slides; sheet tiles pop in with a short stagger once; petal burst (bounded, ~12 petals) after a
successful save or filing; postcard preview flips in. Input is never blocked by animation. Reduced motion:
no travel, rotation, burst or stagger; state changes directly.

## Component contract (design/Cute.kt)

- `enum class RositTint { Home, Buckets, Diary, Keepsakes, Utility }` with themed `container` / `content` colours.
- `RositHeader(title, tint, icon, onBack = null, info: InfoTopic? = null, actions)`.
- `RositInfoButton(topic: InfoTopic)`; copy in `design/InfoCopy.kt`.
- `RositFeatureTile(title, subtitle, icon, tint, onClick, modifier)`.
- `RositActionRow` / `RositListRow(title, subtitle?, icon, onClick)` for settings-style lists.
- `Modifier.squishClickable(...)`, `PetalBurst(trigger)`.

## Done means

`clean lint test assembleDebug assembleDebugAndroidTest assembleRelease` passes, instrumentation passes on
API 26 and 35 emulators (update tests to the new labels without weakening them), and screenshots of every
screen in light and dark have been looked at. Keep content description "Add memory" on the centre button.
