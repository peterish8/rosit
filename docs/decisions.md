# Decisions

## 2026-12-30

### Two ways of hearing, side by side
**Decided:** tinyasr is added next to the phone's own speech recognition, and the owner changes between them in Settings, Hearing you. The phone's own stays the default. The languages are not in the app: each is a download of 32 to 39 MB, on a tap, and the first one brings 2 MB more for telling a voice from silence. One of the two is removed after a few versions.
**Why:** the owner asked to have both, to see the difference, and to keep the app small. tinyasr also writes words while somebody talks on phones older than Android 12, and in Tamil, Hindi and other languages the phone may not have.
**Changes if:** use on real phones shows which one to keep. The Architecture page says what to remove for either.

### Words heard live are kept as they are
**Decided:** when live hearing kept up, its words are used at once. The whole recording is read again only when hearing fell behind or gave nothing.
**Why:** on three one-minute English clips spoken by a computer voice, reading again was not better (8.6, 1.6 and 3.1 percent of words wrong, against 7.0, 1.6 and 1.6 live), and it adds a wait.
**Changes if:** real voices show that a second reading is clearly better.

### The engine is committed as a built library
**Decided:** `librosit_ears.so` is in the repository with its checksums, beside the source and the script that builds it.
**Why:** the release workflow and other computers then need no Rust or NDK. It changes only when the pin moves.
**Changes if:** the workflow gets a Rust step that gives the same file.

### Hindi and Marathi keep English words in English letters
**Decided:** the packs offer two ways of writing these languages. Rosit uses the one that leaves English words as they are.
**Why:** people mix English into everyday talk.
**Changes if:** the owner wants everything in Devanagari.

## 2026-12-29

### The story player has one row of controls
**Decided:** Previous, play and Next stay at the bottom of every page, in the same place. Pressing the photo opens it. Read all and Open memory are beside the words. Exit story is gone, because Back does the same.
**Why:** the owner asked for the app to feel smoother and easier. In a long letter the controls were below the words, and every kind of page had them somewhere else.
**Changes if:** a phone check shows the row is in the way of the letter.

### Scan findings are fixed where they are true
**Decided:** a code scan (GitRoll) was read finding by finding. Ignored file results, repeated words, versions outside the catalog and nested conditions were changed. Findings that are false, or whose change would alter behaviour, stay. No rule was switched off to lower the count. Large functions are split in a separate pull request after 2.4.0.
**Why:** a release that moves people's memories to a new database version should not also carry a rewrite of large screens.
**Changes if:** the scan is made part of the checks.


## 2026-12-28

### Collections and stories follow the existing stage
**Decided:** The collection shelf places names and counts on the sky with small overlapping photos. An open collection uses the warm bucket interior. The story player starts with photo above letter and uses the existing stage and gestures. Video entries pause and offer the memory viewer for playback.
**Why:** This keeps the chosen Last Light direction and does not mistake a poster for a playing clip.
**Changes if:** The story player gains verified inline video playback.

## 2026-12-27

### Incident dismissals follow photos across dates
**Decided:** Across dates, suppress an incident when at least two distinct photo fingerprints match a dismissed incident. Keep journal dismissals specific to the day.
**Why:** Corrected capture times can move a rejected group. A single shared photo should leave a different outing visible.
**Changes if:** Rescan tests show that the threshold hides unrelated outings or brings back rejected groups.

### Journal and memory controls

- Group thoughts by an immutable local date. Ordinary memories and journal entries share media storage and the capture pipeline. Do not create a day record for a missed call.
- Photo suggestions default off. Analyze only on the open, unlocked Suggested screen. Background processing is deferred.
- Show one thought at a time. Open the month from the journal header and let the reading panel move down. Picking a date closes the month. Keep the full Look Back calendar available for long-press photo actions.
- Put accepted suggestion photos straight into the same Talk, Write and photos-only choices. Return to the journal day after saving a thought, select the saved thought, and let people add the whole day to a story from entry details.

- Home has one numbered Drafts button. It always opens the list. This supersedes the previous Continue action.
- Diary, Text and Facts for a kept memory use the current saved letter. Compare versions by swipe or tap, then keep the chosen text explicitly. The exact saved text keys the in-session cache. My words and Original still show the source material. Empty memories offer the editor.
- Opening the media view starts the selected video. Returning to the words pauses it. Manage videos remains under Edit for removal and undo.
- Add recording uses the same microphone and local speech stream as a new memory. Stage the recording as a draft first. Attach audio and transcript together without replacing earlier audio or the saved letter.
- Chats use the other member’s display name for pairs when available. The conversation ID stays the same. Groups use their existing names.


## 2026-12-26

### Typed words stay original through restyling

- Typed-only memories keep the source words separately from the selected letter style. Diary, Text and Facts can be previewed and changed back to the original without replacing it. The source stays on the phone and is not added to shared-memory payloads.
- Home lists up to 20 recent memories below the featured and pinned entries, without repeating them.
- Mixed-media reels follow each memory's saved asset order. Videos wait for a tap. Tap a photo to open the zoomable view and swipe up to close it.

### Everyday capture and review

- The picker offers Talk and Write while no photo is selected. It uses the same two moving controls as the page after Done. Choosing a photo keeps that page, with a separate option to keep only the photos.
- A calendar date or a bucket belongs to the capture that started there. Ordinary saves return to Home with an Open action. A dated draft returns to its day. Keep the existing Quick Camera boundary.
- Shared plain text, including URLs, opens as editable words behind the lock. There is no URL fetch or automatic Keep. An incoming intent cannot displace an active recording or a pending save.
- Continue opens the newest draft. Its adjacent count opens all drafts. Editing history lives in memory for one draft. It never includes media files.
- Search filters narrow direct matches and optional meaning matches alike. The first Home sentence and later swipes must use the same privacy rules. Omission from suggestions leaves the ordinary library and explicit pins alone.
- The cover is the first photo in the existing order. Moving a photo changes only this memory's links. A stale order or stale Undo fails without removing media.
- Playback bookmarks and conversation drafts last only for their session. They are never included in backups. Leaving a conversation keeps unsent words for the same account and thread during that visit.
- A backup check opens and validates the archive up to the first restore write. Checking does not test the destination database or guarantee a future restore. Exporting a letter writes readable text to the chosen location and omits the recording and original transcript.


Choices someone could undo by accident, with the reason. Newest first. Replace a decision by adding a new one that names it.

## 2026-12-25

### The shared password is asked once on a phone, and Rosit's own lock guards it after that
**Decided:** after the first right password, the private page opens with one tap for that Google account: from the bar button or the hold in Settings. The phone keeps only the account's id (`V2Prefs.door`), never the password. An ended Google sign-in is renewed by that tap. Signing out, or a new server password, asks again. A bucket opens on its conversation, and an invitation can be pasted as the whole message.
**Why:** the owner found giving a password and signing in again and again too hard, and said the main lock screen is enough.
**Changes if:** someone else uses a phone without opening lock, or the owner wants the password back.
**Supersedes:** "asked for every time" in "Shared buckets sit behind one secret password".

### The private page opens on a five-second hold, and its bar button is opt-in
**Decided:** 2026-12-25. The lock at the end of Settings ignores taps. The button left of the bar appears only after a switch inside the private page is turned on. Release notes and commit messages do not mention either.
**Why:** the owner does not want it found by chance.
**Changes if:** the owner asks for it to be visible.

### A pull request tests the debug build and builds the release beside it
**Decided:** `android.yml` runs two jobs side by side. On a pull request, one runs the debug tests and uploads a test APK, the other runs release lint and builds the release, without the release tests and the "vital" lint. A push to `main` that the workflow is not set to skip runs both. Pull request builds are never given the release key.
**Why:** a code change took 7 to 12 minutes to check; the two jobs took about 6 minutes 20 seconds. The release tests still run on `main` and in the release workflow.
**Changes if:** something passes a pull request and then fails only in the release tests more than rarely.

## 2026-12-23

### Talk on the home screen asks before it listens
**Decided:** the widget's Talk button opens "Talk or write?" behind the lock. Listening starts with a tap inside Rosit. The widget shows the sky and a question, and nothing from the library.
**Why:** a link from outside must never start the microphone, and a home screen can be seen by anyone.
**Changes if:** the widget gets a one-time proof like the nightly call's, and the owner asks for it.

### Small touches use Android's touch feedback
**Decided:** `Touch.kt` uses the view's own haptic constants, not the vibration motor. On by default, with a switch in Settings.
**Why:** it needs no permission, feels like the phone it is on, and the phone's own setting can turn it off.
**Changes if:** the owner asks for longer patterns.

### Faster screens speeds up time, not the springs
**Decided:** the switch in Settings runs the clock of travelling pieces at twice the speed (`Motion.pace`). Every curve keeps its shape and overshoot; what waits for a piece to arrive waits half as long. It is off by default. The sea, the sky, the photo reel with its fades, how long a message stays and the two-second wait before a delete stay on real time.
**Why:** the owner likes the motion but finds it slow, and asked for the same curves in half the time.
**Changes if:** the owner wants it on for everyone, or a choice of speeds.

### An update is offered, never forced
**Decided:** Rosit shows an update and explains it, and the phone's owner presses Download. Nothing locks an old version, and there is no "you must update" switch. 2.2.0 is only "first" because the code that picks a small file is in it: an older Rosit knows one file name, `rosit.apk`, and always gets the big one.
**Why:** a forced update could shut someone out of their own memories because of a bad release or no internet. Every release has all three files, so nobody has to go through 2.2.0; 2.1.1 can go straight to the newest.
**Changes if:** a server change would break an old version. Then that version is told so, and its memories still open.

### 2.2.1 follows 2.2.0 at once
**Decided:** a small update came right after the big one.
**Why:** only the update after 2.2.0 can show that a phone picks its own file. The owner wanted that proved now, not at some later release. The update page says "made for this phone" when it does.

### One book holds many thoughts
**Decided:** a kept book has a button, "Add a thought". Each thought is its own entry with its date, words and voice (`book_notes`, database version 10). It never changes the first "What it said" and "What you felt". A thought with nothing in it is not kept. One can be taken out, with Undo. Search reads all of them.
**Why:** the owner wants to come back to the same book and add what they felt, or did not feel. A book means something else a year later, so old thoughts are not overwritten.
**Changes if:** thoughts need photos of their own. Photos belong to the whole book now.

### Rosit says what it is doing with a voice
**Decided:** after talking about a book it says "Writing…", the pen moves a little, and a soft light passes over the words. Not "Listening back".
**Why:** the owner read "Listening back" as if Rosit were talking back. Say what the person gets, not what the machine does.

### Search by meaning is one small star
**Decided:** in Books it is a plain star in a 34-unit circle. The place to touch is still 48.
**Why:** a star inside a magnifying glass was too much to read at that size, and the search field below already has the glass.

### The bar beside Books bounces once
**Decided:** it follows the finger along an S-curve, goes a little too far once when let go, and settles. A test holds how far.
**Why:** the owner asked for real weight and a bit of extra bounce. More than one swing looks loose.

### Leaving never costs anything
**Decided:** every step of making a memory has a way out, the photo question too. Its cross puts what is there in Drafts. Books do the same at the top of their shelf.
**Why:** the owner got stuck on "Photos from today?" with no way back.

### A call goes on at the ear
**Decided:** while a microphone is open the screen does not time out. Held to the ear it goes dark through Android's proximity lock, which does not count as switching off, so Rosit does not lock or stop. Really switching the screen off still does both.
**Why:** the call used to end by itself in the middle of a sentence.

### Time is told the way people say it
**Decided:** "3 weeks ago", "6 months ago", "100 days ago today". Round days come first on Home. Past two people it names one and counts the others; it never guesses "family" or "friends".
**Why:** the owner wanted weeks, months and 100 days, not only years. Rosit knows names, not what people are to each other.

### The README pictures are drawn from the app
**Decided:** `docs/art/draw.py` reads the skies, icons and font from the app's code and draws the three SVG pictures. Nobody edits an SVG by hand. The memories in them are made up.
**Why:** the owner wants them to match the app exactly. Pictures made by hand would drift from it, and screenshots could show something private.

### A release is three files, and the phone picks its own
**Decided:** `rosit.apk` works on every phone and is in every release. Beside it are a small build for 64-bit phones and one for 32-bit phones. From 2.2.0 the app downloads the small one that fits. Code for x86 is left out of all of them.
**Why:** the owner found 70 MB too much. 2.1.1 and older ask for `rosit.apk` by name, and it is the file to share with someone new.
**Changes if:** Rosit moves to a store that splits the app itself.

### The nightly call may wake the phone, on the minute
**Decided:** Rosit asks Android for a full-screen intent and an exact alarm, and the ring goes on until it is answered, put off or 45 seconds old. The app itself is not shown over a locked screen: the phone's lock and Rosit's lock both come first. The notification says Rosit, never the chosen name or photo.
**Why:** without the first Android 12 and newer refuse the call; without the second it can be minutes late.
**Changes if:** Rosit goes to a store that allows exact alarms only for alarm clocks.

### Settings is five parts, and an update has its own page
**Decided:** a tap makes a part larger where it is, one at a time. A tap on Updates looks for a new Rosit; if there is one, the sheet grows into a page with every line of its release notes and one big button. Nothing is downloaded before that button.
**Why:** the owner found fifteen rows cluttered, and wants to read what changed first.

### One sea film, coloured by the hour
**Decided:** `sea.mp4` and the still `sea.webp` are the sea at dusk. Their colours are changed on the phone for the hour, with numbers measured from the four films it replaced. `toneAt` in `World.kt` then shifts sky and sea a little all day, and a test compares every half hour with the one before. Light lies on the water in broken strips, not one smooth glow.
**Why:** four films of the same waves were 13 MB, and only one could play, so the sea stood still whenever the light was between two of them.
**Changes if:** a different sea is filmed for some hour.

### The nightly call looks and works like a phone call
**Decided:** the moon is the caller. A photo chosen in Settings is laid into it, 60% photo and 40% moon; without one it is the plain moon. The name is Rosit until another is typed in Settings. Both stand with the time and the last spoken lines below it, a round Mute, and a round red button to hang up. The photo is a small copy on this phone. Photo and name are not in backups and not in the ringing notification, which anyone can see on a locked phone.
**Why:** the owner asked for a real call with their own photo.
**Changes if:** the owner wants the photo on the lock screen too.

### The same words can be told in four ways, and nothing said is lost
**Decided:** a diary, a text, just the facts, or the exact words. It is asked once, and can be switched on the page before keeping. On a kept memory, three dots beside the voice open the same choice. There it is only a preview until "Keep it this way", which has Undo. What was said is stored apart and never changes.
**Why:** the owner wanted to compare and keep whichever they like. A letter written by hand must not vanish because of a tap.
**Supersedes:** the three styles named below.

### Home's sentence goes through every memory, and no AI writes it
**Decided:** swiped left or right, the sentence tells of the next older or newer memory, with its photo and its voice bar. The time in it is worked out on the phone. The rest is the title, which was written once when the memory was kept.
**Why:** writing a line for every memory every day would cost money and send words out for nothing new.
**Changes if:** the owner wants a separate line per memory. It would then be written once, with the letter, never daily.

### After the photo, Rosit asks: talk or write
**Decided:** Done leads to two buttons. Write opens the page with the keyboard and never touches the microphone. The nightly call does not ask; it is a call.
**Why:** some people would rather type.

## 2026-12-22

### Books are separate from memories
**Decided:** books have their own tables, folder, list and search. They are off until turned on in Settings, then open from a round button that a swipe on the bar brings out.
**Why:** the owner asked that they never mix with ordinary memories. One missed filter on a shared table would leak a book into Home, the calendar or the nightly call.
**Changes if:** the owner asks for one search across both.

### Finding by meaning runs on the phone, with three models to choose from
**Decided:** no server and no answer-writing model. Light, Balanced and Best are downloaded from fixed versions on Hugging Face, on a tap. Rosit suggests one from the phone's own details. Words alone always work.
**Why:** the texts are private, and phones of about three years old must manage. In the top three the right book was found for about 88.9, 92.4 and 94.6 of 100 made-up questions, measured on a computer. The owner accepted these numbers for the first version.
**Changes if:** a better small model appears, or real use shows misses. Measure with `docs/plans/books-search` first.

### 2.0.2 was folded into 2.1.0
**Decided:** 2.0.2 (22) was merged but never published. Its changes ship with 2.1.0 (23).
**Why:** review found small mistakes after the merge, and one tested update is better than two.

### Each memory is asked how to write it
**Decided:** once there are words and before the letter is written, Rosit asks: a diary, a text, or just the facts. It asks the same way after talking, after the nightly call and after a recording is written out. The fixed choice is gone from Settings.
**Why:** the owner asked for it. Each memory is different.
**Changes if:** the owner asks for a default again.

### A P.S. is kept inside the letter's own text
**Decided:** `withPs` puts it at the end of `story`, behind "P.S." and one invisible mark, and `splitPs` takes it apart for the screen. No new column.
**Why:** older versions, backups and search keep working and still show it as a normal P.S. A "P.S." that someone types in the letter has no mark, so it stays where they wrote it.

### The menu, the calendar and the slider are one piece of glass
**Decided:** `LetterPanel.kt` draws one panel whose size springs between what it holds (`Stage.show`). The old words leave before the new ones come. A memory can not be moved to a day that has not happened.
**Why:** the owner asked for the three dots themselves to turn into the calendar, and the calendar into the slider.

### Everything in a book can be changed and deleted where it is read
**Decided:** the bin button is at the top of an open book and uses the same card and wait as a memory. Each part has three dots that open Change and Delete under its name. A part or a recording goes at once, with Undo; its files wait a day. A book cannot go while a voice or photo is still coming in, because that would bring it back.
**Why:** all of it existed or half existed, but below the last thought or behind the pencil, and the owner could not find it.
**Changes if:** a part needs more than these two choices.

### The bin empties itself after ten days
**Decided:** Delete asks in its own card and cannot be pressed for two seconds. The memory then waits in the bin for `BIN_DAYS` (10), with the days left shown, and is then deleted for good when the library is read. Memories binned before this version get the full ten days from its first start (`bin_since`), so an update never deletes anything at once.
**Why:** the owner asked for the wait, the second question and the ten days.
**Supersedes:** a bin that kept everything until it was emptied by hand.

### A title is a name, not the first line
**Decided:** every writer is told to name the moment and not to reuse the opening words. The app checks the answer (`echoes`) and otherwise picks a telling phrase from what was said (`ownTitle`). It never invents words. A script it cannot judge keeps the opening words unless a writer model named it.
**Why:** the owner saw the first words twice, as the title and in the letter.

### The camera stays open for several instants
**Decided:** each photo drops onto a small pile and the camera is ready again. Only Done goes on to the voice.
**Why:** the owner wanted to take many before talking.

### The backup folder is a locked copy, not the library itself
**Decided:** the library stays in the app's private storage. If the owner chooses a folder, Rosit writes the whole library there as one encrypted file after changes and keeps the last two. Choosing a folder that already holds a library adds it to this phone and removes nothing. The password is always needed.
**Why:** a readable folder would show the owner's memories to other apps, and Android's folder access is too slow and fragile for a live database. Memories, photos and voices are stored once and only referred to by buckets, in the library and in the copy.
**Changes if:** libraries grow so large that copying everything takes too long.

### A memory in two buckets is one memory
**Decided:** the owner approved moving, copying, choosing several, and editing buckets, including joining and deleting them. "Also keep in" adds a bucket to the same memory; it never makes a second copy. A move from inside a bucket leaves the memory's other buckets alone. Joining or deleting a bucket changes only where memories are kept, never the memories. Moving, copying, joining and deleting have Undo.
**Why:** two copies would drift apart when one is edited, and a bucket must never be a way to lose a memory.
**Changes if:** the owner asks for real copies.
**Supersedes:** the note in the calendar and buckets handoff that bucket deletion was not requested.

### A held date becomes one box
**Decided:** holding a date folds the date grid, and only the grid, into that date and opens one plain box to add to that day, with a Back button. It replaces a small button that floated over the dates.
**Why:** the owner saw the small button and asked for the calendar to become one box, then asked for it to be as simple and clean as possible, without particles.
**Changes if:** the owner asks for another way in.

### Pins and chosen days live in local preferences
**Decided:** Home holds up to five pinned memories, kept as ids in `V2Prefs.pins`. A draft whose day was chosen in the calendar is marked in `rosit_days`, so a photo's own date does not move it, also after a restart. The database did not change.
**Why:** neither needs a migration, and nothing leaves the phone.
Backups carry both (`pins` and `chosenDays` in `data.json`); a backup made before 2.0.2 simply has none.
**Changes if:** they need to be searched or shared between phones.

### Calendar capture, local bucket management, and Home memory browsing
**Decided:** On 2026-12-22 the owner approved selecting a calendar day to create a memory for that date, creating and renaming local buckets, and swiping Home to reveal a tidy memory collage. Cards open the existing memory view. Long-pressing a memory entry pins it in the Home header. The selected calendar date takes precedence over photo EXIF metadata.
**Why:** the owner requested direct capture for a chosen day, straightforward bucket management, and a browsable Home view.
**Changes if:** the owner changes these requested interactions before implementation.

### 2.x is the main app and 1.x is archived
**Decided:** the 2.x app sits at the repository root (`app/`). The complete 1.x app, its onboarding film, design and planning documents are in `archive/v1/`, read-only and built by nothing. "Android checks" now lints and tests the app that ships. It no longer runs the 1.x emulator tests, because 2.x has none.
**Why:** the owner asked for it. Two apps side by side sent agents to the wrong code, the wrong design and a green check that meant nothing.
**Changes if:** 1.x needs a fix for someone who cannot upgrade. Work from the tag `v1.3.9`.
**Supersedes:** "rosit-v2 is the app that ships" below, as far as folders go. The application id and signing key still never change.

### One guide for every agent
**Decided:** rules live in `AGENTS.md` only. `CLAUDE.md` imports it. `docs/ARCHITECTURE.md` explains the code, and `DESIGN.md` describes Last light.
**Why:** the old guides mixed 1.x rules, such as Cherry Letters and onboarding, with the current app.
**Changes if:** a tool cannot read `AGENTS.md`.

### Shared buckets sit behind one secret password, checked by the server
**Decided:** the shared page opens only after Google sign-in and a password, asked for every time. `backend/convex/door.ts` checks it against a PBKDF2 hash in the `SHARED_PASSWORD` deployment variable, slows repeated wrong tries, and every shared function refuses an account that has not given the current password. The app shows one small "Private" icon and names the feature nowhere else.
**Why:** the owner wants only the people who know the password to reach shared buckets. A check inside the app could be read out of the APK or skipped, so the server decides. The icon hides the feature; the server protects it.
**Changes if:** each bucket needs its own password, or the owner wants the feature public again.

### A shared memory in chat stays its owner's, and stays live
**Decided:** a memory is shared into a bucket's chat only after its owner confirms. Later edits sync while Rosit is open, unlocked, signed in and connected. Only the owner can change or stop it. Leaving a bucket does not take back what was already shared there, and the leave dialog says so. The chat opens with five messages; earlier ones load up to thirty at a time.
**Why:** the owner asked for a private invitation, live updates when either person edits, and Convex use as low as possible. No background worker opens the library.
**Changes if:** edits must reach the other phone while Rosit is closed, or files over 20 MiB must be shared.

### A friend's photo may show outside the lock
**Decided:** the moments widget shows the newest photo a friend sent (among the last 120 photos in that chat) without unlocking Rosit. Placing that widget is the choice; it never reads the library. Signing out or losing access empties it. No push service and no long-lived key were added.
**Why:** the owner asked for photos that appear on the home screen. Push messaging needs a new outside service.
**Changes if:** photos must arrive within seconds, or after the sign-in has expired.

### One way to open Rosit at a time
**Decided:** Settings, "Open Rosit with", offers a Rosit PIN, the phone's own lock, or no lock. Changing it needs the lock that guards Rosit now. Allow screenshots always needs the Rosit PIN as well.
**Why:** the owner asked for exactly one choice. The screenshot rule was already in `AGENTS.md` and 2.0.0 did not meet it.
**Changes if:** the owner wants two locks at once.

### Photos of a memory play by themselves until someone touches them
**Decided:** in the small and the full view, each photo drifts closer for 5.5 seconds and fades into the next, in a loop. A swipe takes over; the reel goes on from that photo after 15 seconds without a touch. Reduced motion turns it off. The numbers are `STAY` and `REST` in `app/src/main/java/com/peterish8/rosit/v2/Stage.kt`.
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
**Decided:** letters try Cloudflare Workers AI, then Groq if "Let others help if that fails" is on in Settings (off by default), then a plain letter on the phone. A recording sent by explicit request tries Deepgram Nova-3 first, then Groq. OpenRouter stays off until its zero data retention is confirmed. Keys are Worker secrets only.
**Why:** the owner wants free providers with fallbacks, and memories stay private unless someone chooses to send words. Details are in `backend/worker/LETTERS.md`.
**Changes if:** a free tier ends, or OpenRouter's retention setting is confirmed on the account.
**Supersedes:** the "Implementation status" note in `docs/BACKEND_PLAN.md` that Groq and cloud speech are not enabled.

### ML Kit stays local-first; cloud photo sorting is explicit
**Decided:** ML Kit labels photos on the phone first. When a signed-in owner asks from the bucket picker, `/vision` sends only the selected resized photo, local bucket names and recent memory titles to Cloudflare Workers AI ResNet-50. The Worker returns image labels and a deterministic bucket suggestion. Rosit applies or creates the bucket locally only when the owner keeps the memory.
**Why:** the owner wants scene and object recognition that can use the existing local buckets while keeping the library and voice on the phone. The local classifier remains available without a network request.
**Changes if:** the owner asks for automatic photo uploads or a broader cloud context.

### 1.x postcards, stickers, recaps and reminders are gone from the app
**Decided:** 2.1.1 removed their code and fonts. The `keepsakes_v1` settings row stays in the database. No screen writes it, backups still carry and merge it, and hidden days are still read from it.
**Why:** no 2.x screen opened them, and the release build was already dropping the code. What people made there is theirs, so the data is kept.
**Changes if:** the owner asks for postcards again. The code is in Git before 2.1.1.

### Publish the exact file that was tested
**Decided:** run `release.yml` with `publish=false`, test that APK as an upgrade, then attach the same file to the GitHub release.
**Why:** `publish=true` builds again, so the published file would not be the tested one.
**Changes if:** the workflow can publish an earlier run's artifact.

### A restyle goes online first
**Decided:** 2.2.4. With online writing on, tapping Diary, Text or Facts asks the online writer first and the phone's model second. If both fail the words stay and a message says why. A new letter is still written on the phone first. With online writing off nothing is sent.
**Why:** the owner reported that restyling did not work. The phone's tidying is not a restyle, and it was shown as one.
**Changes if:** the phone's own model becomes good enough on the phones in use.

### Videos stay on the phone
**Decided:** a memory can hold video, and sharing that memory sends its photos, voice and words only. The server and its protocol are unchanged. The check reads the file's tracks, not its name or type.
**Why:** the owner asked for private video without cloud upload, and a container can call a video sound.
**Changes if:** the owner asks for video sharing. That needs a backend design, size limits and consent wording first.

### The video viewer is an overlay, not a new screen
**Decided:** a clip opens over the screen that asked for it, with `MediaPlayer` and a `TextureView`, and never starts by itself. No player library was added.
**Why:** the one-stage design keeps the place and the letter underneath, and the platform player is enough for local files.
**Changes if:** clips from common phones fail to play, or trimming or captions are asked for.
