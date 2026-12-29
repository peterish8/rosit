package com.peterish8.rosit.v2

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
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
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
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
    protected var gate by androidx.compose.runtime.mutableStateOf<Gate?>(null)
    protected val sent = androidx.compose.runtime.mutableStateOf<android.content.Intent?>(null)
    protected val out = File(System.getProperty("rosit.shots") ?: "build/shots").apply { mkdirs() }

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

    protected fun open(hour: Float = 18.1f, still: Boolean = false, prefs: V2Prefs = V2Prefs(nightly = true), settings: RositPreferences = RositPreferences(), lock: Boolean = false, live: Boolean = false, news: Updates? = null, a: AppModel = AppModel(app, SavedStateHandle()), c: CreateModel = CreateModel(app, SavedStateHandle()), read: Boolean = !lock) {
        if (lock) gate = Gate(true, true, {}, {}, {})
        st = Stage(a, c).apply { clock = { hour } }
        rule.mainClock.autoAdvance = false
        rule.setContent { Rosit(st, if (live) V2Store.watch(app).collectAsState().value else prefs, settings, still, gate, sent.value, { sent.value = null }, frames = false, news = news) }
        if (read) wait { a.library.memories.isNotEmpty() }
        run(3.0)
    }
    protected fun wait(what: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!what()) { check(System.currentTimeMillis() < end) { "Took too long: also ${st.also} open ${st.open?.buckets?.map { it.name }} ${st.a.library.problem} ${st.a.library.loaded} ${st.a.route} ${st.a.note?.text} asks ${st.ask?.title} ${st.ask?.yes}" }; org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); run(.05); Thread.sleep(5) } }
    protected fun run(seconds: Double) { repeat((seconds * 60).toInt().coerceAtLeast(1)) { rule.runOnUiThread { st.step(1 / 60f); told() }; rule.mainClock.advanceTimeByFrame() }; org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    /**
     * Compose hears of a change made outside it through one message at a time. Robolectric can drop that message between two tests,
     * and none is ever sent again in that process: pages then stop turning in every later test. So each frame asks for it.
     */
    private fun told() = androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
    protected fun go(route: String) { rule.runOnUiThread { if (route == "home") st.a.reset() else st.a.go(route) } }
    /** What [act] does on the screen comes before any answer from the database, however busy the computer is. */
    protected fun whileStorageWaits(act: () -> Unit) {
        val pool = RositData.database(app).queryExecutor; val threads = 4
        val held = java.util.concurrent.CountDownLatch(threads); val go = java.util.concurrent.CountDownLatch(1)
        repeat(threads) { pool.execute { held.countDown(); go.await() } }
        try { check(held.await(10, java.util.concurrent.TimeUnit.SECONDS)) { "The database was not held back" }; rule.runOnUiThread(act) } finally { go.countDown() }
    }
    /** Presses what a person would press, found by its words or its spoken name. */
    protected fun tapReady(label: String) {
        val matcher = (hasContentDescription(label) or hasText(label)) and hasClickAction()
        wait { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        tap(label)
    }
    protected fun tap(label: String, seconds: Double = .1) {
        val found = rule.onAllNodes((hasContentDescription(label) or hasText(label)) and hasClickAction())
        // On a busy computer the page can come a little after its frames.
        if (found.fetchSemanticsNodes().isEmpty()) wait { found.fetchSemanticsNodes().isNotEmpty() }
        found[0].performSemanticsAction(SemanticsActions.OnClick); run(seconds)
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
    @Test fun orderKeepsAssets() {
        open(still = true)
        val media = PrivateMediaStore(app)
        val repo = RositData.repository(app)
        val id = runBlocking { repo.save(MemoryDraft(title = "An afternoon", media = listOf("sea", "chai", "rain").map {
            media.stage(app.contentResolver, Uri.fromFile(photos[it]!!), "image/jpeg")
        })).memoryId }
        wait { st.mem(id) != null }
        val before = st.mem(id)!!.photos
        go("memory/$id"); wait { st.s == "letter" }; rule.runOnUiThread { st.turn(2) }; run(.5)
        tapReady("More"); tapReady("Edit"); tapReady("Photo order"); run(.5); shot("order-photos")
        tap("Use as cover")
        wait { st.mem(id)?.photos == listOf(before[2], before[0], before[1]) }
        tap("Undo"); wait { st.mem(id)?.photos == before }
        assertTrue(before.all { it.exists() })
    }

    @Test fun rotationRespectsExclusions() {
        open(still = true)
        val memory = st.saying()!!.memory
        val id = memory.id
        val text = memory.copy(letter = "A walk", ps = "Again tomorrow", record = memory.record.copy(transcript = "private voice")).readableLetter()
        assertTrue(text.contains("A walk") && text.contains("Again tomorrow"))
        assertFalse(text.contains("private voice"))
        go("memory/$id"); wait { st.s == "letter" }; tapReady("More"); tapReady("Edit"); tapReady("Skip in rotation")
        wait { id in st.lib.excluded }
        assertTrue(st.lib.rotation.none { it.id == id })
        assertTrue(st.lib.memories.any { it.id == id })
        rule.runOnUiThread { st.a.excludeFromRotation(id, false) }
        wait { st.lib.rotation.any { it.id == id } }
    }

    @Test fun searchFilters() {
        open(); go("search"); run(1.5)
        tap("Photos"); wait { st.found == st.lib.memories.filter { it.photos.isNotEmpty() } }; shot("filter-photos")
        assertEquals(st.lib.memories.filter { it.photos.isNotEmpty() }, st.found)
        tap("Voice"); run(.5)
        assertEquals(st.lib.memories.filter { it.photos.isNotEmpty() && it.voice != null }, st.found)
        tap("All"); run(.5)
        assertEquals(st.lib.memories.take(40), st.found)
    }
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
        tap("Pause slideshow"); val paused = st.drift; run(6.0)
        assertEquals(paused, st.drift, .001f)
        tap("Next photo"); assertEquals(2, st.frame)
        tap("Previous photo"); assertEquals(1, st.frame)
        tap("Play slideshow")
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
    @Test fun findSettings() {
        assertEquals("Small touches", matchingSettings("Haptic").single().name)
        assertTrue(matchingSettings("private").isEmpty())
        open(); go("settings"); run(1.5); tap("Find a setting", 1.5); shot("find-setting")
        tap("Small touches", 1.5); assertEquals("settings", st.a.route)
        assertTrue(rule.onAllNodes(hasText("Small touches")).fetchSemanticsNodes().isNotEmpty())
    }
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

    private fun recoveredVoice(name: String, target: String, words: String): MemoryDraft {
        val file = File(app.cacheDir, "$name.wav")
        WavFile(file).use { it.write(ByteArray(WavFile.BYTES_PER_SECOND) { 5 }, WavFile.BYTES_PER_SECOND) }
        val voice = runBlocking { PrivateMediaStore(app).stage(app.contentResolver, Uri.fromFile(file), "audio/wav") }
        return MemoryDraft(title = name, transcript = words, recordingTargetId = target, media = listOf(voice))
    }

    @Test fun addRecordingPersistsTargetBeforeMicAndReopensAfterModelRecreation() {
        open()
        val targetId = ids.getValue("sea")
        go("memory/$targetId"); run(2.0); tap("More", .7); tap("Add recording", 1.0)
        wait { st.c.state.recording }
        val pending = runBlocking { RositData.repository(app).recoveredDraftsWithMedia().single { it.draft.recordingTargetId == targetId }.draft }
        assertTrue("The target must be stored before the microphone runs", pending.recordingTargetId == targetId)
        assertTrue(pending.media.isEmpty())

        // Wait for real recorder callbacks, not Compose clock time, before stopping the capture.
        wait { st.c.seconds >= 1f }
        // Stop capture but do not run Flow's attach step: this is the boundary process death can hit.
        rule.runOnUiThread { st.c.doneTalking { } }
        wait { !st.c.state.recording && st.c.state.voice != null }
        val afterCapture = runBlocking { RositData.repository(app).recoveredDraftsWithMedia().single { it.draft.id == pending.id }.draft }
        assertEquals(targetId, afterCapture.recordingTargetId)
        val restarted = CreateModel(app, SavedStateHandle())
        val store = androidx.lifecycle.ViewModelStore().apply { put("restarted", restarted) }
        try {
            assertTrue(runBlocking { restarted.open(pending.id) })
            assertEquals("A recreated model retains the selected memory", targetId, restarted.state.draft.recordingTargetId)
            assertNotNull(restarted.state.voice)
        } finally { store.clear() }
    }

    @Test fun navigatingAwayBeforeAdditionalRecordingSaveDoesNotStartMic() {
        open()
        val targetId = ids.getValue("sea")
        go("memory/$targetId"); run(2.0)
        val pendingScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
        )
        try {
            val flow = Flow(st, app, pendingScope)
            // Both actions happen in one main-thread turn, before the async draft write can return.
            whileStorageWaits {
                flow.addRecording(checkNotNull(st.mem(targetId)))
                st.a.reset()
            }
            wait {
                runBlocking {
                    RositData.repository(app).recoveredDraftsWithMedia().any { it.draft.recordingTargetId == targetId }
                }
            }
            run(.5)
            assertEquals("home", st.a.route)
            assertFalse("Leaving the memory cancels the delayed microphone start", st.c.state.recording)
        } finally { pendingScope.cancel() }
    }

    @Test fun lockThenUnlockBeforeAdditionalRecordingSaveDoesNotStartMic() {
        open()
        val targetId = ids.getValue("sea")
        go("memory/$targetId"); run(2.0)
        val pendingScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
        )
        try {
            val flow = Flow(st, app, pendingScope)
            // Stage records both transitions synchronously, before the draft write can resume.
            whileStorageWaits {
                flow.addRecording(checkNotNull(st.mem(targetId)))
                st.locked = true
                st.locked = false
            }
            wait {
                runBlocking {
                    RositData.repository(app).recoveredDraftsWithMedia().any { it.draft.recordingTargetId == targetId }
                }
            }
            run(.5)
            assertEquals("memory/$targetId", st.a.route)
            assertFalse("A completed lock cycle cancels the pending microphone start", st.c.state.recording)
        } finally { pendingScope.cancel() }
    }

    @Test fun recoveredRecordingCanBeAddedToItsMemoryFromTheExplicitChoice() {
        open()
        val targetId = ids.getValue("sea")
        val before = checkNotNull(st.mem(targetId)?.record).assets.count { it.mimeType.startsWith("audio/") }
        val draft = recoveredVoice("Add this recording", targetId, "One more thing")
        runBlocking { RositData.repository(app).saveDraft(draft) }
        st.a.reload(); wait { st.a.library.drafts.any { it.draft.id == draft.id } }
        go("drafts"); run(1.2); tap("Add this recording", 1.0)
        wait { st.ask?.title == "Add this recording?" }
        wait { rule.onAllNodes(hasText("Keep separately")).fetchSemanticsNodes().isNotEmpty() }
        tapReady("Add it")
        wait { st.a.route == "memory/$targetId" && st.a.library.drafts.none { it.draft.id == draft.id } }
        assertEquals(before + 1, checkNotNull(st.mem(targetId)?.record).assets.count { it.mimeType.startsWith("audio/") })
        assertEquals("One more thing", checkNotNull(st.mem(targetId)?.record).transcript?.substringAfterLast("\n\n"))
    }

    @Test fun recoveredRecordingCanBeKeptSeparatelyFromTheExplicitChoice() {
        open()
        val targetId = ids.getValue("sea")
        val before = st.lib.memories.size
        val originalRecordings = checkNotNull(st.mem(targetId)?.record).assets.count { it.mimeType.startsWith("audio/") }
        val draft = recoveredVoice("Said on the way", targetId, "A separate thought")
        runBlocking { RositData.repository(app).saveDraft(draft) }
        st.a.reload(); wait { st.a.library.drafts.any { it.draft.id == draft.id } }
        go("drafts"); run(1.2); tap("Said on the way", 1.0)
        wait { st.ask?.title == "Add this recording?" }
        tapReady("Keep separately")
        wait { st.a.route == "read" && st.c.state.draft.recordingTargetId == null }
        tapReady("Keep it")
        wait { st.a.library.memories.size == before + 1 && st.a.library.drafts.none { it.draft.id == draft.id } }
        assertEquals(originalRecordings, checkNotNull(st.mem(targetId)?.record).assets.count { it.mimeType.startsWith("audio/") })
        assertTrue(st.lib.memories.any { it.record.transcript == "A separate thought" })
    }

    @Test fun rejoinedAdditionalRecordingOffersAttachChoice() {
        open()
        val targetId = ids.getValue("sea")
        val draft = recoveredVoice("Rejoined recording", targetId, "A thought after the walk")
        runBlocking { RositData.repository(app).saveDraft(draft) }
        assertTrue(runBlocking { st.c.open(draft.id) })
        go("talk"); run(.2)
        val pendingScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
        )
        try {
            val flow = Flow(st, app, pendingScope)
            rule.runOnUiThread { flow.rejoin() }
            wait { st.ask?.title == "Add this recording?" }
            tapReady("Add it")
            wait {
                st.a.route == "memory/$targetId" &&
                    runBlocking {
                        val repo = RositData.repository(app)
                        repo.recoveredDraftsWithMedia().none { it.draft.id == draft.id } &&
                            repo.memory(targetId)?.transcript?.contains("A thought after the walk") == true
                    }
            }
            assertTrue(runBlocking { RositData.repository(app).memory(targetId)?.transcript?.contains("A thought after the walk") == true })
        } finally { pendingScope.cancel() }
    }

    @Test fun cancellingRejoinedRecordingChoiceKeepsItsDraft() {
        open()
        val targetId = ids.getValue("sea")
        val draft = recoveredVoice("Cancel rejoined recording", targetId, "Still mine")
        runBlocking { RositData.repository(app).saveDraft(draft) }
        assertTrue(runBlocking { st.c.open(draft.id) })
        go("talk"); run(.2)
        val pendingScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
        )
        try {
            val flow = Flow(st, app, pendingScope)
            rule.runOnUiThread { flow.rejoin() }
            wait { st.ask?.title == "Add this recording?" }
            rule.runOnUiThread { st.ask?.close?.invoke() }
            wait { st.a.route == "drafts" }
            val stillThere = runBlocking { RositData.repository(app).recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft }
            assertEquals(targetId, stillThere.recordingTargetId)
            assertEquals(draft.media.single().sha256, stillThere.media.single().sha256)
        } finally { pendingScope.cancel() }
    }

    /** What Android hands back after it ended Rosit in the middle of adding a recording: the page, the draft, and a file written a moment ago. */
    private fun interrupted(targetId: String): String {
        val id = "interrupted-now"
        runBlocking { RositData.repository(app).saveDraft(MemoryDraft(id = id, recordingTargetId = targetId)) }
        WavFile(voiceFile(app, id)).use { it.write(ByteArray(WavFile.BYTES_PER_SECOND) { 9 }, WavFile.BYTES_PER_SECOND) }
        return id
    }
    private fun returned(draft: String, lock: Boolean = false, still: Boolean = true) = open(still = still, lock = lock, read = false,
        a = AppModel(app, SavedStateHandle(mapOf("stack" to arrayListOf("home", "talk")))), c = CreateModel(app, SavedStateHandle(mapOf("draft" to draft))))
    private fun voices(id: String) = runBlocking { checkNotNull(RositData.repository(app).memory(id)).assets.count { it.mimeType.startsWith("audio/") } }
    /** Nothing can be written to the library until the block is let go, as on a slow phone. */
    private class Slow(app: Application) {
        private val held = java.util.concurrent.CountDownLatch(1); private val go = java.util.concurrent.CountDownLatch(1)
        private val thread = kotlin.concurrent.thread { RositData.database(app).openHelper.writableDatabase.run { beginTransactionNonExclusive(); held.countDown(); go.await(); endTransaction() } }
        init { held.await() }
        fun end() { go.countDown(); thread.join() }
    }

    @Test fun immediateRestartWaitsForTheVoiceAndTheLibraryBeforeAsking() {
        val targetId = ids.getValue("sea"); val before = voices(targetId); val draft = interrupted(targetId)
        val slow = Slow(app)
        try {
            returned(draft)
            assertFalse(st.a.library.loaded)
            assertEquals("Nothing is asked before the recording and its memory are there", null, st.ask)
        } finally { slow.end() }
        wait { st.ask != null }
        assertEquals("Add this recording?", st.ask?.title); shot("recovery-add")
        tapReady("Add it")
        wait { st.a.route == "memory/$targetId" && voices(targetId) == before + 1 }
        assertFalse(voiceFile(app, draft).exists())
    }

    @Test fun lockingWhileTheVoiceIsBroughtBackLoadsNoDraftUntilUnlocked() {
        val targetId = ids.getValue("sea"); val draft = interrupted(targetId)
        val slow = Slow(app)
        try {
            returned(draft)
            gate = Gate(true, true, {}, {}, {}); run(.5)
        } finally { slow.end() }
        wait { st.a.library.loaded }; run(1.0)
        assertEquals(null, st.ask)
        assertFalse("No draft is read while Rosit is locked", st.c.state.draft.id == draft)
        gate = Gate(false, true, {}, {}, {})
        wait { st.ask?.title == "Add this recording?" }
        assertEquals(draft, st.c.state.draft.id)
    }

    @Test fun aLibraryThatDoesNotOpenKeepsTheRecordingForTryAgain() {
        val targetId = ids.getValue("sea"); val draft = interrupted(targetId)
        RositData.database(app).close()
        RositData::class.java.getDeclaredField("instance").apply { isAccessible = true; set(null, null) }
        val file = app.getDatabasePath(RositData.DATABASE_NAME); val aside = File(app.cacheDir, "library-aside")
        aside.delete(); check(file.renameTo(aside)); check(file.mkdir())
        returned(draft)
        wait { st.a.library.problem != null }; run(1.0)
        assertEquals(null, st.ask); assertTrue(voiceFile(app, draft).exists()); shot("recovery-library-problem")
        check(file.delete()); check(aside.renameTo(file))
        tapReady("Try again")
        wait { st.ask?.title == "Add this recording?" }
    }

    @Test fun aVoiceThatCanNotBePutAwayIsNotCalledMissing() {
        val targetId = ids.getValue("sea"); val before = voices(targetId); val draft = interrupted(targetId)
        // No room: nothing can be written where drafts keep their files.
        val staging = File(app.filesDir, "rosit-media/staging"); val aside = File(app.filesDir, "rosit-media/staging-aside")
        val a = AppModel(app, SavedStateHandle(mapOf("stack" to arrayListOf("home", "talk")))); val c = CreateModel(app, SavedStateHandle(mapOf("draft" to draft)))
        check(staging.renameTo(aside)); check(staging.createNewFile())
        open(still = true, a = a, c = c)
        wait { st.ask != null }
        assertEquals("Try again", st.ask?.yes); assertNull("The question says it, and only once", st.c.state.problem); run(1.0); shot("recovery-no-room")
        assertTrue(voiceFile(app, draft).length() > WavFile.HEADER)
        check(staging.delete()); check(aside.renameTo(staging))
        tapReady("Try again")
        wait { st.ask?.title == "Add this recording?" }
        tapReady("Add it")
        wait { voices(targetId) == before + 1 }
    }

    @Test fun lockingDuringAnAdditionalRecordingComesBackToItAndNotToAQuestion() {
        open()
        val targetId = ids.getValue("sea"); val before = voices(targetId)
        go("memory/$targetId"); run(2.0); tap("More", .7); tap("Add recording", 1.0)
        wait { st.c.state.recording && st.c.seconds >= .5f }
        val draft = st.c.state.draft.id
        runBlocking { recoverVoices(app) }
        assertTrue("A file still being recorded is left alone", voiceFile(app, draft).exists())
        rule.runOnUiThread { st.c.flush(); gate = Gate(true, true, {}, {}, {}) }; run(1.0)
        rule.runOnUiThread { gate = Gate(false, true, {}, {}, {}) }; run(1.5)
        assertEquals(null, st.ask); assertEquals("talk", st.a.route); assertEquals(draft, st.c.state.draft.id)
        assertTrue(st.c.state.recording); assertTrue(st.hold)
        tap("Done talking")
        wait { st.a.route == "memory/$targetId" && voices(targetId) == before + 1 }
        assertFalse(voiceFile(app, draft).exists())
    }

    @Test fun talkingAgainSetsAsideAVoiceThatWasNotKeptYet() {
        open()
        rule.runOnUiThread { st.c.begin() }
        val first = voiceFile(app, st.c.state.draft.id)
        WavFile(first).use { it.write(ByteArray(400) { 4 }, 400) }
        rule.runOnUiThread { st.c.talk() }
        val folder = checkNotNull(first.parentFile)
        assertTrue(folder.listFiles().orEmpty().any { it != first && it.length() == 444L })
        rule.runOnUiThread { st.c.begin() }
    }

    @Test fun missingRejoinedTargetCanBeLeftInDrafts() {
        open()
        val draft = recoveredVoice("Missing target recording", "no-such-kept-memory", "Keep this recording")
        runBlocking { RositData.repository(app).saveDraft(draft) }
        assertTrue(runBlocking { st.c.open(draft.id) })
        go("talk"); run(.2)
        val pendingScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
        )
        try {
            val flow = Flow(st, app, pendingScope)
            rule.runOnUiThread { flow.rejoin() }
            wait { st.ask?.title == "Recording still in Drafts" }
            tapReady("Leave it in Drafts")
            wait { st.a.route == "drafts" }
            val stillThere = runBlocking { RositData.repository(app).recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft }
            assertEquals("no-such-kept-memory", stillThere.recordingTargetId)
            assertEquals(draft.media.single().sha256, stillThere.media.single().sha256)
        } finally { pendingScope.cancel() }
    }

    @Test fun delayedRecoveryOpenDoesNotLoadOrNavigateAfterRouteChanges() {
        open()
        val draft = MemoryDraft(title = "Delayed recovery", story = "Keep it here")
        runBlocking { RositData.repository(app).saveDraft(draft) }
        go("drafts"); run(.5)
        val before = st.c.state.draft.id
        val pendingScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
        )
        try {
            val flow = Flow(st, app, pendingScope)
            whileStorageWaits {
                flow.open(draft.id)
                st.a.reset()
            }
            run(1.0)
            assertEquals("home", st.a.route)
            assertEquals("A stale load must not replace the active draft", before, st.c.state.draft.id)
        } finally { pendingScope.cancel() }
    }

    @Test fun delayedRecoveryOpenDoesNotLoadAfterLockAndUnlock() {
        open()
        val draft = MemoryDraft(title = "Locked recovery", story = "Keep it here")
        runBlocking { RositData.repository(app).saveDraft(draft) }
        go("drafts"); run(.5)
        val before = st.c.state.draft.id
        val pendingScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
        )
        try {
            val flow = Flow(st, app, pendingScope)
            whileStorageWaits {
                flow.open(draft.id)
                st.locked = true
                st.locked = false
            }
            run(1.0)
            assertEquals("drafts", st.a.route)
            assertEquals("A load interrupted by a lock cycle must not replace the active draft", before, st.c.state.draft.id)
        } finally { pendingScope.cancel() }
    }

    @Test fun incomingTextWaitsForKeep() {
        open()
        val count = st.lib.memories.size
        val words = "A path through the woods https://example.org/walk"
        rule.runOnUiThread {
            sent.value = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_TEXT, words)
            }
        }
        wait { st.s == "read" }
        assertEquals(words, st.c.state.draft.story)
        assertEquals(count, st.lib.memories.size)
        assertFalse(st.c.state.recording)
        run(1.0); tap("Keep it"); wait { st.a.route == "home" }
        assertEquals(1, st.lib.memories.count { it.letter == words })
    }

    @Test fun photoOnlyInBucket() {
        open()
        val bucket = st.lib.buckets.first().id
        go("bucket/$bucket"); run(1.5); tap("New memory"); roll(); run(1.5)
        tap("Photo 1", .5); tap("Done", 1.5)
        wait { st.c.state.photos.size == 1 && st.c.state.adding == 0 }
        val count = st.of(bucket).size
        shot("only-photo"); tap("Keep just the photo")
        wait { st.a.route == "bucket/$bucket" && st.of(bucket).size == count + 1 }
        assertFalse(st.c.state.recording)
    }

    @Test fun journalThoughtFromHome() {
        open(still = true)
        tapReady("Today’s journal")
        wait { st.s == "journal" }
        run(.6); shot("journal-empty")
        tapReady("Add a thought")
        tapReady("Write")
        wait { st.s == "read" }
        val row = checkNotNull(st.c.state.draft.journal)
        rule.runOnUiThread { st.c.edit(letter = "A quiet afternoon.") }
        tapReady("Keep it")
        wait { st.s == "journal" && st.a.library.journals.containsKey(row.id) }
        run(.6); shot("journal-kept")
        tapReady("Memories")
        tapReady("Journal")
        tapReady("A quiet afternoon.")
        wait { st.s == "letter" }
        go("journal/${row.day}")
        wait { st.s == "journal" }
        tapReady("Calendar")
        run(.5); shot("journal-calendar")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        wait { st.s == "journal" && st.id == row.day }
        tapReady("Calendar")
        val today = java.time.LocalDate.parse(row.day)
        val previous = today.minusDays(1)
        if (today.month != previous.month) tapReady("Previous month")
        tapReady(previous.format(day("d MMMM yyyy")))
        wait { st.s == "journal" && st.id != row.day }
        val earlier = st.id
        tapReady("Add a thought"); tapReady("Write"); wait { st.s == "read" }
        val later = checkNotNull(st.c.state.draft.journal)
        assertEquals(earlier, later.day)
        rule.runOnUiThread { st.c.edit(letter = "The rain came back before breakfast.") }
        tapReady("Leave it in Drafts")
        wait { st.s == "journal" && st.id == earlier }
        tapReady("Continue your thought")
        wait { st.s == "read" && st.c.state.draft.id == later.id }
        tapReady("Keep it")
        wait { st.s == "journal" && st.a.library.journals.containsKey(later.id) }
        tapReady("About this entry, Added later")
        tapReady("Close")
        tapReady("Add a thought"); tapReady("Write"); wait { st.s == "read" }
        val another = checkNotNull(st.c.state.draft.journal)
        rule.runOnUiThread { st.c.edit(letter = "The orange cup was still warm.") }
        tapReady("Keep it")
        wait { st.s == "journal" && st.a.library.journals.containsKey(another.id) }
        val story = com.peterish8.rosit.data.StoryRow("journal-test-story", "collection",
            "Little things", "", null, null, "[]", 1L, 1L)
        runBlocking { RositData.database(app).stories().put(story) }
        tapReady("About this entry, Added later")
        tapReady("Add day to a story")
        wait { st.s == "stories" }
        tapReady("Little things")
        tapReady("Save")
        wait { st.id == story.id }
        assertEquals(listOf("day:$earlier"),
            runBlocking { RositData.database(app).stories().all().single { it.id == story.id }.members() })
        tapReady("Back")
        wait { st.s == "journal" && st.id == earlier }
        tapReady("Thought 2, Added later")
        run(.5); shot("journal-thoughts")
        tapReady("The orange cup was still warm.")
        wait { st.s == "letter" && st.id == another.id }
    }

    @Test fun directDraftAndBucket() {
        open(still = true)
        val bucket = st.a.library.buckets.first().id
        go("bucket/$bucket"); wait { st.s == "bucket" && st.id == bucket }
        tapReady("New memory")
        wait { st.s == "pick" }
        assertEquals(bucket, st.c.state.bucket?.id)
        assertEquals("pick", st.a.route)
        assertTrue(st.chooseWords)
        shot("bucket-write")
        tapReady("Write")
        assertEquals("read", st.a.route)
        wait { st.s == "read" }
        shot("bucket-read")
        rule.runOnUiThread { st.c.edit(letter = "Finish later") }
        tapReady("Leave it in Drafts")
        wait { st.a.route == "home" && st.a.library.drafts.any { it.draft.story == "Finish later" } }
        run(.5); shot("draft-count"); tapReady("Drafts, ${st.a.library.drafts.size}")
        wait { st.a.route == "drafts" }
        tapReady("Finish later")
        wait { st.a.route == "read" }
        assertEquals("Finish later", st.c.state.draft.story)
        assertEquals(bucket, st.c.state.bucket?.id)
    }

    @Test fun writeFromRecentPhotos() {
        open(); tap("New memory"); roll(); run(2.0); shot("capture-choices")
        tap("Write", 1.5)
        assertEquals("read", st.a.route)
        assertFalse(st.c.state.recording)
        rule.runOnUiThread { st.c.edit(letter = "A few words."); st.c.edit(letter = "A change.") }
        run(.5); tap("Undo"); assertEquals("A few words.", st.c.state.draft.story)
        tap("Redo"); assertEquals("A change.", st.c.state.draft.story)
        tap("Undo"); shot("capture-undo")
        tap("Keep it")
        wait { st.a.route == "home" && st.a.library.memories.any { it.letter == "A few words." } }
        assertTrue(st.a.library.memories.single { it.letter == "A few words." }.photos.isEmpty())
    }

    @Test fun making() {
        open()
        tap("New memory"); roll(); run(3.0); tap("Photo 6", 3.0); shot("pick-00")
        tap("Photo 7", .5); tap("Done, 2 photos", 2.0); assertEquals("how", st.a.route); shot("how-00"); tap("Talk", 2.0); assertEquals("talk", st.a.route)
        say(said.split(' ').take(17).joinToString(" ")); run(1.0); shot("talk-00")
        tap("Pause and think", 2.0); shot("talk-01"); tap("Resume talking", 1.0)
        say(said); run(2.0)
        tap("Done talking", .9); shot("write-fall"); assertTrue("It asks before it writes", st.c.state.draft.story == null)
        style(0, "write-ask"); run(.8); shot("write-00"); run(1.0); shot("write-01")
        wait { st.a.route == "read" }; run(3.0); shot("read-00")
        assertTrue(st.c.state.draft.story!!.startsWith("Dear Diary, the auto uncle"))
        // Every way of telling it, and back, before anything is kept.
        val diary = st.c.state.draft.story!!; tap("My words", .15); run(1.0); assertEquals(said, st.c.state.draft.story); shot("read-exact")
        tap("Facts", .5); shot("read-telling"); wait { !st.tale.busy }; run(.7); shot("read-turning"); run(2.0); shot("read-facts"); assertFalse(st.c.state.draft.story!!.startsWith("Dear Diary")); assertEquals(said, st.c.state.said)
        rule.runOnUiThread { st.c.edit(letter = "By hand.") }; tap("Diary", 3.0); assertEquals(diary, st.c.state.draft.story)
        tap("Facts", 3.0); assertEquals("What was changed by hand is still there", "By hand.", st.c.state.draft.story); tap("Diary", 3.0)
        go("file"); wait { st.s == "file" }; run(3.0); shot("file-00")
        tap("On the way"); wait { st.a.route == "read" && st.c.state.bucketName == "On the way" }
        run(2.0)
        tap("Keep it"); wait { st.a.route == "home" }; run(3.0); shot("kept-00")
        assertEquals(1, st.a.library.memories.count { it.photos.size == 2 && it.voice != null })
        assertTrue(st.a.library.drafts.isEmpty())
    }
    /** Nobody has to talk: the same photo can be written about, and the microphone is never opened. */
    @Test fun writing() {
        open(); tap("New memory"); roll(); run(2.0); tap("Photo 6", 1.0); tap("Done", 2.0); shot("how-one"); tap("Write", 2.5)
        assertEquals("read", st.a.route); assertFalse(st.c.state.recording); assertEquals(null, st.c.state.voice); shot("read-write")
        rule.runOnUiThread { st.c.edit(letter = "We only went for tea.") }; run(1.0); assertTrue("Nothing was said, so there is nothing to tell another way", rule.onAllNodes(hasText("My words")).fetchSemanticsNodes().isEmpty())
        tap("Keep it"); wait { st.a.library.memories.any { it.letter == "We only went for tea." } }
    }
    @Test fun typedWordsCanCycleAndReturnToTheOriginal() {
        open(still = true); tap("New memory"); tapReady("Write"); wait { st.s == "read" }
        val original = "so, we walked past the old cinema and found a little tea shop."
        rule.runOnUiThread { st.c.edit(letter = "s"); st.c.edit(letter = original) }
        wait { st.c.state.draft.story == original }
        tapReady("Change writing style"); run(.5); shot("typed-styles"); tapReady("Facts"); wait { !st.tale.busy }
        assertTrue(st.c.state.draft.story != original)
        tapReady("Original"); assertEquals(original, st.c.state.draft.story)
        tapReady("Diary"); wait { !st.tale.busy && st.c.state.draft.story != original }
        val rewritten = st.c.state.draft.story
        tapReady("Keep it"); wait { st.a.route == "home" && st.a.library.memories.any { it.letter == rewritten } }
        val memory = st.a.library.memories.first { it.letter == rewritten }
        assertEquals(original, memory.record.sourceText)
        go("memory/${memory.id}"); wait { st.s == "letter" }
        tapReady("Tell it another way")
        run(.5); shot("saved-styles")
        tapReady("Original"); assertEquals(original, st.tale.preview)
        tapReady("Saved"); assertEquals(rewritten, st.tale.preview)
        tapReady("Original"); assertEquals(original, st.tale.preview)
        tapReady("Keep it this way"); wait { st.mem(memory.id)?.letter == original }
        assertEquals(original, st.mem(memory.id)?.record?.sourceText)
    }
    /** Three dots beside the voice of a kept memory. It only shows the other way until it is kept, and it can come back. */
    @Test fun tellingAKeptMemoryAgain() {
        open(); val mine = "I wrote this one myself."
        val id = runBlocking { val media = PrivateMediaStore(app); RositData.repository(app).save(MemoryDraft(title = "The long way", story = mine, transcript = said, eventDate = System.currentTimeMillis(), media = listOf(media.stage(app.contentResolver, Uri.fromFile(photos["auto"]!!), "image/jpeg"), media.stage(app.contentResolver, Uri.fromFile(File(app.cacheDir, "voice.wav")), "audio/wav")))).memoryId }
        wait { st.mem(id) != null }; go("memory/$id"); run(3.0); shot("tell-0"); fun letter() = st.mem(id)!!.letter
        tap("Tell it another way", .25); shot("tell-1-sliding"); run(1.5); shot("tell-2-open")
        tap("Diary", .6); shot("tell-3-writing"); wait { !st.tale.busy }; run(.75); shot("tell-4-turning"); run(2.5); shot("tell-5-diary")
        assertEquals(plainLetter(mine, 0).body, st.tale.preview)
        assertEquals("Only shown so far", mine, letter())
        tap("My words", 1.0); assertEquals(said, st.tale.preview); tap("Close, and leave it as it was", 1.5); assertEquals(null, st.tale.preview); assertEquals(mine, letter()); shot("tell-6-closed")
        tap("Tell it another way", 1.0)
        tap("Facts"); wait { !st.tale.busy }; assertEquals(plainLetter(mine, 2).body, st.tale.preview)
        tap("Text"); wait { !st.tale.busy }; run(2.5); val text = st.tale.preview!!
        assertEquals(plainLetter(mine, 1).body, text)
        tap("Keep it this way"); wait { letter() == text }; run(1.0); shot("tell-7-kept")
        assertEquals("What was said never changes", said, st.mem(id)!!.record.transcript); assertEquals("The long way", st.mem(id)!!.title)
        tap("Undo"); wait { letter() == mine }; run(1.0); assertFalse(st.tale.open)
        go("memory/${ids["sea"]}"); run(2.0); tapReady("Tell it another way"); wait { st.tale.open }
    }
    @Test fun calling() {
        open()
        tap("Nightly call", 1.0); tap("Ring me now", 1.0); tap("Answer", 2.0); shot("call-00")
        say("it was fine we had chai near the station and then it rained"); run(2.0); shot("call-01")
        tap("Hang up", 1.0); style(0); wait { st.a.route == "add" }; run(1.0); assertTrue("There is a way out", rule.onAllNodes(hasContentDescription("Leave it in Drafts")).fetchSemanticsNodes().isNotEmpty()); roll(); rule.runOnUiThread { st.offered = "auto" }; run(3.0); shot("add-00")
        tap("The latest photo", 1.0); tap("Add this photo"); wait { st.a.route == "read" }; run(2.0); shot("read-call")
        tap("Leave it in Drafts"); wait { st.a.library.drafts.size == 1 }; run(2.0); shot("home-draft")
    }
    /** Held to the ear, nothing may end a call by itself: the screen stays on while Rosit listens, and goes dark against a cheek. */
    @Test fun callAtTheEar() {
        val near = android.os.PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK
        org.robolectric.Shadows.shadowOf(app.getSystemService(android.os.PowerManager::class.java)).setIsWakeLockLevelSupported(near, true)
        fun face(name: String) { val b = android.graphics.BitmapFactory.decodeFile(File(out, "$name.png").path); val c = b.getPixel(b.width / 2, (st.m["moon"] * b.width / 390).toInt()); assertTrue("The chosen photo is the caller, not ${Integer.toHexString(c)}: ${st.caller} ${st.m["face"]}", android.graphics.Color.green(c) > android.graphics.Color.red(c) + 15); assertTrue("And the moon shows through it", android.graphics.Color.red(c) > 100) }
        fun ear() = org.robolectric.shadows.ShadowPowerManager.getLatestWakeLock()?.isHeld == true
        fun awake(v: android.view.View = rule.activity.window.decorView): Boolean = v.keepScreenOn || v is android.view.ViewGroup && (0 until v.childCount).any { awake(v.getChildAt(it)) }
        assertTrue(runBlocking { CallPhoto.choose(app, Uri.fromFile(photos["candles"]!!)) }); val chosen = V2Store.now(app)
        try {
            assertFalse("A file that is no photo changes nothing", runBlocking { CallPhoto.choose(app, Uri.fromFile(File(app.cacheDir, "voice.wav"))) }); assertEquals(chosen.callPhoto, V2Store.now(app).callPhoto)
            open(prefs = chosen.copy(nightly = true)); assertEquals("Rosit", st.prefs.callerName); assertFalse(awake()); assertFalse(ear())
            tap("Nightly call", 1.0); tap("Ring me now"); wait { st.caller != null }; run(3.0); shot("ring-photo"); face("ring-photo")
            val late = st.caller; rule.runOnUiThread { st.caller = null }; run(.5); rule.runOnUiThread { st.caller = late }; run(.5); shot("ring-photo"); face("ring-photo"); assertFalse(ear())
            tap("Answer", .35); shot("answer-moving"); run(2.5); assertTrue(awake()); assertTrue(ear())
            say("it was fine we had chai near the station and then it rained"); run(2.0); shot("call-photo"); face("call-photo"); say("it was fine we had chai near the station and then it rained so we waited under the old clock and Meera counted every train that went by until the lights came on"); run(2.0); shot("call-lines")
            tap("Mute", 1.5); assertTrue(st.c.state.held); assertFalse("Nothing to hear, so the screen may rest", awake()); assertTrue(ear()); shot("call-muted")
            tap("Unmute", 1.0); assertFalse(st.c.state.held); assertTrue(awake())
            tap("Hang up", .4); shot("call-ending"); wait { !st.c.state.recording }; run(.2); assertFalse(awake()); assertFalse(ear())
        } finally { CallPhoto.use(app, 0) }
    }
    /** The caller can have any name. Without one it is Rosit. */
    @Test fun aNewRositHasThePage() {
        val news = Updates(kotlinx.coroutines.MainScope()); val notes = "## New\n\n" + (1..14).joinToString("\n") { "- Change number $it, said in one plain sentence that needs two lines." }
        open(news = news); go("settings"); run(2.0); rule.runOnUiThread { news.offer = com.peterish8.rosit.features.updates.Upgrade("9.0.0", 900, "https://example.invalid/rosit-arm64-v8a.apk", null, 26_000_000, null, notes) }; run(.3)
        tap("Updates", .25); shot("update-0"); run(1.5); assertEquals("update", st.a.route); shot("update-1")
        assertTrue(rule.onAllNodes(hasText("made for this phone", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertTrue("Every change is there", rule.onAllNodes(hasText("Change number 14,", substring = true)).fetchSemanticsNodes().isNotEmpty())
        // Without its checksum nothing is fetched, and the page says so.
        tap("Download", .5); wait { news.line != null }; run(.3); shot("update-2"); assertFalse(news.busy)
    }
    @Test fun nameOnTheCall() {
        try {
            V2Store.update(app) { it.copy(nightly = true) }; open(live = true); go("settings"); run(2.0); shot("set-0"); tap("Privacy", .16); shot("set-1"); run(1.0); shot("set-2"); assertTrue(rule.onAllNodes(hasText("Allow screenshots")).fetchSemanticsNodes().isNotEmpty())
            tap("Nightly call", 1.0); assertTrue("Only one part is open", rule.onAllNodes(hasText("Allow screenshots")).fetchSemanticsNodes().isEmpty()); shot("set-3"); tap("Name on the call", 1.0); shot("name-00"); val field = rule.onNode(hasSetTextAction())
            field.performTextReplacement("Amma and the whole family at home"); run(.5); assertEquals("Amma and the whole famil", V2Store.now(app).callName)
            field.performTextReplacement("Amma"); run(.5); shot("name-01"); go("nightly"); run(1.0); tap("Ring me now", 2.0); assertTrue(rule.onAllNodes(hasText("Amma is calling")).fetchSemanticsNodes().isNotEmpty()); shot("name-ring")
            tap("Answer", 2.5); assertTrue(rule.onAllNodes(hasText("Amma")).fetchSemanticsNodes().isNotEmpty()); shot("name-call"); tap("Hang up", 1.0)
            V2Store.update(app) { it.copy(callName = "  ") }; assertEquals("Rosit", V2Store.now(app).callerName)
        } finally { V2Store.update(app) { it.copy(callName = "", nightly = false, callAt = 0) } }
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
            shot("cam-3"); tap("Done, 3 photos", 2.0); assertEquals("how", st.a.route); tap("Talk", 2.0); assertEquals("talk", st.a.route); shot("talk-3")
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
    /** Twice as fast is the same curve, frame for frame: overshoot, delay and what waits for it included. */
    @Test fun fasterIsTheSameCurve() {
        val slow = Motion(); val fast = Motion().apply { pace = FAST }; val rang = IntArray(2) { -1 }; var frame = 0; var over = 0f
        listOf(slow, fast).forEachIndexed { i, m -> m.jump("a", 0f); m.jump("b", 0f); m.to("a", 100f, 9f, .5f); m.to("b", 1f, 8f, 1f, .3f); m.later(.32) { rang[i] = frame } }
        repeat(240) { frame = it; slow.step(1 / 60f); fast.step(1 / 120f); assertEquals("a at $it", slow["a"], fast["a"], .001f); assertEquals("b at $it", slow["b"], fast["b"], .00001f); over = maxOf(over, fast["a"]) }
        assertTrue("It still goes a little too far", over > 101f); assertEquals(100f, fast["a"], 0f); assertEquals(rang[0], rang[1]); assertTrue(rang[0] > 0)
        assertEquals("Real time is not hurried", slow.t / 2, fast.t, .0001)
    }
    /** The switch is kept, works at once, and a letter is open in half the time. */
    @Test fun fasterScreens() {
        fun opening(): Int { go("home"); run(4.0); go("memory/${ids["sea"]}"); var n = 0; while (n < 600 && (n < 5 || st.sprites.first { it.key == "m:${ids["sea"]}" }.let { kotlin.math.abs(it.w.x - 390f) > 1f || kotlin.math.abs(it.y.x) > 1f })) { run(1 / 60.0); n++ }; return n }
        try {
            open(live = true); val slow = opening(); go("settings"); run(3.0); tap("Screen and touch", 1.0); shot("fast-off"); tap("Faster screens", 1.0); shot("fast-on")
            assertTrue(V2Store.now(app).fast); assertTrue(app.getSharedPreferences("rosit_v2", 0).getBoolean("fast", false)); assertEquals(FAST, st.m.pace, 0f)
            val fast = opening(); assertTrue("$slow frames, then $fast", fast in (slow / 2 - 3)..(slow / 2 + 3)); shot("fast-letter")
            go("settings"); run(2.0); tap("Screen and touch", 1.0); tap("Faster screens", 1.0); assertFalse(V2Store.now(app).fast); assertEquals(1f, st.m.pace, 0f)
        } finally { V2Store.update(app) { it.copy(fast = false) } }
    }
    @Test fun reducedMotionHasNothingToHurry() { open(still = true, prefs = V2Prefs(fast = true)); assertEquals(1f, st.m.pace, 0f) }
    /** All day long, one half hour never looks like the next. */
    @Test fun everyHalfHourLooksItsOwn() {
        open(); go("settings"); run(2.0); go("home"); run(3.0); var before: IntArray? = null; val same = ArrayList<String>()
        for (half in 0 until 48) {
            st.clock = { half / 2f }; run(4.0); shot("day-%02d".format(half)); val b = android.graphics.BitmapFactory.decodeFile(File(out, "day-%02d.png".format(half)).path)
            val now = IntArray(3); var n = 0; for (y in 120 until b.height * 40 / 100 step 24) for (x in 8 until b.width step 24) { val c = b.getPixel(x, y); now[0] += android.graphics.Color.red(c); now[1] += android.graphics.Color.green(c); now[2] += android.graphics.Color.blue(c); n++ }
            for (i in 0..2) now[i] = now[i] * 10 / n
            before?.let { old -> if ((0..2).sumOf { kotlin.math.abs(now[it] - old[it]) } < 20) same += "$half: ${old.toList()} ${now.toList()}" }; before = now
        }
        assertTrue("$same", same.isEmpty())
    }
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
    /** Android 12 and newer refuse a call that can not fill the screen, and the app stops. This phone in the test does not, so the rule is checked here. */
    @Test fun theNightlyCallRingsAsACall() {
        val shade = app.getSystemService(android.app.NotificationManager::class.java); org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        try {
            V2Store.update(app) { it.copy(nightly = true) }; NightCall.ringNow(app)
            val note = shade.activeNotifications.single().notification; assertNotNull("It fills the screen", note.fullScreenIntent); assertTrue("It goes on ringing", note.flags and android.app.Notification.FLAG_INSISTENT != 0)
            val asked = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!.toList()
            assertTrue(android.Manifest.permission.USE_FULL_SCREEN_INTENT in asked); assertTrue(android.Manifest.permission.USE_EXACT_ALARM in asked)
            val old = NightCall.open(app, "ring").putExtra("rang", 1_000L); assertTrue(NightCall.over(old, 1_000L + 6 * 60_000)); assertFalse(NightCall.over(old, 60_000)); assertFalse(NightCall.over(NightCall.open(app, "ring")))
        } finally { shade.cancelAll(); V2Store.update(app) { it.copy(nightly = false, callAt = 0) } }
    }
    @Test fun onlyRositsOwnCallCanStartListening() {
        assertEquals(false, NightCall.placed(app, NightCall.open(app)))
        val pending = app.getSharedPreferences("night_call", 0)
        val intended = java.time.LocalDate.now().minusDays(1)
        pending.edit().putString("proof", "right").putLong("rang", System.currentTimeMillis())
            .putString("ring_day", intended.toString()).commit()
        assertEquals(false, NightCall.placed(app, NightCall.open(app)))
        assertEquals(false, NightCall.placed(app, NightCall.open(app).putExtra("proof", "wrong")))
        assertTrue(NightCall.placed(app, NightCall.open(app).putExtra("proof", "right")))
        assertEquals(intended, NightCall.journalDay(app))
        assertEquals(false, NightCall.placed(app, NightCall.open(app).putExtra("proof", "right")))
        pending.edit().putString("proof", "old").putLong("rang", System.currentTimeMillis() - 360_000L).commit()
        assertFalse(NightCall.placed(app, NightCall.open(app).putExtra("proof", "old")))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class StoryScreensTest : Screens() {
    private fun keep(vararg keys: String) = runBlocking { RositData.database(app).stories().put(com.peterish8.rosit.data.StoryRow("s", "collection", "A long weekend", "", null, null,
        org.json.JSONArray().apply { keys.forEach { put("memory:${ids.getValue(it)}") } }.toString(), 1L, 1L)) }
    private fun play(vararg keys: String) { keep(*keys); go("stories/s"); wait { st.id == "s" && st.storyDetail }; tapReady("Play story"); wait { st.storyPlayer }; run(.5) }
    private fun at(place: String) = rule.onAllNodes(hasContentDescription(place)).fetchSemanticsNodes().isNotEmpty()

    @Test fun aPlayingStoryGoesOnAndWaitsAtItsEnd() {
        open(); play("sea", "walk", "chai")
        wait { at("1 of 3") }; run(2.0); shot("story-playing")
        wait { at("2 of 3") }; tapReady("Pause"); run(9.0); assertTrue("A pause is a pause", at("2 of 3"))
        tapReady("Play"); wait { at("3 of 3") }; wait { rule.onAllNodes(hasContentDescription("Play")).fetchSemanticsNodes().isNotEmpty() }; run(9.0); assertTrue("It ends on " + (1..3).map { at("$it of 3") }, at("3 of 3")); assertEquals("It can be played again", 1, rule.onAllNodes(hasContentDescription("Play") and hasClickAction()).fetchSemanticsNodes().size)
    }
    @Test fun aPhotoThatCanNotBeOpenedDoesNotStopTheStory() {
        val bad = app.filesDir.walk().filter { it.isFile && it.readBytes().contentEquals(photos.getValue("walk").readBytes()) }.toList(); assertTrue(bad.isNotEmpty()); bad.forEach { it.writeText("not a photo") }
        open(); play("sea", "walk", "chai"); wait { at("2 of 3") }
        wait { rule.onAllNodes(hasText("This photo can’t be opened on this phone.")).fetchSemanticsNodes().isNotEmpty() }
        wait { at("3 of 3") }
    }
    @Test fun aPageWithoutAPhotoIsSwipedLikeTheOthers() {
        open(still = true); play("Rain on the roof", "sea"); wait { at("1 of 2") }; run(1.0); shot("story-words-only")
        assertTrue("Nothing is said to be missing", rule.onAllNodes(hasText("isn’t available", substring = true)).fetchSemanticsNodes().isEmpty())
        fun swipe(from: Float, to: Float, y: Float) { rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * from, height * y)); repeat(8) { moveBy(androidx.compose.ui.geometry.Offset(width * (to - from) / 8, 0f)); advanceEventTime(16) }; up() }; run(.6) }
        swipe(.8f, .2f, .25f); wait { at("2 of 2") }; assertEquals("A sideways swipe opens nothing", 0, st.storyMode)
        swipe(.2f, .8f, .6f); wait { at("1 of 2") }
    }
    @Test fun writingAStoryPutsItsShelfAway() {
        open(still = true); keep("sea", "walk"); go("stories"); wait { st.storyCards.isNotEmpty() && st.sprites.any { it.key.startsWith("story:") && it.o.x > .9f } }
        tapReady("New collection"); run(1.0); assertTrue(st.sprites.none { it.key.startsWith("story:") && it.o.x > .01f }); shot("story-new")
        tapReady("Back"); wait { st.sprites.any { it.key.startsWith("story:") && it.o.x > .9f } }
    }
    @Test fun collectionShelfDetailAndReaderStayOnTheSameStage() {
        open(still = true)
        val story = com.peterish8.rosit.data.StoryRow(
            "host-story", "collection", "A long weekend", "Two ordinary days together.", null, null,
            org.json.JSONArray().put("memory:${ids.getValue("sea")}").put("memory:${ids.getValue("walk")}").toString(),
            1L, 1L,
        )
        runBlocking { RositData.database(app).stories().put(story) }

        go("days")
        wait { st.s == "days" }
        tapReady("Collections and chapters")
        wait { st.s == "stories" && st.id == null && st.storyCards.any { it.id == story.id } }
        run(1.0); shot("stories-shelf-new")
        tapReady("A long weekend")
        wait { st.s == "stories" && st.id == story.id && st.storyDetail }
        run(1.0); shot("stories-collection-new")

        tapReady("Play story")
        wait { st.storyPlayer && st.storyFocus != null }
        run(1.0); shot("stories-player-new")
        tapReady("Open photo")
        wait { st.storyMode == 1 }
        tapReady("Close photo")
        wait { st.storyMode == 0 }
        tapReady("Read all")
        wait { st.storyMode == 2 }
        assertTrue(rule.onAllNodes(hasText("Dear Diary,", substring = true)).fetchSemanticsNodes().isNotEmpty())
        tapReady("Back to story")
        wait { st.storyMode == 0 }

        tapReady("Back")
        wait { st.s == "stories" && st.id == story.id && !st.storyPlayer }
        tapReady("Back")
        wait { st.s == "stories" && st.id == null }
        rule.runOnUiThread { st.wipe() }
        assertTrue(st.storyCards.isEmpty())
        assertTrue(st.storyCardTops.isEmpty())
        assertEquals(null, st.storyFocus)
    }
}
