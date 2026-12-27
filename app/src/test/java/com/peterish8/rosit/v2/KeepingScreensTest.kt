package com.peterish8.rosit.v2

import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.PrivateMediaStore
import com.peterish8.rosit.data.RositData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Fingers, in the units of the design. */
abstract class Fingers : Screens() {
    protected val repo get() = RositData.repository(app)
    protected fun swipe(x0: Float, y0: Float, x1: Float, y1: Float, up: Boolean = true) {
        rule.onRoot().performTouchInput { val u = width / 390f; down(Offset(x0 * u, y0 * u)); repeat(12) { moveTo(Offset((x0 + (x1 - x0) * (it + 1) / 12) * u, (y0 + (y1 - y0) * (it + 1) / 12) * u)) }; if (up) up() }; run(.1)
    }
    protected fun lift() { rule.onRoot().performTouchInput { up() }; run(.1) }
    protected fun hold(x: Float, y: Float) { rule.onRoot().performTouchInput { down(Offset(x * width / 390f, y * width / 390f)) }; run(.8); rule.onRoot().performTouchInput { up() }; run(.1) }
    protected fun longPress(label: String) { rule.onAllNodes(hasContentDescription(label))[0].performSemanticsAction(SemanticsActions.OnLongClick); run(.3) }
    protected fun has(label: String) = rule.onAllNodes(hasContentDescription(label) or hasText(label)).fetchSemanticsNodes().isNotEmpty()
    protected fun type(words: String) { rule.onNode(hasSetTextAction()).performTextReplacement(words); run(.3) }
    protected fun add(title: String, day: LocalDate, photo: String? = null, bucket: String? = null, hour: Int = 9) = runBlocking {
        repo.save(MemoryDraft(title = title, story = "Dear Diary, $title.", eventDate = day.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), bucketIds = setOfNotNull(bucket),
            media = listOfNotNull(photo?.let { PrivateMediaStore(app).stage(app.contentResolver, Uri.fromFile(photos[it]!!), "image/jpeg") }))).memoryId
    }
    protected fun where(id: String) = st.mem(id)!!.buckets.map { it.name }.toSet()
    protected fun bucket(name: String) = st.a.library.buckets.first { it.name == name }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class DayScreensTest : Fingers() {
    @org.junit.Before fun allowed() = org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.CAMERA)
    private fun emptyDay() = (1..28).map { st.month.atDay(it) }.first { st.onDay(it).isEmpty() }
    private fun dayOf(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

    @Test fun anEmptyDayStartsAMemoryThatStaysOnThatDay() {
        // The photo says another day than the one that was chosen.
        ExifInterface(photos["sea"]!!.path).apply { setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2019:03:04 10:00:00"); saveAttributes() }
        open(); go("days"); run(3.0); val day = emptyDay(); val (x, y) = st.cell(day)
        rule.onRoot().performTouchInput { down(Offset(x * width / 390, y * width / 390)); up() }; run(2.0)
        assertEquals(day, st.day); shot("day-empty")
        tap("Add a memory to ${day.format(day("d MMMM"))}", 1.0); assertEquals("pick", st.a.route); assertEquals(day, dayOf(st.c.state.draft.eventDate))
        rule.runOnUiThread { st.roll = listOf("sea", "chai").map { Shot(it, Uri.fromFile(photos[it]!!)) } }; run(2.0); shot("day-pick")
        tap("Photo 1", .5); tap("Done", 1.0); tap("Talk", .5); wait { st.c.state.photos.size == 1 }
        assertEquals("The chosen day wins over the photo", day, dayOf(st.c.state.draft.eventDate))
        val draft = st.c.state.draft.id
        rule.runOnUiThread { st.c.edit(title = "On a chosen day", letter = "Dear Diary, this one belongs here."); st.a.swap("read") }; run(2.0)
        // Left, and opened again later: it is still the chosen day.
        tap("Leave it in Drafts"); wait { st.a.library.drafts.any { it.draft.id == draft && it.draft.title == "On a chosen day" } }
        go("drafts"); run(2.0); tap("On a chosen day"); wait { st.a.route == "read" }; run(1.0); assertTrue(st.c.state.dated); assertEquals(day, dayOf(st.c.state.draft.eventDate))
        tap("Keep it"); wait { st.a.route == "days" }; run(3.0)
        assertEquals(day, st.day); assertEquals("On a chosen day", st.today!!.title); assertEquals(false, V2Store.chosenDay(app, draft)); shot("day-kept")
    }
    @Test fun withoutAChosenDayThePhotoStillDecides() {
        ExifInterface(photos["sea"]!!.path).apply { setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2019:03:04 10:00:00"); saveAttributes() }
        open(); tap("New memory", 1.0); rule.runOnUiThread { st.roll = listOf(Shot("sea", Uri.fromFile(photos["sea"]!!))) }; run(1.0); tap("Photo 1", .5); tap("Done", 1.0); tap("Talk", .5); wait { st.c.state.photos.size == 1 }
        assertEquals(LocalDate.of(2019, 3, 4), dayOf(st.c.state.draft.eventDate))
    }
    /** Held, a date takes the whole month in and opens into one box. Back lets every day out again. */
    @Test fun holdingADateTurnsTheMonthIntoOneBox() {
        open(); go("days"); run(3.0); val full = st.inMonth().first().day; val empty = emptyDay()
        val (x, y) = st.cell(full); hold(x, y); assertEquals(full, st.adding)
        for (i in 1..6) { shot("box-0$i"); run(.12) }; run(2.0); shot("box-full")
        assertEquals("The days behind it can not be reached", false, has("${empty.format(day("d MMMM"))}, nothing kept")); val month = st.month
        swipe(300f, 205f, 80f, 205f); assertEquals("A finger on it does not turn the month", month, st.month); assertEquals(full, st.adding)
        tap("Back to the calendar", .15); for (i in 1..3) { shot("box-back$i"); run(.15) }; run(2.0); assertNull(st.adding); assertEquals("days", st.a.route); shot("box-closed"); assertTrue(has("${empty.format(day("d MMMM"))}, nothing kept"))
        longPress("${empty.format(day("d MMMM"))}, nothing kept"); run(2.0); shot("box-empty"); rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; run(1.0); assertNull("Android's own back closes it too", st.adding); assertEquals("days", st.a.route)
        fun again(what: String, route: String) { go("home"); run(1.0); go("days"); run(1.5); rule.runOnUiThread { st.day = empty; st.picked = true; st.adding = empty }; run(1.5); tap("$what ${empty.format(day("d MMMM"))}", .1); shot("box-leaving"); run(1.0); assertEquals(what, route, st.a.route); assertEquals(empty, dayOf(st.c.state.draft.eventDate)); assertNull(st.adding) }
        again("Add photos to", "pick")
    }
    @Test fun swipingTheCardGoesThroughTheDay() {
        val day = LocalDate.now().minusDays(2); add("Before breakfast", day, "rain", hour = 7); add("Just a note", day, hour = 12)
        open(); rule.runOnUiThread { st.month = java.time.YearMonth.from(day); st.day = day }; go("days"); run(3.0); assertEquals(3, st.onDay(day).size); shot("card-0")
        val first = st.today!!.id
        swipe(300f, 600f, 150f, 604f, up = false); shot("card-drag"); lift(); assertEquals(1, st.nth); run(.15); shot("card-mid"); run(2.0); shot("card-1")
        swipe(300f, 600f, 150f, 604f); run(2.0); assertEquals(2, st.nth); swipe(300f, 600f, 150f, 604f); run(2.0); assertEquals("It goes round", first, st.today!!.id)
        swipe(150f, 600f, 300f, 604f); run(2.0); assertEquals("And back", 2, st.nth)
        swipe(200f, 600f, 165f, 600f); run(2.0); assertEquals("A small slip changes nothing", 2, st.nth); assertEquals(0f, st.m["dx"], .01f)
        assertEquals("days", st.a.route); val month = st.month; swipe(300f, 300f, 100f, 300f); run(1.0); assertTrue("The dates still turn the month", st.month != month || month == java.time.YearMonth.now())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class BucketScreensTest : Fingers() {
    @Test fun makingAndRenaming() {
        open(); go("buckets"); run(3.0); shot("buckets-new"); tap("New bucket", 2.5); shot("bucket-make")
        tap("Make this bucket", .5); assertEquals("bucketnew", st.a.route); assertEquals(4, st.a.library.buckets.size)
        type("  chai "); shot("bucket-same"); tap("Make this bucket", .5); assertEquals("bucketnew", st.a.route)
        type("Rainy days"); tap("Make this bucket"); wait { st.a.library.buckets.size == 5 && st.a.route == "buckets" }; run(2.0); shot("buckets-five")
        val sea = bucket("Sea days"); val inside = st.of(sea.id).map { it.id }.toSet(); assertEquals(2, inside.size)
        go("bucket/${sea.id}"); run(2.0); shot("bucket-inside"); tap("Change this bucket", 2.5); shot("bucket-edit")
        type("CHAI"); tap("Save", .5); assertEquals("bucketedit/${sea.id}", st.a.route); type(""); tap("Save", .5); assertEquals("bucketedit/${sea.id}", st.a.route)
        type("By the sea"); tap("Save"); wait { st.a.route == "bucket/${sea.id}" && st.a.library.buckets.any { it.name == "By the sea" } }
        assertEquals(sea.id, bucket("By the sea").id); assertEquals(inside, st.of(sea.id).map { it.id }.toSet())
        // Only the capitals change: the same bucket may keep its own name.
        go("bucketedit/${sea.id}"); run(1.0); type("BY THE SEA"); tap("Save"); wait { st.a.library.buckets.any { it.name == "BY THE SEA" } }
    }
    @Test fun movingAndCopyingOneMemory() {
        open(); val id = ids["chai"]!!; go("memory/$id"); run(3.0); tap("More", 1.5); shot("letter-menu"); tap("Move or copy", 2.5); shot("file-move")
        tap("Also keep in", 1.0); tap("Sea days"); wait { where(id) == setOf("Chai", "Sea days") }; run(1.0); shot("file-also")
        assertEquals("One memory, not two", 1, st.a.library.memories.count { it.title == "One more chai" })
        tap("Close this message", 1.0); assertNull(st.a.note); assertEquals("Closing keeps what was done", setOf("Chai", "Sea days"), where(id)); assertEquals("file/$id", st.a.route)
        tap("Sea days"); wait { where(id) == setOf("Chai") }
        // Two taps before the screen has caught up with the first.
        val stale = st.mem(id)!!; rule.runOnUiThread { st.a.alsoIn(listOf(stale), bucket("Sea days"), null); st.a.alsoIn(listOf(stale), bucket("On the way"), null) }; wait { where(id) == setOf("Chai", "Sea days", "On the way") }
        rule.runOnUiThread { st.a.alsoIn(listOf(stale), bucket("Sea days"), null, false); st.a.alsoIn(listOf(stale), bucket("On the way"), null, false) }; wait { where(id) == setOf("Chai") }; run(1.0)
        tap("Big days"); wait { where(id) == setOf("Chai", "Big days") }; tap("Done", 1.0); assertEquals("memory/$id", st.a.route)
        go("file/$id"); run(2.0); tap("On the way"); wait { where(id) == setOf("On the way") }; run(1.0); tap("Undo"); wait { where(id) == setOf("Chai", "Big days") }
        go("file/$id"); run(2.0); tap("No bucket"); wait { where(id).isEmpty() }; run(.5); tap("Undo"); wait { where(id) == setOf("Chai", "Big days") }
    }
    /** The glass becomes a calendar, then a slider for the year, the month and the day. Only the day changes, and it can be undone. */
    @Test fun changingTheDay() {
        open(); val id = ids["chai"]!!; go("memory/$id"); run(3.0)
        fun mem() = st.mem(id)!!
        val was = mem().at; val words = mem().letter
        tap("More", 1.5); tap("Share", 1.0); shot("menu-share"); tap("Back to the menu", 1.0); tap("Edit", 1.0); shot("menu-edit"); tap("Change the day", .12); shot("day-turning"); run(1.4); shot("day-calendar")
        tap("The month before", 1.0); rule.onNode(hasContentDescription("Choose the year", substring = true)).performSemanticsAction(SemanticsActions.OnClick); run(1.4); shot("day-year")
        rule.onNode(hasContentDescription("Year")).performSemanticsAction(SemanticsActions.SetProgress) { it(2019f - 1950f) }; run(1.0); tap("Next", 1.0); shot("day-month")
        rule.onNode(hasContentDescription("Month")).performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }; run(1.0); tap("Next", 1.0)
        rule.onNode(hasContentDescription("Day")).performSemanticsAction(SemanticsActions.SetProgress) { it(27f) }; run(1.0); shot("day-day"); tap("Save")
        wait { mem().day == java.time.LocalDate.of(2019, 2, 28) }; run(1.5); shot("day-done"); assertEquals(was.toLocalTime(), mem().at.toLocalTime()); assertEquals(words, mem().letter); assertFalse(st.menu)
        tap("Undo"); wait { mem().at == was }
    }
    /** Something remembered later has its own small button, and more photos can join a kept memory. */
    @Test fun addingLater() {
        open(); val id = ids["chai"]!!; go("edit/$id"); run(2.0)
        fun mem() = st.mem(id)!!
        val words = mem().letter; val had = mem().photos.size
        tap("Add P.S.", 1.0); rule.onNode(hasContentDescription("P.S. What came to you later")).performTextInput("The cup is still on my desk. Nobody has asked for it back, and I am not going to say anything."); run(.5); shot("ps-write")
        rule.runOnUiThread { st.a.edit(mem(), mem().title, words, "The cup is still on my desk. Nobody has asked for it back, and I am not going to say anything.") { } }; wait { mem().ps.isNotEmpty() }
        assertEquals(words, mem().letter); go("memory/$id"); run(3.0); shot("ps-button"); tap("P.S. Read what was added later", 1.5); shot("ps-open"); tap("Close", 1.0); assertFalse(st.menu)
        val other = st.a.library.memories.first { it.id != id && it.photos.isNotEmpty() && it.photos[0] !in mem().photos }.photos[0]; val copy = java.io.File(app.cacheDir, "one-more.jpg"); other.copyTo(copy, true)
        rule.runOnUiThread { st.a.addPhotos(id, listOf(android.net.Uri.fromFile(copy), android.net.Uri.fromFile(copy))) }; wait { mem().photos.size == had + 1 }; run(1.0); shot("photo-added")
        tap("Undo"); wait { mem().photos.size == had }; assertTrue(other.isFile)
        java.io.File(app.cacheDir, "bad.jpg").also { it.writeText("no picture") }.let { bad -> rule.runOnUiThread { st.a.addPhotos(id, listOf(android.net.Uri.fromFile(copy), android.net.Uri.fromFile(bad))) } }
        wait { st.a.note?.text?.startsWith("The photos were not added") == true }; assertEquals(had, mem().photos.size)
    }
    /** Delete is in the menu, waits two seconds, asks, and leaves ten days to change one's mind. */
    @Test fun deletingAsksAndWaits() {
        open(); val id = ids["chai"]!!; go("memory/$id"); run(3.0); tap("More", 1.5); tap("Delete", .6); shot("sure-wait")
        rule.onNode(hasContentDescription("Yes, delete. Wait two seconds")).assertIsNotEnabled(); assertEquals(0, st.a.library.trash.size)
        run(2.2); shot("sure-ready"); tap("Keep it", .5); assertEquals("memory/$id", st.a.route); assertEquals(0, st.a.library.trash.size)
        tap("More", 1.5); tap("Delete", 2.6); tap("Yes, delete"); wait { st.a.library.trash.size == 1 }; assertEquals("home", st.a.route)
        go("bin"); wait { st.s == "bin" }; run(2.5); shot("bin-days"); assertTrue("on ${st.a.route}, shows ${st.s}, ${st.a.library.trash.size} binned", rule.onAllNodes(hasText("Put back. 10 days left", substring = true)).fetchSemanticsNodes().isNotEmpty())
        // Eleven days on, it is gone, and everything else is still here.
        val kept = st.a.library.memories.size; val long = System.currentTimeMillis() - 11L * 86_400_000
        app.getSharedPreferences("rosit_v2", 0).edit().putLong("bin_since", long).commit()
        com.peterish8.rosit.data.RositData.database(app).openHelper.writableDatabase.execSQL("UPDATE memories SET trashedAt=$long WHERE id='$id'")
        rule.runOnUiThread { st.a.reload() }; wait { st.a.library.trash.isEmpty() }; assertEquals(kept, st.a.library.memories.size)
    }
    @Test fun choosingSeveral() {
        val big = runBlocking { repo.buckets().first { it.name == "Big days" }.id }
        open(); go("bucket/$big"); run(3.0); val all = st.of(big); assertEquals(3, all.size)
        val p = st.tile(0); hold(p[0] + 60, p[1] + 60); assertTrue(st.selecting); assertEquals(setOf(all[0].id), st.select); run(1.0); shot("several-one")
        rule.runOnUiThread { st.select = st.select + all[1].id }; run(1.0); shot("several-two")
        tap("Move or copy", 2.5); shot("several-file"); tap("Also keep in", .5); tap("Chai"); wait { where(all[0].id) == setOf("Big days", "Chai") && where(all[1].id) == setOf("Big days", "Chai") }
        tap("Done", 1.0); assertEquals("bucket/$big", st.a.route); assertTrue("Still chosen", st.selecting)
        // A move takes them out of this bucket only.
        tap("Move or copy", 2.0); tap("Sea days"); wait { where(all[0].id) == setOf("Sea days", "Chai") }; run(1.0); assertEquals(setOf("Sea days", "Chai"), where(all[1].id)); assertEquals(setOf("Big days"), where(all[2].id))
        tap("Undo"); wait { where(all[0].id) == setOf("Big days", "Chai") }; run(1.0); assertEquals("bucket/$big", st.a.route); assertEquals(false, st.selecting)
        tap("Choose several", .5); tap("All", .5); assertEquals(3, st.select.size); tap("To the bin"); wait { st.a.library.trash.size == 3 }; run(1.0); shot("several-none")
        tap("Undo"); wait { st.of(big).size == 3 }; assertEquals(setOf("Big days", "Chai"), where(all[0].id))
    }
    @Test fun coverTopJoinAndDelete() {
        open(); val big = bucket("Big days"); val sea = bucket("Sea days"); val inBig = st.of(big.id).map { it.id }; val inSea = st.of(sea.id).map { it.id }
        go("bucketedit/${big.id}"); run(2.0); tap("Keep it at the top"); wait { bucket("Big days").pinned }; assertEquals("Big days", st.a.library.buckets.first().name)
        go("home"); run(1.0); go("bucket/${big.id}"); run(2.0); tap("Change this bucket", 1.5); tap("Choose its cover", 1.5); assertTrue(st.selecting)
        val cover = st.of(big.id).last { it.photos.isNotEmpty() }; rule.runOnUiThread { st.select = setOf(cover.id) }; run(.5); tap("Cover"); wait { bucket("Big days").coverAssetId != null }; run(.5)
        assertEquals(cover.id, st.faces(bucket("Big days")).first().id)
        go("bucketedit/${big.id}"); run(2.0); tap("Join it with another bucket", 2.0); shot("bucket-join"); tap("Sea days"); wait { st.a.library.buckets.none { it.id == big.id } }; run(1.0)
        assertEquals("bucket/${sea.id}", st.a.route); assertEquals((inBig + inSea).toSet(), st.of(sea.id).map { it.id }.toSet())
        tap("Undo"); wait { st.a.library.buckets.any { it.id == big.id } }; assertEquals(inBig.toSet(), st.of(big.id).map { it.id }.toSet()); assertEquals(inSea.toSet(), st.of(sea.id).map { it.id }.toSet()); assertTrue(bucket("Big days").pinned)
        val n = st.a.library.memories.size; go("bucketedit/${big.id}"); run(2.0); tap("Delete this bucket"); wait { st.a.library.buckets.none { it.id == big.id } }; run(1.0); assertEquals("No memory goes with it", n, st.a.library.memories.size); shot("bucket-deleted")
        tap("Undo"); wait { st.a.library.buckets.any { it.id == big.id } }; assertEquals(inBig.toSet(), st.of(big.id).map { it.id }.toSet())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class HomeWallTest : Fingers() {
    @Test fun homeShowsTwentyRecentMemoriesInAQuietScrollableList() {
        val start = LocalDate.now().minusDays(30)
        repeat(26) { add("Recent $it", start.minusDays(it.toLong())) }
        open(); wait { st.lately().size == 20 }; run(2.0)
        assertEquals(20, st.lately().size)
        assertTrue("The recent list extends below its viewport", st.scroll("home").maxValue > 0)
        val first = st.lately().first()
        assertTrue(has("${first.title}, ${whenText(first.at)}"))
        swipe(195f, 700f, 195f, 515f); run(1.5)
        val scrolled = st.scroll("home").value
        assertTrue(scrolled > 0)
        shot("home-twenty-scrolled")
        val draft = MemoryDraft(title = "Untitled", story = "A draft")
        runBlocking { repo.saveDraft(draft) }
        wait { st.a.library.drafts.size == 1 }
        swipe(195f, 515f, 195f, 700f); run(1.5)
        assertTrue(st.scroll("home").value < scrolled)
        assertEquals("home", st.s)
        tapReady("Drafts, 1")
        assertEquals("drafts", st.a.route)
    }
    @Test fun pullingHomeDown() {
        open(); shot("wall-home"); swipe(195f, 250f, 195f, 290f); run(1.5); assertEquals("A little goes back", "home", st.a.route); assertEquals(0f, st.m["hd"], .01f)
        swipe(195f, 250f, 195f, 480f, up = false); shot("wall-pull"); lift(); assertEquals("all", st.a.route); run(.12); shot("wall-go1"); run(.2); shot("wall-go2"); run(3.0); shot("wall-00")
        assertTrue("Nothing is tilted", st.sprites.filter { it.list == "all" }.all { it.a.x == 0f }); assertEquals(st.a.library.memories.size, st.sprites.count { it.list == "all" })
        swipe(195f, 700f, 195f, 300f); run(1.5); assertTrue(st.offset("all") > 0); shot("wall-low")
        val m = st.a.library.memories.first { it.photos.isNotEmpty() && it.id == ids["candles"] }
        tap("${m.title}, ${whenText(m.at)}", 3.0); assertEquals("memory/${m.id}", st.a.route); shot("wall-letter")
        rule.runOnUiThread { st.a.back() }; run(3.0); assertEquals("all", st.a.route)
        rule.runOnUiThread { st.scroll("all").dispatchRawDelta(-9999f) }; run(.5); swipe(195f, 250f, 195f, 480f); run(3.0); assertEquals("home", st.a.route); shot("wall-back")
    }
    @Test fun pinning() {
        open(); val rows = st.lately().map { it.id }; hold(200f, 530f); assertEquals(listOf(rows[0]), st.pins); run(2.0); shot("pin-one"); assertTrue(rows[0] !in st.lately().map { it.id })
        go("all"); run(2.0); for (m in st.a.library.memories.filter { it.id !in st.pins }.take(4)) longPress("${m.title}, ${whenText(m.at)}"); assertEquals(MOST_PINS, st.pins.size)
        val more = st.a.library.memories.first { it.id !in st.pins }; longPress("${more.title}, ${whenText(more.at)}"); assertEquals("No more than fit", MOST_PINS, st.pins.size); shot("pin-wall")
        go("home"); run(3.0); shot("pin-five"); assertEquals(st.pins.joinToString(","), app.getSharedPreferences("rosit_v2", 0).getString("pins", ""))
        val last = st.pinned().last(); longPress("Pinned: ${last.title}"); assertEquals(4, st.pins.size); run(1.0); tap("Undo"); assertEquals(5, st.pins.size); assertEquals(5, V2Store.now(app).pins.size)
        // One that goes to the bin leaves its place, and the words come back up when none is left.
        rule.runOnUiThread { st.a.trash(last) }; wait { st.a.library.memories.none { it.id == last.id } }; run(1.0); assertEquals(4, st.pinned().size)
    }
    /** A big library: only what is near the screen is held, and it still opens. */
    @Test fun many() {
        val day = LocalDate.now().minusDays(40); repeat(150) { add("Memory number $it", day.minusDays(it.toLong()), if (it % 3 == 0) null else listOf("sea", "chai", "rain")[it % 3]) }
        open(); go("all"); wait { st.s == "all" }; run(3.0); assertTrue("held ${st.sprites.size}", st.sprites.size < 60); rule.runOnUiThread { st.scroll("all").dispatchRawDelta(9999f) }; run(2.0); assertTrue(st.sprites.size < 60); shot("wall-many")
    }
    /** The sentence of Home, swiped: every memory in turn, with its own voice bar, and the rows below stay where they are. */
    @Test fun theSentenceGoesThroughEveryMemory() {
        open(); val all = st.a.library.memories; val first = st.saying()!!.memory; val rows = st.lately(); shot("say-0")
        swipe(300f, 200f, 200f, 200f, up = false); shot("say-1-drag"); lift(); run(.25); shot("say-2-in"); run(2.0); shot("say-3")
        assertEquals(all[(all.indexOf(first) + 1) % all.size].id, st.saying()!!.memory.id); assertEquals(rows.map { it.id }, st.lately().map { it.id }); assertEquals("home", st.a.route); assertEquals(0f, st.m["dx"], .01f)
        swipe(200f, 200f, 300f, 200f); run(2.0); assertEquals("And back", first.id, st.saying()!!.memory.id)
        val seen = HashSet<String>(); repeat(all.size) { n -> rule.runOnUiThread { st.sayNext(1) }; run(1.5); val now = st.saying()!!.memory; seen += now.id; assertEquals("A bar only with a voice: ${now.title}", if (now.voice != null) 1f else 0f, st.m["po"], .02f); if (n < 4) shot("say-all-$n") }
        assertEquals("Every one of them", all.map { it.id }.toSet(), seen)
        swipe(200f, 200f, 235f, 200f); run(1.0); assertEquals("home", st.a.route); assertEquals("A little goes back", first.id, st.saying()!!.memory.id)
        rule.runOnUiThread { st.sayNext(1) }; run(1.5); val now = st.saying()!!.memory; tap("${st.saying()!!.since}. ${now.title}", 2.0); assertEquals("memory/${now.id}", st.a.route); shot("say-open"); rule.runOnUiThread { st.a.back() }; run(2.0); assertEquals(now.id, st.saying()!!.memory.id)
    }
    @Test fun still() { open(still = true); swipe(195f, 250f, 195f, 480f); run(.1); assertEquals("all", st.a.route); shot("wall-still"); assertNotNull(st.wall().firstOrNull()); go("home"); run(.2); go("days"); run(.2); val (x, y) = st.cell(st.month.atDay(10)); hold(x, y); shot("box-still") }
}

/** The narrowest phone, with the largest words. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.6f)
class SmallAndLargeTest : Fingers() {
    @Test fun everythingFits() {
        val now = LocalDate.now(); add("One more on that day with a rather long name", now.minusDays(2), "rain"); open(); shot("s-home")
        rule.runOnUiThread { st.pins = st.a.library.memories.take(5).map { it.id } }; run(2.0); shot("s-pins"); go("all"); run(3.0); shot("s-wall")
        go("home"); run(1.0); go("days"); run(3.0); shot("s-days"); val (x, y) = st.cell(st.month.atDay(10)); hold(x, y); run(1.0); shot("s-add"); rule.runOnUiThread { st.adding = null; st.day = (1..28).map { st.month.atDay(it) }.first { st.onDay(it).isEmpty() } }; run(2.0); shot("s-empty")
        go("home"); run(1.0); go("buckets"); run(3.0); shot("s-buckets"); go("bucketnew"); run(2.0); shot("s-new"); val b = bucket("Big days"); go("home"); run(1.0); go("bucket/${b.id}"); run(2.0); tap("Choose several", 1.0); tap("All", 1.0); shot("s-several"); go("file/$MANY"); run(2.5); shot("s-file"); go("bucketedit/${b.id}"); run(2.0); shot("s-edit")
    }
}
