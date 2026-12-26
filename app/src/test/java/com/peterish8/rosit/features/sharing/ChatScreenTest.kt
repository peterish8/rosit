package com.peterish8.rosit.features.sharing

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.*
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.v2.*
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
    private var picked = false
    private var alone = false
    private var lake by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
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
        rule.setContent {
            CompositionLocalProvider(LocalChatSky provides { st.chatSky = it }, LocalShared provides { chat, back ->
                SideEffect { chat(true) }
                var sky by remember { mutableStateOf<Int?>(null) }
                val show = LocalChatSky.current
                var draft by remember { mutableStateOf("") }
                ChatPanes(pane) { shown ->
                    if (shown == "thread") ChatThread("Our trips", rows, emptyList(), !connecting && issue == null, connecting, issue, false, busy,
                        draft, rememberLazyListState(), back, {}, {}, { draft = it }, { picked = true }, { said = draft }, {}, sky = sky, setSky = { sky = it; show(it) },
                        actions = listOf("Invite someone", "Members", "Notes and files").map { it to {} }, invite = if (alone) ({}) else null) {
                        CardLabel("At the lake", 1700000000000L, 2, 1, lake)
                    } else if (shown == "moment") momentUp() else Text("Inside the memory")
                }
            }) { Rosit(st, V2Prefs(), RositPreferences(), still, frames = false) }
        }
        wait { a.library.memories.isNotEmpty() }
        lake = a.library.memories.flatMap { it.photos }.firstOrNull()?.let { android.graphics.BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
        go("shared"); run(4.0)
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
        rule.onNodeWithText("Night").performClick(); run(8.0)
        assertEquals(4, st.chatSky)
        shot("chat-sky-night")
        st.chatSky = null; run(8.0)
        rule.onNodeWithContentDescription("Share a memory").performClick()
        check(picked)
        rule.onNode(hasSetTextAction()).performTextInput("Me too"); run(.2)
        busy = true; run(.3); rule.onNode(hasSetTextAction()).assertIsFocused(); busy = false; run(.3)
        rule.onNodeWithContentDescription("Add to message").assertExists()
        rule.onNodeWithContentDescription("Send").performClick()
        assertEquals("Me too", said)
        pane = "lake"; run(.15); shot("chat-going-in"); run(1.0); shot("chat-inside")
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
        var asked = false; var opened = false
        hardwarePictures = false
        rule.setContent {
            ChatThread("Our trips", emptyList(), emptyList(), true, false, null, false, false, "", rememberLazyListState(), {}, {}, {}, {}, {}, {}, {},
                actions = listOf("Members" to { opened = true }), invite = { asked = true }) {}
        }
        rule.onNodeWithText("Invite someone").performClick()
        check(asked)
        rule.onNodeWithContentDescription("Chat options").performClick()
        rule.onNodeWithText("Members").performClick()
        check(opened)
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

    @Test fun momentsSwipeThroughAndTakeReactions() {
        val bytes = picture().readBytes()
        val service = SharedService(object : SharedTransport {
            override suspend fun query(path: String, args: JSONObject): Any = JSONObject()
            override suspend fun mutation(path: String, args: JSONObject): Any = JSONObject()
            override suspend fun download(mediaId: String) = bytes
        })
        var reacted = ""
        val one = JSONObject().put("seq", 2).put("mine", false).put("moment", true).put("photo", "a").put("text", "Morning")
            .put("reactions", org.json.JSONArray().put(JSONObject().put("emoji", "❤️").put("mine", true)))
        val cache = SessionMedia()
        momentUp = { Moments(listOf(one), {}, {}) { Moment(it, service, cache, { e -> reacted = e }, {}) } }
        pane = "moment"
        talking(18.1f)
        wait { rule.onAllNodesWithContentDescription("Photo").fetchSemanticsNodes().isNotEmpty() }
        shot("moment-history")
        rule.onNodeWithText("React").performClick()
        // The choices open a frame or more later, so wait for them and not for a length of time.
        wait { rule.onAllNodesWithText("🔥").fetchSemanticsNodes().isNotEmpty() }
        run(.5)
        rule.onNodeWithText("🔥").performClick()
        assertEquals("🔥", reacted)
    }
}
