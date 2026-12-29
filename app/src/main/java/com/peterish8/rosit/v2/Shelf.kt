package com.peterish8.rosit.v2

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.BookEntity
import com.peterish8.rosit.data.BookFileEntity
import com.peterish8.rosit.data.BookNoteEntity
import com.peterish8.rosit.data.BookStore
import com.peterish8.rosit.data.BookStore.Companion.FELT
import com.peterish8.rosit.data.BookStore.Companion.PHOTO
import com.peterish8.rosit.data.BookStore.Companion.SAID
import com.peterish8.rosit.data.LibraryFolderBackup
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.features.meaning.Entry
import com.peterish8.rosit.features.meaning.Sense
import com.peterish8.rosit.features.meaning.Words
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** How many photos one book holds. */
const val BOOK_PHOTOS = 7

/** One book, ready to draw. */
data class Book(val row: BookEntity, val files: List<BookFileEntity> = emptyList(), val at: Map<String, File> = emptyMap(), val notes: List<BookNoteEntity> = emptyList()) {
    val id get() = row.id
    val title get() = row.title.ifBlank { plainTitle(row.felt.ifBlank { row.said }).ifBlank { "A book" } }
    val photos get() = files.filter { it.part == PHOTO }
    fun words(part: String) = when (part) { SAID -> row.said; FELT -> row.felt; else -> notes.firstOrNull { it.part == part }?.text.orEmpty() }
    fun with(part: String, text: String) = when {
        part == SAID -> copy(row = row.copy(said = text)); part == FELT -> copy(row = row.copy(felt = text))
        notes.any { it.part == part } -> copy(notes = notes.map { if (it.part == part) it.copy(text = text) else it })
        else -> copy(notes = notes + BookNoteEntity(id, part, text, System.currentTimeMillis()))
    }
    /** Files that come back. One whose place was taken meanwhile goes behind the others. */
    fun plus(more: List<BookFileEntity>, paths: Map<String, File>): Book { var all = files
        for (f in more) if (all.none { it.part == f.part && it.relativePath == f.relativePath }) { val same = all.filter { it.part == f.part }; all = all + if (same.any { it.position == f.position }) f.copy(position = same.maxOf { it.position } + 1) else f }
        return copy(files = all.sortedBy { it.position }, at = paths + at) }
    /** A thought with nothing in it is not kept. */
    val told get() = notes.filter { n -> n.text.isNotBlank() || files.any { it.part == n.part } }
    fun voices(part: String) = files.filter { it.part == part }.mapNotNull { at[it.relativePath] }
    fun file(f: BookFileEntity) = at[f.relativePath]
    /** The photo keeps its name on every screen, so it travels. */
    fun key(f: BookFileEntity) = "k:$id:${f.sha256}"
    val empty get() = files.isEmpty() && row.title.isBlank() && row.said.isBlank() && row.felt.isBlank() && told.isEmpty()
    fun entry() = Entry(id, row.title, listOf(row.said, row.felt) + notes.map { it.text })
}

/** Everything about books: what is there, what is being made, and finding one again. It shares nothing with ordinary memories but the phone. */
@Stable class Shelf(private val app: Application, private val scope: CoroutineScope, private val say: (String, String?, (() -> Unit)?) -> Unit) {
    private val store by lazy { BookStore(app, RositData.database(app)) }
    var loaded by mutableStateOf(false); private set
    var books by mutableStateOf<List<Book>>(emptyList()); private set
    var unfinished by mutableStateOf<List<Book>>(emptyList()); private set
    var binned by mutableStateOf<List<Book>>(emptyList()); private set
    /** The photo that is large on an open book. */
    var face by mutableIntStateOf(0)
    fun book(id: String?) = books.firstOrNull { it.id == id } ?: unfinished.firstOrNull { it.id == id }
    private fun ready(row: BookEntity, files: List<BookFileEntity>, notes: List<BookNoteEntity>) = Book(row, files, files.associate { it.relativePath to store.media.file(it.relativePath) }, notes)

    private val reading = Mutex()
    suspend fun load() = reading.withLock {
        try {
            if (!loaded) withContext(Dispatchers.IO) { recover(); store.tidy() }
            val since = V2Store.binSince(app); var all = store.all()
            val over = all.filter { (row, _) -> row.trashedAt?.let { daysLeft(it, since) == 0 } == true }
            over.forEach { store.delete(it.first.id) }; all = all - over.toSet()
            val (gone, here) = all.map { ready(it.first, it.second, it.third) }.partition { it.row.trashedAt != null }
            books = here.filter { it.row.kept }; unfinished = here.filter { !it.row.kept }; binned = gone; loaded = true; look()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { say("Your books could not be opened just now. Nothing was changed.", null, null) }
    }
    private fun change(failed: String, copy: Boolean = true, run: suspend () -> Unit) = scope.launch {
        try { run(); load(); if (copy) LibraryFolderBackup.schedule(app) } catch (e: CancellationException) { throw e } catch (e: Exception) { say(if ("full" in plainProblem(e)) plainProblem(e) else failed, null, null) }
    }

    /* ---------- making one ---------- */
    var making by mutableStateOf<Book?>(null); private set
    var adding by mutableIntStateOf(0); private set
    /** The question being answered out loud. */
    var talking by mutableStateOf<String?>(null); private set
    /** The question whose recording is still being turned into words. */
    var hearing by mutableStateOf<String?>(null); private set
    var forming by mutableStateOf(""); private set
    var level by mutableFloatStateOf(0f); private set
    var seconds by mutableFloatStateOf(0f); private set
    private var capture: VoiceCapture? = null
    private var saving: Job? = null
    private val disk = Mutex()

    /** The one part being added or changed. Without it the whole book is open. */
    var note by mutableStateOf<String?>(null); private set
    var fresh by mutableStateOf(false); private set
    fun think(id: String) { val b = book(id) ?: return; val part = "note-${UUID.randomUUID()}"; note = part; fresh = true; making = b.with(part, "") }
    fun revise(id: String, part: String) { making = book(id) ?: return; note = part; fresh = false }
    /** Takes out a part with its voices, or only one [voice]. The files wait a day, so Undo finds them. */
    fun remove(id: String, part: String, voice: BookFileEntity? = null) {
        val b = making?.takeIf { it.id == id } ?: book(id) ?: return; if (talking == part || hearing == part) { say("Your words are still being written. Try again in a moment.", null, null); return }
        val old = b.notes.firstOrNull { it.part == part }; val files = if (voice != null) listOf(voice) else b.files.filter { it.part == part }
        fun out(x: Book) = x.copy(files = x.files - files.toSet()).let { if (voice != null) it else if (old != null) it.copy(notes = it.notes.filter { n -> n.part != part }) else it.with(part, "") }
        fun back(x: Book) = x.plus(files, b.at).let { if (old != null && it.notes.none { n -> n.part == part }) it.copy(notes = (it.notes + old).sortedBy { n -> n.createdAt }) else if (old == null && it.words(part).isBlank()) it.with(part, b.words(part)) else it }
        alter(id, ::out) { say(if (voice != null) "Recording deleted" else "Deleted", "Undo") { alter(id, ::back) } }
    }
    /** Changes a book whether it is open for changing or only being read. */
    private fun alter(id: String, turn: (Book) -> Book, then: () -> Unit = {}) {
        if (making?.id == id) { set(true, id, turn); then() }
        else change("It could not be changed. Nothing was lost.") { book(id)?.let { b -> if (keepSafe(turn(b).let { it.copy(row = it.row.copy(updatedAt = System.currentTimeMillis())) })) then() } }
    }

    fun begin(): String = UUID.randomUUID().toString().also { id -> val now = System.currentTimeMillis(); making = Book(BookEntity(id, createdAt = now, updatedAt = now)) }
    fun edit(id: String) { if (making?.id == id) return; making = book(id) ?: System.currentTimeMillis().let { now -> Book(BookEntity(id, createdAt = now, updatedAt = now)) } }
    fun title(text: String) = set { it.copy(row = it.row.copy(title = text)) }
    fun answer(part: String, text: String) = set { it.with(part, text) }
    fun words(part: String) = making?.words(part).orEmpty()
    private fun set(now: Boolean = false, id: String? = making?.id, change: (Book) -> Book) {
        val b = making?.takeIf { it.id == id } ?: return
        val next = change(b).let { it.copy(row = it.row.copy(updatedAt = System.currentTimeMillis())) }; making = next
        saving?.cancel(); saving = scope.launch { if (!now) delay(350); keepSafe(next) }
    }
    /** From the first word or photo on it is on disk, finished or not. */
    private suspend fun keepSafe(b: Book): Boolean = disk.withLock {
        try { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { if (b.empty) store.delete(b.id) else store.save(b.row, b.files, b.told) }; true } catch (e: Exception) { say(plainProblem(e), null, null); false }
    }
    /** Leaving the page. What is not finished waits at the top of the shelf. */
    fun leave() { val b = making ?: return; val talks = talking != null; hush(); saving?.cancel(); making = null; note = null
        scope.launch { val asked = !b.row.kept && !b.empty; if (keepSafe(b)) { load(); if (b.row.kept) LibraryFolderBackup.schedule(app); if (b.row.kept && talks) say("Kept with this book", null, null) else if (asked) say("It waits with your books until you finish it", null, null) } } }

    fun add(id: String, uris: List<Uri>, mine: File? = null) {
        if (uris.isEmpty()) return
        scope.launch {
            if (making == null) { if (!loaded) load(); edit(id) }
            val room = BOOK_PHOTOS - (making?.photos?.size ?: return@launch) - adding; if (room <= 0) { say("A book holds $BOOK_PHOTOS photos", null, null); return@launch }
            val start = making ?: return@launch; val some = uris.take(room); adding += some.size; var lost = 0
            for (uri in some) {
                try {
                    val f = store.take(uri, "image/jpeg", id, PHOTO, 0); val file = store.media.file(f.relativePath)
                    require(withContext(Dispatchers.IO) { opens(file) }) { "Unsupported media type" }
                    fun put(b: Book) = if (b.photos.any { it.sha256 == f.sha256 }) b else b.copy(files = b.files + f.copy(position = (b.photos.maxOfOrNull { it.position } ?: -1) + 1), at = b.at + (f.relativePath to file))
                    // The page may have been left while the photo was still coming in.
                    if (making?.id == id) set(true, id, ::put) else { load(); keepSafe(put(book(id) ?: start)); load() }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { lost++ } finally { adding-- }
            }
            mine?.discard()
            if (lost > 0) say(if (lost == 1) "One photo could not be opened" else "$lost photos could not be opened", null, null) else if (uris.size > room) say("A book holds $BOOK_PHOTOS photos", null, null)
        }
    }
    fun drop(f: BookFileEntity) {
        val b = making ?: return
        if (b.row.kept && b.photos.size == 1) { say("A book keeps at least one photo. Add another first.", null, null); return }
        set(true) { it.copy(files = it.files - f) }; say("Photo taken out", "Undo") { set(true, b.id) { now -> if (f in now.files) now else now.plus(listOf(f), b.at) } }
    }

    private fun folder() = File(app.filesDir, "book-voices")
    fun talk(part: String) {
        val b = making ?: return; if (talking != null || hearing != null) return
        val file = File(folder(), "${b.id}.$part.${System.currentTimeMillis()}.wav").also { it.parentFile?.mkdirs() }; val before = words(part); forming = ""; seconds = 0f
        val v = VoiceCapture(app, file, { settled, now -> if (talking == part) { forming = now; set(id = b.id) { it.with(part, join(before, settled)) } } }, { l, s -> level = l; if (s >= 0) seconds = s }, { problem -> say(problem, null, null); hush() })
        try { v.start(); capture = v; talking = part; this.file = file; this.before = before } catch (_: Exception) { file.discard(); say("The microphone is busy. You can write instead.", null, null) }
    }
    private var file: File? = null; private var before = ""
    private fun join(a: String, b: String) = listOf(a.trimEnd(), b.trim()).filter(String::isNotEmpty).joinToString(" ")
    /** Ends the recording. The voice is kept first; the words follow. */
    fun hush() {
        val part = talking ?: return; val v = capture ?: return; val b = making ?: return; val sound = file ?: return; val start = before
        talking = null; capture = null; level = 0f; hearing = part
        v.stop { heard -> forming = ""
            scope.launch {
                try {
                    val kept = store.take(Uri.fromFile(sound), "audio/wav", b.id, part, 0)
                    var text = heard.trim(); val more = if (text.isEmpty() || v.cut) Hearing.of(app).words(sound).orEmpty() else ""; if (more.isNotBlank()) text = more.trim()
                    fun put(x: Book) = x.copy(files = x.files + kept.copy(position = (x.files.filter { it.part == part }.maxOfOrNull { it.position } ?: -1) + 1), at = x.at + (kept.relativePath to store.media.file(kept.relativePath))).let { it.with(part, if (text.isEmpty()) it.words(part) else join(start, text)) }
                    // The page may have been left while the phone was still listening.
                    if (making?.id == b.id) set(true, b.id, ::put) else { load(); (book(b.id) ?: b).let { keepSafe(put(it)) }; load() }
                    sound.discard()
                    if (text.isEmpty()) say("Your voice is kept. Write a few words too, so you can find this book.", null, null)
                } catch (e: CancellationException) { throw e } catch (_: Exception) { say("That recording could not be added. It is tried again when Rosit opens.", null, null) } finally { hearing = null }
            }
        }
    }
    /** A recording that was cut off by a crash still finds its book. */
    private suspend fun recover() { for (f in folder().listFiles().orEmpty()) runCatching {
        val (id, part) = f.name.split('.'); if (f.length() <= WavFile.HEADER) { f.discard(); return@runCatching }
        WavFile(f).close(); val now = System.currentTimeMillis(); val (row, files, notes) = store.all().firstOrNull { it.first.id == id } ?: Triple(BookEntity(id, createdAt = now, updatedAt = now), emptyList(), emptyList())
        val kept = store.take(Uri.fromFile(f), "audio/wav", id, part, (files.filter { it.part == part }.maxOfOrNull { it.position } ?: -1) + 1)
        if (files.none { it.part == part && it.sha256 == kept.sha256 }) Book(row, files + kept, notes = notes).let { store.save(row, it.files, it.with(part, it.words(part)).notes) }; f.discard()
    } }

    fun keep(done: () -> Unit) {
        val b = making ?: return
        when {
            talking != null || hearing != null -> { say("Finish talking first", null, null); return }
            adding > 0 -> { say("Still adding a photo", null, null); return }
            b.photos.isEmpty() -> { say("Add a photo of the book first", null, null); return }
            note?.let { n -> b.words(n).isBlank() && b.files.none { it.part == n } } == true -> { say("Say or write it first", null, null); return }
            b.row.said.isBlank() && b.row.felt.isBlank() && b.files.none { it.part != PHOTO } && b.told.isEmpty() -> { say("Say or write a little about it first", null, null); return }
        }
        saving?.cancel(); val fresh = !b.row.kept
        scope.launch {
            val row = b.row.copy(title = b.row.title.trim(), said = b.row.said.trim(), felt = b.row.felt.trim(), kept = true, updatedAt = System.currentTimeMillis())
            if (!keepSafe(b.copy(row = row, notes = b.notes.map { it.copy(text = it.text.trim()) }))) return@launch
            making = null; note = null; load(); LibraryFolderBackup.schedule(app); done(); say(if (fresh) "Kept with your books" else "Saved", null, null)
        }
    }
    /** To the bin, finished or not. Nothing may still be on its way in, or it would bring the book back. */
    fun trash(id: String): Boolean {
        if (talking != null || hearing != null || adding > 0) { say("Something is still being added. Try again in a moment.", null, null); return false }
        val b = making?.takeIf { it.id == id } ?: book(id) ?: return false; saving?.cancel(); making = null; note = null
        change("It could not be moved. It is still here.") { disk.withLock { store.save(b.row.copy(trashedAt = System.currentTimeMillis()), b.files, b.told) }; say("Moved to the bin", "Undo") { restore(b) } }
        return true
    }
    fun erase(b: Book) = change("It could not be deleted.") { store.delete(b.id); say("Deleted for good", null, null) }
    fun restore(b: Book) = change("It could not be brought back. It is still in the bin.") { store.save(b.row.copy(trashedAt = null), b.files); say("Back where it was", null, null) }

    /* ---------- finding one again ---------- */
    var query by mutableStateOf(""); private set
    var shown by mutableStateOf<List<Book>>(emptyList()); private set
    var looking by mutableStateOf(false); private set
    /** Nothing was close, neither by words nor by meaning. */
    var nothing by mutableStateOf(false); private set
    private var search: Job? = null
    /** Something new was read: an open question gets its answer again. */
    fun again() { if (query.isNotBlank()) look() }
    fun ask(text: String) { query = text; look() }
    /** Words answer at once. Meaning joins a moment later, and only when a model is on this phone. */
    private fun look() {
        search?.cancel(); val q = query.trim()
        if (q.isEmpty()) { looking = false; nothing = false; shown = unfinished + books; return }
        search = scope.launch {
            try {
                delay(140); val all = books.map { it.entry() }; val by = books.associateBy { it.id }
                val hits = withContext(Dispatchers.Default) { Words.search(all, q) }; val top = hits.firstOrNull()?.score ?: 0.0
                val words = hits.filter { it.title || it.score >= top * .4 }.take(12).map { it.id }; val sense = Sense.of(app)
                if (!sense.ready) { shown = words.mapNotNull(by::get); nothing = shown.isEmpty(); return@launch }
                looking = true; if (words.isNotEmpty()) { shown = words.mapNotNull(by::get); nothing = false }
                delay(200); val near = sense.near("book", q)
                val found = if (near?.close == true) hits.filter { it.title }.map { it.id } + near.all.filterIndexed { i, one -> i < 3 || one.gate >= near.least }.take(6).map { it.id } else words
                shown = found.distinct().mapNotNull(by::get); nothing = shown.isEmpty()
            } finally { if (search === coroutineContext[Job]) looking = false }
        }
    }
}
