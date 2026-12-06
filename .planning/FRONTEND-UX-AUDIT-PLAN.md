# rosit frontend audit and design plan

Date: 2026-12-06

## Scope and evidence

Planning and source audit of the native Android Compose frontend, informed by the ten selected design skills and the product, design, onboarding, accessibility, motion and redesign guidance. No product code changed. The running emulator was inspected across several existing light-theme screens; the detailed layout audit below records the device and observed states. Its installed build was not matched to the checkout, so findings are illustrative of that build. No full flow, competitor app, dark theme, TalkBack, timing or physical device was tested. Do not treat source patterns as verified behavior. The 25-point review has not been run; every flow remains unscored pending actual evidence.

## Direction

Make rosit feel like a personal collection of little paper keepsakes: warm editorial structure, real photos as the visual hero, a small vocabulary of original stationery details, and playful choices where the person is making something. Keep capture and reading calm, clear and fast. Use the existing Cherry Letters and Midnight Letters palettes and the six-petal flower; avoid decorating every surface. The user should return because their memories are rewarding to revisit and easy to find, not because of guilt, streak pressure or infinite feeds.

## Audit findings

- **P1 — Keepsakes hub does not follow the approved redesign.** `KeepsakesScreen.kt:309–336` uses a primary Surprise me button followed by full-width secondary buttons; `REDESIGN.md` asks for grouped Make/Revisit tiles and a wide hero. This makes a creative destination read as a settings list. Design a responsive tile hub with clear names and honest empty/eligibility states.
- **P1 — First capture is a long stack.** `Onboarding.kt:133–153` presents note, photo, camera where available, and audio as full-width buttons. This conflicts with the redesign rule against stacks of more than two outline buttons, while the regular capture sheet already has responsive feature tiles (`RositRoot.kt:482–511`). Share the visual choice pattern while preserving Skip, lock access, available capabilities, draft recovery and first-save behavior. Verify reachability with large text and short screens.
- **P2 — Home offers a promising starting point but limited visual variety.** `Home.kt:104–107,146–190,275–368` uses a featured item, bucket shelf and aligned recent cards; photo crops are fixed and the featured item is the first record. This is a source observation, not proof of an aesthetic failure. Explore a restrained editorial composition and mixed content treatments with real sample data. Keep predictable targets, captions and photo integrity; do not make arbitrary masonry the only way to browse.
- **P2 — Discovery depends on hidden interaction.** The one-time hold hint and `Selection.kt:147–149` provide a labelled long-press path and accessibility semantics, but discoverability and actual TalkBack use remain untested. Test whether people can file a memory without instruction; if needed expose a visible More/Select route as well. Preserve selection, multi-bucket partial states and recovery.
- **P2 — Header space is vulnerable on narrow screens.** `Cute.kt:202–232` switches to a second action row only at font scale 1.5; Home includes info, search and settings. Width can be constrained at lower font scales too. Verify short widths, long labels and Tamil, then reflow based on available width if clipping occurs. This is a risk to validate, not a confirmed visual defect.
- **P2 — Design contract drift.** `PROJECT.md` names Timeline and Notes as primary destinations, while the later `REDESIGN.md` explicitly overrides this with Diary and Keepsakes. `DESIGN.md` references the newer navigation but elsewhere retains old screen names. Consolidate these documents after confirming the implemented navigation; do not redesign from the obsolete HTML prototype.
- **P2 — Dense Settings needs task-led visual review.** The observed emulator state uses readable grouped cards, but the visible Library and App updates sections are tall and text-heavy. Assess grouping and information hierarchy on a known build and multiple font sizes before altering copy; preserve accurate privacy and recovery explanations.
- **Evidence gap — Completion and accessibility.** Shared controls include 48dp targets and font-scale handling, and reduced-motion paths exist in source; these do not prove full-flow accessibility, visual contrast, persistence, device performance or quality. `STATE.md` also records open device and performance validations.

## Research and transferable patterns

- [Day One](https://dayoneapp.com/features/) combines multiple media, calendar, search and rediscovery. Its [Android On This Day guidance](https://dayoneapp.com/guides/tips-and-tutorials/on-this-day-view/) shows a route back through the calendar. Apply the principle of easy retrieval and gentle rediscovery using eligible local memories and user exclusions.
- [Zinnia](https://apps.apple.com/us/app/planner-journal-zinnia/id1485310935) brings templates, stickers, frames and washi into a creative journal. Apply the principle of a coherent, ready-to-use creative kit to postcards; provide a usable starting composition and make decoration optional. The source is an iOS listing, so this is inspiration, not Android interaction validation.
- [Stampling's photo-journal comparison](https://stampling.app/blog/best-photo-journal-apps) describes its own stamp-shaped photo keepsakes and visual board. Treat this as a vendor account, not independent proof of results. Its transferable idea is one recognizable material treatment that makes a collection feel personal; rosit can use its own photo mat, flower and paper language.
- [Zapier's journal-app comparison](https://zapier.com/blog/best-journaling-apps/) describes Day One's unobtrusive controls and optional prompts. Translate this into focused writing and optional contextual help, keeping operational labels direct. These sources describe features or reviewer impressions; they do not establish retention or prove what will work for rosit.

## Prioritized plan

### 0. Establish a visual baseline

Record current commit, APK/version and test device. Capture empty, sparse and populated datasets in light and dark: welcome, capture, receipt, Home, Buckets, Diary, memory detail, Keepsakes, postcard and Settings. Include long English/Tamil text, denied permissions, errors, large font and keyboard. Run the repository's 25-point checklist for each major flow, with pass / applicable / inapplicable and evidence per item. Record untested items, not assumed passes.

### 1. Make first value effortless

Redesign welcome → capture choice → editor → confirmed save → optional personalization → reopen. Reuse shared tiles with an adaptive one-column fallback. Keep lock and skip available, protect drafts and confirm only after persistence. Compare shortest paths for note and photo, and time the actual first durable save and separately the skip route with participants. Target under 30 seconds remains a hypothesis.

### 2. Build the visual system around real memories

Create a small set of shared Compose treatments: photo mat, note excerpt, audio keepsake, folder tile, section heading, small decorative sticker and clear action rows. Specify light/dark, empty, loading, selected, error, long text and font-scale states. Use one primary action, 48dp targets and semantic labels. Keep decoration away from dense reading surfaces; maintain consistent crops and access to uncropped originals. Review Home, Diary and Buckets together so navigation and information hierarchy remain coherent.

### 3. Make Keepsakes feel like a creative studio

Implement the approved Make/Revisit hierarchy and responsive tiles. Give each tile a recognisable icon, short explanation and useful empty state. Offer a gentle eligible memory to revisit, respecting exclusions and dismissals. Keep feature availability honest and every destination reachable without long press. Prototype with empty, one-memory and full libraries before implementation.

### 4. Make postcard creation playful and controllable

Follow the existing redesign contract: memory → style with live preview → message → optional Decorate → preview/share. Review a small curated initial view of the existing styles and sticker categories before showing the full collection; use original licensed assets. Preserve drafts, undo/redo, accessible non-gesture controls and preview/export parity. Confirm existing implementation and gaps before adding scope; test long and Tamil text, multiple photos, no photo, restart and actual exported bitmap.

### 5. Add restrained motion and finish

Apply Soft Physics only to meaningful moments: press, nav change, save confirmation and postcard manipulation. Keep input responsive, respect system reduced motion and announce state changes without depending on animation or haptics. Inspect interruption, failure, rapid taps and lifecycle behavior. Refine optical alignment, spacing and consistency in both themes on actual devices.

### 6. Validate and iterate

Run the full 25-point review per major flow, automated checks appropriate to changes, emulator tests and physical-device checks. Include TalkBack, large fonts, dark theme, Tamil/English, keyboard, rotation, offline capture, denied permissions, process death, actual export and measured performance. Conduct task-based usability sessions: save a first memory, find it again, sort into a bucket, make a postcard and exclude a memory from resurfacing. Track completion, time, errors and qualitative feedback with consent; avoid adding analytics against the local-first policy. Revisit visual choices based on observed friction.

## Definition of done

The approved design contract is reconciled; major flows have reproducible screenshots and 25-point evidence; first save and reopen work with real persisted data; key flows remain usable in both themes, large text and TalkBack; failure and privacy states are clear; creative preview matches export; motion respects preferences; and performance/device claims are supported by measurements. Open gaps remain explicitly recorded.

## Detailed layout, component and icon audit — 2026-12-06

### Observed baseline

Inspected the already-installed emulator app (version 1.1.0, versionCode 2) in light theme at 1080 × 1920 pixels, 420 dpi, default font scale: Home with three note entries, Buckets with one empty folder, Diary list, capture sheet, a text memory detail, Keepsakes hub and part of Settings. Checkout was at `d5d6021`; installed APK was not cryptographically matched to it. Screenshots were viewed locally, not retained as project artifacts. Observations describe this single configuration; first run, photo/voice states, keyboard, narrow sizes, dark theme and physical devices remain to be inspected. Fast initial captures caught in-flight navigation transitions; stable captures were used for layout findings.

### Findings and design decisions

| Priority | Surface | What is wrong or at risk | Proposed arrangement and verification |
| --- | --- | --- | --- |
| P1 | Keepsakes hub | Emulator confirms one full-width cherry button followed by a long sequence of identical outline buttons. The repeated shapes give unrelated actions equal weight, make scanning hard, and put postcards below several rows. This conflicts with the approved Make/Revisit hub. | Use a compact header; a wide Surprise me feature when eligible; then labelled Make and Revisit sections with responsive, equal-height tiles and one short descriptor. Put privacy and reminders in their appropriate settings context without removing access. Test sparse content and disabled/unavailable states. |
| P1 | Memory detail | Emulator shows the same note text twice: on the handwritten paper card and again below the title. A large “Don’t remind me of this” control competes with the content even though the same action exists in More. Source: `Detail.kt:123–154,173–191` and `KeepsakesScreen.kt:258–263`. | Show body once, with an accessible, readable full-text treatment; keep the reversible resurfacing control available and accurately stateful inside More or a clearly labelled privacy section. Verify long notes, title-only notes, mixed media and both states before changing semantics. |
| P2 | Buckets grid | The emulator shows the folder card and New bucket tile with different heights, creating a broken baseline and mismatched visual weight. Source uses different card components in `Buckets.kt:90–107`. | Align tiles to a shared responsive grid contract, with consistent top/bottom edges where content permits. Preserve flexible height for long names and large text; test 1, 2 and many folders, 320–360dp widths and 200% text. |
| P2 | Home | The large hold hint, featured note and generous gaps push most of Buckets below the first viewport on the inspected device. The hint is visually more prominent than the user's memory. | Reduce hint prominence and space without sacrificing its dismiss control or explanation. Keep a clear greeting → featured memory → buckets → recent rhythm; use content-aware featured sizes and maintain comfortable touch targets. Compare before/after with note and photo data. |
| P2 | Diary | Calendar and Write a note are equally large side-by-side outlined buttons, followed by a tall chip strip. Filters consume substantial vertical space before entries. Write a note also competes with global Add; the partially visible last chip signals scrolling but its label is cut. | Make calendar/list a compact view control and treat filters as smaller accessible chips; retain direct note access if user testing shows value. Keep the first entry visible where height permits and ensure horizontal scroll is obvious. Test narrow widths and text wrapping rather than shrinking controls. |
| P2 | Bottom navigation | Five equal slots and a raised Add provide clear labels on the inspected device, but `Navigation.kt:79–82,125–136` caps label font scaling at 1.15 and permits ellipsis. A 56dp fixed pill may also be tight on small widths. | Remove the dependence on capped user font scaling; design an adaptive alternative that keeps all destinations understandable and targets ≥48dp. Validate 320/360dp, 200% text, long localized labels, system insets and selection indication. The exact fallback should be tested, not assumed. |
| P2 | First capture | Source presents up to four full-width capture choices and additional Skip/lock controls in a centred scrolling column (`Onboarding.kt:80–88,133–153`). On small screens primary choices and exit/privacy controls may be separated by scrolling. | Reuse the regular capture sheet's visually clear two-column tiles; reflow to one column when space requires. Keep Skip and App lock visibly reachable with a scrollable layout, preserve existing capability checks and recovery. Validate first-run on short screens and keyboard. |
| P2 | Capture sheet | Observed 2×2 tiles have clear labels, consistent alignment and useful contrast in this one light-theme state. Lock action is far below the options and its relationship to the sheet deserves review. | Retain the tile direction; give the optional lock a clearly grouped secondary location, retain early availability, check dismiss/back and all options with large text, short screens and screen reader. |
| P2 | Editor | Source places Save outside the scrolling content and applies IME padding (`EditorScreen.kt:156–238`), which is a good starting point. The three outlined media actions wrap in a FlowRow and details can grow; actual keyboard placement and small-screen reach are unverified. | Audit Note, Photo, Voice, error and keyboard states. Keep Save and current field reachable, make attachment actions compact and consistently aligned, and keep optional metadata behind More details. Do not obscure recoverable errors or hide text. |
| P2 | Header and Settings | Home's wordmark shares one row with three icon actions; `Cute.kt:214–230` only changes arrangement at 1.5 font scale, independent of width. Settings uses tall grouped cards; the inspected section is coherent but requires scrolling. | Set explicit title/action alignment and reflow based on actual available width, not font scale alone. Keep Settings grouped by task with readable supporting copy and avoid compressing targets. Verify both themes, short widths, Tamil and large text. |
| P2 | Keepsakes icon | The observed gift icon reads visually busy/awkward at navigation size; user specifically dislikes it. `Icons.kt:14` maps Keepsakes to `ph_gift.xml`, a Phosphor Duotone gift. A broken vector is not established. | Compare 2–3 simpler Phosphor Duotone candidates representing a collection or keepsake at actual 24dp and in the pastel selected pill, in light/dark and alongside all four nav icons. Test recognition with the visible label, keep family and licence provenance consistent, choose one after visual review. |
| P2 | Component language | Capture tiles, folder cards, outlined controls, list cards and detail surfaces currently use different proportions and visual density. Repeating outlined pill buttons in Keepsakes makes navigation look like a form. | Create a component board showing header, primary/secondary/text buttons, icon buttons, selection chips, memory cards, folder/create tiles, feature tiles, action rows, sheets, empty/error/success in both themes. Define when to use each, common alignment, padding, icon size and states. Use existing 4dp spacing tokens, 48dp targets and flexible text; review on real content before rollout. |
| P3 | Motion and transitions | Immediate screenshot captures during tab changes showed simultaneous old/new content, consistent with an in-flight transition; this alone does not prove a bug or slow animation. | Review a recording on device for interruption, legibility and duration. Reduced motion must remove travel/stagger and keep interaction immediate. Do not treat an in-flight still as the resting state. |

### Typography direction requested by owner

The supplied reference is a relaxed handwritten note. The observed paper-note excerpt looks visually consistent with it, and source `Detail.kt:294–305` uses `RositTheme.type.handwritten`, defined as bundled **Caveat** in `Type.kt:35,92`. Exact font identity cannot be proven from the image alone. Use this existing typeface as the first visual candidate for prominent expressive areas across rosit: greetings, memory excerpts, gentle section introductions, scrapbook captions, postcard messages and occasional empty-state headlines. Review an actual type specimen against the image before committing to a font change.

Give the handwriting a coherent role and size scale; do not apply it mechanically to long reading passages, form fields, navigation, buttons, dates, errors or privacy controls. Use the existing clear DM Sans for functional and extended reading, and retain Fraunces selectively for editorial hierarchy. Long note detail must remain fully legible without duplicating the text. Test Tamil fallback, mixed-script lines, large font, contrast and user-authored long strings. If the owner means a different typeface than Caveat, identify it through a supplied font file or specimen before replacing bundled assets; verify licence for shipping.

### Layout implementation order and acceptance

1. Resolve the detail duplication and competing resurfacing control; confirm state and action remain accessible.
2. Recompose Keepsakes into the approved grouped hub; review icon candidates with the complete bottom bar.
3. Align Bucket card geometry and streamline Home/Diary hierarchy while preserving their current routes and capabilities.
4. Unify first capture and regular capture patterns, then verify editor and keyboard placement.
5. Apply the handwritten role through shared type tokens and expressive components; create a component board and inspect every state in both themes.
6. Audit at 320/360/411dp widths, short and tall heights, default and 200% font sizes, light/dark, mixed Tamil/English, keyboard and TalkBack. Capture before/after screenshots with known build and fixtures; run the 25-point checklist for each major flow and record pass/fail/unverified. Measure tap target bounds, clipping and scroll reach rather than assuming them from tokens.


## Owner visual references: soft, layered memory journal

The four supplied images establish an updated art direction for the proposed redesign. They are visual references, not evidence of implemented functionality or assets to copy. Combine their airy pastel atmosphere, soft-focus backgrounds, layered cards, rounded compact controls and photo-led compositions with rosit's Cherry Letters / Midnight Letters colours and the owner's handwriting reference. This is a refinement of the existing brand, not authorization to add collaborative sharing, social counts, feeds, AI, accounts or network features shown or implied in references.

### What to take from each reference

1. **Pink atmospheric screen:** a gentle colour glow, generous breathing room and a single emotionally resonant moment. Use this treatment sparingly on welcome, a save receipt or a keepsake reveal, with real controls legible and immediately available.
2. **Memory journal screens:** photo-led cards, layered sheets, small rounded controls and a warm blurred backdrop. Translate to a featured memory and an optional keepsake surface, with genuine user content and no fabricated engagement metrics.
3. **Pastel notes grid:** varied card content and sizes, calm background, concise filters and a compact creation control. Adapt the sense of variety to Home and Keepsakes while preserving logical reading order, predictable touch targets and a single-column large-text fallback.
4. **Music memory screens:** soft accent backgrounds, orderly list cards with thumbnails, compact chips and an anchored utility area. Apply the hierarchy to Diary and search; keep metadata and actions legible without requiring translucent surfaces.

### Updated design language

- **Colour:** warm paper and porcelain remain the primary everyday surfaces, with Cherry Jam for key actions and rosewater, sage, buttercream, lavender and dusty blue as semantic accents. Use subtle cherry/rose gradients as atmospheric backdrops for selected hero moments. Create deliberate Midnight Letters equivalents instead of inverting light gradients.
- **Depth:** use a restrained stack of paper or translucent-looking cards, soft shadows and thin outlines. Maintain an opaque or high-contrast fallback beneath text; do not depend on platform blur or use background transparency that compromises readability. Verify actual contrast in both themes.
- **Layout:** use an editorial hierarchy with one clear focal area, then useful content and short sections. Introduce controlled card size variation where it improves scanning, while preserving aligned gutters, accessible reading order and predictable grid behavior. Avoid covering interactive controls with decorative overlap.
- **Typography:** use the previously requested handwriting style, with bundled Caveat as the first candidate, prominently for greetings, selected memory excerpts and expressive headings. Pair with DM Sans for navigation, buttons, form labels and long content, and Fraunces where its editorial character helps. Confirm the specimen, Tamil fallback, long strings and system text scaling.
- **Components:** create a compact family of rounded memory cards, photo-led tiles, paper note cards, bucket cards, grouped feature tiles, compact filter chips, icon controls and one clear primary button. Use visual hierarchy rather than repeated large outlines. Maintain clear press, selected, disabled, focus, loading and error states; targets remain at least 48dp.
- **Navigation:** retain the approved Home, Buckets, Add, Diary and Keepsakes architecture. Study a visually lighter bottom bar inspired by the references without making labels too small, obscuring content or capping accessibility font size. Replace the awkward gift icon with a more legible family-consistent candidate after review.
- **Imagery and texture:** photos and personal writing are the hero; no fabricated content in real libraries. Use original, licensed illustration assets, subtle paper grain or soft glows only where they support the moment. No large blur behind functional text and no mandatory motion.
- **Motion and performance:** use gentle, interruptible state transitions and restrained depth, with direct reduced-motion alternatives. Profile on representative Android hardware before adopting blur, large translucent layers or complex animation; use static gradients or opaque surfaces when needed.

### Screen translation and acceptance

- **Welcome and first save:** a soft cherry-paper glow, envelope/flower and handwritten greeting, with visible Get started, Skip and privacy entry. Capture stays fast and first-save confirmation follows persistence.
- **Home:** a personal greeting and one generous featured memory over a quiet background, followed by a tidy bucket shelf and varied but aligned recent cards. Avoid a wall of buttons and let the user's photos lead.
- **Buckets:** tactile, consistently sized folder/cover cards and a clearly distinguished create tile. Preserve actual counts and readable labels.
- **Diary:** compact view switch and filters above readable cards, dates and thumbnail treatments; use gentle accents rather than oversized pills. Keep accessible chronological reading and calendar views.
- **Memory detail:** a focused photo or paper note on a quiet surface, clear title and story, and one More menu for management. Display note text once, retain legible long-form reading and prevent decorative background from competing with media.
- **Keepsakes:** use grouped Make and Revisit cards, a modest featured action and meaningful icons. Postcards become the richest creative surface with preview/export fidelity.
- **Settings and editor:** carry the palette and rounded shapes into orderly, high-contrast rows and fields; protect keyboard access, error recovery and the primary Save action.

Before implementation, create and review a small component board and representative Home, Diary, memory detail and Keepsakes designs in light and dark, with a real-content fixture, sparse and populated states, long Tamil/English text and large fonts. Verify rendering, accessibility and performance on a running build. The supplied references are aesthetic targets; similarity to a screenshot alone is not acceptance.

## Detailed design contract and execution plan

This section refines the preceding audit into implementation-ready direction. The owner's handwritten specimen and four app references are the current visual inspiration. Preserve the functional, privacy, accessibility and first-save requirements in the project documents. Resolve any earlier visual wording in favour of the reference-led direction here; do not treat a visual reference as a feature specification.

### 1. Design intent

**A little place where memories feel collected, soft and alive.** The UI should feel like a personal scrapbook with the clarity of a useful Android app. The four references contribute atmospheric colour, soft layered surfaces, cards with different content types, gentle rounded controls, photographic emphasis and confident use of whitespace. The handwriting specimen contributes an intimate personal voice. Rosit's own identity comes from Cherry Letters, the six-petal flower and the user's actual memories.

Create a visual rhythm of **atmosphere → personal content → clear action**. Keep normal reading surfaces calm. Concentrate bolder glow, layering and transitions in welcome, first save, featured memories and keepsake creation. Do not use decorative blur as a substitute for hierarchy.

### 2. Reference-to-product mapping

| Reference | Specific visual cues | rosit application | Boundary |
| --- | --- | --- | --- |
| Handwritten sentence | Relaxed, slightly irregular handwritten rhythm and friendly personal tone | Greetings, short memory excerpts, expressive section introductions and postcard messages; begin by comparing bundled Caveat to the specimen | Keep functional copy and long reading in a legible companion face; image alone cannot prove font identity |
| Pink atmospheric canvas | Diffuse cherry-pink and peach light, grain, large central message, restrained circular controls | Welcome, save receipt and selected keepsake reveal | Tone down saturation for the brand; preserve contrast and immediate access to actions |
| Pink memory app | Soft-focus image backdrop, stacked rounded cards, content-first photos, compact pills and playback | Home feature, memory detail, audio card and keepsake previews | No invented social metrics, sharing or content |
| Pastel notes app | Varied card sizes, photo/quote/audio content, compact filter chips and creation control | Home recent memories, Diary filters and Keepsakes cards | Maintain predictable navigation and logical reading order; avoid overlapping touch targets |
| Music memory app | Calm tinted background, consistent list rows with thumbnails, compact chips and anchored controls | Diary/search results and restrained navigation | No media features solely because the reference shows them |

### 3. Visual system and component contracts

**Colour and surfaces.** Retain the semantic theme roles in `design/Color.kt`. Use warm paper for the base, porcelain for readable cards, cherry for the principal action, and restrained rose, sage, buttercream, lavender and blue for meaningful accents. Develop an atmospheric gradient from existing colours for hero surfaces, not a new untested global background. Specify equivalent dark surfaces and verify the actual rendered text and essential boundaries against project contrast targets. Avoid white text on unpredictable photos: place it on a tested scrim or solid surface.

**Typography.** Compare the actual bundled Caveat specimen with the supplied handwriting image at multiple sizes; the screenshot does not establish its exact font. Create shared handwritten display, greeting and short-caption roles instead of arbitrary per-screen styles. Retain DM Sans for actions, labels, data, errors, forms and extended reading, and Fraunces selectively for editorial titles. Define hierarchy through size, weight, line height and spacing; use bundled Tamil fallback and avoid rendering essential text only as an image. Validate long strings, mixed Tamil/English and 200% text.

**Card families.** Define and build a reviewed gallery of (a) photo memory with clear caption, (b) handwritten note excerpt with an accessible full reading path, (c) voice memory with playback state, (d) bucket/cover and create bucket, (e) Keepsakes feature and (f) utility/action row. Define each component's padding, alignment, corner radius, aspect behavior, thumbnail crop, light/dark colours, pressed/focused/selected/disabled/loading/error states and semantic role. The same action must not look like a selection control on one screen and a destructive action on another. Photo cropping is for previews; preserve original media in the viewer.

**Buttons and controls.** One filled primary action when a screen needs one; use compact secondary controls and labelled icon actions for supporting tasks. Minimum 48dp interaction targets, meaningful state cues beyond colour, clear focus, and sufficient separation between nested actions. Group mutually exclusive chips consistently; allow scrolling with visible affordance or wrapping where appropriate. At narrow widths and large text, reflow or stack before clipping, shrinking or overlapping. Save remains reachable above the keyboard with errors visible.

**Depth and motion.** Cards may appear gently layered through spacing, subtle shadows, thin edges and small offsets where they cannot obscure text, selection or touch targets. Use transparent-looking colour overlays only when contrast is verified; provide opaque fallbacks. Animate meaningful changes using the project's motion contract, keep gestures interruptible, and honour reduced motion. Measure frame performance on Android before shipping expensive blur or large compositing layers.

**Icons.** Audit the entire Phosphor Duotone family at actual navigation and header sizes. Replace the current gift candidate with a simpler symbol that conveys kept memories, selected through a small labelled comparison in both themes; retain consistent icon weight and asset provenance. Preserve visible nav labels and accessible descriptions for icon-only controls.

### 4. Screen-by-screen layout specifications

**Welcome and first capture.** Use a subtle warm gradient and envelope or flower as an atmospheric focal point. Place the handwritten greeting and concise explanation above an immediately reachable Get started action; keep Skip and optional App lock discoverable. First capture uses the same choice language as the main capture sheet: Photo, Note, Voice and Camera where available, in an adaptive grid. Preserve draft restoration and avoid blocking interaction for animation. Receipt shows the actual saved memory and a single Continue after persistence; optional personalization follows.

**Home.** Header contains the wordmark plus labelled or accessible utility actions, reflowing by available width. A handwritten greeting leads into a content-led featured memory, followed by a compact bucket shelf and recent memories. Use photo-led tiles, note paper and voice cards with a common geometry and clear captions. Reduce visual weight of the dismissible hold hint. Keep the centre Add reachable and avoid a second competing filled action on populated Home. Empty Home gives one clear route to a real first save.

**Buckets and bucket detail.** Use equal-geometry grid cells for folder/cover and New bucket at normal sizes; allow cells to grow for long labels and switch to one column when necessary. Place count under title. Detail presents a clear title, relevant management actions and stable memory grid. Keep selection, multi-bucket filing and removal semantics intact.

**Diary and search.** Use a compact list/calendar switch, then accessible filters and chronological content. Separate note creation from filtering without duplicating visual emphasis of the global Add button. Cards align thumbnails, title, excerpt, date and favourite consistently. Clearly show no-results and reset/retry where applicable. Search input remains reachable, and opening/back restores the relevant state.

**Memory detail.** A simple back/More top bar precedes photo pager, voice player or readable note. Render note text once; if expressive handwriting is used as an excerpt, ensure full text has a clear, nonduplicative reading experience. Put management and the reversible resurfacing control in a discoverable, clearly labelled More/privacy location. Keep optional story prompts below the content and non-blocking. Verify multiple photos and error/missing-media states.

**Keepsakes.** Use a restrained feature hero for Surprise me and two clear groups: Make (Postcards, Time capsules, Life Lately) and Revisit (On This Day, Friend stories, Things They Said). Equal-geometry responsive feature cards contain a meaningful icon, title and one-line description. Show honest empty/eligibility states and preserve access to privacy/reminder controls. Avoid a long stack of equivalent outline buttons.

**Postcard and editor.** Follow the existing memory → style → message → optional Decorate → preview/share flow. Use soft layered preview and a manageable style selector; preserve accessible non-gesture controls, undo/redo, drafts and exact export parity. The memory editor uses calm writing space, compact attachment controls, progressive metadata and an anchored primary save. Test long content, keyboard and denied permission states.

**Settings and shared surfaces.** Organize settings into task-based groups of aligned icon rows and clear explanatory text. Sheets, dialogs and empty/error states use the same component vocabulary, meaningful action order and explicit dismiss/back behavior. Do not trade privacy or recovery clarity for shorter copy.

### 5. Phased delivery and gates

1. **Baseline and decisions:** record source commit, build identity and device; document current layouts and evidence. Resolve navigation/document drift and verify the existing font against the reference. Inventory implemented components before proposing replacements.
2. **Visual exploration:** produce one cohesive component board and representative Home, Diary, memory detail and Keepsakes designs, including light/dark and sparse/populated content. Compare icon candidates at real size. Review typography, hierarchy, action placement, contrast and creative direction against both image sets.
3. **Shared system:** update semantic theme, typography, icons and reusable component states in Compose. Build a representative playground; avoid duplicated screen-specific primitives and keep existing capabilities and data contracts intact.
4. **Core journey:** implement welcome, first capture, save receipt, Home, Buckets, Diary, memory detail and navigation. Fix observed detail duplication, conflicting action placement, uneven grid cells and hierarchy issues. Preserve local persistence, privacy and recoverable drafts.
5. **Creative journey:** implement the grouped Keepsakes hub and refine postcard style/decorate/preview experience using existing capabilities. Verify actual output matches preview and keep sharing user initiated.
6. **Polish and validation:** review motion, colour, spacing and optical alignment; verify both themes, 320/360/411dp widths, short screens, large text, mixed Tamil/English, TalkBack, reduced motion, keyboard, offline, lifecycle recovery and export. Run appropriate automated tests and 25-point reviews per major flow; record measured device/performance evidence separately.

### 6. Reviewable acceptance criteria

- A design board demonstrates the supplied handwriting and soft layered references in rosit's own palette across all four representative screens, without introducing unsupported product features.
- Every screen has a clear visual hierarchy and appropriate primary action; button alignment, grouping, spacing and touch targets have been inspected, not inferred solely from code.
- The chosen Keepsakes icon remains recognisable with its text label at actual size in both themes.
- Empty, sparse and populated states use real or explicitly marked debug content. Long notes, Tamil/English and large text remain readable and reachable without obscured controls.
- Private/offline guarantees, accessible navigation, reduced motion, persistent-save confirmation and failure recovery remain intact.
- Light/dark screenshots, automated results, emulator and physical-device observations, usability findings and measured performance are recorded separately. Any missing evidence remains open; a source review or mockup is not a device pass.
