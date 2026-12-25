package com.peterish8.rosit.v2

import androidx.compose.ui.test.performTouchInput
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.peterish8.rosit.data.BookEntity
import com.peterish8.rosit.data.BookStore
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.features.meaning.Entry
import com.peterish8.rosit.features.meaning.Near
import com.peterish8.rosit.features.meaning.Sense
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import org.robolectric.shadows.ShadowAudioRecord

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class BooksScreensTest : Fingers() {
    private val on = V2Prefs(nightly = true, books = true)
    private val shelf get() = st.a.shelf
    @Before fun quiet() {
        ShadowAudioRecord.setSourceProvider { object : ShadowAudioRecord.AudioRecordSource { override fun readInByteArray(data: ByteArray, at: Int, size: Int, blocking: Boolean): Int { Thread.sleep(20); return size } } }
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.CAMERA)
    }
    @After fun real() { Sense.phone = null }
    private fun put(id: String, title: String, said: String, felt: String, vararg photo: String) = runBlocking {
        val store = BookStore(app, RositData.database(app)); val now = System.currentTimeMillis() - 1000 * id.hashCode().mod(50)
        store.save(BookEntity(id, title, said, felt, now, now, true), photo.mapIndexed { i, p -> store.take(Uri.fromFile(photos[p]!!), "image/jpeg", id, BookStore.PHOTO, i) })
    }
    private fun some() {
        put("tea", "The Tea Shop at the End", "Two sisters keep their father's shop open one more winter. It says staying is also a kind of courage.", "I called home before the last chapter. I laughed at the uncle and then I cried at the uncle.", "chai", "rain", "candles")
        put("sea", "Sea Letters", "A sailor writes every week to somebody who never answers.", "Lonely, but a good lonely.", "sea"); put("tree", "Four Trees", "How a village grew its forest back.", "Hopeful all day.", "tree"); put("late", "Late Trains", "Strangers share one long night.", "I wanted to be on that train.", "train")
    }
    private fun write(n: Int, words: String) { rule.onAllNodes(hasSetTextAction())[n].performTextReplacement(words); run(.3) }
    private fun nav(): Float = st.m["bk"]

    @Test fun theBarStepsAside() {
        some(); open(prefs = on); assertFalse(has("Books")); shot("books-0-home")
        rule.onRoot(); swipe(250f, 784f, 180f, 784f, up = false); shot("books-1-drag"); lift(); var top = 0f; repeat(60) { run(1 / 60.0); top = maxOf(top, nav()) }; assertTrue("A small bounce: $top", top in 1.1f..1.35f); run(1.0); assertTrue(st.reveal); assertEquals(1f, nav(), .02f); shot("books-2-open"); assertEquals("home", st.a.route)
        swipe(170f, 784f, 250f, 784f, up = false); lift(); var low = 1f; repeat(60) { run(1 / 60.0); low = minOf(low, nav()) }; assertTrue("And one on the way back: $low", low in -.35f..-.08f); run(1.0); assertEquals(0f, nav(), .02f); assertFalse("And back again", st.reveal); assertFalse(has("Books"))
        val action = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("can open Books") { n -> n.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == "Open Books" } == true }).fetchSemanticsNodes()
        assertTrue("A screen reader can do it too", action.isNotEmpty())
        swipe(250f, 784f, 150f, 784f); run(1.0); tap("Books", 2.5); assertEquals("books", st.a.route); shot("books-3-shelf")
        go("home"); run(2.0); assertTrue("No book on Home or in search", st.a.library.memories.none { "Sea Letters" in it.title })
    }
    @Test fun offMeansNothingIsThere() { open(); swipe(250f, 784f, 150f, 784f); run(1.0); assertFalse(st.reveal); assertEquals(0f, nav(), .001f); assertFalse(has("Books")); go("settings"); run(2.5); tap("Letters and books", 1.0); shot("books-settings"); assertTrue(has("Books")) }

    @Test fun theOtherSideOfTheBar() {
        open(prefs = V2Prefs(nightly = true, beside = true)); assertFalse(has("Private"))
        swipe(150f, 784f + st.dy, 260f, 784f + st.dy); run(1.5); assertTrue(st.tucked); assertEquals(-1f, nav(), .02f); shot("beside-0-home")
        swipe(260f, 784f + st.dy, 150f, 784f + st.dy); run(1.5); assertFalse(st.tucked); assertFalse("No books here to go on to", st.reveal); assertEquals(0f, nav(), .02f)
        swipe(150f, 784f + st.dy, 260f, 784f + st.dy); run(1.5); tap("Private", 2.5); assertEquals("shared", st.a.route); shot("beside-1-door")
    }
    @Test fun theLockOpensOnlyWhenHeld() {
        open(); go("settings"); run(2.5)
        val lock = rule.onNode(androidx.compose.ui.test.hasContentDescription("Private")); repeat(5) { swipe(195f, 760f, 195f, 240f); run(1.0) }
        lock.performTouchInput { down(center) }; run(1.0); lock.performTouchInput { up() }; run(1.0); assertEquals("A short press does nothing", "settings", st.a.route)
        lock.performTouchInput { down(center) }; run(5.5); assertEquals("shared", st.a.route); run(2.0); shot("door-held")
    }
    @Test fun makingOne() {
        open(prefs = on); go("books"); run(2.5); shot("books-empty")
        assertFalse("No other bar on top of the title", has("Tap the ones you want")); tap("New book", 2.0); val id = st.id!!; shot("books-make-empty")
        tap("Keep it", .5); assertEquals("Add a photo of the book first", st.a.note?.text); assertEquals("bookedit/$id", st.a.route)
        rule.runOnUiThread { shelf.add(id, listOf("chai", "rain", "chai").map { Uri.fromFile(photos[it]!!) }) }; wait { shelf.adding == 0 && shelf.making?.photos?.size == 2 }; run(1.5)
        tap("Keep it", .5); assertTrue(st.a.note!!.text.startsWith("Say or write"))
        write(0, "The Tea Shop"); tap("Talk. What did it say?", 1.0); assertEquals("said", shelf.talking); speak("two sisters keep the shop open"); run(.5); shot("books-talking")
        tap("Done talking", .3); wait { shelf.hearing == null }; run(.5); assertEquals("two sisters keep the shop open", shelf.words("said")); assertEquals(1, shelf.making!!.files.count { it.part == "said" })
        write(2, "It made me call home"); shot("books-make-full")
        tap("Keep it"); wait { st.a.route == "books" }; run(2.5); assertEquals("The Tea Shop", shelf.books.single().title); assertTrue(shelf.unfinished.isEmpty()); shot("books-kept")
        tap("The Tea Shop", 2.5); shot("books-one"); assertEquals(2, shelf.books.single().photos.size); tap("Photo 2 of 2", 1.5); assertEquals(1, shelf.face); shot("books-one-second")
        tap("Change this book", 2.0); shot("books-change"); tap("Take out photo 1", 1.0); assertEquals(1, shelf.making!!.photos.size); tap("Undo", 1.0); assertEquals(2, shelf.making!!.photos.size)
        write(0, "The Tea Shop, again"); tap("Save"); wait { st.a.route == "book/$id" }; run(2.0); assertEquals("The Tea Shop, again", shelf.books.single().title); assertEquals(1, shelf.books.single().voices("said").size)
    }
    @Test fun oneBookHoldsManyThoughts() {
        some(); open(prefs = on); go("book/tea"); run(2.5); shot("thought-0"); tap("Add a thought", 2.0); assertEquals("bookedit/tea", st.a.route); shot("thought-1")
        tap("Save", .5); assertEquals("Say or write it first", st.a.note?.text)
        write(0, "I did not feel sad this time."); tap("Save"); wait { st.a.route == "book/tea" }; run(2.0); assertEquals(listOf("I did not feel sad this time."), shelf.book("tea")!!.notes.map { it.text })
        // A second one, spoken, and left before it was kept: nothing is lost.
        tap("Add a thought", 2.0); tap("Talk. What do you feel?", 1.0); speak("the uncle was right"); run(.3); rule.runOnUiThread { shelf.hush(); assertEquals("Left while the words are still on their way", shelf.note, shelf.hearing); st.a.back() }; run(1.0); wait { shelf.hearing == null && shelf.book("tea")!!.notes.size == 2 }; run(1.5); swipe(195f, 600f, 195f, 150f); run(1.0); shot("thought-3")
        val two = shelf.book("tea")!!; assertEquals("the uncle was right", two.notes[1].text); assertEquals(1, two.voices(two.notes[1].part).size); assertTrue("The first words stay", two.row.felt.startsWith("I called home"))
        // Opened and left empty, it leaves nothing.
        tap("Add a thought", 1.5)
        // Held in the moment the words are still on their way.
        @Suppress("UNCHECKED_CAST") val hearing = Shelf::class.java.getDeclaredField("hearing\$delegate").apply { isAccessible = true }.get(shelf) as androidx.compose.runtime.MutableState<String?>
        rule.runOnUiThread { hearing.value = shelf.note }; run(.9); shot("thought-2"); assertTrue(has("Writing…")); rule.runOnUiThread { hearing.value = null }; run(.3)
        rule.runOnUiThread { st.a.back() }; run(1.5); assertEquals(2, shelf.book("tea")!!.notes.size)
        rule.runOnUiThread { shelf.ask("uncle was right") }; wait { shelf.shown.firstOrNull()?.id == "tea" && !shelf.looking }; rule.runOnUiThread { shelf.ask("") }
        // One can be taken out, and comes back with its voice.
        tap("Change this book", 2.0); shot("thought-4"); rule.runOnUiThread { shelf.remove("tea", two.notes[1].part) }; run(.5); assertEquals(1, shelf.making!!.notes.size); tap("Undo", .5); assertEquals(2, shelf.making!!.notes.size)
        tap("Save"); wait { st.a.route == "book/tea" }; run(1.0); assertEquals(two.notes.map { it.text }, shelf.book("tea")!!.notes.map { it.text }); assertEquals(1, shelf.book("tea")!!.voices(two.notes[1].part).size)
    }
    @Test fun aPhotoStillComingInIsNotLost() {
        open(prefs = on); go("books"); run(1.0); tap("New book", 1.5); val id = st.id!!; write(1, "A thought")
        rule.runOnUiThread { shelf.add(id, listOf(Uri.fromFile(photos["chai"]!!))); st.a.back() }; run(1.0); wait { shelf.adding == 0 && shelf.book(id)?.photos?.size == 1 }; assertEquals("A thought", shelf.book(id)!!.row.said)
    }
    @Test fun leavingLosesNothing() {
        open(prefs = on); go("books"); run(1.0); tap("New book", 1.5); val id = st.id!!; write(1, "Half a thought"); rule.runOnUiThread { st.a.back() }; run(1.0); wait { shelf.unfinished.size == 1 }; run(1.0); shot("books-unfinished")
        assertEquals("Half a thought", shelf.unfinished.single().row.said); go("bookedit/$id"); run(1.5); assertEquals("Half a thought", shelf.words("said"))
        // Leaving in the middle of talking keeps the voice and its words.
        tap("Talk. What did you feel?", 1.0); speak("very calm"); rule.runOnUiThread { st.a.back() }; run(1.0); wait { shelf.hearing == null && shelf.unfinished.single().voices("felt").size == 1 }; assertEquals("very calm", shelf.unfinished.single().row.felt)
        // Empty ones leave nothing behind.
        tap("New book", 1.5); rule.runOnUiThread { st.a.back() }; run(1.0); assertEquals(1, shelf.unfinished.size)
    }
    private fun surely(count: Int) { wait { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Yes, delete")).fetchSemanticsNodes().any { SemanticsProperties.Disabled !in it.config } }; tap("Yes, delete"); wait { shelf.books.size + shelf.unfinished.size == count }; run(1.5) }
    @Test fun deletingWaitsAndCanBeUndone() {
        some(); open(prefs = on); go("book/tea"); run(2.0); tap("Delete this book", 1.0); shot("books-delete"); assertTrue(has("Delete this book?")); assertEquals(4, shelf.books.size); tap("Keep it", 1.0); assertFalse(st.sure); assertEquals("book/tea", st.a.route)
        tap("Delete this book", .5); surely(3); assertEquals("books", st.a.route); assertEquals("tea", shelf.binned.single().id); tap("Undo"); wait { shelf.books.size == 4 }; assertTrue(shelf.binned.isEmpty())
        // Also from the page that changes it, and it does not come back by itself.
        go("bookedit/sea"); run(2.0); rule.runOnUiThread { st.sure = true }; run(.5); surely(3); assertEquals("books", st.a.route); run(1.0); assertEquals("sea", shelf.binned.single().id); shot("books-bin")
        tap("Delete Sea Letters for good. It asks once more", .5); assertEquals(1, shelf.binned.size); shot("books-bin-asks"); tap("Delete Sea Letters for good"); wait { shelf.binned.isEmpty() }; assertEquals(3, shelf.books.size)
        // One that was never finished can go too.
        tap("New book", 1.5); val id = st.id!!; write(1, "Half a thought"); run(1.0); tap("Delete this book", .5); surely(3); wait { shelf.binned.isNotEmpty() }; assertEquals(id, shelf.binned.single().id); assertTrue(shelf.unfinished.isEmpty())
    }
    @Test fun everyPartCanBeChangedAndDeleted() {
        some(); open(prefs = on); go("book/sea"); run(2.0)
        tap("Add a thought", 1.5); tap("Talk. What do you feel?", 1.0); speak("it was the harbour"); run(.3); tap("Done talking", .3); wait { shelf.hearing == null }; run(.3); tap("Save"); wait { st.a.route == "book/sea" }; run(2.0)
        val part = shelf.book("sea")!!.notes.single().part; val day = shelf.book("sea")!!.notes.single().createdAt; fun dots(n: Int) { swipe(195f, if (n == 2) 640f else 240f, 195f, if (n == 2) 240f else 640f); run(1.0); rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Change or delete.", substring = true))[n].performClick(); run(1.0) }
        shot("part-0"); dots(1); shot("part-1"); tap("Change", 2.0); shot("part-2"); assertEquals("felt", shelf.note); assertEquals("Only that part", 1, rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
        write(0, "Not lonely any more."); tap("Save"); wait { st.a.route == "book/sea" }; run(2.0); assertEquals("Not lonely any more.", shelf.book("sea")!!.row.felt); assertEquals("A sailor writes every week to somebody who never answers.", shelf.book("sea")!!.row.said)
        dots(2); tap("Change", 2.0); write(0, "It was the harbour, mostly."); tap("Save"); wait { st.a.route == "book/sea" }; run(2.0); shelf.book("sea")!!.notes.single().let { assertEquals("It was the harbour, mostly.", it.text); assertEquals("It keeps its day", day, it.createdAt) }
        // Only the recording, and back.
        dots(2); swipe(195f, 600f, 195f, 200f); run(1.0); shot("part-3"); tap("Delete this recording"); wait { shelf.book("sea")!!.voices(part).isEmpty() }; assertEquals(1, shelf.book("sea")!!.notes.size); run(.5); tap("Undo"); wait { shelf.book("sea")!!.voices(part).size == 1 }; run(1.0)
        // The whole thought, and back with its voice.
        tap("Delete"); wait { shelf.book("sea")!!.notes.isEmpty() }; assertTrue(shelf.book("sea")!!.voices(part).isEmpty()); run(.5); shot("part-4"); tap("Undo"); wait { shelf.book("sea")!!.notes.size == 1 }; assertEquals("It was the harbour, mostly.", shelf.book("sea")!!.notes.single().text); assertTrue(shelf.book("sea")!!.voices(part).single().exists()); run(1.0)
        // The two first answers go the same way.
        dots(0); tap("Delete"); wait { shelf.book("sea")!!.row.said.isEmpty() }; run(.5); tap("Undo"); wait { shelf.book("sea")!!.row.said.startsWith("A sailor") }
        tap("Change this book", 2.0); swipe(195f, 700f, 195f, 200f); run(1.0); shot("part-5"); assertTrue(has("Delete this recording"))
    }
    @Test fun aLongShelfKeepsItsCovers() {
        repeat(30) { put("n$it", "Book number $it", "It said $it", "It felt $it", listOf("sea", "chai", "rain", "tree")[it % 4]) }; open(prefs = on); go("books"); run(2.5); shot("books-many-0")
        swipe(195f, 700f, 195f, 640f); shot("books-many-1"); repeat(3) { swipe(195f, 740f, 195f, 240f) }; run(1.5); shot("books-many-2")
        val shown = st.sprites.count { it.key.startsWith("k:") && it.o.x > .9f && it.y.x - st.offset("books") in 206f..700f }; assertTrue("Only $shown covers in sight", shown >= 6)
    }
    @Test fun wordsFirstThenMeaning() {
        some(); val gate = CompletableDeferred<Unit>(); val learned = HashMap<String, List<Entry>>(); var times = 0
        val fake = object : Sense {
            override val ready = true
            override var changes by mutableStateOf(0)
            override suspend fun learn(kind: String, all: List<Entry>) { learned[kind] = all; times++ }
            override suspend fun near(kind: String, query: String): Sense.Answer { gate.await(); return if ("motor" in query) Sense.Answer(learned[kind]!!.map { Near(it.id, 0f, 0f) }, .2f) else Sense.Answer(learned[kind]!!.map { Near(it.id, if (it.id == "sea" || " rain" in it.whole.lowercase()) .9f else .3f, .5f) }.sortedByDescending { it.score }, .2f) }
        }
        Sense.phone = fake; open(prefs = on); go("books"); run(2.0); wait { learned.size == 2 }; val had = times; rule.runOnUiThread { fake.changes++ }; wait { times > had + 1 }; assertEquals(4, learned["book"]!!.size); assertTrue("Never mixed", learned["memory"]!!.none { it.id == "sea" })
        write(0, "trees that made me hopeful"); wait { shelf.looking }; run(.5); assertEquals("What has the words is there at once", listOf("tree"), shelf.shown.map { it.id }); shot("books-looking")
        gate.complete(Unit); wait { !shelf.looking }; run(1.0); assertEquals("sea", shelf.shown.first().id); shot("books-found")
        write(0, "four trees"); wait { shelf.shown.firstOrNull()?.id == "tree" && !shelf.looking }
        write(0, "motorcycle"); wait { shelf.nothing }; run(.5); shot("books-nothing"); tap("Clear"); wait { shelf.shown.size == 4 }
        go("search"); run(1.5); write(0, "zzz wet afternoon"); wait { st.found.isNotEmpty() }; run(1.0); shot("books-memories-near"); assertTrue(st.found.all { m -> st.a.library.memories.any { it.id == m.id } })
    }
    @Test fun choosingAModel() { some(); open(prefs = on); go("meaning"); run(2.5); shot("meaning-0"); tap("Light, suggested") ; run(.6); shot("meaning-1"); assertNull(st.a.note) }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.5f) fun smallAndLarge() {
        some(); open(prefs = on); swipe(250f, 784f + st.dy, 150f, 784f + st.dy); run(1.0); assertTrue(st.reveal); for (r in listOf("books", "book/tea", "bookedit/tea", "meaning")) { go("home"); run(1.0); go(r); run(2.5); shot("books-small-" + r.substringBefore('/')) }
    }
    private fun speak(words: String) = rule.runOnUiThread {
        val voice = Shelf::class.java.getDeclaredField("capture").apply { isAccessible = true }.get(shelf)!!
        VoiceCapture::class.java.getDeclaredField("settled").apply { isAccessible = true }.set(voice, words)
        @Suppress("UNCHECKED_CAST") (VoiceCapture::class.java.getDeclaredField("onWords").apply { isAccessible = true }.get(voice) as (String, String) -> Unit)(words, "")
    }
}
