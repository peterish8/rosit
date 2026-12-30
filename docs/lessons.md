# Lessons

## 2026-12-30: hearing on the phone

- **The waves lay over the last line of the words.** *Cause:* the place of the waiting picture was measured with normal text, and large text needs more room. All tests passed; the picture at 1.6 times text showed it. *Fix:* its place follows the height of the lines. *Rule:* anything under a block of text gets its place from that text, and every new screen gets one picture with large text.
- **A test voice was not heard at all, and it looked like a broken language pack.** *Cause:* a very plain robot voice is not taken for a voice by the part that tells talk from silence. A clearer computer voice in the same language was read nearly word for word. *Rule:* try a second voice before blaming the engine.
- **Two recovery tests failed only on a busy computer.** *Cause:* a draft had the same name as the button that the test pressed next, so the row under the question was tapped, and the other test looked for a button before it was drawn. *Fix:* the draft has its own name, and the test waits for the button. *Rule:* nothing on a test screen shares its words with a button the test presses.
- **A release stopped on a test that raced its own stand-in.** *Cause:* the pretend download failed at once, sometimes before the test had looked for it. *Fix:* it waits until the test has looked. *Rule:* a stand-in that fails or ends by itself waits for the test to let it.
- **A test that failed once on a busy computer had found a real fault.** *Cause:* "Listen again" turned the page and left the question to the motion for later, and turning a page drops everything left for later. When the page turned first, the question never came. 2.4.0 has the same code. *Fix:* coming from another page, the question is set at once. *Rule:* before calling a failure slow, find out what was on the screen when it gave up.
- **The 32-bit library did not build.** *Cause:* Rust leaves NEON out for 32-bit Android phones, and the engine is written for it. *Fix:* the build script turns it on, and Rosit looks for it on a 32-bit phone before it loads the engine.

## 2026-12-29: finishing 2.4.0

- **A draft was asked about before the library was there.** *Cause:* startup resumed the draft right after `AppModel.open()`, which only starts the reading. A recording that was safe could be called missing. *Fix:* startup waits for `whenRead()`. *Rule:* a question about what is kept is asked only after what is kept has been read. The tests for it fail on the old order.
- **A full phone was told that a photo could not be read.** *Cause:* a voice that could not be put away used the words for photos. No test read that line; a picture of the screen showed it. *Fix:* voices have their own words, and the question says it once. *Rule:* look at the picture of every failure, not only at the test result.
- **Next was off the screen in a long story.** *Cause:* the controls came after the letter. *Fix:* they stay at the bottom and the words fade out above them. *Rule:* check a page with its longest letter, without a photo, and on a tall phone.
- **Two buttons said Try again.** A test pressed the wrong one only when the computer was busy. *Rule:* when a test fails once in a few runs, find out which node it pressed before calling it slow.


## 2026-12-28 — Recovery and suggestion identity

- A restored recording draft must never resolve a missing backup target to an unrelated local memory with the same ID. Check that the target belongs to the backup before remapping it.
- A gallery row ID can be reused. Do not apply an individual photo exclusion to a new photo based on that ID alone; test changed dates and ambiguous fingerprints as well.
- Compose's test clock does not advance a microphone worker's captured audio. Wait for recorder progress when a test requires a playable recording.

## 2026-12-27 — Journal suggestions: dismissed photos resurfaced

**1. A dismissed incident could return after a photo rescan.** Correcting capture times moved the same photos to another day.
*Cause:* `Proposal.hidden` rejected every dismissal from a different date before comparing photos. *Fix:* Commit `185b940` matched two distinct photo fingerprints across dates in `SuggestionIndex.kt`. `SuggestionRulesTest.kt` checked that an unrelated incident stayed visible.

**Would do differently:** Include a changed date and an unrelated photo group in the first dismissal test.

## 2026-12-27

- A writing menu tied to audio playback disappears when a saved letter lacks a recording or a transcript. Test typed, spoken and wordless memories separately.
- A kept letter and a voice transcript can describe different facts after an edit. Test a one-character edit and confirm that restyling uses the exact saved words while the original remains available.
- Running screen tests in parallel exhausted Windows commit space. Use one Gradle worker when memory is tight.


## 2026-12-27 — Typed originals and recent memories

- Capture typed text at the first rewrite or save. Capturing it during the first edit can leave only a single letter. Test with multiple edits and reopen a saved rewrite before restoring the original.
- Test both directions of a nested list with finger swipes. Programmatic scrolling skipped the gesture that Home intercepted when swiping back through recent memories.
- Temporary photos must be removable as soon as their viewer closes. Scope image and orientation reads with use and check cleanup on Windows.

## 2026-12-27: what a chat opens

- A second viewer drawn for the chat never kept up with the real one. *Rule:* a thing the app already shows somewhere is opened there, as a guest if it is not the owner's, and not drawn again.
- Android's own menus and dialogs are separate windows: they can not take the app's motion, and the screen tests can not see them. Use `Glass.kt`.

## 2026-12-26: a pass over video and chat

- A message added below the first row of a reversed list stays out of sight: the list holds on to the row it was showing. Ask with `requestScrollToItem` when the rows change, before they are laid out; a scroll started beside the change still sees the old rows.
- A button that fades with the words over it was still there to be pressed (again). Take it away with what it belongs to.
- Undo has to be on top of, or outside, the thing that offered it. The video viewer covered its own Undo.
- A screen drawn at the phone's own text size does not get the limits of `T`: they work only inside the stage.

## 2026-12-26 — Returning to a draft

- Read capture context from the navigation stack when starting a memory. The animated stage can still describe the previous screen. Check the bucket before typing, after reopening, and after Keep.
- A route change does not prove a control can be pressed. Reduced motion still uses Compose layout and semantics. Wait for the named control and verify the next route.
- Privacy rules for the first suggestion must also apply to subsequent swipes. Test both omission and continued access from the library.


*Paths were updated on 2026-12-22, when the app moved from `rosit-v2/` to the repository root.*

Mistakes that happened or nearly shipped, with their cause and fix. Newest first. Rules that came out of them live in [AGENTS.md](../AGENTS.md); choices live in [decisions.md](decisions.md).

## 2026-12-25: two flaky tests stopped release builds

**1. The test process aborted with `JniConstants: Class not found: java/nio/FloatBuffer`** (exit 134), several times in one day on GitHub. *Cause:* the likely one, reported by another project: two threads making Android's first java.nio native call at once. *Fix:* `WarmedNativeRuntimeLoader` in the test sources makes that call once on one thread. Whether it ends the aborts is not proven yet.

**2. A chat test failed only in the release run.** It tapped a choice 0.3 seconds after opening the menu. *Fix:* it waits for the choice. *Rule:* wait for the thing, never for a length of time (again).

## 2026-12-25: releasing 2.2.4

**1. The first release build stopped on the all-phones APK.** `rosit.apk` held `armeabi`, `mips` and `mips64` libraries. *Cause:* they came with a new dependency (the Convex client, through JNA), and only the release workflow looks inside the APK, so the pull request checks passed. *Fix:* `app/build.gradle.kts` leaves those folders out of the release build. *Rule:* after adding a library with native code, list the libraries in the release APK before merging.

**2. A removed photo widget could still be given its photo.** *Cause:* removing the widget deleted the picture but a download already on its way still passed the account and chat check. *Fix:* `MomentWidget.keep` also checks that a widget is still there. *Rule:* when something is removed, check every slow write that could bring it back.

**3. A diary could open as `Dear Diary:` or hold the greeting alone.** *Cause:* the check looked for the two words and added the greeting before asking whether anything was written. *Fix:* `letterText` in `backend/worker/providers.ts` checks the rest first and writes `Dear Diary,` itself.

**4. A local commit carried a co-author line.** *Cause:* a tool's default commit instructions were followed over `AGENTS.md`. *Fix:* the message was amended before the push.

**Would do differently:** read the review comments and look at the built APK before calling a feature ready to release.

## 2026-12-25: release checks on a busy machine

The Android build daemon ran out of native memory while other builds were still running. Stop only confirmed leftover processes, run one build at a time, and use the independent CI results; an interrupted run is not a passing check.

The release shrinker also found JNA's optional desktop AWT references, which do not exist on Android. Suppress only those desktop types and test the minified client on a device; debug tests alone cannot verify release shrinking.

## 2026-12-25: chat, found in the last check before release

**1. Reacting to an old photo hid messages.** The one refreshed row was added to the end of the loaded ones, so "Earlier messages" started from it and skipped everything between. *Fix:* `renewed` replaces rows that are there and adds none. *Rule:* a list that loads from its last row must have no gaps.

**2. The keyboard could close after every message.** The field was switched off while a message was stored, and Android takes the keyboard from a field that is off. *Fix:* only the Send button is switched off.

## 2026-12-25: chat, found in review before release

**1. A second sky was drawn behind the chat.** *Cause:* the shared page covered the stage, so a new `World` was added on top instead of telling the stage about the new state. *Fix:* `Stage.chatting` moves the sheet and the light; the page over it clears. *Rule:* a new screen is a state of the one stage.

**2. "Already unshared" looked like "no access".** A second phone of the owner editing a stopped memory would have dropped every queued message of that bucket. *Fix:* its own server answer, `Memory no longer shared`. *Rule:* do not reuse an access error for a missing item when the client deletes things on it.

**3. A tap on Share could be lost** when an older edit was still unanswered. *Fix:* only a send that carried the post clears it.

**5. No memory with a photo could be shared.** The cover maker divided by `BitmapFactory.Options.inSampleSize`, which starts at 0, and no test made a cover. *Fix:* it reuses the moment's upright picture, with a test. *Rule:* test each step that only runs on a real file.

**4. The widget could keep a photo it should have lost.** A download that finished after sign-out wrote the photo back, and leaving a bucket waited for the next 15-minute check. *Fix:* `MomentWidget.keep` checks who it is for before writing, and `ChatSync.forget` empties it at once. *Rule:* after a slow call, check again that the answer is still wanted before storing it.

## 2026-12-23: an invisible button in the way (2.2.3)

**1. A touch in the middle of the voice waves did nothing.** Dragging worked, and so did a touch near the left end.
*Cause:* the big button is still there, invisible, on screens that do not show it, and an invisible button takes the touch. Nothing had been under it before. *Fix:* where it is not shown it is not placed (`BigButton`). *Rule:* alpha 0 does not remove a button. When something new can be touched, test it at several places along its length.

**2. A Books test passed alone and failed on a busy computer.**
*Cause:* it waited for a count that was already right before the deletion had finished. *Fix:* it waits for the deleted book itself. *Rule:* wait for something that is only true afterwards.

## 2026-12-23: a delete nobody could find (2.2.2)

**1. Deleting a book worked, and its test passed, but the owner said it was not possible.** The button came after every thought, so more thoughts pushed it further away. *Fix:* it is at the top, and each part carries its own choices. *Rule:* when something grows, look at where the buttons below it end up.

**2. A test stood still without failing.** `performScrollTo` waits for a clock these tests hold still. *Rule:* use `swipe` in the screen tests.

## 2026-12-23: a tested file that was no longer the same file (2.2.1)

**1. The computer restarted without warning after the signed files had been checked.** All three kept their right sizes, but none matched its checksum any more, and the end of one was only zeros. *Fix:* download them again from the build and check again. *Rule:* compare checksums right before publishing, not only once after the download.

## 2026-12-23: a test that looked too early (2.2.1)

**1. The delete test failed once in a full run and passed every time after.** Its picture showed Home although the bin had been asked for. Nothing in the app leaves the bin by itself, so the likely cause is that the test looked before the screen had followed the route. *Fix:* it waits until the bin is on screen. *Rule:* a time to wait is a guess on a busy computer; wait for the screen itself.

**2. An animation on an SVG group threw away its position.** `transform` in CSS replaces the `transform` written on the element, and huge letters covered the picture. *Fix:* animate `translate` or `opacity`, and look at the picture after every change.

## 2026-12-23: a still sea, a missing photo and a call that never rang (2.2.0)

**0. The nightly call never rang on Android 12 and newer.** At its time the app stopped with "CallStyle notifications must be for a foreground service or use a fullScreenIntent". Nobody saw it, and the record only said "not verified". *Fix:* a full-screen intent, an exact alarm, and a sound that goes on. *Rule:* anything that happens by itself is made to happen on a real Android at least once before it ships. "Not verified" next to a main feature is work, not a note.

**1. The sea stood still on some screens, even at full movement.** The film played only when the light was wholly dawn, noon, dusk or night. *Fix:* one film that takes any colour. *Rule:* check what a screen shows between two states, not only at them.

**2. The caller's photo was sometimes missing.** It was a layer of its own above the moon and was not always drawn; a first fix passed twice and failed in the full run. *Fix:* the moon draws it. *Rule:* what must move with something is drawn with it, and a test that passes alone has to pass in the full run too.

## 2026-12-23: the nightly call stopped at the ear

**1. The call went off by itself while someone was talking.** Held to the ear, nobody touches the screen, so after the phone's normal timeout it slept. Rosit then paused the recording and locked, as it should when a screen goes off.
*Cause:* nothing kept the screen on while Rosit listened, and nothing turned it off against the ear. A cheek could also press Hang up. *Fix:* `Listening` in `App.kt` keeps the screen on while a microphone is open and holds Android's proximity lock during a call. Android does not count that as switched off, so nothing locks or stops. *Rule:* test anything that listens for longer than the screen timeout.

**2. The test phone hid it.** It was set never to turn its screen off, so every earlier call test passed. *Rule:* give a test phone the settings a real one has, at least for long tasks.

## 2026-12-22: calendar box, buckets and Home wall (2.0.2)

**1. Two quick bucket taps could undo each other.** A test failed once and passed the next time. The second tap worked from the buckets the screen still showed, not from what was stored, so it put a memory back in a bucket it had just left.
*Cause:* the new list of buckets was made on the screen and written whole. *Fix:* `MemoryRepository.refile` reads and changes the links inside one transaction; a test taps twice on old data. *Rule:* send the change, not the finished list, and look into a test that fails only once.

**2. A small floating button was not what was asked for.** The first long-press opened a pill over the dates. The owner wanted the whole calendar to become the box.
The next version covered the whole screen with orbits and glows, and was too much. *Fix:* the date grid alone becomes one plain box. *Rule:* change only the part that was named, add no decoration, and show a picture of a new gesture early.

## 2026-12-22 — Rosit 2.0.2: transcription and photo sorting

**1. The cloud speech option was hidden behind the phone's speech-pack state.** A signed-in owner could only see the cloud action after the local pack was reported missing, even though the recording was already saved and Deepgram was configured.
*Cause:* the UI tied the one-time cloud request to the local model's `Missing` state, and the Worker tried Groq first. *Fix:* show the explicit Deepgram request as soon as the saved recording is available, use Deepgram Nova-3 first and Groq as fallback, and keep the phone option beside it. *Rule:* a cloud option must not wait for unrelated device setup, and a recording still leaves the phone only after its own tap.

**2. Removing the first staged photo could leave a stale local bucket suggestion.** `CreateModel.suggest()` ran when a photo was added, but `drop()` did not recalculate after the first photo changed. *Fix:* recalculate when the first photo is removed or replaced. *Rule:* update derived suggestions when their source item changes.

**3. Image sorting needed to know the owner's buckets without uploading the library.** ML Kit already labels photos locally, but had no fallback for a phone where it returned no useful label. *Fix:* add an authenticated, rate-limited Worker endpoint that classifies one explicitly selected resized photo and matches its labels against bounded local bucket names and recent titles. Bucket changes remain local until Keep. *Rule:* cloud context must be narrow and disclosed at the action.

## 2026-12-22 — Rosit 2.0.1: what went wrong

**1. The nightly call kept the voice but wrote no words.** The owner spoke in a call and was asked to write the letter by hand.
*Cause:* Android's speech pack was not on the phone, and the app treated that like "nothing was heard" and never offered to fetch it. *Fix:* `aeba101` reads the finished recording with ML Kit and offers the download. On a hosted Android 14 phone the letter was then written, with two misheard words. *Rule:* when something the phone needs is missing, name it and offer to get it.

**2. The speech download looked finished while Android was still asking.** On that phone a second tap was needed after accepting Google's prompt.
*Cause:* the download flow ended before the pack was ready. *Fix:* `hear()` in `app/src/main/java/com/peterish8/rosit/v2/Flow.kt` waits for the ready state. Not yet run on a phone. *Rule:* wait for the state, not for the call to return.

**3. Agents were sent to the wrong app.** The root folder, `DESIGN.md`, the roadmap and "Android checks" all described 1.x after 2.0.0 had shipped.
*Cause:* 2.x was added in a subfolder and the guides were only patched. *Fix:* 1.x moved to `archive/v1/`, and the guides were written again for 2.x. *Rule:* when one thing replaces another, move the old one out of the way in the same release.

**4. The first shared password hash was a single fast SHA-256.** A security check flagged it before it was committed.
*Cause:* PBKDF2 support in Convex was assumed to be uncertain and was not looked up. *Fix:* PBKDF2 with 600,000 rounds; Convex's runtime source supports it. *Rule:* use a slow hash for anything a person types as a password.

**5. A timed wait in the reel test passed in debug and failed in release.** The reel only turns once its photo is loaded, and photos load in real time.
*Cause:* the test advanced a fixed five seconds. *Fix:* it waits for the turn, with a limit. *Rule:* wait for the state, not for a number of seconds, whenever real loading is involved.

## 2026-12-22 — Rosit 2.0.0 (Last light): what went wrong

**1. The first native version did not look or move like the approved design.** The owner compared the app with the approved HTML prototype and said it was not what they had asked for. The screens and motion were then rebuilt.
*Cause:* the first pass was a Compose interpretation of the design, and it was not compared with the prototype frame by frame. *Fix:* `bfc731f` rebuilt the screens around `Stage.kt` and `Motion.kt`, and strips of the picker motion were checked against the prototype. *Rule:* compare with the approved prototype before calling a screen done.

**2. App lock could be turned off without proving who you are.** With the phone's own lock chosen and no Rosit PIN, Settings asked the person to make a new PIN and then turned the lock off. It was found in review after the merge to `main` and before publication.
*Cause:* `PrivacyPage` in `app/src/main/java/com/peterish8/rosit/v2/Rooms.kt` treated making a PIN as permission. The screen tests covered the PIN lock only. *Fix:* `23a1343` asks for the phone's lock first; `GuardScreensTest` covers it. *Rule:* test lock settings with each unlock method, and with no PIN.

**3. The fix for item 2 left screenshots outside the written rule.** In 2.0.0, with app lock on and no Rosit PIN, the phone's lock is enough to change Allow screenshots. AGENTS.md says both directions need the separate Rosit PIN.
*Cause:* one check was used for both settings, and the rule was not reread before release. *Fix:* `PrivacyPage` asks for the Rosit PIN in both directions from 2.0.1 on; `GuardScreensTest` has a test for it.

**4. Any app could open the nightly call and start the microphone.** The exported activity answered `rosit://call` from any sender. It was found in the same review, before publication.
*Cause:* the link itself was trusted. *Fix:* `23a1343` adds a one-time proof to the Answer button (`NightCall.placed`); without it the link only rings. *Rule:* a link from outside may open a screen, never start recording.

**5. Screen tests passed in debug and failed in the release build.** The error was "Unable to resolve activity" for `ComponentActivity`.
*Cause:* the test activity was only declared for debug builds, and only `testDebugUnitTest` had been run. *Fix:* `ScreensTest.kt` registers the activity itself. *Rule:* run `testReleaseUnitTest` before starting the release workflow.

**6. A green "Android checks" run says nothing about the shipping app.** `.github/workflows/android.yml` builds the older root app. Only `release.yml` builds and tests `rosit-v2`.
*Cause:* the workflow was not extended when `rosit-v2` was added. *Fix:* recorded in `docs/release/VERIFICATION.md`; the workflow now builds the app that ships. *Rule:* cite the release workflow as evidence for `rosit-v2`.

**7. One of two in-app updates did not install.** Google Play Protect asked to scan the new APK. The test relaunched Rosit while that prompt was open, and Android then said "App not installed".
*Cause:* the test did not expect the prompt, which appeared on one run only. What happens after tapping "Scan app" was not tested. *Fix:* the second run installed 2.0.0 without the prompt. Tell people to tap "Scan app".

**8. The bar for choosing memories lay on top of the Books title.**
*Cause:* two pieces of the screen were both called `k-top`, and the stage keeps one state per name. Every test passed; only the picture showed it. *Fix:* the new pieces are called `shelf-…`. *Rule:* search for a piece's name before giving it to a new one, and look at the pictures.

**9. The test emulator closed by itself three times.**
*Cause:* its software graphics (`-gpu swiftshader_indirect`) stopped while Rosit drew its moving screens. The camera was blamed first, wrongly. *Fix:* start it with `-gpu host`. *Rule:* one change that seems to help is not a cause until the same steps pass again.

**Would do differently:** check the finished thing against what was asked for (the prototype, the written privacy rules, the release build) before merging, because the tests only covered the paths already thought of.

**Restyling gave the same words back.**
*Cause:* the Google token lasts about an hour and nothing renewed it, so a stored account was treated as signed in, every online call failed, and the plain letter was shown as the new style. Debug builds never call the server, so no test saw it. *Fix:* renew the sign-in on a tap, and say when a restyle fails. *Rule:* a fallback that looks like success hides the failure; test signed-in features on a signed release, more than an hour after signing in.
