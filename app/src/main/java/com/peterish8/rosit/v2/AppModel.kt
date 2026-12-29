package com.peterish8.rosit.v2

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.peterish8.rosit.data.clipLength
import com.peterish8.rosit.data.poster
import com.peterish8.rosit.features.keepsakes.KeepsakeRules
import kotlin.math.atan2
import kotlin.math.cos
import android.net.Uri
import com.peterish8.rosit.data.StagedMedia
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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

private const val IMAGE = "image/"

/** One memory, ready to draw. */
data class Mem(
    val id: String, val title: String, val letter: String, val at: ZonedDateTime, val photos: List<File>, val voice: File?,
    val buckets: List<BucketEntity>, val tint: Int, val record: MemoryRecord, val ps: String = "",
    val videos: List<Clip> = emptyList(), val guest: Guest? = null, val slides: List<MemorySlide> = emptyList(), val recordings: List<File> = emptyList(),
) {
    val day: LocalDate get() = at.toLocalDate()
    val reelItems: List<MemorySlide> get() = slides.ifEmpty {
        photos.mapIndexed { index, file -> MemorySlide.Photo("photo-$index", file) } +
            videos.map { MemorySlide.Video(it) }
    }
    /** What a memory is shown by: its photos, or one still of a clip when there are none. Never what is shared. */
    val face: List<File> get() = photos.ifEmpty { listOfNotNull(videos.firstNotNullOfOrNull { it.still }) }
}

sealed interface MemorySlide {
    data class Photo(val id: String, val file: File) : MemorySlide
    data class Video(val clip: Clip) : MemorySlide
}

/** What a shared copy has instead of a place in the library: its own line under the words, every recording, what was said, and what may be done with it. */
class Guest(val meta: String?, val voices: List<File>, val said: String, val menu: List<Item>)

/** One kept clip. [still] is a local picture of it, when this phone could make one. */
data class Clip(val id: String, val file: File, val still: File?, val millis: Long)

/** Only the words visible in the letter. Never include the recording or hidden transcript. */
internal fun Mem.readableLetter() = listOf(title, day.toString(), letter.takeUnless { it == title }.orEmpty(),
    if (ps.isBlank()) "" else "P.S. $ps").filter(String::isNotBlank).joinToString("\n\n")

data class DraftCard(val draft: MemoryDraft, val photo: File?, val updatedAt: Long, val job: JobEntity?)
data class Look(val memory: Mem, val since: String, val exact: Boolean)

data class Library(
    val loaded: Boolean = false, val problem: String? = null, val memories: List<Mem> = emptyList(), val buckets: List<BucketEntity> = emptyList(),
    val drafts: List<DraftCard> = emptyList(), val look: Look? = null, val trash: List<Mem> = emptyList(),
    val rotation: List<Mem> = emptyList(), val excluded: Set<String> = emptySet(),
    val journals: Map<String, com.peterish8.rosit.data.JournalRow> = emptyMap(),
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
    val shelf = Shelf(application, viewModelScope, ::say)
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
    /** A page a conversation opened belongs to that conversation: a new screen, or a new process, starts without it. */
    fun unvisit() { if (stack.any(::visiting)) place(stack.filterNot(::visiting)) }
    private fun visiting(route: String) = route == CHOOSE || route.startsWith("$GUEST/")
    /** Off [route], and only if that is where we are. */
    fun leave(route: String) { if (this.route == route) back() }
    /** Out of what is shared, and out of anything opened from it. */
    fun leaveShared() { if ("shared" in stack) place(stack.takeWhile { it != "shared" }) }
    fun reset(vararg routes: String) = place(listOf("home") + routes)
    /** A link waits here until the lock has opened. */
    fun offer(route: String?) { pending = route; handle["pending"] = route }

    init { viewModelScope.launch { preferences.preferences.collect { settings = it } } }

    /** Called only once the lock is open: nothing private is read before that. */
    fun open() {
        if (opened) return
        opened = true
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) {
                // Shared copies that were open when Android ended Rosit.
                guestFiles(getApplication()).deleteRecursively()
                db.openHelper.writableDatabase.version
            } }
            catch(e:Exception) {
                opened=false
                library=Library(loaded=true,problem="Could not open the library. Check available storage and retry. Your original files are still on this phone.")
                return@launch
            }
            runCatching { ShareImportCoordinator(getApplication(), db, repo).resumeStagedImports() }
            runCatching { withContext(Dispatchers.IO) { recoverVoices(getApplication()) } }
            launch { shelf.load() }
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
    /** Waits until recordings an ended process left are back in their drafts and the library is read. A failure is waited out until Try again works. */
    suspend fun whenRead() { snapshotFlow { library }.first { it.loaded && it.problem == null } }
    fun reload() { if(opened) { refresh.tryEmit(Unit); if (!shelf.loaded) viewModelScope.launch { shelf.load() } } else { library=Library(); open() } }
    /** After a backup came back, books may have come with it. */
    fun reloadAll() { reload(); viewModelScope.launch { shelf.load() } }
    fun close() { opened = opened && library.loaded }

    private suspend fun read(times: Map<String, Long>, jobs: List<JobEntity>): Library = withContext(Dispatchers.Default) {
        val zone = ZoneId.systemDefault(); val since = V2Store.binSince(getApplication())
        val (over, waiting) = repo.trash().partition { m -> m.trashedAt?.let { daysLeft(it, since) == 0 } == true }
        // One that could not be deleted stays in sight, and is tried again next time.
        val binned = waiting + over.filter { try { repo.permanentlyDelete(it.id); false } catch (e: CancellationException) { throw e } catch (_: Exception) { true } }
        val records = repo.timeline()
        val files = db.memoryDao().allAssets().associate { it.id to media.file(it.relativePath) }
        val used = records.flatMap { it.buckets }.groupingBy { it }.eachCount()
        val buckets = repo.buckets().sortedWith(compareByDescending<BucketEntity> { it.pinned }.thenByDescending { used[it.id] ?: 0 })
        val byId = buckets.associateBy { it.id }
        val tints = db.v2Dao().tints().associate { it.assetId to it.color }
        fun ui(m: MemoryRecord): Mem {
            val at = Instant.ofEpochMilli(m.eventDate).atZone(zone)
            val photos = m.assets.filter { it.mimeType.startsWith(IMAGE) }
            val videos = m.assets.filter { it.mimeType.startsWith("video/") }.mapNotNull { a ->
                files[a.id]?.let { file -> Clip(a.id, file, poster(media.posters, a.sha256, file), clipLength(a.sha256, file)) }
            }
            val videoById = videos.associateBy { it.id }
            val slides = m.assets.mapNotNull { asset -> when {
                asset.mimeType.startsWith(IMAGE) -> files[asset.id]?.let { MemorySlide.Photo(asset.id, it) }
                asset.mimeType.startsWith("video/") -> videoById[asset.id]?.let { MemorySlide.Video(it) }
                else -> null
            } }
            val (letter, ps) = splitPs(letterOf(m))
            return Mem(m.id, titleOf(m.title, letter, at), letter, at,
                photos.mapNotNull { files[it.id] }, m.assets.firstOrNull { it.mimeType.startsWith("audio/") }?.let { files[it.id] },
                m.buckets.mapNotNull(byId::get), photos.firstNotNullOfOrNull { tints[it.id] } ?: DEFAULT_TINT, m, ps,
                videos, slides = slides, recordings = m.assets.filter { it.mimeType.startsWith("audio/") }.mapNotNull { files[it.id] })
        }
        val memories = records.map(::ui).sortedByDescending { it.at }
        val drafts = repo.recoveredDraftsWithMedia().map { it.draft }.filterNot { it.id.startsWith("edit-") }.map { d ->
            DraftCard(d, d.media.firstOrNull { it.mimeType.startsWith(IMAGE) }?.let { media.stagedFile(it.stagingId) }, times[d.id] ?: d.eventDate, jobs.firstOrNull { it.draftId == d.id })
        }.sortedByDescending { it.updatedAt }
        val hidden = try { KeepsakeRules.hidden(getApplication(), db) }
            catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val eligible = hidden?.let { KeepsakeRules.eligible(records, it, zone) }.orEmpty()
        val ids = eligible.mapTo(hashSetOf()) { it.id }
        Library(true, null, memories, buckets, drafts, hidden?.let { look(eligible, memories, zone, it) },
            binned.map(::ui), memories.filter { it.id in ids }, hidden?.memoryIds.orEmpty(), db.stories().entries().associateBy { it.id })
    }

    /** What to bring back today. People, days and memories the owner hid stay hidden. */
    private fun look(open: List<MemoryRecord>, all: List<Mem>, zone: ZoneId,
                     hidden: com.peterish8.rosit.data.ResurfacingExclusions): Look? {
        val today = LocalDate.now(zone)
        val byId = all.associateBy { it.id }
        KeepsakeRules.onThisDay(open, today, hidden.days, zone).mapNotNull { byId[it.id] }.maxByOrNull { it.photos.size }?.let {
            val years = ChronoUnit.YEARS.between(it.day, today).toInt()
            return Look(it, if (years <= 1) "A year ago today" else "$years years ago today", true)
        }
        // No year is round today: 100 days, then half a year and the other round months, then weeks.
        open.mapNotNull { byId[it.id] }.filter { round(it.day, today) > 0 }.maxWithOrNull(compareBy<Mem> { round(it.day, today) }.thenBy { it.photos.size })?.let { return Look(it, agoText(it.day, today), true) }
        val old = open.mapNotNull { byId[it.id] }.filter { ChronoUnit.DAYS.between(it.day, today) >= 7 }
        val pick = old.getOrNull(Math.floorMod(today.toEpochDay(), maxOf(1, old.size).toLong()).toInt()) ?: return null
        return Look(pick, agoText(pick.day, today), false)
    }

    /** The page behind a letter takes its colour from the photo, dark enough for white words. */
    private fun tintNext() = viewModelScope.launch(Dispatchers.IO) {
        val known = db.v2Dao().tints().map { it.assetId }.toSet()
        val missing = library.memories.mapNotNull { m -> m.record.assets.firstOrNull { it.mimeType.startsWith(IMAGE) }?.takeIf { it.id !in known }?.let { it.id to m.photos.firstOrNull() } }.distinctBy { it.first }
        if (missing.isEmpty()) return@launch
        missing.forEach { (id, file) -> runCatching { db.v2Dao().putTint(PhotoTintEntity(id, file?.let(::tintOf) ?: DEFAULT_TINT)) } }
        refresh.tryEmit(Unit)
    }

    /* ---------- changing things ---------- */
    fun excludeFromRotation(id: String, exclude: Boolean) = change("Could not change the Home suggestion") {
        val store = com.peterish8.rosit.data.ResurfacingExclusionStore(getApplication())
        val current = store.current()
        store.update(current.copy(memoryIds = if (exclude) current.memoryIds + id else current.memoryIds - id))
        say(if (exclude) "Skipped in Home suggestions. Still in your library." else "Home preference restored")
    }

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
    fun erase(m: Mem) = change("Couldn’t delete it. Check for links in Collections and Chapters.") { repo.permanentlyDelete(m.id); say("Deleted for good") }
    fun edit(m: Mem, title: String, letter: String, ps: String, done: () -> Unit) = change("Your change was not saved. The words are still in the box.") {
        val r = m.record
        // The old note and story become one letter; what was actually said stays as it was.
        repo.editMemory(MemoryDraft(id = r.id, title = title.trim().ifEmpty { null }, body = null, story = withPs(letter, ps).ifEmpty { null }, transcript = r.transcript, eventDate = r.eventDate,
            sourceText = r.sourceText,
            favorite = r.favorite, personIds = r.people.map { it.id }.toSet(), tagIds = r.tags.map { it.id }.toSet()))
        done()
        say("Saved")
    }
    /** The same memory in other words. What was said and the P.S. stay as they are, and the letter before it can come back. */
    fun retell(m: Mem, letter: String, done: () -> Unit) = change("It was not changed. The letter is as it was.") {
        val r = m.record
        suspend fun put(body: String?, story: String?) = repo.editMemory(MemoryDraft(id = r.id, title = r.title, body = body, story = story, transcript = r.transcript, eventDate = r.eventDate,
            sourceText = r.sourceText,
            favorite = r.favorite, personIds = r.people.map { it.id }.toSet(), tagIds = r.tags.map { it.id }.toSet()))
        put(null, withPs(letter, m.ps)); done()
        say("Kept this way", "Undo") { change("It was not changed back.") { put(r.body, r.story); say("Back as it was") } }
    }
    /** Only the day changes. The time of day stays, unless that would be later than now. */
    fun redate(m: Mem, to: LocalDate) = change("The day was not changed.") {
        val before = m.record.eventDate; val at = minOf(m.at.with(to).toInstant().toEpochMilli(), maxOf(before, System.currentTimeMillis()))
        repo.setDay(m.id, at)
        say("Now on ${to.format(day(WHOLE_DATE))}", "Undo") { change("The day was not changed.") { repo.setDay(m.id, before); say("Back where it was") } }
    }
    /** More photos for a memory that is already kept. All of them, or none. */
    fun movePhoto(memory: Mem, from: Int, to: Int) {
        val ids = memory.record.assets.filter { it.mimeType.startsWith(IMAGE) }.map { it.id }
        if (from == to || from !in ids.indices || to !in ids.indices || ids.size != memory.photos.size) return
        val next = ids.toMutableList().apply { add(to, removeAt(from)) }
        change("The photos changed. Open this memory again.") {
            repo.orderPhotos(memory.id, ids, next)
            say(if (to == 0) "Cover changed" else "Photo moved", "Undo") {
                change("The photos changed again. Check their order.") { repo.orderPhotos(memory.id, next, ids) }
            }
        }
    }

    fun addPhotos(id: String, uris: List<Uri>) { if (uris.isNotEmpty()) change("The photos were not added. The memory is as it was.") {
        val room = MOST_PHOTOS - (repo.memory(id) ?: error("Memory not found")).assets.count { it.mimeType.startsWith(IMAGE) }
        if (room <= 0) { say("One memory holds $MOST_PHOTOS photos"); return@change }
        val staged = ArrayList<StagedMedia>()
        try {
            uris.take(room).forEach { uri -> val item = media.stage(getApplication<Application>().contentResolver, uri); staged += item; require(item.mimeType.startsWith(IMAGE) && opens(media.stagedFile(item.stagingId))) { "Unsupported media type" } }
            val fresh = repo.addMedia(id, staged, MOST_PHOTOS)
            if (fresh.isEmpty()) say("Already in this memory")
            else say((if (fresh.size == 1) "One photo added" else "${fresh.size} photos added") + if (uris.size > room) ". A memory holds $MOST_PHOTOS" else "", "Undo") { change("They are still in the memory.") { repo.removeMedia(id, fresh); say("Taken out again") } }
        } finally { staged.forEach { media.discardStage(it.stagingId) } }
    } }
    /** More clips for a memory that is already kept. The ones that work are kept even when another does not. */
    fun addVideos(id: String, uris: List<Uri>) { if (uris.isNotEmpty()) change("The video was not added. The memory is as it was.") {
        say(if (uris.size == 1) "Adding your video…" else "Adding your videos…")
        val staged = ArrayList<StagedMedia>(); var failed: String? = null
        try {
            for (uri in uris) try { staged += media.stageVideo(getApplication<Application>().contentResolver, uri) }
                catch (e: CancellationException) { throw e } catch (e: Exception) { failed = plainProblem(e) }
            if (staged.isEmpty()) { say(failed ?: "The video was not added."); return@change }
            val fresh = repo.addMedia(id, staged)
            val added = when (fresh.size) { 0 -> "Already in this memory"; 1 -> "One video added"; else -> "${fresh.size} videos added" }
            if (failed != null) say("$added. $failed")
            else if (fresh.isEmpty()) say(added)
            else say(added, "Undo") { change("The videos are still in the memory.") { repo.removeMedia(id, fresh); say("Taken out again") } }
        } finally { staged.forEach { media.discardStage(it.stagingId) } }
    } }
    /** Takes one clip out, keeping a copy aside until Undo is no longer offered. */
    fun removePhoto(memory: Mem, photo: MemorySlide.Photo) = change("The photo is still in the memory.") {
        val asset = memory.record.assets.firstOrNull { it.id == photo.id } ?: return@change
        if (memory.record.assets.size == 1 && memory.letter.isBlank()) {
            say("Add words or another photo first")
            return@change
        }
        val aside = media.stageKept(photo.file, asset.mimeType, asset.sha256)
        try { repo.removeMedia(memory.id, listOf(photo.id)) }
        catch (e: Exception) { media.discardStage(aside.stagingId); throw e }
        say("Photo removed", "Undo") {
            change("Couldn’t put the photo back.") {
                try { repo.addMedia(memory.id, listOf(aside)) }
                finally { media.discardStage(aside.stagingId) }
            }
        }
    }
    fun removeVideo(memory: Mem, clip: Clip) = change("The video is still in the memory.") {
        val asset = memory.record.assets.firstOrNull { it.id == clip.id } ?: return@change
        val aside = media.stageKept(clip.file, asset.mimeType, asset.sha256)
        try { repo.removeMedia(memory.id, listOf(clip.id)) } catch (e: Exception) { media.discardStage(aside.stagingId); throw e }
        say("Video taken out", "Undo") { change("The video could not be put back.") {
            try { repo.addMedia(memory.id, listOf(aside)); say("Video put back") } finally { media.discardStage(aside.stagingId) }
        } }
    }
    private fun putBack(before: Map<String, Set<String>>) = change("That could not be undone.") { repo.setBuckets(before); say("Back where ${if (before.size == 1) "it was" else "they were"}") }
    /** Moves memories to one bucket, or to none. [from] is the bucket they are being looked at in: the other buckets they are in stay as they are. */
    fun move(all: List<Mem>, bucket: BucketEntity?, newName: String?, from: String? = null) = change("Nothing was moved. Try again.") {
        val into = bucket ?: newName?.let { repo.createBucket(it) }
        val before = repo.refile(all.map { it.id }) { now -> (if (from == null) emptySet() else now - from) + setOfNotNull(into?.id) }
        say(if (into != null) (if (all.size == 1) "Moved to ${into.name}" else "${all.size} moved to ${into.name}") else if (from != null) "Taken out of this bucket" else "Taken out of every bucket", "Undo") { putBack(before) }
    }
    /** The same memory in one more bucket, or one fewer. It is never a second copy. */
    fun alsoIn(all: List<Mem>, bucket: BucketEntity?, newName: String?, on: Boolean = true) = change("That was not changed. Try again.") {
        val into = bucket ?: newName?.let { repo.createBucket(it) } ?: return@change
        val before = repo.refile(all.map { it.id }) { now -> if (on) now + into.id else now - into.id }
        say(if (on) (if (all.size == 1) "Also in ${into.name}" else "${all.size} are also in ${into.name}") else "Taken out of ${into.name}", "Undo") { putBack(before) }
    }
    fun trashAll(all: List<Mem>) = change("Nothing was moved to the bin.") {
        val ids = all.map { it.id }; repo.moveToTrash(ids)
        say(if (ids.size == 1) "Moved to the bin" else "${ids.size} moved to the bin", "Undo") { change("They are still in the bin.") { repo.restore(ids); say("Back where ${if (ids.size == 1) "it was" else "they were"}") } }
    }

    /* ---------- the buckets themselves ---------- */
    private fun taken(name: String, but: String? = null) = library.buckets.firstOrNull { it.id != but && it.name.equals(name.trim(), true) }
    /** What is wrong with a bucket name, in words for the screen, or nothing. */
    fun nameProblem(name: String, but: String? = null): String? = if (name.isBlank()) "Give the bucket a name first" else taken(name, but)?.let { "You already have a bucket called ${it.name}" }
    fun newBucket(name: String, done: () -> Unit) { val wrong = nameProblem(name); if (wrong != null) say(wrong) else change("The bucket was not made. Try again.") { repo.createBucket(name); done(); say("${name.trim()} is ready") } }
    fun renameBucket(b: BucketEntity, name: String, done: () -> Unit) {
        val wrong = nameProblem(name, b.id); if (wrong != null) { say(wrong); return }
        if (name.trim() == b.name) { done(); return }
        change("The name was not changed. Try again.") { if (repo.renameBucket(b.id, name)) { done(); say("Now called ${name.trim()}") } else say("You already have a bucket with that name") }
    }
    fun pinBucket(b: BucketEntity) = change("That was not changed. Try again.") { repo.changeBucket(b.id) { it.copy(pinned = !it.pinned) } }
    fun cover(b: BucketEntity, m: Mem) = change("The cover was not changed. Try again.") {
        val photo = m.record.assets.firstOrNull { it.mimeType.startsWith(IMAGE) } ?: run { say("That memory has no photo"); return@change }
        repo.changeBucket(b.id) { it.copy(coverAssetId = photo.id) }; say("Now the cover of ${b.name}")
    }
    fun removeBucket(b: BucketEntity, into: BucketEntity? = null) = change("The bucket is still here. Try again.") {
        val removed = repo.removeBucket(b.id, into?.id)
        say(if (into != null) "Joined with ${into.name}" else "Bucket deleted. Its memories are safe.", "Undo") { change("The bucket could not be brought back. Its memories are safe.") { repo.bringBack(removed); say("${b.name} is back") } }
    }
    fun dropDraft(card: DraftCard) = change("The draft could not be removed.") {
        LetterJobs.forget(getApplication(), card.draft.id)
        repo.deleteDraft(card.draft.id)
        // The files stay for a day, so this can be undone.
        say("Draft removed", "Undo") { change("The draft could not be brought back.") { repo.saveDraft(card.draft) } }
    }
    fun set(change: (RositPreferences) -> RositPreferences) = viewModelScope.launch { runCatching { preferences.update(change) }.onFailure { say("That setting was not saved. Try again.") } }
    fun entries() = library.memories.map { m -> com.peterish8.rosit.features.meaning.Entry(m.id, m.record.title.orEmpty(), listOf(m.letter, m.ps)) }
    /** Memories close to what was asked, though the words may be different. Never books. */
    suspend fun near(query: String): List<Mem> {
        val answer = com.peterish8.rosit.features.meaning.Sense.of(getApplication()).near("memory", query)?.takeIf { it.close } ?: return emptyList(); val by = library.memories.associateBy { it.id }
        return answer.all.take(6).filter { it.gate >= answer.least }.mapNotNull { by[it.id] }
    }
    suspend fun find(query: String): List<Mem> { val ids = repo.search(query).map { it.id }.toSet(); return library.memories.filter { it.id in ids } }
}

/** Where shared copies are while they are looked at. Nothing here is backed up or kept. */
internal fun guestFiles(context: android.content.Context) = File(context.cacheDir, GUEST)

fun letterOf(m: MemoryRecord): String = writtenWords(m).ifBlank { m.transcript.orEmpty() }.trim()
private fun writtenWords(m: MemoryRecord) = listOfNotNull(m.body, m.story).filter(String::isNotBlank).joinToString("\n\n")
internal val Mem.writtenLetter: String get() = splitPs(writtenWords(record).trim()).first
fun titleOf(title: String?, letter: String, at: ZonedDateTime) = title?.takeIf(String::isNotBlank) ?: plainTitle(letter).ifBlank { "${at.format(day("EEEE"))} ${part(at.hour)}" }
fun day(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
fun part(hour: Int) = when (hour) { in 5..11 -> "morning"; in 12..16 -> "afternoon"; in 17..20 -> "evening"; else -> "night" }

/** How round the time since [then] is today; 0 is not at all. */
fun round(then: LocalDate, today: LocalDate): Int {
    val days = ChronoUnit.DAYS.between(then, today); val months = ChronoUnit.MONTHS.between(then, today)
    return when { days <= 0 -> 0; days % 100 == 0L && (days <= 300 || days % 500 == 0L) -> 4; then.plusMonths(months) != today || months == 0L -> if (days in setOf(7L, 14L, 21L)) 1 else 0; months % 12 == 0L -> 5; months >= 24 -> if (months % 6 == 0L) 2 else 0; months % 3 == 0L || months == 1L -> 3; else -> 2 }
}
/** The time since then the way a person would say it: 100 days, 3 weeks, 6 months, a year and 2 months. "Today" when it is that long to the day. */
fun agoText(then: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(then, today)
    val months = ChronoUnit.MONTHS.between(then, today)
    fun few(n: Long, unit: String) = if (n == 1L) "A $unit ago" else "$n ${unit}s ago"
    val round = round(then, today); if (round == 4) return "$days days ago today"
    val said = when { months in 13..23 -> "A year and ${if (months == 13L) "a month" else "${months - 12} months"} ago"; months % 12 >= 6 && months >= 24 -> "${months / 12} and a half years ago"; months >= 12 -> few(months / 12, "year"); months >= 1 -> few(months, "month"); days >= 7 -> few(days / 7, "week"); days <= 0 -> "Today"; days == 1L -> "Yesterday"; else -> "$days days ago" }
    return if (round > 0) "$said today" else said
}

/** "Today, 9:40 pm" near now, the weekday within a week, the full date after that. */
fun whenText(at: ZonedDateTime, today: LocalDate = LocalDate.now()): String {
    val time = clock(at.hour * 60 + at.minute)
    return when (ChronoUnit.DAYS.between(at.toLocalDate(), today)) {
        0L -> "Today, $time"; 1L -> "Yesterday, $time"; in 2L..6L -> "${at.format(day("EEEE"))}, $time"
        else -> at.format(day(if (at.year == today.year) "EEEE d MMMM" else WHOLE_DATE))
    }
}

fun metaText(m: Mem): String {
    m.guest?.meta?.let { return it }
    val where = when (m.buckets.size) { 0 -> ""; 1 -> " In ${m.buckets[0].name}"; 2 -> " In ${m.buckets[0].name} and ${m.buckets[1].name}"; else -> " In ${m.buckets[0].name} and ${m.buckets.size - 1} more" }
    val who = m.record.people.map { it.name }
    val people = when (who.size) { 0 -> ""; 1 -> "ith ${who[0]}"; else -> "ith ${who.dropLast(1).joinToString(", ")} and ${who.last()}" }
    val days = ChronoUnit.DAYS.between(m.day, LocalDate.now()); val on = if (days < 2) whenText(m.at) else m.at.format(day(if (m.at.year == LocalDate.now().year) "EEEE d MMMM" else WHOLE_DATE))
    return "$on.$where" + (if (people.isEmpty()) "" else if (where.isEmpty()) " W$people" else ", w$people") + if (where.isEmpty() && people.isEmpty()) "" else "."
}

/** A temporary photo can disappear between reading its size and decoding it. */
internal fun File.decodePhoto(options: BitmapFactory.Options): android.graphics.Bitmap? = try {
    inputStream().use { BitmapFactory.decodeStream(it, null, options) }
} catch (_: java.io.IOException) {
    null
} catch (_: SecurityException) {
    null
}

internal fun tintOf(file: File): Int {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    file.decodePhoto(bounds)
    if (bounds.outWidth <= 0) return DEFAULT_TINT
    val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / 48) }
    val small = file.decodePhoto(options) ?: return DEFAULT_TINT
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
