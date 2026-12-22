package com.peterish8.rosit.v2

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.JobEntity
import com.peterish8.rosit.data.LibraryFolderBackup
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.PhotoTintEntity
import com.peterish8.rosit.data.PrivateMediaStore
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositPreferenceStore
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.data.ShareImportCoordinator
import com.peterish8.rosit.features.keepsakes.KeepsakeRules
import com.peterish8.rosit.features.keepsakes.KeepsakeStore
import com.peterish8.rosit.features.keepsakes.exclusionsFor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One memory, ready to draw. */
data class Mem(
    val id: String, val title: String, val letter: String, val at: ZonedDateTime, val photos: List<File>, val voice: File?,
    val buckets: List<BucketEntity>, val tint: Int, val record: MemoryRecord,
) { val day: LocalDate get() = at.toLocalDate() }

data class DraftCard(val draft: MemoryDraft, val photo: File?, val updatedAt: Long, val job: JobEntity?)
data class Look(val memory: Mem, val since: String, val exact: Boolean)

data class Library(
    val loaded: Boolean = false, val problem: String? = null, val memories: List<Mem> = emptyList(), val buckets: List<BucketEntity> = emptyList(),
    val drafts: List<DraftCard> = emptyList(), val look: Look? = null, val trash: List<Mem> = emptyList(),
)

/** A line at the bottom of the screen, with one way back when there is one. */
data class Note(val text: String, val action: String? = null, val run: (() -> Unit)? = null, val at: Long = System.nanoTime())

const val DEFAULT_TINT = 0xFF34263A.toInt()

class AppModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val db by lazy { RositData.database(application) }
    private val repo by lazy { RositData.repository(application) }
    private val media = PrivateMediaStore(application)
    val preferences = RositPreferenceStore(application)
    var settings by mutableStateOf<RositPreferences?>(null); private set
    var library by mutableStateOf(Library()); private set
    var note by mutableStateOf<Note?>(null); private set
    private val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var opened = false

    /* ---------- where we are ---------- */
    var stack by mutableStateOf(handle.get<ArrayList<String>>("stack")?.toList() ?: listOf("home")); private set
    val route: String get() = stack.last()
    var pending: String? = handle["pending"]; private set
    private fun place(next: List<String>) { stack = next; handle["stack"] = ArrayList(next) }
    fun go(route: String) { if (route != this.route) place(stack + route) }
    fun swap(route: String) { place(stack.dropLast(1) + route) }
    fun tab(route: String) = place(if (route == "home") listOf("home") else listOf("home", route))
    fun back(): Boolean { if (stack.size < 2) return false; place(stack.dropLast(1)); return true }
    fun reset(vararg routes: String) = place(listOf("home") + routes)
    /** A link waits here until the lock has opened. */
    fun offer(route: String?) { pending = route; handle["pending"] = route }

    init { viewModelScope.launch { preferences.preferences.collect { settings = it } } }

    /** Called only once the lock is open: nothing private is read before that. */
    fun open() {
        if (opened) return
        opened = true
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { db.openHelper.writableDatabase.version } }
            catch(e:Exception) {
                opened=false
                library=Library(loaded=true,problem="Could not open the library. Check available storage and retry. Your original files are still on this phone.")
                return@launch
            }
            runCatching { ShareImportCoordinator(getApplication(), db, repo).resumeStagedImports() }
            runCatching { withContext(Dispatchers.IO) { recoverVoices(getApplication()) } }
            val v2 = db.v2Dao()
            combine(v2.watchMemoryCount(), v2.watchDrafts(), v2.watchJobs(), refresh.onStart { emit(Unit) }) { _, drafts, jobs, _ -> drafts to jobs }
                .catch { e -> opened=false; library = library.copy(loaded = true, problem = plainProblem(e)) }
                .collect { (drafts, jobs) ->
                    library = try { read(drafts.associate { it.id to it.updatedAt }, jobs) } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { library.copy(loaded = true, problem = "Your library could not be opened just now. Nothing was changed.") }
                    if(library.problem==null) tintNext()
                }
        }
    }
    fun reload() { if(opened) refresh.tryEmit(Unit) else { library=Library(); open() } }
    fun close() { opened = opened && library.loaded }

    private suspend fun read(times: Map<String, Long>, jobs: List<JobEntity>): Library = withContext(Dispatchers.Default) {
        val zone = ZoneId.systemDefault()
        val records = repo.timeline()
        val files = db.memoryDao().allAssets().associate { it.id to media.file(it.relativePath) }
        val used = records.flatMap { it.buckets }.groupingBy { it }.eachCount()
        val buckets = repo.buckets().sortedByDescending { used[it.id] ?: 0 }
        val byId = buckets.associateBy { it.id }
        val tints = db.v2Dao().tints().associate { it.assetId to it.color }
        fun ui(m: MemoryRecord): Mem {
            val at = Instant.ofEpochMilli(m.eventDate).atZone(zone)
            val photos = m.assets.filter { it.mimeType.startsWith("image/") }
            val letter = letterOf(m)
            return Mem(m.id, m.title?.takeIf(String::isNotBlank) ?: plainTitle(letter).ifBlank { "${at.format(day("EEEE"))} ${part(at.hour)}" }, letter, at,
                photos.mapNotNull { files[it.id] }, m.assets.firstOrNull { it.mimeType.startsWith("audio/") }?.let { files[it.id] },
                m.buckets.mapNotNull(byId::get), photos.firstNotNullOfOrNull { tints[it.id] } ?: DEFAULT_TINT, m)
        }
        val memories = records.map(::ui).sortedByDescending { it.at }
        val drafts = repo.recoveredDraftsWithMedia().map { it.draft }.filterNot { it.id.startsWith("edit-") }.map { d ->
            DraftCard(d, d.media.firstOrNull { it.mimeType.startsWith("image/") }?.let { media.stagedFile(it.stagingId) }, times[d.id] ?: d.eventDate, jobs.firstOrNull { it.draftId == d.id })
        }.sortedByDescending { it.updatedAt }
        Library(true, null, memories, buckets, drafts, look(records, memories, zone), repo.trash().map(::ui))
    }

    /** What to bring back today. People, days and memories the owner hid stay hidden. */
    private suspend fun look(records: List<MemoryRecord>, all: List<Mem>, zone: ZoneId): Look? {
        val data = runCatching { KeepsakeStore(getApplication<Application>()).load() }.getOrNull() ?: return null
        val today = LocalDate.now(zone)
        val open = KeepsakeRules.eligible(records, exclusionsFor(getApplication(), data), zone)
        val byId = all.associateBy { it.id }
        KeepsakeRules.onThisDay(open, today, data.hiddenDays, zone).mapNotNull { byId[it.id] }.maxByOrNull { it.photos.size }?.let {
            val years = ChronoUnit.YEARS.between(it.day, today).toInt()
            return Look(it, if (years <= 1) "A year ago today" else "$years years ago today", true)
        }
        val old = open.mapNotNull { byId[it.id] }.filter { ChronoUnit.DAYS.between(it.day, today) >= 7 }
        val pick = old.getOrNull(Math.floorMod(today.toEpochDay(), maxOf(1, old.size).toLong()).toInt()) ?: return null
        return Look(pick, agoText(pick.day, today), false)
    }

    /** The page behind a letter takes its colour from the photo, dark enough for white words. */
    private fun tintNext() = viewModelScope.launch(Dispatchers.IO) {
        val known = db.v2Dao().tints().map { it.assetId }.toSet()
        val missing = library.memories.mapNotNull { m -> m.record.assets.firstOrNull { it.mimeType.startsWith("image/") }?.takeIf { it.id !in known }?.let { it.id to m.photos.firstOrNull() } }.distinctBy { it.first }
        if (missing.isEmpty()) return@launch
        missing.forEach { (id, file) -> runCatching { db.v2Dao().putTint(PhotoTintEntity(id, file?.let(::tintOf) ?: DEFAULT_TINT)) } }
        refresh.tryEmit(Unit)
    }

    /* ---------- changing things ---------- */
    fun say(text: String, action: String? = null, run: (() -> Unit)? = null) { note = Note(text, action, run) }
    fun hush(old: Note) { if (note == old) note = null }

    private fun change(failed: String, done: (suspend () -> Unit)) = viewModelScope.launch {
        try { done(); reload(); LibraryFolderBackup.schedule(getApplication()) } catch (e: CancellationException) { throw e } catch (e: Exception) { say(if ("full" in plainProblem(e)) plainProblem(e) else failed) }
    }
    fun trash(m: Mem) = change("It could not be moved. It is still here.") {
        repo.moveToTrash(m.id)
        say("Moved to the bin", "Undo") { restore(m) }
    }
    fun restore(m: Mem) = change("It could not be brought back. It is still in the bin.") { repo.restore(m.id); say("Back where it was") }
    fun erase(m: Mem) = change("It could not be deleted.") { repo.permanentlyDelete(m.id); say("Deleted for good") }
    fun edit(m: Mem, title: String, letter: String, done: () -> Unit) = change("Your change was not saved. The words are still in the box.") {
        val r = m.record
        // The old note and story become one letter; what was actually said stays as it was.
        repo.editMemory(MemoryDraft(id = r.id, title = title.trim().ifEmpty { null }, body = null, story = letter.trim().ifEmpty { null }, transcript = r.transcript, eventDate = r.eventDate,
            favorite = r.favorite, personIds = r.people.map { it.id }.toSet(), tagIds = r.tags.map { it.id }.toSet()))
        done()
        say("Saved")
    }
    fun move(m: Mem, bucket: BucketEntity?, newName: String?) = change("It could not be moved. It is still where it was.") {
        val into = bucket ?: newName?.let { repo.createBucket(it) } ?: return@change
        repo.fileInBuckets(listOf(m.id), setOf(into.id), m.buckets.map { it.id }.toSet() - into.id)
        say("Now in ${into.name}")
    }
    fun dropDraft(card: DraftCard) = change("The draft could not be removed.") {
        LetterJobs.forget(getApplication(), card.draft.id)
        repo.deleteDraft(card.draft.id)
        // The files stay for a day, so this can be undone.
        say("Draft removed", "Undo") { change("The draft could not be brought back.") { repo.saveDraft(card.draft) } }
    }
    fun set(change: (RositPreferences) -> RositPreferences) = viewModelScope.launch { runCatching { preferences.update(change) }.onFailure { say("That setting was not saved. Try again.") } }
    suspend fun find(query: String): List<Mem> { val ids = repo.search(query).map { it.id }.toSet(); return library.memories.filter { it.id in ids } }
}

fun letterOf(m: MemoryRecord): String = listOfNotNull(m.body, m.story).filter(String::isNotBlank).joinToString("\n\n").ifBlank { m.transcript.orEmpty() }.trim()
fun day(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
fun part(hour: Int) = when (hour) { in 5..11 -> "morning"; in 12..16 -> "afternoon"; in 17..20 -> "evening"; else -> "night" }

fun agoText(then: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(then, today)
    val months = ChronoUnit.MONTHS.between(then, today)
    fun few(n: Long, unit: String) = if (n == 1L) "A $unit ago" else "$n ${unit}s ago"
    return when { months >= 12 -> few(months / 12, "year"); months >= 1 -> few(months, "month"); days >= 7 -> few(days / 7, "week"); days <= 0 -> "Today"; days == 1L -> "Yesterday"; else -> "$days days ago" }
}

/** "Today, 9:40 pm" near now, the weekday within a week, the full date after that. */
fun whenText(at: ZonedDateTime, today: LocalDate = LocalDate.now()): String {
    val time = clock(at.hour * 60 + at.minute)
    return when (ChronoUnit.DAYS.between(at.toLocalDate(), today)) {
        0L -> "Today, $time"; 1L -> "Yesterday, $time"; in 2L..6L -> "${at.format(day("EEEE"))}, $time"
        else -> at.format(day(if (at.year == today.year) "EEEE d MMMM" else "d MMMM yyyy"))
    }
}

fun metaText(m: Mem): String {
    val where = m.buckets.firstOrNull()?.let { " In ${it.name}" }.orEmpty()
    val who = m.record.people.map { it.name }
    val people = when (who.size) { 0 -> ""; 1 -> "ith ${who[0]}"; else -> "ith ${who.dropLast(1).joinToString(", ")} and ${who.last()}" }
    val days = ChronoUnit.DAYS.between(m.day, LocalDate.now()); val on = if (days < 2) whenText(m.at) else m.at.format(day(if (m.at.year == LocalDate.now().year) "EEEE d MMMM" else "d MMMM yyyy"))
    return "$on.$where" + (if (people.isEmpty()) "" else if (where.isEmpty()) " W$people" else ", w$people") + if (where.isEmpty() && people.isEmpty()) "" else "."
}

internal fun tintOf(file: File): Int {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return DEFAULT_TINT
    val small = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / 48) }) ?: return DEFAULT_TINT
    // The strongest colour in the photo rather than its average, which is nearly always mud.
    val dots = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
    val hsv = FloatArray(3); var x = 0.0; var y = 0.0; var weight = 0.0; var rich = 0.0
    for (dot in dots) {
        android.graphics.Color.colorToHSV(dot, hsv); val w = (hsv[1] * hsv[1] * hsv[2]).toDouble(); val turn = Math.toRadians(hsv[0].toDouble())
        x += cos(turn) * w; y += sin(turn) * w; weight += w; rich += w * hsv[1]
    }
    if (weight < dots.size * .004) return DEFAULT_TINT
    // Two opposite colours, such as a sunset over water, meet in plum.
    if (hypot(x, y) < weight * .4) return DEFAULT_TINT
    val hue = ((Math.toDegrees(atan2(y, x)) + 360) % 360).toFloat()
    return android.graphics.Color.HSVToColor(floatArrayOf(hue, (rich / weight).toFloat().coerceIn(.42f, .8f), .29f))
}
