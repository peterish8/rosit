package com.peterish8.rosit.features.sharing

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.v2.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatScreenTest : Screens() {
    private var rows by mutableStateOf(emptyList<JSONObject>())
    private var issue by mutableStateOf<String?>(null)
    private var connecting by mutableStateOf(false)
    private var pane by mutableStateOf("thread")
    private var busy by mutableStateOf(false)
    private var said = ""
    private var alone = false
    private var members = false; private var invited = false; private var shared: String? = null; private var stopped: String? = null; private var reacted: String? = null
    private var sentPhotos by mutableStateOf<List<JSONObject>?>(null)
    /** What the server holds: files by id, and one memory whose card can change. */
    private val files = HashMap<String, java.io.File>()
    private val card = MutableStateFlow(JSONObject())
    private var letter = "Dear Diary, we rowed out before anyone was awake. The birds were louder than the oars. Meera counted eleven of them and then lost count on purpose, so that we would have to stay."
    private var offline = ""; private var refusal: Exception? = null
    private val server = SharedService(object : SharedTransport {
        override suspend fun query(path: String, args: JSONObject): Any = JSONObject()
        override suspend fun mutation(path: String, args: JSONObject): Any = JSONObject()
        override suspend fun download(mediaId: String): ByteArray { if (mediaId == offline) throw SharedRequestException("network"); return files.getValue(mediaId).readBytes() }
    })
    private fun kept() = guestFiles(app).walk().filter { it.isFile }.toList()
    private var momentUp: @Composable () -> Unit = {}

    private fun line(seq: Int, mine: Boolean, text: String) = JSONObject().put("seq", seq).put("mine", mine).put("text", text)
    private val talk = listOf(
        line(4, false, "I can still hear those birds."),
        JSONObject().put("seq", 3).put("mine", true).put("card", "lake"),
        line(2, true, "I kept it. Look."),
        line(1, false, "Remember this day?"),
    )

    /** The real stage and sky, with a made-up conversation where the server's would be. */
    private fun talking(hour: Float, still: Boolean = false) {
        hardwarePictures = false
        val a = AppModel(app, androidx.lifecycle.SavedStateHandle()); val c = CreateModel(app, androidx.lifecycle.SavedStateHandle())
        st = Stage(a, c).apply { clock = { hour } }
        rule.mainClock.autoAdvance = false
        for (key in listOf("sea", "chai", "walk", "auto")) files[key] = photos.getValue(key)
        files["voice1"] = java.io.File(app.cacheDir, "voice.wav"); files["voice2"] = files.getValue("voice1")
        card.value = JSONObject().put("title", "At the lake").put("day", 1700000000000L).put("photos", 2).put("voices", 2).put("cover", "sea").put("mine", true).put("link", "link1").put("revision", 1)
        rule.setContent {
            CompositionLocalProvider(LocalChatSky provides { st.chatSky = it }, LocalShared provides { chat, back ->
                SideEffect { chat(true) }
                var sky by remember { mutableStateOf<Int?>(null) }
                val show = LocalChatSky.current; val scope = rememberCoroutineScope()
                var draft by remember { mutableStateOf("") }; val media = remember { SessionMedia() }; val list = rememberLazyListState()
                val cards = remember { Cards({ flow { emitAll(card.onEach { refusal?.let { e -> throw e } }) } }) {
                    JSONObject().put("revision", card.value.getInt("revision")).put("files", org.json.JSONArray(listOf("sea", "chai", "voice1", "voice2").take(2 + card.value.getInt("voices")))).put("story", letter).put("transcript", "We rowed out, um, before anyone was up.") } }
                var opened by remember { mutableStateOf<Opening?>(null) }
                opened?.let { key(it.id) { SharedCopy(it, { name -> media.load(server, name) }) { opened = null } } }
                fun photo(message: JSONObject, from: Pose?) { opened = photoOpening(st, message, from, snapshotFlow { rows + sentPhotos.orEmpty() }, { _, mark -> reacted = mark }) { st.sureRemove { } } }
                ChatPanes(pane) { shown ->
                    when (shown) {
                        "thread" -> ChatThread("Our trips", rows, emptyList(), !connecting && issue == null, connecting, issue, false, busy,
                            draft, list, back, {}, {}, { draft = it }, { st.chooseFor(app, scope, "Our trips") { shared = it } }, { said = draft }, {}, sky = sky, setSky = { sky = it; show(it) },
                            moment = { Moment(it, server, media, { from -> photo(it, from) }, { mark -> reacted = mark }) { st.sureRemove { } } }, history = { pane = "moments" },
                            actions = listOf(Triple("Invite someone", Icon.Share) { invited = true }, Triple("Members", Icon.People) { members = true }, Triple("Notes and files", Icon.Card) {}), invite = if (alone) ({ invited = true }) else null) { id ->
                            LiveMemory(cards, id, server, media) { now, from -> opened = memoryOpening(st, id, now, from, flowOf(cards)) { stopped = it } }
                        }
                        "moments" -> Moments(sentPhotos, { pane = "thread" }, {}, server, media, ::photo)
                        else -> momentUp()
                    }
                }
            }) { Rosit(st, V2Prefs(), RositPreferences(), still, frames = false) }
        }
        wait { a.library.memories.isNotEmpty() }
        go("shared"); run(4.0)
        if (rows.any { it.has("card") || it.optBoolean("moment") }) wait { rule.onAllNodes(hasContentDescription("Cover photo") or hasContentDescription("Photo")).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; run(.1) }
    private fun finger(from: Float, to: Float) { rule.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width / 2f, height * from), androidx.compose.ui.geometry.Offset(width / 2f, height * to)) }; run(.1) }
    private fun openLake() {
        rows = talk; talking(18.1f)
        rule.onNodeWithContentDescription("Cover photo").performClick()
        wait { st.s == "letter" }
    }
    private fun photo(seq: Int, mine: Boolean, file: String, words: String = "", mark: String? = null) = JSONObject().put("seq", seq).put("mine", mine).put("moment", true).put("photo", file).put("text", words)
        .apply { if (mark != null) put("reactions", org.json.JSONArray().put(JSONObject().put("emoji", mark).put("mine", true))) }

    /** A shared memory is read on the letter page, like any other, and leaves nothing behind. */
    @Test fun aSharedMemoryOpensLikeAnyOther() {
        openLake()
        shot("copy-0"); run(.12); shot("copy-1"); run(.2); shot("copy-2"); run(2.0)
        wait { st.open?.photos?.size == 2 && st.open?.voice != null }; run(1.5); shot("copy-letter")
        assertEquals(letter, st.open!!.letter); assertEquals("At the lake", st.open!!.title)
        assertEquals("Not in the library", null, st.lib.memories.firstOrNull { it.id == st.open!!.id }); assertEquals(4, kept().size)
        rule.onNodeWithContentDescription("Chat options").assertDoesNotExist()
        rule.runOnUiThread { st.turn(0) }; finger(.3f, .7f); run(2.0); assert(st.view); shot("copy-full"); rule.onNodeWithText("1 of 2").assertExists()
        rule.runOnUiThread { st.turn(1) }; run(1.0); assertEquals(1, st.frame); back(); run(1.5); assert(!st.view)
        finger(.7f, .3f); run(2.0); assert(st.read > 280f); shot("copy-read"); back(); run(1.5)
        tapReady("More"); run(1.0); shot("copy-menu")
        for (never in listOf("Edit", "Share", "Delete", "Move or copy")) rule.onNodeWithText(never).assertDoesNotExist()
        val first = st.open!!.voice
        tap("Listen"); run(.8); rule.onNodeWithText("Recording 1 of 2").assertExists(); shot("copy-listen"); tap("Next recording"); run(.6)
        rule.onNodeWithText("Recording 2 of 2").assertExists(); assert(st.open!!.voice != first)
        tap("Back to the menu"); run(.6); tap("What was said"); run(.8); shot("copy-said"); rule.onNodeWithText("We rowed out, um, before anyone was up.").assertExists(); tap("Close"); run(.6)
        back(); wait { st.s == "shared" }; run(.15); shot("copy-back"); run(2.0); shot("copy-chat")
        wait { st.guest == null && kept().isEmpty() }
        rule.onNodeWithContentDescription("Cover photo").assertExists()
    }

    @Test fun stoppingAsksOnTheAppsOwnSheet() {
        openLake(); wait { st.open?.voice != null }; run(1.5)
        tapReady("More"); run(.6); tap("Stop sharing"); run(1.2); shot("copy-stop")
        back(); run(.6); assertEquals("Back only closes the question", "letter", st.s); assertEquals(null, st.ask)
        tapReady("More"); run(.6); tap("Stop sharing"); run(.8); rule.onAllNodesWithText("Stop sharing").onLast().performClick()
        wait { stopped == "link1" && st.s == "shared" }
        card.value = JSONObject().put("removed", true); wait { kept().isEmpty() }; run(1.0)
        rule.onNodeWithText("This memory is no longer shared.").assertExists()
    }

    @Test fun aCopyClosesWhenItIsTakenAwayOrRefusedOrLocked() {
        openLake(); wait { st.open?.voice != null }
        card.value = JSONObject().put("removed", true)
        wait { st.s == "shared" }; wait { kept().isEmpty() && st.guest == null }
        card.value = JSONObject().put("title", "Again").put("day", 0).put("photos", 2).put("voices", 0).put("cover", "sea").put("mine", false).put("revision", 2)
        wait { rule.onAllNodesWithContentDescription("Cover photo").fetchSemanticsNodes().isNotEmpty() }; run(1.0)
        rule.onNodeWithContentDescription("Cover photo").performClick(); wait { st.s == "letter" }
        tapReady("More"); run(.6); rule.onNodeWithText("Listen").assertDoesNotExist(); rule.onNodeWithText("Stop sharing").assertDoesNotExist()
        refusal = SharedRequestException("access"); card.value = JSONObject(card.value.toString()).put("revision", 3)
        wait { st.s == "shared" }; wait { kept().isEmpty() }
        refusal = null
    }

    @Test fun lockingTakesACopyAway() {
        openLake(); wait { st.open?.voice != null }
        rule.runOnUiThread { st.a.leaveShared(); st.wipe() }; run(.5)
        wait { kept().isEmpty() }; assertEquals(null, st.guest); assert(st.a.stack.none { it == "shared" || it.startsWith(GUEST) })
    }

    @Test fun aRestoredScreenFallsBackToTheChat() {
        val saved = androidx.lifecycle.SavedStateHandle(mapOf("stack" to arrayListOf("home", "shared", "$GUEST/$GUEST:lake")))
        val a = AppModel(app, saved); Stage(a, CreateModel(app, androidx.lifecycle.SavedStateHandle()))
        assertEquals(listOf("home", "shared"), a.stack)
    }

    @Test fun aBadConnectionSaysSoAndTriesAgain() {
        offline = "chai"; openLake(); run(2.0); assertEquals(1, st.open!!.photos.size)
        shot("copy-offline"); offline = ""; tapReady("Try again"); wait { st.open?.photos?.size == 2 }
    }

    /** Choosing is the app's own search page; what would go is asked on its own sheet. */
    @Test fun choosingAMemory() {
        rows = talk; talking(18.1f)
        rule.onNodeWithContentDescription("Share a memory").performClick(); wait { st.s == "search" && st.found.isNotEmpty() }; run(2.0); shot("choose")
        rule.onNodeWithText("Choose a memory").assertExists()
        val m = st.found.first { it.title == "The sea looked tired" }
        tap("${m.title}, ${whenText(m.at)}"); wait { st.ask != null }; run(.8); shot("choose-ask")
        assertEquals("search", st.s); assertEquals(null, shared)
        tap("Share and sync"); wait { shared == m.id && st.s == "shared" }; run(1.5); shot("choose-done")
    }

    @Test fun aSentPhotoOpensLikeAMemory() {
        rows = listOf(photo(6, false, "auto", "The rain got here before we did, so we waited under the shop.", "❤️"), line(5, true, "Where are you?")); talking(18.1f)
        shot("photo-chat")
        rule.onNodeWithText("React").performClick(); run(.6); shot("photo-react")
        rule.onNodeWithText("🔥").performClick(); assertEquals("🔥", reacted)
        rule.onNodeWithContentDescription("Photo").performClick(); wait { st.s == "letter" }; run(2.5); shot("photo-letter")
        assertEquals(1, kept().size)
        tapReady("More"); run(.6); tap("React"); run(.8); shot("photo-menu"); tap("😂"); assertEquals("😂", reacted)
        back(); wait { st.guest == null && kept().isEmpty() }
    }

    @Test fun aPhotoOfMineAndItsRemoval() {
        rows = listOf(photo(6, true, "walk", "One lap, then four")); talking(18.1f); shot("photo-mine")
        rule.onNodeWithText("Remove").performClick(); run(1.0); shot("photo-remove"); rule.onNodeWithText("Remove this photo?").assertExists()
        tap("Cancel"); run(.5); assertEquals(null, st.ask)
    }

    /** What the options of a chat lead to: the same sheet, with a list or a field in it. */
    @Test fun sheetsOfABucket() {
        var sheet by mutableStateOf("members"); var closed = false; var gone: String? = null; var words by mutableStateOf(""); var saved = false
        momentUp = {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().padding(horizontal = 28.dp), androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                com.peterish8.rosit.design.RositHeader("Our trips", com.peterish8.rosit.design.RositTint.Buckets, Icon.Bucket, {}) {}
                SharedRow(SharedContribution("1", "note", "a", "Bring the red umbrella next time.", null), "Meera", false) {}
                SharedRow(SharedContribution("2", "photo", "a", null, "sea"), "Meera", false) {}
                SharedRow(SharedContribution("3", "voice", "a", null, "voice1"), "You", false) {}
            }
            when (sheet) {
                "members" -> MembersSheet(listOf(SharedMember("a", "Meera", "owner"), SharedMember("b", "Arun", "member"), SharedMember("c", "Someone with a rather long name", "member")), true, null, false, { closed = true }, {}) { gone = it.name }
                "join", "note" -> WordsSheet(sheet, words, { words = it }, null, false, { sheet = "" }) { saved = true }
            }
        }
        pane = "bucket"; talking(18.1f); shot("sheet-members")
        rule.onNodeWithContentDescription("Remove Arun").performClick(); assertEquals("Arun", gone); back(); check(closed)
        sheet = "join"; words = "hello"; run(1.0); shot("sheet-join"); rule.onNodeWithText("Join").assertIsNotEnabled()
        words = ""; sheet = "note"; run(.6); rule.onNode(hasSetTextAction()).performTextInput("The boat leaves at six."); run(.5); shot("sheet-note"); rule.onNodeWithText("Save").performClick(); check(saved)
        back(); run(1.0); shot("sheet-gone"); assertEquals(null, st.ask)
    }

    @Test fun momentsAreAWall() {
        sentPhotos = listOf(photo(9, false, "sea", "Morning", "❤️"), photo(8, true, "chai"), photo(7, true, "walk", "One lap, then four"), photo(6, false, "auto"), photo(5, false, "sea", "Again"))
        rows = talk; talking(18.1f)
        rule.onNodeWithContentDescription("Moments").performClick()
        wait { rule.onAllNodesWithText("Opening…").fetchSemanticsNodes().isEmpty() }; run(1.0); shot("moments")
        rule.onNodeWithContentDescription("Photo from them, Morning, ❤️").performClick(); wait { st.s == "letter" }; run(.15); shot("moments-going"); run(2.0); shot("moments-open")
        back(); wait { st.guest == null }; run(1.0); shot("moments-back"); rule.onNodeWithContentDescription("Photo from you").assertExists()
        tap("Back"); run(1.0); rule.onNodeWithContentDescription("Chat options").assertExists()
    }

    @Test fun aCopyWithLargeTextAndReducedMotion() {
        RuntimeEnvironment.setFontScale(2f)
        rows = talk; talking(18.1f, still = true); shot("large-chat")
        rule.onNodeWithContentDescription("Chat options").performClick(); run(.5); shot("large-menu"); back(); run(.3)
        rule.onNodeWithContentDescription("Share a memory").performClick(); wait { st.s == "search" && st.found.isNotEmpty() }; run(.5)
        val m = st.found.first { it.title == "The sea looked tired" }; tap("${m.title}, ${whenText(m.at)}"); wait { st.ask != null }; run(.5); shot("large-ask")
        tap("Cancel"); run(.3); back(); wait { st.s == "shared" }; run(1.0)
        wait { rule.onAllNodesWithContentDescription("Cover photo").fetchSemanticsNodes().isNotEmpty() }; rule.onNodeWithContentDescription("Cover photo").performClick(); wait { st.s == "letter" && st.open?.voice != null }; run(1.0); shot("large-letter")
    }

    @Test fun aPictureTakenOffACardIsNotShownAgain() {
        val card = JSONObject("""{"title":"At the lake","day":1,"photos":1,"voices":0,"cover":"c1"}""")
        assertEquals("c1", copyOf(card, null, emptyList()).cover)
        card.remove("cover"); card.put("photos", 0)
        assertEquals(null, copyOf(card, null, emptyList()).cover)
    }

    @Test fun conversation() {
        rows = talk
        talking(18.1f)
        assertEquals("The page has cleared for the sky", 1f, st.m["chat"], .02f)
        shot("chat-evening")
        rule.onNodeWithContentDescription("Send").assertDoesNotExist()
        rule.onNodeWithContentDescription("Take a photo").assertExists()
        rule.onNodeWithContentDescription("Chat options").performClick(); run(.5)
        shot("chat-menu")
        rule.onNodeWithText("Sky").performClick(); run(.8); shot("chat-menu-sky")
        rule.onNodeWithText("Night").performClick(); run(8.0)
        assertEquals(4, st.chatSky)
        shot("chat-sky-night")
        st.chatSky = null; run(8.0)
        rule.onNodeWithContentDescription("Share a memory").performClick()
        wait { st.s == "search" }; run(1.0); back(); wait { st.s == "shared" }; run(1.5)
        rule.onNode(hasSetTextAction()).performTextInput("Me too"); run(.2)
        busy = true; run(.3); rule.onNode(hasSetTextAction()).assertIsFocused(); busy = false; run(.3)
        rule.onNodeWithContentDescription("Add to message").assertExists()
        rule.onNodeWithContentDescription("Send").performClick()
        assertEquals("Me too", said)
        rule.onNodeWithContentDescription("Add to message").performClick(); run(.6); shot("chat-attach"); rule.onNodeWithText("Take a photo").assertExists(); back(); run(.5)
    }

    @Test fun aNewMessageComesIntoViewOnlyForSomeoneAtTheLatest() {
        rows = (30 downTo 1).map { line(it, it % 2 == 0, "Line $it") }
        talking(18.1f)
        rows = listOf(line(31, false, "Just now")) + rows; run(1.0)
        rule.onNodeWithText("Just now").assertIsDisplayed()
        rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }; run(1.5)
        rows = listOf(line(32, false, "Later still")) + rows; run(1.0)
        shot("chat-further-up")
        rule.onNodeWithContentDescription("1 new. Go to the latest message").performClick(); run(2.0)
        rule.onNodeWithText("Later still").assertIsDisplayed()
    }

    @Test fun aloneInAChatOffersAnInvitation() {
        alone = true; talking(18.1f)
        rule.onNodeWithText("Invite someone").performClick()
        check(invited)
        rule.onNodeWithContentDescription("Chat options").performClick(); run(.6)
        rule.onNodeWithText("Members").performClick(); run(.3)
        check(members); assertEquals(false, st.menu)
    }

    @Test fun anInvitationIsFoundInTheWholeMessage() {
        val code = "0123456789abcdef".repeat(4)
        assertEquals(code, invitationIn(code))
        assertEquals(code, invitationIn(invitationMessage(code)))
        assertEquals(code, invitationIn("  ${code.uppercase()}\n"))
        assertEquals(null, invitationIn(code.dropLast(1)))
        assertEquals(null, invitationIn(code + "a"))
    }

    @Test fun aNewChat() {
        alone = true
        talking(18.1f)
        shot("chat-alone")
        rule.onNodeWithContentDescription("Chat options").performClick(); run(.5)
        shot("chat-alone-menu")
    }

    @Test fun noonAndNight() { rows = talk; talking(12.5f); shot("chat-noon"); st.clock = { 23f }; run(8.0); shot("chat-night") }

    @Test fun emptyWaitingAndFailed() {
        connecting = true
        talking(7f)
        rule.onNodeWithText("Connecting…").assertExists(); shot("chat-connecting")
        connecting = false; run(1.0)
        rule.onNodeWithText("Send a few words or tap + to share a memory.").assertExists(); shot("chat-empty")
        issue = sharedErrorMessage("network"); run(1.0)
        rule.onNodeWithText("Retry").assertExists(); shot("chat-failed")
    }

    @Test fun largeTextAndReducedMotion() {
        RuntimeEnvironment.setFontScale(2f)
        rows = talk
        talking(18.1f, still = true)
        assertEquals("Reduced motion arrives at once", 1f, st.m["chat"], 0f)
        rule.onNodeWithContentDescription("Share a memory").assertIsDisplayed()
        shot("chat-large-still")
    }

    @Test fun leavingGivesTheSheetBack() {
        talking(18.1f)
        go("home"); run(3.0)
        assertEquals(0f, st.m["chat"], .02f)
    }

    private fun picture(): java.io.File {
        val file = java.io.File(app.cacheDir, "moment.jpg")
        val image = android.graphics.Bitmap.createBitmap(900, 1200, android.graphics.Bitmap.Config.ARGB_8888)
        image.eraseColor(android.graphics.Color.rgb(40, 110, 130))
        file.outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    @Test fun aLargePhotoMakesASmallCover() {
        val bytes = cover(picture())
        val made = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assert(maxOf(made.width, made.height) <= 440 && bytes.size < 256000)
    }

    @Test fun aNewMomentIsDrawnOnAndSent() {
        var sent: Pair<ByteArray, String>? = null
        val file = picture()
        momentUp = { NewMoment(file, false, null, {}) { bytes, words -> sent = bytes to words } }
        pane = "moment"
        talking(18.1f)
        wait { rule.onAllNodesWithContentDescription("Your photo. Draw on it with a finger.").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Your photo. Draw on it with a finger.").performTouchInput { swipeRight() }
        run(.3)
        rule.onNodeWithText("Undo drawing").assertIsEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("Look at this"); run(.3)
        shot("moment-new")
        rule.onNodeWithText("Send").performClick()
        wait { sent != null }
        assertEquals("Look at this", sent!!.second)
        val kept = android.graphics.BitmapFactory.decodeByteArray(sent!!.first, 0, sent!!.first.size)
        assertEquals(900, kept.width)
    }
}
