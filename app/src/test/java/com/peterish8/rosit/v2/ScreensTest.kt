package com.peterish8.rosit.v2

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.work.testing.WorkManagerTestInitHelper
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.PrivateMediaStore
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioRecord
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One made-up library, and every screen drawn from it at an exact moment, so it can be laid beside the design. */
abstract class Screens {
    /** Only debug builds declare the empty activity the screens are drawn in; the release tests need it too. */
    @get:Rule(order = 0) val host = object : org.junit.rules.ExternalResource() {
        override fun before() { shadowOf(app.packageManager).addActivityIfNotPresent(android.content.ComponentName(app, ComponentActivity::class.java)) }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<ComponentActivity>()
    protected lateinit var st: Stage
    protected val app: Application get() = RuntimeEnvironment.getApplication()
    protected val ids = HashMap<String, String>()
    protected val photos = HashMap<String, File>()
    protected var gate: Gate? = null
    private val out = File(System.getProperty("rosit.shots") ?: "build/shots").apply { mkdirs() }

    private class Tale(val key: String, val title: String, val back: Long, val time: String, val bucket: String, val letter: String)
    private val tales = listOf(
        Tale("train", "Late, but worth it", 3, "11:40", "On the way", "Dear Diary, the train was two hours late, so we got the whole coast in daylight. Meera took the window seat and then slept through the best bridge. I still have not said which one."),
        Tale("sea", "The sea looked tired", 2, "18:10", "Sea days", "Dear Diary, we only went for ten minutes. Meera said the sea looked tired today, so we just sat there with it. One corn between us, too much chilli, and neither of us would say so first. A small boy came and asked if we had lost something, because we had been looking at the same bit of water for so long. Meera told him yes, a ship. He sat down and helped us look. After a while he said he had found it and it was fine, and he went home. Then we talked about the old house, and the terrace with the broken tap, and how nobody ever fixed it because we all liked complaining about it. Meera remembers the colour of the door as green. It was blue. We have agreed to never check. The wind picked up and the corn man packed his cart, so we were the last two people on the wall. I wanted to say something nice about the day but I could not think of anything better than the day. Then the streetlights came on, all of them together, and we both went, oh. Ten minutes turned out to be almost two hours."),
        Tale("chai", "One more chai", 5, "16:25", "Chai", "Dear Diary, this was the third glass. We were leaving after the first one. Meera says the second does not count because it was mostly foam."),
        Tale("rain", "Stuck, happily", 9, "16:40", "On the way", "Dear Diary, forty minutes at one signal and nobody minded. We sang all of it."),
        Tale("candles", "Too many candles", 16, "20:30", "Big days", "Dear Diary, I bought the big pack, so we used the big pack. Meera wished twice and says that is allowed. The cake was mostly wax by the end. We ate it anyway."),
        Tale("tree", "Four of us, one tree", 19, "17:00", "Big days", "Dear Diary, four of us and exactly one tree. Nobody brought water and nobody left either."),
        Tale("walk", "Until the streetlights", -1, "18:20", "Sea days", "Dear Diary, we said one lap of the beach and did four. We only turned back because the streetlights came on."),
        Tale("", "Rain on the roof", 14, "21:10", "Chai", "Only the rain, and nobody talking over it."), Tale("", "Called home", 11, "13:00", "Big days", "An hour on the phone about nothing."))

    @Before fun seed() = runBlocking {
        hardwarePictures = false
        // Coil can not open a Windows path, so on a computer it is handed the bytes.
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(app).components {
            add(coil3.map.Mapper<File, ByteArray> { f, _ -> f.readBytes() })
            add(coil3.map.Mapper<Uri, ByteArray> { u, _ -> u.path?.let(::File)?.takeIf(File::isFile)?.readBytes() })
        }.build())
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        // Every test starts from its own empty library.
        RositData::class.java.getDeclaredField("instance").apply { isAccessible = true; (get(null) as? com.peterish8.rosit.data.RositDatabase)?.close(); set(null, null) }
        app.deleteDatabase(RositData.DATABASE_NAME)
        val given = System.getProperty("rosit.photos")?.let(::File)?.takeIf(File::isDirectory)
        for ((i, key) in listOf("sea", "walk", "chai", "train", "candles", "auto", "rain", "tree").withIndex()) photos[key] = File(app.cacheDir, "$key.jpg").also { f ->
            val from = given?.let { File(it, "$key.jpg") }?.takeIf(File::isFile)
            if (from != null) from.copyTo(f, true) else Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.HSVToColor(floatArrayOf(i * 45f, .5f, .6f))) }.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        }
        val repo = RositData.repository(app); val media = PrivateMediaStore(app); val zone = ZoneId.systemDefault()
        val buckets = listOf("Sea days", "Chai", "On the way", "Big days").associateWith { repo.createBucket(it).id }; val her = repo.createPerson("Meera")
        val voice = File(app.cacheDir, "voice.wav").also { f -> f.delete(); WavFile(f).apply { write(ByteArray(64000), 64000); close() } }
        for (t in tales) {
            val day = if (t.back < 0) LocalDate.now().minusYears(1) else LocalDate.now().minusDays(t.back)
            val kept = listOfNotNull(photos[t.key]?.let { media.stage(app.contentResolver, Uri.fromFile(it), "image/jpeg") }, if (t.key in setOf("sea", "train", "candles", "walk")) media.stage(app.contentResolver, Uri.fromFile(voice), "audio/wav") else null)
            ids[t.key.ifEmpty { t.title }] = repo.save(MemoryDraft(title = t.title, story = t.letter, eventDate = day.atTime(LocalTime.parse(t.time)).atZone(zone).toInstant().toEpochMilli(), media = kept, bucketIds = setOf(buckets[t.bucket]!!), personIds = setOf(her.id))).memoryId
        }
    }

    protected fun open(hour: Float = 18.1f, still: Boolean = false, prefs: V2Prefs = V2Prefs(nightly = true), settings: RositPreferences = RositPreferences(), lock: Boolean = false) {
        if (lock) gate = Gate(true, true, {}, {}, {})
        val a = AppModel(app, SavedStateHandle()); val c = CreateModel(app, SavedStateHandle())
        st = Stage(a, c).apply { clock = { hour } }
        rule.mainClock.autoAdvance = false
        rule.setContent { Rosit(st, prefs, settings, still, gate, frames = false) }
        if (!lock) wait { a.library.memories.isNotEmpty() }
        run(3.0)
    }
    protected fun wait(what: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!what()) { check(System.currentTimeMillis() < end) { "Took too long: also ${st.also} open ${st.open?.buckets?.map { it.name }} ${st.a.library.problem} ${st.a.library.loaded} ${st.a.route} ${st.a.note?.text}" }; org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); run(.05); Thread.sleep(5) } }
    protected fun run(seconds: Double) { repeat((seconds * 60).toInt().coerceAtLeast(1)) { rule.runOnUiThread { st.step(1 / 60f) }; rule.mainClock.advanceTimeByFrame() }; org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    protected fun go(route: String) { rule.runOnUiThread { if (route == "home") st.a.reset() else st.a.go(route) } }
    /** Presses what a person would press, found by its words or its spoken name. */
    protected fun tap(label: String, seconds: Double = .1) {
        val found = rule.onAllNodes((hasContentDescription(label) or hasText(label)) and hasClickAction()); found[0].performSemanticsAction(SemanticsActions.OnClick); run(seconds)
    }
    /** What the phone's own speech service would have handed over. */
    protected fun say(words: String) = rule.runOnUiThread {
        val voice = CreateModel::class.java.getDeclaredField("capture").apply { isAccessible = true }.get(st.c)!!
        VoiceCapture::class.java.getDeclaredField("settled").apply { isAccessible = true }.set(voice, words)
        (VoiceCapture::class.java.getDeclaredField("onWords").apply { isAccessible = true }.get(voice) as (String, String) -> Unit)(words, "")
    }
    protected fun shot(name: String) {
        // Photos are read in the background, in real time.
        repeat(200) { if (st.sprites.any { it.model != null && it.o.x > .01f && it.picture == null }) { Thread.sleep(10); run(.001) } }
        val window = rule.activity.window; val b = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888); val main = android.os.Looper.getMainLooper()
        android.view.PixelCopy.request(window, b, { check(it == android.view.PixelCopy.SUCCESS) }, android.os.Handler(main)); org.robolectric.Shadows.shadowOf(main).idle()
        check(st.sprites.none { it.model != null && it.o.x > .01f && it.picture == null }) { "$name: a photo is missing" }
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class LookingScreensTest : Screens() {
    /** Several photos play by themselves, stop for a finger, and go on from the same photo fifteen seconds later. */
    @Test fun reel() {
        open()
        val id = runBlocking { val media = PrivateMediaStore(app); RositData.repository(app).save(MemoryDraft(title = "Three of the day", story = "Dear Diary, three photos and one walk.", eventDate = System.currentTimeMillis(), media = listOf("sea", "chai", "rain").map { media.stage(app.contentResolver, Uri.fromFile(photos[it]!!), "image/jpeg") })).memoryId }
        wait { st.mem(id) != null }; go("memory/$id"); run(1.0); shot("reel-0"); assertEquals(0, st.frame)
        fun swipe(from: Float, to: Float, y: Float = .3f) { rule.onRoot().performTouchInput { val at = height * y; down(androidx.compose.ui.geometry.Offset(width * from, at)); repeat(10) { moveTo(androidx.compose.ui.geometry.Offset(width * (from + (to - from) * (it + 1) / 10), at)) }; up() }; run(.2) }
        fun seen() { repeat(100) { if (st.sprites.any { it.key == "m:$id" && it.shownModel != st.open!!.photos[st.frame] }) { Thread.sleep(10); run(.02) } } }
        var waited = 0.0; while (st.frame == 0 && waited < 12.0) { run(.1); waited += .1; seen() }
        assertEquals("It turns by itself", 1, st.frame); assertTrue("Not at once", waited > 2.0); seen(); run(.45); shot("reel-fade"); run(2.0)
        swipe(.8f, .3f); assertEquals("A swipe turns it in the small view", 2, st.frame); seen(); run(1.0); assertEquals(false, st.view)
        val stopped = st.drift; run(12.0); assertEquals("It waits", 2, st.frame); assertEquals(stopped, st.drift, .001f)
        run(4.0); assertTrue("It goes on from this photo", st.frame == 2 && st.drift > stopped); run(5.0); assertEquals(0, st.frame); seen()
        rule.runOnUiThread { st.look(true) }; run(6.0); assertEquals("It plays in the full view", 1, st.frame); seen(); shot("reel-full")
        swipe(.3f, .8f); assertEquals(0, st.frame); seen(); assertTrue(st.view); run(12.0); assertEquals(0, st.frame)
    }
    /** A real finger: down opens the photo, up puts it back, up again opens the whole letter, however short. */
    @Test fun swipesOnALetter() {
        fun swipe(from: Float, to: Float) { rule.onRoot().performTouchInput { val x = width / 2f; down(androidx.compose.ui.geometry.Offset(x, height * from)); repeat(12) { moveTo(androidx.compose.ui.geometry.Offset(x, height * (from + (to - from) * (it + 1) / 12))) }; up() }; run(2.0) }
        open(); go("memory/${ids["tree"]}"); run(3.0); assertEquals(false, st.long)
        swipe(.6f, .85f); assertTrue(st.view)
        swipe(.4f, .8f); assertTrue("Down again keeps the photo", st.view)
        swipe(.8f, .4f); assertEquals(false, st.view); assertEquals(0f, st.read, .5f); shot("swipe-rest")
        swipe(.8f, .4f); assertEquals("opens ${st.opens} long ${st.long} view ${st.view} sc ${st.m["sc"]} vw ${st.m["vw"]}", 290f, st.read, 1f); shot("swipe-short-full")
        swipe(.4f, .8f); assertEquals(0f, st.read, 1f); assertEquals(false, st.view)
    }
    @Test fun looking() {
        open()
        shot("home-00")
        tap("Look back", 3.0); shot("days-00")
        tap("Buckets", 3.0); shot("buckets-00")
        val b = st.a.library.buckets.first { it.name == "Sea days" }
        go("bucket/${b.id}"); run(3.0); shot("bucket-00")
        rule.runOnUiThread { st.a.tab("days"); st.a.go("month") }; run(3.0); shot("month-00")
        go("home"); run(2.0); go("memory/${ids["sea"]}"); run(3.0); shot("letter-00")
        tap("Read it all", 3.0); shot("letter-01")
        rule.runOnUiThread { st.glide(0f) }; run(2.0); rule.runOnUiThread { st.look(true) }; run(3.0); shot("letter-02")
        rule.runOnUiThread { st.look(false) }; run(2.0); go("home"); wait { st.s == "home" }; run(1.0)
        go("memory/${ids["train"]}"); wait { st.s == "letter" && st.open?.id == ids["train"] }; run(3.0); shot("letters-00")
        tap("More", 1.5); shot("letters-01")
        go("home"); run(1.0); go("memory/${ids["Called home"]}"); run(3.0); shot("letter-note")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class SharingScreensTest : Screens() {
    @Test fun sharing() {
        open()
        go("memory/${ids["sea"]}"); run(3.0); tap("More", 1.0); tap("Share", 1.0); tap("As a card", 3.0); shot("share-01")
        for (i in 2..5) { tap("The next style", 3.0); shot("share-0$i") }
        tap("Keep", 2.0); shot("share-06")
    }
    @Test fun sending() {
        open(); go("memory/${ids["sea"]}"); run(3.0); tap("More", 1.0); tap("Share", 1.0); tap("As a card", 3.0)
        tap("Share this card"); shot("sent-00"); run(3.0); assertEquals("memory/${ids["sea"]}", st.a.route)
        run(.1)
        // The chooser itself needs a phone's paths; here the finished card is enough.
        wait { File(app.cacheDir, "keepsake_exports").listFiles().orEmpty().any { it.length() > 50_000 } }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class RoomsScreensTest : Screens() {
    @Test fun settings() {
        open(settings = RositPreferences(appLockEnabled = true))
        tap("Settings", 3.0); shot("settings-00")
        go("home"); run(1.0); tap("Nightly call", 3.0); shot("calltime-00")
        tap("Ring me now", 3.0); shot("ring-00")
        tap("In ten minutes", 3.0); shot("later-00")
        for (r in listOf("words", "drafts", "bin", "backup", "search", "edit/${ids["sea"]}", "file/${ids["sea"]}", "pin", "shared")) { go("home"); run(1.0); go(r); run(2.5); shot("x-" + r.substringBefore('/')) }
    }
    @Test fun lock() { open(lock = true); shot("lock-00"); tap("1"); tap("2", 1.0); shot("lock-two"); tap("Delete last digit", .5); assertEquals(1, st.pin) }
    @Test fun noon() { open(hour = 12.4f); shot("homenoon-00") }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class MakingScreensTest : Screens() {
    private val said = "okay so the auto uncle took the long way and Meera knew every single song on his radio, so nobody complained, and we made him go round the circle twice"
    /** A quiet microphone that keeps real time. */
    @Before fun quiet() {
        ShadowAudioRecord.setSourceProvider { object : ShadowAudioRecord.AudioRecordSource { override fun readInByteArray(data: ByteArray, at: Int, size: Int, blocking: Boolean): Int { Thread.sleep(20); return size } } }
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.CAMERA)
    }
    private fun roll() = rule.runOnUiThread { st.roll = listOf("sea", "walk", "chai", "train", "candles", "auto", "rain", "tree").map { Shot(it, Uri.fromFile(photos[it]!!)) } }

    @Test fun making() {
        open()
        tap("New memory"); roll(); run(3.0); tap("Photo 6", 3.0); shot("pick-00")
        tap("Photo 7", .5); tap("Talk about these 2", 2.0)
        say(said.split(' ').take(17).joinToString(" ")); run(1.0); shot("talk-00")
        tap("Pause and think", 2.0); shot("talk-01"); tap("Resume talking", 1.0)
        say(said); run(2.0)
        tap("Done talking", .9); shot("write-fall"); assertTrue("It asks before it writes", st.c.state.draft.story == null)
        style(0, "write-ask"); run(.8); shot("write-00"); run(1.0); shot("write-01")
        wait { st.a.route == "read" }; run(3.0); shot("read-00")
        assertTrue(st.c.state.draft.story!!.startsWith("Dear Diary, the auto uncle"))
        go("file"); wait { st.s == "file" }; run(3.0); shot("file-00")
        tap("On the way"); wait { st.a.route == "read" && st.c.state.bucketName == "On the way" }
        run(2.0)
        tap("Keep it"); wait { st.a.route == "days" }; run(3.0); shot("kept-00")
        assertEquals(1, st.a.library.memories.count { it.photos.size == 2 && it.voice != null })
        assertTrue(st.a.library.drafts.isEmpty())
    }
    @Test fun calling() {
        open()
        tap("Nightly call", 1.0); tap("Ring me now", 1.0); tap("Answer", 2.0); shot("call-00")
        say("it was fine we had chai near the station and then it rained"); run(2.0); shot("call-01")
        tap("Hang up", 1.0); style(0); wait { st.a.route == "add" }; roll(); rule.runOnUiThread { st.offered = "auto" }; run(3.0); shot("add-00")
        tap("The latest photo", 1.0); tap("Add this photo"); wait { st.a.route == "read" }; run(2.0); shot("read-call")
        tap("Leave it in Drafts"); wait { st.a.library.drafts.size == 1 }; run(2.0); shot("home-draft")
    }
    /** The first call on a new phone: no speech pack yet, so the call itself has to get it and write the words. */
    @Test fun callWithoutTheSpeechPack() {
        val before = Hearing.phone; var ready = false; val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        Hearing.phone = object : Hearing {
            override suspend fun state() = if (ready) Hearing.State.Ready else Hearing.State.CanDownload
            override fun download() = kotlinx.coroutines.flow.flow { emit(.4f); gate.await(); ready = true; emit(1f) }
            override suspend fun words(voice: File) = if (ready && voice.length() > WavFile.HEADER) said else null
        }
        try {
            open(); tap("Nightly call", 1.0); tap("Ring me now", 1.0); tap("Answer", 2.0); Thread.sleep(1500); run(1.0)
            tap("Hang up"); wait { st.a.route == "add" }; roll(); run(1.0); rule.runOnUiThread { st.a.swap("read") }; run(3.0); shot("read-pack")
            tap("Get it and write my words", 1.0); shot("read-pack-40"); gate.complete(Unit)
            wait { st.a.route == "write" }; run(1.0); style(0)
            wait { st.c.state.draft.story != null && st.a.route == "read" }; run(2.0); shot("read-pack-done")
            assertEquals(said, st.c.state.said); assertTrue(st.c.state.draft.story!!.contains("auto uncle"))
        } finally { Hearing.phone = before }
    }
    /** With the pack here, a call the phone did not hear live is written from the recording with no extra tap. */
    @Test fun callHeardFromTheRecording() {
        val before = Hearing.phone
        Hearing.phone = object : Hearing { override suspend fun state() = Hearing.State.Ready; override fun download() = kotlinx.coroutines.flow.emptyFlow<Float>(); override suspend fun words(voice: File) = said }
        try {
            open(); tap("Nightly call", 1.0); tap("Ring me now", 1.0); tap("Answer", 2.0); Thread.sleep(1500); run(1.0); tap("Hang up"); wait { st.a.route == "write" && st.c.state.said.isNotBlank() }; run(1.0); style(0)
            wait { st.a.route == "add" && st.c.state.draft.story != null }; assertEquals(said, st.c.state.said)
        } finally { Hearing.phone = before }
    }
    /** Answers the question once it is there: a recording is stored first, in real time. */
    private fun style(i: Int, name: String? = null) {
        val label = listOf("A diary. Dear Diary, the long way home was worth it.", "A text. took the long way home, nobody complained", "Just facts. Went home by the long route. It rained.")[i]
        wait { rule.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty() }; run(1.0); name?.let { shot(it) }; tap(label)
    }
    @Test fun camera() { open(); tap("New memory", 1.0); tap("Take an instant", 2.5); shot("cam-00") }
    /** The camera stays open for as many as wanted, and only Done goes on to the voice. */
    @Test fun severalInstants() {
        val taken = ArrayDeque(listOf("sea", "chai", "rain"))
        Lens.stand = { File(app.cacheDir, "instant-${taken.first()}.jpg").also { photos[taken.removeFirst()]!!.copyTo(it, true) } }
        try {
            open(); tap("New memory", 1.0); tap("Take an instant", 2.5)
            repeat(3) { n -> tap("Take photo", 1.5); wait { st.c.state.photos.size == n + 1 }; assertEquals("cam", st.a.route); assertEquals(n + 1, st.chosen.size) }
            shot("cam-3"); tap("Done, 3 photos", 2.0); assertEquals("talk", st.a.route); shot("talk-3")
            say(said); run(1.0); tap("Done talking", 1.5); style(2); wait { st.a.route == "read" }; run(2.0)
            assertEquals(3, st.c.state.photos.size); val draft = st.c.state.draft
            assertFalse("Just the facts has no Dear Diary", draft.story!!.startsWith("Dear Diary")); assertFalse(draft.title, echoes(draft.title!!, draft.story!!))
        } finally { Lens.stand = null }
    }
}

/** The same moments of each change of screen as the design was filmed at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi")
class MotionScreensTest : Screens() {
    private fun film(name: String) { for (i in 0..5) { run(.1); shot("$name-0$i") } }
    @Test fun looking() {
        open(); go("memory/${ids["sea"]}"); film("m-open"); run(2.0); rule.runOnUiThread { st.a.back() }; film("m-close"); run(2.0)
        go("days"); film("m-days"); run(2.0); rule.runOnUiThread { st.a.swap("buckets") }; film("m-buckets")
    }
    @Test fun making() {
        open(); tap("New memory", .01); rule.runOnUiThread { st.roll = listOf("sea", "walk", "chai", "train", "candles", "auto", "rain", "tree").map { Shot(it, Uri.fromFile(photos[it]!!)) } }; film("m-pick")
    }
    @Test fun settings() { open(); go("settings"); film("m-settings"); run(2.0); go("calltime"); film("m-call") }
}

/** What an unlocked phone in someone else's hand, or another app, must not be able to do. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi")
class GuardScreensTest : Screens() {
    @Before fun keys() { FakeKeys.install(); app.getSharedPreferences("rosit_local_pin", 0).edit().clear().commit() }
    private var answer: ((String) -> Unit)? = null
    private fun digits(pin: String) { pin.forEach { tap("$it") } }
    private fun phone(problem: String) { val say = answer!!; answer = null; rule.runOnUiThread { say(problem) }; run(1.0) }
    private fun secure(yes: Boolean) = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(yes)
    private fun lock(on: Boolean, pin: Boolean) = wait { st.a.settings?.let { it.appLockEnabled == on && (!on || it.useRositPin == pin) } == true }
    private fun choose() { go("home"); run(1.0); go("opening"); run(2.0) }

    @Test fun oneLockAtATimeAndTheOldOneHasToAgree() {
        gate = Gate(false, false, { answer = it }, {}, {}); open(); rule.runOnUiThread { st.a.set { it.copy(appLockEnabled = false, useRositPin = false) } }; lock(false, false)
        choose(); shot("opening-none")
        secure(false); tap("This phone's lock", 1.0); assertEquals(null, answer); assertEquals(false, st.a.settings!!.appLockEnabled)
        // None to PIN: chosen twice.
        tap("A Rosit PIN", 2.0); digits("2580"); tap("Done", 1.0); digits("2580"); lock(true, true); choose(); shot("opening-pin")
        // PIN to phone: a wrong PIN changes nothing, and the right one still needs the phone to say yes.
        secure(true); tap("This phone's lock", 2.0); digits("1111"); wait { st.pin == 0 }; run(1.0); assertEquals(null, answer); assertTrue(st.a.settings!!.useRositPin)
        digits("2580"); wait { answer != null }; phone("Cancelled"); assertTrue(st.a.settings!!.useRositPin)
        choose(); tap("This phone's lock", 2.0); digits("2580"); wait { answer != null }; phone(""); lock(true, false); choose(); shot("opening-phone")
        // Phone to none.
        tap("No lock", 1.0); phone("Cancelled"); assertTrue(st.a.settings!!.appLockEnabled)
        tap("No lock", 1.0); phone(""); lock(false, false)
    }
    @Test fun phoneLockAloneNeverChangesScreenshots() {
        gate = Gate(false, false, { answer = it }, {}, {}); open()
        rule.runOnUiThread { st.a.set { it.copy(appLockEnabled = true, useRositPin = false) } }; lock(true, false)
        go("screenshots"); run(2.0); assertTrue(answer != null)
        digits("2580"); run(1.0); assertEquals(false, st.a.settings!!.screenshotsAllowed)
        go("home"); run(1.0); answer = null; go("screenshots"); run(2.0); phone(""); assertEquals(false, st.a.settings!!.screenshotsAllowed)
        digits("2580"); tap("Done", 1.0); digits("2580"); wait { st.a.settings?.screenshotsAllowed == true }
    }
    @Test fun onlyRositsOwnCallCanStartListening() {
        assertEquals(false, NightCall.placed(app, NightCall.open(app)))
        app.getSharedPreferences("night_call", 0).edit().putString("proof", "right").commit()
        assertEquals(false, NightCall.placed(app, NightCall.open(app)))
        assertEquals(false, NightCall.placed(app, NightCall.open(app).putExtra("proof", "wrong")))
        assertTrue(NightCall.placed(app, NightCall.open(app).putExtra("proof", "right")))
        assertEquals(false, NightCall.placed(app, NightCall.open(app).putExtra("proof", "right")))
    }
}
