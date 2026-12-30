# How Rosit is built

This describes the 2.x app in `app/`. Version 1.x is in `archive/v1/`. App paths below start at `app/src/main/java/com/peterish8/rosit/`.

## The parts

| Part | Runs on | Does |
|---|---|---|
| App | The phone | Everything personal: photos, voice, letters, drafts, lock, backups. Works offline |
| Convex (`backend/convex/`) | Convex | Checks Google sign-in, the shared password, membership, invitations and shared records |
| `rosit-private-media` (`backend/worker/index.ts`) | Cloudflare | Moves shared photos and voice in and out of a private Backblaze B2 bucket after asking Convex |
| `rosit-letters` (`backend/worker/letters.ts`) | Cloudflare | Writes a letter, transcribes one recording, or classifies one photo after an authenticated owner asks |
| GitHub Releases | GitHub | Holds the signed APK that Settings installs |

## The app: one stage

The app is one Compose screen that never swaps pages. `v2/App.kt` lays every piece out once. Pieces show, hide and travel.

| File in `v2/` | Holds |
|---|---|
| `Motion.kt` | The springs. Every moving number has a place, a speed and a goal. Reduced motion makes values arrive at once. `trip` is the clock of what travels and runs at `pace` (2 with "Faster screens"); `t` is real seconds for the sea, the sky and the reel |
| `Stage.kt` | Where everything belongs on each screen, letter gestures, and the ordered photo/video reel |
| `World.kt`, `Skies.kt`, `SeaFilm.kt` | Sky, sun, moon, clouds and sea, following the phone's clock |
| `Layers.kt` | Photos, sheets, the navigation pill and the one white button |
| `Player.kt` | Video playback in place in mixed photo reels, and the full clip viewer |
| `Kit.kt`, `Icons.kt` | Text, taps, `Kid` (a piece that enters and leaves) and icons |
| `Looking.kt` | Home, Look back, buckets, months, and the letter with its photo view |
| `Making.kt` | Picking photos, camera, talking, reading and keeping |
| `Retell.kt` | Telling the same words another way: the choice, the preview and the way the words change |
| `Glass.kt` | The glass a round button opens into, and the sheet that asks one question (`Stage.askFirst`, or `Question` where a dialog would be called) |
| `LetterPanel.kt` | The three-dot menu of a memory, its calendar and slider, and the P.S. |
| `Rooms.kt` | Settings, update card, lock choices, screenshots, drafts, bin, backup, words |
| `Hearing.kt`, `OwnHearing.kt`, `HearingPage.kt` | The two ways of turning a voice into words, their page in Settings, and the wait while a recording is read |
| `Flow.kt` | What each button does, and where it goes next |
| `Shelf.kt`, `BookPages.kt` | Books: their own list, their own making and their own search. The round button beside the bar |
| `Stories.kt`, `StoryGroups.kt`, `StoryMemoryFrame.kt` | Collections, chapters, their ordered story view and player controls; photos are placed by `Stage` |
| `SuggestedPage.kt`, `SuggestionIndex.kt` | Opt-in foreground photo suggestions, album scope and local exclusions |
| `AppModel.kt` | The route stack, library and settings |
| `CreateModel.kt` | The memory being made. It is in a draft on disk from the first photo or word |

Routes are strings such as `home`, `all` (every memory), `days`, `bucketnew`, `bucketedit/<id>`, `join/<id>`, `file/many` (the memories chosen together), `memory/<id>`, `settings`, `update` (a new Rosit and everything that changed), `opening`, `books`, `book/<id>`, `bookedit/<id>`, `meaning`. `AppModel.go`, `back`, `tab` and `reset` change them. `Stage` turns the route into the screen name `st.s`; a memory's screen is `letter`.

Read springs and `tick` inside drawing or layout, not in composition, or every frame composes the whole screen again.

**To add a screen:** add its place in `Stage.place`, a page built from `Kid`s, the page's line in `App.kt`, and an entry that calls `a.go`. A plain list page also goes in `LISTS` in `Stage.kt`. Then add it to `ScreensTest`.

## Everyday workflows

- `Stage.chooseWords` drives the picker and the existing Talk and Write controls. `Flow.plus` carries the selected day or bucket into `CreateModel`. `Flow.keep` waits for a storage receipt before navigation.
- `CreateModel` keeps up to 30 undo steps for text edits. Undo and redo use the same autosave path as typing. Leaving the draft clears both stacks.
- `Rooms.MemoryFilters` narrows word and meaning results. `FindSettings.kt` lists public destinations and routes queries back through the existing settings controls.
- `AppModel` computes the eligible Home rotation alongside the first suggestion. `Stage` only cycles through the eligible set.
- Video: capture uses the image-and-video picker (`Flow.openGallery`), `Flow.openVideos` adds clips on their own, the letter's Edit menu has Add videos, and search can filter to Videos. `MemoryRecord.assets` order supplies one photo/video sequence for the letter reel; a video plays inside the expanding picture when the words are hidden. Swiping up pauses it and restores the words. `Player.kt` also keeps the full clip viewer for direct viewing and removal. `Projector` wraps one `MediaPlayer`, starts paused, holds audio focus only while playing, stops when headphones are pulled or the app leaves the front, and releases the decoder with the picture. It comes and goes on the spring `cl`, over the note bar, so taking a clip out closes it: Undo is on the screen underneath.
- `LetterPanel` offers existing photo order, voice controls and text export. `MemoryRepository.orderPhotos` validates the old and proposed asset IDs inside one transaction. `Tape` keeps session positions for up to 32 files.
- `EncryptedBackup.preview` and restore share the archive reader. Preview exits before any preference, database or library write and clears extracted temporary files.
- Private files are removed through `File.discard()` (`data/PrivateFiles.kt`). If the phone refuses, the file is emptied and the refusal is logged without a name.
- An additional recording saves its target in the draft before the microphone opens. Attachment checks the live target and removes the draft in the same transaction. Additive restore remaps the target only if that memory is present in the backup.
- Starting up reads the library, and puts any voice an interrupted recording left behind back into its draft, before a draft is opened again (`AppModel.whenRead`). A recording in progress is held in `LiveVoices`, so recovery never touches its file. A voice that cannot be put away stays where it is and is tried again.
- `StoryMemoryFrame.kt` keeps Previous, play and Next in one place on every page. Pages turn by themselves until a finger stops them, and wait for the next photo to be readable. A photo that is missing or cannot be decoded is said on its page, and the story can still go on. The player pauses on entries containing video and offers the existing memory viewer for actual playback. Photo suggestion scans run only on the open, unlocked screen; deliberate choices are separate from the disposable analysis cache.

## Making a memory

1. Photos are copied into private storage. The draft is saved.
2. The voice is recorded to a WAV file whose header is refreshed every second, so a crash costs about a second (`Voice.kt`).
3. Words come from the phone while talking, or from the finished recording. There are two ways to hear, chosen under Settings, Hearing you (see [Hearing](#hearing)). If live words are missing, a signed-in owner can ask once to send that recording to Deepgram Nova-3; Groq is the fallback. The recording is never sent automatically, and the phone's speech pack remains available as an alternative.
4. `LetterJobs.kt` writes the letter outside any screen. After 8 seconds the screen lets go. WorkManager finishes it if Android ends the app.
5. `LetterWriters.kt` tries the phone's own model, then the online writer if it was allowed (`CloudLetter.kt`), then always a plain letter.
6. The owner reads it and taps Keep. Only then does the draft become a memory.

`NightCall.kt` is an alarm on the phone that looks like a call. Nobody is on the other end.

### Hearing

`Hearing` (in `Hearing.kt`) is what the rest of Rosit talks to, and `Hearing.of(context)` gives the one in use.

- **The phone's own:** `PhoneHearing`, ML Kit, Android 12 and later, in the phone's language. While talking, `VoiceCapture` uses Android's on-device recognizer, from Android 13.
- **Rosit's own:** `OwnHearing.kt`, tinyasr behind the small Rust bridge in [native/ears](../native/ears). It runs on Android 8 and later, on phones that are not low-memory. The app carries only the engine. A language pack (32 to 39 MB, and 2 MB more with the first one) comes from GitHub when the owner asks for it, is checked twice by SHA-256, and stays in `noBackupFilesDir/ears`. `Need.fetch` continues a stopped download. Android never copies the packs into a backup.
- Choosing is a tap and never touches a saved memory. When Rosit's own is in use and its pack is there, `VoiceCapture` gives it the same sound that goes into the WAV file. When a phone falls more than twenty seconds behind, live hearing stops, the recording is read from the start afterwards, and the next recording uses less work.
- `Flow.reading` holds how far a recording has been read. `WritingDown` shows it as a voice being lit up, and it appears only when reading takes longer than half a second.
- The engine runs on one thread of its own, on the fast cores, and closes its pack a minute after it was last used. A fault comes back as "no words", and the voice stays safe.
- "Hear the difference" gives one recording to both and shows each one's words and time. That recording is deleted.

To take one way out: for the phone's own, remove `PhoneHearing` with the `mlkit.speech` library, and the recognizer in `Voice.kt`. For Rosit's own, remove `OwnHearing.kt`, `HearingPage.kt` except `WritingDown`, `native/ears`, the two `jniLibs` folders, and `own` in `Voice.kt` and `Hearing.of`.

### Photo bucket suggestions

`CreateModel.kt` uses ML Kit image labeling on the phone and matches labels against local bucket names and recent memories. In the bucket picker, a signed-in owner can explicitly request a cloud suggestion. The app sends only the first selected photo, resized to 768 px, up to 100 bucket names and up to 100 recent memory titles with their bucket IDs. `/vision` authenticates and rate-limits the request, then Cloudflare Workers AI `@cf/microsoft/resnet-50` returns image labels. The Worker compares those labels with the supplied local context; it does not read the phone or change a bucket. Rosit validates the suggested bucket against its local library and creates a suggested new bucket only when the owner keeps the memory.

## Storage

- Room, version 13: `data/RositDatabase.kt`, with schemas in `app/schemas/`. Version 8 added `jobs` and `photo_tints`. Version 9 added `books`, `book_files` and `meaning`. Version 10 added `book_notes`, the later thoughts about a book. Version 11 added nullable `sourceText` to memories and drafts so typed words survive letter restyling. Version 13 adds a nullable target to recording drafts.
- Photos, voice and video are private files (`data/PrivateMediaStore.kt`). A picked video is copied once in pieces, up to 100 MiB, and kept only if it holds a video track this phone can read. It is never transcoded or trimmed. Stills of clips (`posters/`) are made from the clip when missing and are never backed up or shared.
- Video uses the existing asset tables, so there is no migration. One encrypted backup may now restore up to 8 GiB.
- Older settings are in DataStore (`data/RositPreferences.kt`). Settings new in 2.x are in `v2/Prefs.kt`.
- `data/PreUpgradeCopy.kt` sets the 1.x database aside once, before 2.x first opens it.
- Backups are encrypted files (`data/EncryptedBackup.kt`, `BackupArchive.kt`), or rolling copies in a chosen folder (`LibraryFolderBackup.kt`).
- The PIN is checked in `data/RositPinStore.kt`. It is never logged, exported or backed up.

## Books and finding by meaning

Books are not memories. They have their own tables and their own folder, `rosit-media/books/`, so no memory query or clean-up can reach them. They are in backups; an older backup without them still opens.

`features/meaning/` finds things by what they mean, on the phone:

- `Words.kt` finds by words. It needs nothing and always answers first.
- `Tokens.kt` and `Net.kt` run up to two small models with ONNX Runtime and hold the measured formula. `assets/meaning.bin` has its fixed numbers.
- `Meaning.kt` suggests a model from the phone's memory and class, downloads it only on a tap, checks its SHA-256, and reads new texts while Rosit is open and unlocked. What it makes is kept in the `meaning` table, can always be made again, and is not in a backup.

Books and memories are read and searched under separate names, so neither can appear among the other.

## Ways in

| Entry | File | Note |
|---|---|---|
| App icon, shared photos, `rosit://` links | `MainActivity.kt` | Holds the lock. Links wait until it opens |
| Quick Camera tile | `QuickActivity.kt`, `QuickCameraTile.kt` | New photos only. The tile's old component name is kept for pinned tiles |
| Nightly call | `v2/NightCall.kt` | Only a call Rosit placed may start listening |
| Home-screen widget | `features/keepsakes/KeepsakeWidget.kt` | Draws the sky of this hour (`v2/SkyPicture.kt`) every half hour and when Rosit closes. Reads only the light setting, never the library. Talk opens `rosit://talk`, the page that asks; it can not start the microphone. The 1.x class name stays, so placed widgets keep working |

## Shared buckets

1. The small "Private" icon at the bottom of Settings, held for five seconds, opens `features/sharing/SharedDoor.kt`: Google sign-in, then the password, asked once. After that `V2Prefs.door` holds the account and it opens directly, renewing the sign-in if it has ended. A bucket opens on its conversation; notes, files, members and invitations are in its menu. A switch inside (off by default) adds the same door to the left of the bottom bar. Its pieces come from `v2/SharedControls.kt`, over the night sheet that `Stage.kt` draws.
2. `door:open` compares the password with a slow salted hash held in the `SHARED_PASSWORD` variable. Five wrong tries start growing waits.
3. Every shared function calls `requirePass`, then checks membership. The app hides the feature; the server protects it.
4. `SharedUploadQueue.kt` uploads in the background. `SharedBackend.kt` turns server answers into plain messages.

### Chat and live memories

A shared bucket has one private conversation. There is no directory of people: joining still takes a one-use invitation.

- `backend/convex/chat.ts` holds three tables: `chatMessages` (text, or a pointer to a card), `chatCards` (the small live label of a shared memory) and `chatDetails` (its long words and file list). A card is edited in place, so an edit adds no message.
- `LiveChat.kt` subscribes to the newest 5 messages and to one small preview for each card on screen. Older messages and a memory's long words are fetched only when asked for. Its socket is closed when the app stops.
- `ChatSync.kt` keeps unsent messages and shared-memory links in `shared_cache` (no new table). While Rosit is open and unlocked it sends edits of shared memories, and repeats an unanswered send with the same operation ID. Moving a memory to the bin stops sharing it.
- Only what `Shareable.kt` selects can leave: photos and voice. `data/MediaBytes.kt` reads each file's own tracks, so a video filed as a photo or as sound is left out too, and a file it cannot verify stops the share with a plain message. Video appended to a motion photo is cut off before upload. The same selection drives the counts, limits, fingerprint, cover and upload, so a change to a video alone sends nothing.
- Each eligible file may be 20 MiB, a memory 32 files. `shareBlock` says so before anything leaves the phone.
- While a conversation is open `Stage.chatting` sends the shared page's sheet away, and the spring `chat` clears the page over the one sky and sea.
- `ChatThread` draws the timeline and `ChatComposer` the reply: a 48 dp attachment button beside one field, with the camera in the trailing place until there are words to send. While typing, the attachment button opens both "Share a memory" and "Take a photo". With large text the field has its own row. Messages say "Sending…", "Waiting to send" or "Sent"; the server has no read receipts, so none are shown.
- What a chat opens is a page of the stage. `SharedCopy.kt` makes a guest `Mem` from the shared card, puts its files in `cacheDir/guest`, and opens it as `guest/<id>` on the letter page, with the photo travelling from its card (`Stage.welcome`, `Stage.origin`) and back. A guest is never in `Library`, so search, Home, backup, widgets and meaning can not see it, and its three dots offer only `Guest.menu`, listening and what was said. Its files go when the page closes, when it is taken away or refused, and when Rosit locks or leaves the chat; `AppModel.open` clears what a killed process left.
- While such a page is open the conversation stays composed but is not placed (the `aside` spring in `App.kt`), so its place, connection and draft are kept. `AppModel.unvisit` drops `guest/` and `choose` from a restored route stack.
- Choosing a memory to share is the search page under the route `choose`, with `Stage.choosing` in place of opening the row. The menus and questions of the shared pages are drawn above them by `OptionsPage` and `AskPage`.
- Moments are messages with `moment` and `photo` in the same `chatMessages` table. `Moments.kt` turns the camera's picture upright, draws the lines into it and re-encodes it (so no camera data travels), and shows the history as a wall of two columns; a photo opens as a guest too. One reaction each. Only the sender removes a photo. A conversation's bucket holds the owner and at most twenty friends.
- `MomentWidget.kt` is a second home-screen widget with the newest photo a friend sent in the chat opened last. It refreshes while Rosit is open and every 15 minutes while the Google sign-in is still valid. There is no push messaging, so it is not instant.

Debug builds use the development Convex and media Worker. Release builds get production addresses from the release workflow.

## Updates

`features/updates/AppUpdates.kt` asks GitHub for the latest release when the owner taps. It checks the checksum, package and signer, then opens Android's installer. It takes `rosit-<processor>.apk` for the first processor the phone names, if that file and its `.sha256` are there, else `rosit.apk`, which works on every phone. The release must carry all three, and its title must contain the version code, such as `rosit 2.0.1 (21)`.

## Journals and life stories

Room 12 adds journal_entries and life_stories. Each journal entry uses its existing draft ID through saving and retains the same memory ID. One ISO date identifies the whole day, so there is no empty parent record or second journal to race against. The creation time, recording interval and zone are independent of the day being remembered. The calendar separates entries from ordinary memories using Library.journals. Other library surfaces still use the shared underlying memory records.

JournalPage shows one thought at a time with time controls and a swipe gesture. Its header can reveal the month without leaving the day. Draft close and Keep return to the journal, preserving the route back to the calendar or story. The Suggested link carries the journal date. When reopening an interrupted journal draft, CreateModel can restage a playable WAV from its private capture file.

Collections and chapters link to dates, memory IDs and collections by ordered references. EncryptedBackup includes both tables and remaps linked IDs on additive restore. Permanent removal of a referenced memory is blocked until it is unlinked. SuggestedPage runs only while visible and unlocked with consent. SuggestionIndex uses a separate local thumbnail feature cache, outside the encrypted library export. No model weights were added.

## Additional recordings

The letter menu starts a separate capture draft. VoiceCapture sends the same PCM stream to the WAV writer and Android’s on-device recognizer on supported phones. CreateModel.attachRecording serializes attachment against draft writes. MemoryRepository.addMedia links the asset, updates the original words and removes the staging draft in one Room transaction. Stage.recordingIndex selects a recording for playback within the current memory.

## Tests

- [Journal acceptance checks](plans/journal-acceptance.md) follow journal capture, suggestions, story links, and restore through their public workflows.
- `ScreensTest.kt` draws the real app with Robolectric, moves time forward itself and saves pictures. Its classes are `LookingScreensTest`, `SharingScreensTest`, `RoomsScreensTest`, `MakingScreensTest`, `MotionScreensTest` and `GuardScreensTest`.
- `KeepingScreensTest.kt` and `BooksScreensTest.kt` do the same with a finger. `LastLightTest.kt` covers plain logic, backup and upgrade. `MeaningTest.kt` compares finding by meaning with what was measured, when the models are at hand. `DoorTest.kt` covers the shared password's answers. `ChatTest.kt` and `ChatScreenTest.kt` cover the conversation's rules and draw it over the real stage, with made-up messages, and open, read, stop and lose a shared memory there; the server rules are in `backend/tests/chat.test.ts`. `FakeKeys.kt` stands in for the phone's key store.
- `backend/tests/` covers membership, uploads, clean-up, the letters Worker and the password.
- These do not replace a real microphone, camera, sign-in or phone.
