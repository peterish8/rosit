package com.peterish8.rosit.v2

import android.app.Application
import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.LibraryFolderBackup
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.PrivateMediaStore
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.StagedMedia
import com.peterish8.rosit.data.newId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

private const val AUDIO = "audio/"

const val MOST_PHOTOS = 20

data class Create(
    val draft: MemoryDraft, val call: Boolean = false, val adding: Int = 0, val problem: String? = null,
    val said: String = "", val forming: String = "", val recording: Boolean = false, val held: Boolean = false, val finishing: Boolean = false,
    val slow: Boolean = false, val saving: Boolean = false, val kept: Boolean = false, val bucket: BucketEntity? = null, val newBucket: String? = null, val chosen: Boolean = false, val savedAt: Long = 0,
    /** The owner picked the day in the calendar, so a photo's own date does not change it. */
    val dated: Boolean = false,
    val visionBusy: Boolean = false, val visionError: Boolean = false, val visionLabels: List<String> = emptyList(),
) {
    val photos get() = draft.media.filter { it.mimeType.startsWith("image/") }
    val videos get() = draft.media.filter { it.mimeType.startsWith("video/") }
    val voice get() = draft.media.firstOrNull { it.mimeType.startsWith(AUDIO) }
    val empty get() = draft.recordingTargetId == null && draft.media.isEmpty() && listOf(draft.title, draft.story, draft.body, draft.transcript, draft.sourceText).all { it.isNullOrBlank() }
    val bucketName get() = bucket?.name ?: newBucket
}

/** Makes one memory. From the first photo or word on, everything is also in a draft on disk. */
class CreateModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val db by lazy { RositData.database(application) }
    private val repo by lazy { RositData.repository(application) }
    private val media = PrivateMediaStore(application)
    var state by mutableStateOf(Create(MemoryDraft())); private set
    var level by mutableFloatStateOf(0f); private set
    var seconds by mutableFloatStateOf(0f); private set
    private var capture: VoiceCapture? = null
    private var autosave: Job? = null
    private var writing: Job? = null
    private var starting = false
    /** From the moment a letter is asked for until it is there. */
    val writes get() = starting || writing?.isActive == true
    private val disk = Mutex()
    val ready = CompletableDeferred<Unit>()

    /** Android may have ended the app in the background: pick the same draft up again. Only called once the lock is open. */
    fun resume() {
        if (resumed) return
        resumed = true
        val id = handle.get<String>("draft")?.takeUnless { handle.get<Boolean>("captureOnly") == true || it == state.draft.id }
        if (id == null) ready.complete(Unit) else viewModelScope.launch { open(id); ready.complete(Unit) }
    }
    private var resumed = false

    /** The screen's name for each photo it handed over, and what it became in the draft. */
    val origin = mutableStateMapOf<String, StagedMedia>()
    private val inOrder = Mutex()

    /** [on] is a day chosen in the calendar. It keeps the time of day it is now. */
    fun begin(call: Boolean = false, on: LocalDate? = null, journalDay: LocalDate? = null) {
        leave(); origin.clear()
        val draft = MemoryDraft().let { d -> if (on == null) d else d.copy(eventDate = on.atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }
        val owner = journalDay?.let { com.peterish8.rosit.data.JournalRow(draft.id, it.toString(), System.currentTimeMillis(), ZoneId.systemDefault().id) }
        state = Create(draft.copy(journal = owner), call = call, dated = on != null)
        if (on != null) V2Store.chooseDay(getApplication(), draft.id, true)
        remember()
    }

    /** Save the selected target before opening the microphone, so a process death can recover it. */
    fun beginRecordingFor(memoryId: String, ready: () -> Unit) {
        begin()
        state = state.copy(draft = state.draft.copy(recordingTargetId = memoryId))
        val id = state.draft.id
        viewModelScope.launch {
            if (!store()) {
                if (state.draft.id == id && state.draft.recordingTargetId == memoryId)
                    state = state.copy(problem = "The recording could not be started safely. Your memory is still there.")
            } else if (state.draft.id == id && state.draft.recordingTargetId == memoryId) ready()
        }
    }

    /** The owner chose to keep a recovered recording as a separate memory. */
    suspend fun keepRecordingAsNew(): Boolean = disk.withLock {
        val target = state.draft.recordingTargetId ?: return@withLock true
        try {
            if (!repo.clearRecordingTarget(state.draft.id, target)) return@withLock false
            state = state.copy(draft = state.draft.copy(recordingTargetId = null))
            true
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    }

    suspend fun open(id: String, stillActive: () -> Boolean = { true }): Boolean {
        val draft = runCatching { repo.recoveredDraftsWithMedia().firstOrNull { it.draft.id == id }?.draft }.getOrNull() ?: return false
        if (!stillActive()) return false
        val bucket = draft.bucketIds.firstOrNull()?.let { b -> repo.buckets().firstOrNull { it.id == b } }
        if (!stillActive()) return false
        leave(); origin.clear()
        val editable=if(draft.story==null && !draft.body.isNullOrBlank()) draft.copy(story=draft.body,body=null) else draft
        state = Create(editable, said = draft.transcript.orEmpty(), bucket = bucket, chosen = bucket != null, savedAt = System.currentTimeMillis(), dated = V2Store.chosenDay(getApplication(), id))
        remember()
        // Usually this was done at the start. It is tried again here if the phone was full then.
        if ((draft.journal?.started != null || draft.recordingTargetId != null) && draft.media.none { it.mimeType.startsWith(AUDIO) } && voiceWaiting()) {
            val sealed = withContext(Dispatchers.IO) { runCatching { WavFile(voiceFile(getApplication(), id)).use { } }.isSuccess }
            if (sealed) keepVoice()
            // The question about an added recording says this itself, so it is not said twice.
            if (state.voice == null && draft.recordingTargetId != null) calm()
        }
        val job = db.v2Dao().job(id)
        if (job?.state == LetterJobs.WORKING) await(id) else suggest()
        return true
    }
    private fun remember() { handle["draft"] = state.draft.id }
    /** There is sound on the phone for this draft that could not be put into it yet. */
    fun voiceWaiting() = voiceFile(getApplication(), state.draft.id).let { it !in LiveVoices && it.length() >= WavFile.HEADER + 2 }

    private fun set(now: Boolean = false, change: (Create) -> Create) {
        state = change(state)
        autosave?.cancel()
        autosave = viewModelScope.launch { if (!now) delay(350); store() }
    }

    /** Returns false, with a message on screen, when the phone would not take it. */
    suspend fun store(): Boolean = disk.withLock {
        val s = state
        // While a letter is being written the draft belongs to the job.
        if (s.kept || writing?.isActive == true) return true
        try {
            withContext(NonCancellable) {
                val draft = s.draft.copy(transcript = s.said.ifBlank { null }, bucketIds = setOfNotNull(s.bucket?.id))
                if (s.empty && s.said.isBlank() && !(s.recording && s.draft.journal != null)) repo.deleteDraft(draft.id) else repo.saveDraft(draft)
                state = state.copy(draft = state.draft.copy(transcript = draft.transcript), savedAt = System.currentTimeMillis())
            }
            true
        } catch (e: Exception) { state = state.copy(problem = plainProblem(e)); false }
    }
    fun flush() { if (state.recording) hold(true); autosave?.cancel(); viewModelScope.launch(NonCancellable) { store() } }
    fun calm() { state = state.copy(problem = null) }

    /* ---------- photos ---------- */
    fun add(uris: List<Uri>, keys: List<String> = uris.map(Uri::toString)) {
        val room = MOST_PHOTOS - state.photos.size - state.adding
        if (uris.size > room) state = state.copy(problem = "One memory holds $MOST_PHOTOS photos. The first ${maxOf(0, room)} were added.")
        uris.take(maxOf(0, room)).forEachIndexed { i, uri -> stage(uri, null, keys[i]) }
    }
    fun add(file: File, key: String = file.name) { if (state.photos.size+state.adding < MOST_PHOTOS) stage(Uri.fromFile(file), file, key) else { file.discard(); state = state.copy(problem = "One memory holds $MOST_PHOTOS photos.") } }

    private fun stage(uri: Uri, temporary: File?, key: String) = viewModelScope.launch {
        val into = state.draft.id
        state = state.copy(adding = state.adding + 1)
        // One at a time, so the photos stay in the order they were picked.
        inOrder.withLock { try {
            val item = media.stage(getApplication<Application>().contentResolver, uri, temporary?.let { "image/jpeg" })
            val file = media.stagedFile(item.stagingId)
            if (!item.mimeType.startsWith("image/") || !opens(file)) { file.discard(); error("Unsupported media type") }
            val same = state.draft.media.firstOrNull { it.sha256 == item.sha256 }
            if (state.draft.id != into) file.discard()
            else if (same != null) { file.discard(); origin[key] = same }
            else {
                origin[key] = item
                val taken = if (state.photos.isEmpty() && temporary == null) takenAt(file)?.takeIf { at -> !state.dated || dayOf(at) == dayOf(state.draft.eventDate) } else null
                set(now = true) { it.copy(draft = it.draft.copy(media = it.draft.media + item, eventDate = taken ?: it.draft.eventDate)) }
                suggest()
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { state = state.copy(problem = plainProblem(e)) } finally {
            temporary?.discard()
            if (state.draft.id == into) state = state.copy(adding = state.adding - 1)
        } }
    }
    /**
     * Clips are copied one at a time and each is in the draft as soon as it is whole, so a failure or a
     * closed screen keeps the ones already there. [into] is the draft the picker was opened for.
     */
    fun addVideos(uris: List<Uri>, into: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            // Android may have closed Rosit behind the picker: wait for the same draft to come back.
            if (handle.get<String>("draft") != null) ready.await()
            val draft = into ?: state.draft.id
            if (state.draft.id != draft) { state = state.copy(problem = "That memory is no longer open. Pick the video again."); return@launch }
            state = state.copy(adding = state.adding + uris.size)
            var failed: String? = null
            inOrder.withLock { for (uri in uris) try {
                val item = media.stageVideo(getApplication<Application>().contentResolver, uri)
                if (state.draft.id != draft || state.draft.media.any { it.sha256 == item.sha256 }) media.discardStage(item.stagingId)
                else set(now = true) { it.copy(draft = it.draft.copy(media = it.draft.media + item)) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = plainProblem(e) } finally {
                if (state.draft.id == draft) state = state.copy(adding = state.adding - 1)
            } }
            failed?.let { state = state.copy(problem = it) }
        }
    }
    fun drop(item: StagedMedia) {
        val wasFirstPhoto = state.photos.firstOrNull() == item
        set { it.copy(draft = it.draft.copy(media = it.draft.media - item)) }
        if (wasFirstPhoto) suggest()
    }
    fun putBack(item: StagedMedia, at: Int) {
        val firstPhotoChanged = at <= 0 || state.photos.isEmpty()
        set { s -> s.copy(draft = s.draft.copy(media = s.draft.media.toMutableList().apply { if (item !in this) add(at.coerceIn(0, size), item) })) }
        if (firstPhotoChanged) suggest()
    }
    fun file(item: StagedMedia): File = media.stagedFile(item.stagingId)

    /* ---------- talking ---------- */
    fun talk() {
        if (state.recording) return
        capture?.abandon()
        level = 0f; seconds = 0f
        state = state.copy(said = "", forming = "", recording = true, held = false, problem = null)
        val file = voiceFile(getApplication(), state.draft.id)
        // One that could not be put into the draft is set aside. The next start brings it back as a draft of its own.
        if (file.length() < WavFile.HEADER + 2 || !file.renameTo(voiceFile(getApplication(), newId()))) file.discard()
        letGo(); LiveVoices.hold(file); holding = file
        capture = VoiceCapture(getApplication(), file,
            onWords = { settled, forming -> if (state.recording || state.finishing) { val fresh = settled != state.said; state = state.copy(said = settled, forming = forming); if (fresh) set { it } } },
            onLevel = { l, s -> level = l; if (s >= 0) seconds = s },
            onStopped = { text ->
                if (state.recording && !state.finishing) {
                    state = state.copy(problem = text)
                    doneTalking { }
                }
            })
        try {
            capture!!.start()
            state.draft.journal?.let { row ->
                state = state.copy(draft = state.draft.copy(journal = row.copy(started = System.currentTimeMillis(), ended = null)))
                set(now = true) { it }
            }
        } catch (e: Exception) { capture = null; letGo(); state = state.copy(recording = false, problem = "The microphone is busy or not available. You can write it instead.") }
    }
    /** The recording is this model's until it is in the draft, also after the microphone has closed. */
    private var holding: File? = null
    private fun letGo() { holding?.let(LiveVoices::release); holding = null }
    /** Words came out of the last recording, but the phone stopped listening before it ended. */
    var cut = false; private set
    fun hold(value: Boolean) { capture?.pause(value); state = state.copy(held = value) }

    /** The voice is safely in the draft before [then] runs. */
    fun doneTalking(then: (heard: Boolean) -> Unit) {
        if (state.finishing) return
        state = state.copy(finishing = true)
        state.draft.journal?.takeIf { state.recording }?.let { row ->
            state = state.copy(draft = state.draft.copy(journal = row.copy(ended = System.currentTimeMillis())))
        }
        val current = capture; cut = false
        val finish: (String) -> Unit = { words ->
            cut = current?.cut == true; capture = null
            viewModelScope.launch {
                state = state.copy(recording = false, held = false, said = words.trim().ifBlank { state.said }, forming = "")
                keepVoice(); letGo()
                store()
                state = state.copy(finishing = false)
                then(state.said.isNotBlank())
            }
        }
        if (current == null) finish(state.said) else current.stop(finish)
    }

    private suspend fun keepVoice() {
        val id = state.draft.id
        val file = voiceFile(getApplication(), id)
        // Keep every non-empty PCM fragment. A stop, crash or low-storage event can leave
        // less than half a second, but that is still the owner's recording to decide about.
        if (file.length() < WavFile.HEADER + 2) { file.discard(); return }
        try {
            val item = media.stage(getApplication<Application>().contentResolver, Uri.fromFile(file), "audio/wav")
            // Another draft was opened meanwhile. The file stays, and goes into its own draft at the next start.
            if (state.draft.id != id) { media.discardStage(item.stagingId); return }
            val saved = state.draft.copy(sourceText = null, media = state.draft.media.filterNot { it.mimeType.startsWith(AUDIO) } + item)
            repo.saveDraft(saved.copy(transcript = state.said.ifBlank { null }))
            state = state.copy(draft = saved)
            file.discard()
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            // What goes wrong with a photo has its own words, and none of them are true of a voice.
            state = state.copy(problem = plainProblem(e).takeIf { it.startsWith("Your phone is full") } ?: "The recording is still on this phone, but it could not be put into the draft yet.")
        }
    }

    /* ---------- the letter ---------- */
    fun write(voice: Int, online: Boolean = false, then: () -> Unit = {}) {
        if (writes) return
        starting = true
        state = state.copy(slow = false, draft = state.draft.copy(title = null, story = null))
        viewModelScope.launch {
            val id = state.draft.id
            try {
                autosave?.cancel()
                if (!store()) return@launch
                try { LetterJobs.start(getApplication(), id, voice, online) } catch (e: Exception) {
                    state = state.copy(problem = "Could not write the letter. Your words are in Drafts.")
                    return@launch
                }
                await(id)
            } finally { starting = false }
            writing?.join()
            if (state.draft.id == id) then()
        }
    }

    private fun await(id: String) {
        writing = viewModelScope.launch {
            val slow = launch { delay(LetterJobs.SLOW_AFTER_MS); if (state.draft.id == id) state = state.copy(slow = true) }
            val job = db.v2Dao().watchJobs().first { all -> all.none { it.draftId == id && it.state == LetterJobs.WORKING } }.firstOrNull { it.draftId == id }
            slow.cancel()
            if (state.draft.id != id) return@launch
            val written = repo.recoveredDraftsWithMedia().firstOrNull { it.draft.id == id }?.draft
            state = if (written?.story != null) state.copy(slow = false, draft = state.draft.copy(title = written.title, story = written.story))
            else plainLetter(state.said, job?.voice ?: 0).let { state.copy(slow = false, problem = job?.message, draft = state.draft.copy(title = it.title.ifBlank { null }, story = it.body.ifBlank { null })) }
        }
        viewModelScope.launch { writing?.join(); if (state.draft.id == id && !state.saving && !state.kept) { store(); suggest() } }
    }
    /** The phone's second listening only counts when it brings more. Rosit's own is the better one, unless most of it went missing. */
    private fun fuller(words: String, live: String) = words.length > if (Hearing.of(getApplication()) is OwnHearing) live.length * 6 / 10 else live.length
    fun acceptTranscript(id: String, stagingId: String, words: String, whole: Boolean = false): Boolean {
        if(state.draft.id != id || state.voice?.stagingId != stagingId || state.said.isNotBlank() && !(whole && fuller(words, state.said)) ||
            state.recording || state.finishing || state.saving || state.kept || !state.draft.story.isNullOrBlank()) return false
        set(now=true) { it.copy(said=words) }
        return true
    }

    private data class Words(val title: String?, val story: String?)
    private val before = ArrayDeque<Words>()
    private val after = ArrayDeque<Words>()
    private var lastEdit = 0L
    private var editedTitle = false
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private fun words() = Words(state.draft.title, state.draft.story)
    private fun applyWords(next: Words) {
        canUndo = before.isNotEmpty()
        canRedo = after.isNotEmpty()
        set { it.copy(draft = it.draft.copy(title = next.title, story = next.story)) }
    }
    fun preserveTypedSource(text: String) {
        if (state.said.isNotBlank() || state.draft.sourceText != null || text.isBlank()) return
        set { it.copy(draft = it.draft.copy(sourceText = text)) }
    }
    fun undoWords() {
        if (before.isEmpty() || state.saving || state.kept) return
        after.addLast(words()); lastEdit = 0L
        applyWords(before.removeLast())
    }
    fun redoWords() {
        if (after.isEmpty() || state.saving || state.kept) return
        before.addLast(words()); lastEdit = 0L
        applyWords(after.removeLast())
    }
    fun edit(title: String = state.draft.title.orEmpty(), letter: String = state.draft.story.orEmpty()) {
        if (state.saving || state.kept) return
        val old = words()
        val next = Words(title.ifEmpty { null }, letter.ifEmpty { null })
        if (old == next) return
        val now = android.os.SystemClock.elapsedRealtime()
        val titleChange = old.title != next.title
        val delta = if (titleChange) title.length - old.title.orEmpty().length else letter.length - old.story.orEmpty().length
        // Keep a run of typing together. Pasting and replacing a letter get their own step.
        val typing = kotlin.math.abs(delta) == 1
        if (!typing || before.isEmpty() || editedTitle != titleChange || lastEdit == 0L || now - lastEdit > 800) {
            if (before.size >= 30) before.removeFirst()
            before.addLast(old)
        }
        editedTitle = titleChange
        lastEdit = if (typing) now else 0L
        after.clear()
        applyWords(next)
    }

    /* ---------- where it goes ---------- */
    fun choose(bucket: BucketEntity?, name: String?) = set { it.copy(bucket = bucket, newBucket = name?.ifBlank { null }, chosen = true) }

    /** The selected photo and bounded local context leave the phone only after this action. */
    fun suggestWithCloud() {
        val photo = state.photos.firstOrNull() ?: return
        if (state.visionBusy) return
        val id = state.draft.id
        val sha = photo.sha256
        state = state.copy(visionBusy = true, visionError = false, visionLabels = emptyList(), chosen = false)
        viewModelScope.launch {
            val result = try {
                cloudVisionSuggestion(getApplication(), file(photo), repo.buckets(), repo.timeline())
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (state.draft.id != id) return@launch
            if (state.photos.firstOrNull()?.sha256 != sha) {
                state = state.copy(visionBusy = false)
                return@launch
            }
            if (result == null) {
                state = state.copy(visionBusy = false, visionError = true)
                suggest()
                return@launch
            }
            if (state.chosen) {
                state = state.copy(visionBusy = false, visionLabels = result.labels)
                return@launch
            }
            val buckets = repo.buckets()
            val match = result.bucketId?.let { selected -> buckets.firstOrNull { it.id == selected } }
                ?: result.newBucketName?.let { name -> buckets.firstOrNull { it.name.equals(name, true) } }
            state = state.copy(visionBusy = false, visionError = false, visionLabels = result.labels, chosen = true,
                bucket = match, newBucket = if (match == null) result.newBucketName else null)
        }
    }

    var captureOnly=false
        set(value) { field=value; handle["captureOnly"]=value }
    private var labels: Pair<String, List<String>>? = null
    private fun suggest() = viewModelScope.launch {
        if (captureOnly || state.chosen || state.visionBusy) return@launch
        val id = state.draft.id
        val seen = state.photos.firstOrNull()?.let { p -> labels?.takeIf { it.first == p.sha256 }?.second ?: labelsOf(getApplication(), file(p)).also { labels = p.sha256 to it } }.orEmpty()
        val words = listOf(state.said, state.draft.story.orEmpty()).joinToString(" ")
        val found = runCatching { withContext(Dispatchers.Default) { guessBucket(words, seen, repo.buckets(), repo.timeline()) } }.getOrNull()
        if (state.chosen || state.visionBusy || state.draft.id != id) return@launch
        state = state.copy(bucket = found, newBucket = if (found == null) newBucketName(seen)?.takeIf { n -> repo.buckets().none { it.name.equals(n, true) } } else null)
    }

    /** Says "kept" only after the memory is really in the library. */
    fun attachRecording(memory: String, done: (Boolean) -> Unit) {
        if (state.draft.recordingTargetId != memory) { done(false); return }
        val draft = state.draft.copy(transcript = state.said.ifBlank { null })
        val voice = state.voice
        if (voice == null || state.saving) { done(false); return }
        state = state.copy(saving = true)
        autosave?.cancel()
        viewModelScope.launch {
            val saved = disk.withLock {
                try {
                    repo.addMedia(memory, listOf(voice), voiceDraft = draft)
                    state = state.copy(kept = true)
                    true
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { false }
            }
            if (saved) {
                handle.remove<String>("draft")
                runCatching { LibraryFolderBackup.schedule(getApplication()) }
            }
            state = state.copy(saving = false, kept = saved)
            done(saved)
        }
    }

    fun keep(done: (String) -> Unit) {
        if (state.draft.recordingTargetId != null) { state = state.copy(problem = "Choose where to keep this recording first."); return }
        if (state.kept || state.saving || state.adding>0 || writing?.isActive==true) return
        state = state.copy(saving = true, problem = null)
        viewModelScope.launch {
            try {
                autosave?.cancel()
                if (!store()) { state = state.copy(saving = false); return@launch }
                val into = state.bucket ?: state.newBucket?.let { name -> repo.buckets().find { it.name.equals(name.trim(),true) } ?: repo.createBucket(name) }
                val original = if (state.said.isBlank()) state.draft.sourceText ?: state.draft.story?.takeIf { it.isNotBlank() } else null
                val receipt = repo.save(state.draft.copy(sourceText = original, transcript = state.said.ifBlank { null }, bucketIds = setOfNotNull(into?.id)))
                state = state.copy(kept = true, saving = false)
                runCatching { LetterJobs.forget(getApplication(), state.draft.id) }
                handle.remove<String>("draft")
                V2Store.chooseDay(getApplication(), state.draft.id, false)
                runCatching { LibraryFolderBackup.schedule(getApplication()) }
                done(receipt.memoryId)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { state = state.copy(saving = false, problem = plainProblem(e)) }
        }
    }

    /** Leaves the screen; whatever was made stays in Drafts. */
    fun saveDraft(done: (saved: Boolean) -> Unit) {
        viewModelScope.launch {
            if (state.recording) { val wait = CompletableDeferred<Unit>(); doneTalking { wait.complete(Unit) }; withTimeoutOrNull(4_000) { wait.await() } }
            // What is still being copied belongs in this draft, so leaving waits for it.
            if (state.adding > 0) inOrder.withLock { }
            autosave?.cancel()
            if (store()) { val had = !state.empty; if (!had) V2Store.chooseDay(getApplication(), state.draft.id, false); begin(); handle.remove<String>("draft"); done(had) }
        }
    }
    private fun leave() {
        before.clear(); after.clear(); lastEdit = 0L; canUndo = false; canRedo = false
        capture?.abandon(); capture = null; letGo(); autosave?.cancel(); writing?.cancel(); level = 0f; seconds = 0f }
    override fun onCleared() { capture?.abandon(); letGo() }
}

internal fun opens(file: File): Boolean {
    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, o)
    return o.outWidth > 0
}

private fun dayOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

/** The day a photo was taken, so an old photo lands on its own day. */
internal fun takenAt(file: File): Long? = runCatching {
    val text = ExifInterface(file.path).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: return null
    SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(text)?.time?.takeIf { it in 1..System.currentTimeMillis() }
}.getOrNull()

/** What ML Kit sees, on the phone. An empty answer is fine: it only helps to pick a bucket. */
private suspend fun labelsOf(context: Context, file: File): List<String> = withTimeoutOrNull(6_000) {
    val answer = CompletableDeferred<List<String>>()
    runCatching {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, Uri.fromFile(file)) }
        val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.65f).build())
        labeler.process(image).addOnCompleteListener { task -> answer.complete(if (task.isSuccessful) task.result.map { it.text } else emptyList()); labeler.close() }
    }.onFailure { answer.complete(emptyList()) }
    answer.await()
}.orEmpty()

internal fun voiceFile(context: Context, draftId: String) = File(context.filesDir, "rosit-voice/$draftId.wav")

/**
 * A voice left behind by a crash or a dead battery goes back into its draft, however short ago that was.
 * One that is still being recorded is never touched, and one that can not be put away now stays for the next start.
 */
internal suspend fun recoverVoices(context: Context) {
    val repo = RositData.repository(context)
    val media = PrivateMediaStore(context)
    File(context.filesDir, "rosit-voice").listFiles { f -> f.extension == "wav" }.orEmpty().forEach { file ->
        if (file in LiveVoices) return@forEach
        // A short interrupted clip is incomplete, not disposable. Preserve it in Drafts
        // whenever it contains at least one complete 16-bit sample.
        if (file.length() < WavFile.HEADER + 2) { file.discard(); return@forEach }
        LiveVoices.hold(file)
        try {
            val at = file.lastModified()
            WavFile(file).close()
            val item = media.stage(context.contentResolver, Uri.fromFile(file), "audio/wav")
            // What was already kept has its name taken, so its leftover sound gets a draft of its own.
            val id = file.nameWithoutExtension.takeIf { repo.memory(it) == null } ?: newId()
            val old = repo.recoveredDraftsWithMedia().firstOrNull { it.draft.id == id }?.draft ?: MemoryDraft(id = id, eventDate = at)
            repo.saveDraft(old.copy(media = old.media.filterNot { it.mimeType.startsWith(AUDIO) } + item))
            file.discard()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { } finally { LiveVoices.release(file) }
    }
}

