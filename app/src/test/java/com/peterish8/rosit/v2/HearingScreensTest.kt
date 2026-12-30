package com.peterish8.rosit.v2

import android.net.Uri
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import com.peterish8.rosit.data.RositData
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioRecord

/** Rosit's own ears, from the first tap in Settings to the words on the page. The engine is a stand-in; what it is told and what the screens say is real. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HearingScreensTest : Screens() {
    private val said = "okay so the auto uncle took the long way and Meera knew every single song on his radio, so nobody complained, and we made him go round the circle twice"
    private val engine = FakeEngine(said.split(' ')); private val before = Hearing.phone
    private val phone = object : Hearing { override suspend fun state() = Hearing.State.Ready; override fun download() = kotlinx.coroutines.flow.emptyFlow<Float>(); override suspend fun words(voice: java.io.File) = "okay so the auto uncle took a long way and Mira knew every single song" }
    @Before fun quiet() {
        unsettle(app); Hearing.phone = phone
        ShadowAudioRecord.setSourceProvider { object : ShadowAudioRecord.AudioRecordSource { override fun readInByteArray(data: ByteArray, at: Int, size: Int, blocking: Boolean): Int { Thread.sleep(20); return size } } }
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.CAMERA)
    }
    @After fun away() { Hearing.phone = before; unsettle(app) }
    private fun there(text: String) = rule.onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun use(vararg t: Tongue) { settle(app, *t); OwnHearing.one = OwnHearing(app, engine) }
    private fun talkAbout(photo: String = "auto") { tapReady("New memory"); rule.runOnUiThread { st.roll = listOf(Shot(photo, Uri.fromFile(photos[photo]!!))) }; run(1.0); tapReady("Photo 1"); run(.5); tapReady("Done"); run(2.0) }

    /** Getting it, seeing how far it is, and having it in use, with the phone's own still one tap away. */
    @Test fun gettingALanguage() {
        val gate = CompletableDeferred<Unit>()
        val own = OwnHearing(app, engine) { need, to, on -> if (need.bytes > 5_000_000) { on(need.bytes * 4 / 10); gate.await(); throw java.io.IOException("cut") } else { on(need.bytes); java.io.RandomAccessFile(to, "rw").use { it.setLength(need.bytes) }; throw java.io.IOException("cut") } }
        settleSilence(); OwnHearing.one = own; open(); go("hearing"); run(2.0); shot("hear-0")
        assertTrue(there("In use")); assertFalse(own.chosen)
        tap("Rosit’s own", 1.5); shot("hear-1"); assertTrue("A tap alone fetches nothing", own.coming == null)
        tap("English", 1.5); shot("hear-2"); tap("Tamil", 1.5); shot("hear-3")
        tap("Get Tamil, 39 MB", .5); wait { own.part > .3f }; run(1.0); shot("hear-4")
        assertTrue("A screen reader can ask how far it is", rule.onAllNodes(SemanticsMatcher("progress") { n -> n.config.getOrElseNullable(SemanticsProperties.ProgressBarRangeInfo) { null }?.let { it != ProgressBarRangeInfo.Indeterminate && it.current in .3f..0.5f } == true }).fetchSemanticsNodes().isNotEmpty())
        gate.complete(Unit); wait { own.coming == null }; run(1.0); shot("hear-5"); assertTrue(there("carries on from here")); assertFalse(own.chosen)
    }
    private fun settleSilence() = java.io.RandomAccessFile(java.io.File(app.noBackupFilesDir, "ears").apply { mkdirs() }.resolve("silero_vad.onnx"), "rw").use { it.setLength(2_204_103) }

    @Test fun changingBetweenTheTwo() {
        use(Tongue.Tamil, Tongue.English); open(); go("hearing"); run(2.0); shot("hear-ready"); assertTrue(there("In use, Tamil"))
        tap("The phone’s own", 1.0); assertTrue(Hearing.of(app) === phone); shot("hear-phone"); tap("Rosit’s own", 1.0); assertTrue(Hearing.of(app) is OwnHearing)
    }
    @Test fun hearingTheDifference() {
        use(Tongue.English); open(); go("hearing"); run(2.0); swipeUp(); run(1.0); shot("try-0"); engine.slow = 80; tap("Talk", .5); wait { there("Done 0:01") }; shot("try-1"); tap("Done talking", .3); shot("try-2")
        wait { there("Try again") }; run(1.0); shot("try-3"); assertTrue(there("Mira knew")); assertTrue(there("seconds"))
        assertFalse("Nothing of it stays", java.io.File(app.cacheDir, "hearing-try.wav").exists()); go("home"); run(1.0); assertEquals(0, engine.held)
    }
    private fun swipeUp() { rule.onAllNodes(androidx.compose.ui.test.hasScrollAction())[0].fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.ScrollBy].action!!(0f, 1200f) }

    /** The words come while talking, and the end of them right after. */
    @Test fun wordsWhileTalking() {
        use(Tongue.English); open(); talkAbout(); tap("Talk", 2.0); wait { st.c.state.said.split(' ').size > 8 }; run(1.0); shot("own-talk")
        wait { (st.c.state.said + st.c.state.forming).length > said.length - 12 }; Thread.sleep(200); tap("Done talking", .2); shot("own-done")
        wait { rule.onAllNodes(hasText("How should I write it?")).fetchSemanticsNodes().isNotEmpty() }; run(1.0); assertEquals(said, st.c.state.said); shot("own-ask")
    }
    /** A phone that can not keep up reads the recording afterwards, and says so while it does. */
    @Test fun readingItAfterwards() {
        use(Tongue.English); open(); talkAbout(); engine.faults = true; tap("Talk", 1.0); wait { st.c.seconds > 3.2f }; Thread.sleep(300); engine.faults = false; engine.slow = 350
        tap("Done talking", .3); wait { there("Writing down your words") }; run(.3); shot("read-0")
        wait { progress() > .4f }; run(.7); shot("read-1")
        wait { there("How should I write it?") }; run(1.0); assertTrue(st.c.state.said, said.startsWith(st.c.state.said) && st.c.state.said.split(' ').size > 20)
    }
    private fun progress() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNodes().maxOfOrNull { it.config[SemanticsProperties.ProgressBarRangeInfo].current } ?: 0f
    @Test fun theLanguageIsATapAwayBeforeTalking() {
        use(Tongue.Tamil, Tongue.English); open(); talkAbout(); shot("how-tongue"); val own = Hearing.of(app) as OwnHearing
        tap("You talk in Tamil. Change to English", .5); assertEquals(Tongue.English, own.tongue); assertTrue(there("You talk in English. Change to Tamil"))
    }
    /** Nothing came of it: the voice is there, and so is a way on. */
    @Test fun whenNoWordsCome() {
        use(Tongue.English); open(); talkAbout(); engine.faults = true; tap("Talk", 1.0); wait { st.c.seconds > 1.5f }; tap("Done talking", .5); wait { st.a.route == "read" }; run(3.0); shot("none-0")
        assertTrue(there("no words came out of it")); assertTrue(st.c.state.voice != null)
        engine.faults = false; engine.slow = 800; tap("Listen again", .4); wait { there("Writing down your words") }; run(1.0); shot("none-1"); wait { there("How should I write it?") }; assertTrue(st.c.state.said.startsWith("okay so"))
    }
    /** The page can turn before the next step of the motion, and turning drops what the motion still had to do. The question comes all the same. */
    @Test fun theQuestionOutlivesThePageTurn() {
        use(Tongue.English); open(); talkAbout(); engine.faults = true; tap("Talk", 1.0); wait { st.c.seconds > 1.5f }; tap("Done talking", .5); wait { st.a.route == "read" }; run(3.0)
        engine.faults = false; tap("Listen again", .01); val end = System.currentTimeMillis() + 20_000
        while (st.s != "write") { check(System.currentTimeMillis() < end) { "It never turned: ${st.a.route}" }; org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame(); Thread.sleep(5) }
        wait { there("How should I write it?") }
    }
    @Test fun aPhoneWithoutItsOwnIsOfferedRosits() {
        Hearing.phone = object : Hearing { override suspend fun state() = Hearing.State.Missing; override fun download() = kotlinx.coroutines.flow.emptyFlow<Float>(); override suspend fun words(voice: java.io.File): String? = null }
        OwnHearing.one = OwnHearing(app, engine); open(); talkAbout(); tap("Talk", 1.0); wait { st.c.seconds > 1f }; tap("Done talking", .5); wait { st.a.route == "read" }; run(3.0); shot("offer-0")
        tap("Let Rosit hear it itself", 2.0); assertEquals("hearing", st.a.route); shot("offer-1"); rule.runOnUiThread { st.a.back() }; run(2.0); assertEquals("read", st.a.route); assertTrue("The voice is still in the draft", st.c.state.voice != null)
        assertTrue(runBlocking { RositData.repository(app).recoveredDraftsWithMedia() }.isNotEmpty())
    }
    /** Large text and no movement: everything is still there and nothing moves. */
    @Test @Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi", fontScale = 1.6f) fun largeAndStill() {
        use(Tongue.Tamil); open(still = true); go("hearing"); wait { st.s == "hearing" }; run(3.0); shot("big-hear"); go("home"); wait { st.s == "home" }; run(3.0); talkAbout(); engine.faults = true; tap("Talk", 1.0); wait { st.c.seconds > 3.2f }; Thread.sleep(200); engine.faults = false; engine.slow = 350
        tap("Done talking", .3); wait { progress() > .4f }; run(.5); shot("big-read"); wait { there("How should I write it?") }
    }
}
