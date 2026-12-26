package com.peterish8.rosit.v2

import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.peterish8.rosit.data.RositPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer

/** What a finger does and feels: dragging through a voice, the small touches, and Talk on the home screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class TouchScreensTest : Screens() {
    private var player: android.media.MediaPlayer? = null
    @Before fun sound() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(20_000, 0) }
        ShadowMediaPlayer.setCreateListener { made, _ -> player = made }
    }
    private val waves get() = rule.onNode(hasContentDescription("Place in your voice"))
    private fun at() = player!!.currentPosition / 20_000f
    private fun find(v: View): View? = if (v.javaClass.simpleName == "AndroidComposeView") v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
    private fun view() = find(rule.activity.window.decorView)!!
    private fun felt() = shadowOf(view()).lastHapticFeedbackPerformed()

    /** Dragging moves only the light; the sound goes on from there when the finger lifts. */
    @Test fun skipAndResume() {
        open(); go("memory/${ids["sea"]}"); run(2.0)
        tap("More", 1.0); tap("Listen", 1.0); shot("listen-controls")
        tap("Ahead 10 sec", .3); assertEquals(.5f, at(), .08f)
        tap("Back 10 sec", .3); assertTrue(at() < .12f)
        tap("Ahead 10 sec", .3)
        go("days"); run(1.0); go("memory/${ids["sea"]}"); run(1.0)
        tap("Play your voice", .3); assertEquals(.5f, at(), .17f)
    }

    @Test fun dragThroughYourVoice() {
        open(); go("memory/${ids["sea"]}"); run(3.0); shot("voice-0")
        waves.performTouchInput { down(Offset(width * .1f, height / 2f)); repeat(8) { moveBy(Offset(width * .07f, 0f)) } }; run(.1); shot("voice-1")
        assertNull("Nothing plays under the finger yet", player)
        waves.performTouchInput { up() }; run(.6); run(.1)
        assertTrue(player!!.isPlaying); assertEquals(.66f, at(), .08f); shot("voice-2")
        assertEquals("The photo was not turned and the letter not moved", 0f, st.read, 0f); assertFalse(st.view)
        // Touched, it is there at once, further on or back.
        waves.performTouchInput { down(Offset(width * .25f, height / 2f)); up() }; run(.3); assertEquals(.25f, at(), .06f)
        // While paused, a touch goes on from there.
        tap("Pause", .2); assertFalse("It paused", player!!.isPlaying); waves.performTouchInput { down(Offset(width * .5f, height / 2f)); up() }; run(.3); assertTrue("It goes on, at ${at()}", player!!.isPlaying); assertEquals(.5f, at(), .06f)
        // A screen reader can move it too.
        waves.performSemanticsAction(SemanticsActions.SetProgress) { it(.8f) }; run(.3); assertEquals(.8f, at(), .06f)
        // Pulling down on it still belongs to the letter.
        val before = at(); waves.performTouchInput { down(center); repeat(12) { moveBy(Offset(0f, height * .35f)) }; up() }; run(1.5); assertTrue(st.view); assertTrue(at() >= before - .01f)
    }
    /** The voice bar of Home does not turn to the next memory when it is dragged. */
    @Test fun dragOnHome() {
        open(); repeat(12) { if (st.saying()?.memory?.voice == null) { rule.runOnUiThread { st.sayNext(1) }; run(1.5) } }
        val now = st.saying()!!.memory; assertTrue(now.voice != null); run(1.0)
        waves.performTouchInput { down(Offset(width * .1f, height / 2f)); repeat(8) { moveBy(Offset(width * .05f, 0f)) }; up() }; run(1.0)
        assertEquals(now.id, st.saying()!!.memory.id); assertTrue(player!!.isPlaying); assertEquals(.5f, at(), .1f); assertEquals("home", st.s)
    }
    @Test fun smallTouches() {
        try {
            open(live = true); go("memory/${ids["sea"]}"); run(3.0); assertEquals(-1, felt()); val told = ArrayList<Touch>(); val real = st.feel; st.feel = { told += it; real(it) }
            waves.performTouchInput { down(Offset(width * .3f, height / 2f)); up() }; run(.2); assertEquals("told $told, player $player", HapticFeedbackConstants.VIRTUAL_KEY, felt())
            go("settings"); run(3.0); tap("Screen and touch", 1.0); shot("touch-on"); tap("Small touches", .5); assertFalse(V2Store.now(app).touch); shot("touch-off")
            assertFalse(app.getSharedPreferences("rosit_v2", 0).getBoolean("touch", true))
            st.feel(Touch.Kept); assertEquals("Off is off", HapticFeedbackConstants.VIRTUAL_KEY, felt())
            tap("Small touches", .5); assertTrue(V2Store.now(app).touch); assertEquals("Turned on, it shows itself", HapticFeedbackConstants.CONFIRM, felt())
            tap("Try vibration", .5); assertEquals(HapticFeedbackConstants.CONFIRM, felt())
            st.feel(Touch.Kept); assertEquals(HapticFeedbackConstants.CONFIRM, felt())
        } finally { V2Store.update(app) { it.copy(touch = true) } }
    }
    private val talk get() = Intent(Intent.ACTION_VIEW, Uri.parse("rosit://talk"))
    /** The widget asks; only a tap inside Rosit listens. */
    @Test fun talkFromTheHomeScreen() {
        open(); rule.runOnUiThread { sent.value = talk }; run(.2); wait { st.a.route == "how" }; run(3.0); shot("talk-widget")
        assertFalse("It does not listen by itself", st.c.state.recording); assertNull(sent.value)
        rule.runOnUiThread { st.a.reset() }; run(1.0); assertEquals("home", st.s)
    }
    /** Behind the lock nothing opens and nothing listens. */
    @Test fun talkWaitsBehindTheLock() {
        sent.value = talk; open(settings = RositPreferences(appLockEnabled = true), lock = true); run(2.0)
        assertEquals("lock", st.s); assertFalse(st.a.route == "how"); assertFalse(st.c.state.recording); assertTrue("It is still waiting", sent.value != null); assertTrue(st.a.library.memories.isEmpty())
    }
}
