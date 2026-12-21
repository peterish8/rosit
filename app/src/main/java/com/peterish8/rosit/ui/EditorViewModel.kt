package com.peterish8.rosit.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.peterish8.rosit.data.AssetRecord
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.PersonEntity
import com.peterish8.rosit.data.SaveReceipt
import com.peterish8.rosit.data.StagedMedia
import com.peterish8.rosit.data.TagEntity
import com.peterish8.rosit.features.craft.MAX_QUICK_PHOTOS
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EditorState(
    val loading: Boolean = true,
    val title: String = "",
    val body: String = "",
    val story: String = "",
    val transcript: String = "",
    val eventDate: Long = System.currentTimeMillis(),
    val favorite: Boolean = false,
    val bucketIds: Set<String> = emptySet(),
    val personIds: Set<String> = emptySet(),
    val tagIds: Set<String> = emptySet(),
    val media: List<StagedMedia> = emptyList(),
    val existing: List<AssetRecord> = emptyList(),
    val importing: Boolean = false,
    val saving: Boolean = false,
    val recording: Boolean = false,
    val recordingSeconds: Int = 0,
    val level: Int = 0,
    val message: String? = null,
) {
    val hasContent: Boolean
        get() = title.isNotBlank() || body.isNotBlank() || story.isNotBlank() || media.isNotEmpty() || existing.isNotEmpty()
    val canSave: Boolean get() = !loading && !saving && !importing && !recording && hasContent
}

/** Draft ids of unsaved edits to an existing memory, kept apart from new-memory drafts. */
const val EDIT_DRAFT_PREFIX = "edit-"

class EditorViewModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val services = Services(application)
    private val recorder = AudioRecorder(application)
    private val writeLock = Mutex()
    private var autosave: Job? = null
    private var ticker: Job? = null
    private var opened = false
    private var finished = false
    private var originalBuckets = emptySet<String>()
    private var memoryId: String? = null

    var state by mutableStateOf(EditorState())
        private set
    var buckets by mutableStateOf(emptyList<BucketEntity>())
        private set
    var people by mutableStateOf(emptyList<PersonEntity>())
        private set
    var tags by mutableStateOf(emptyList<TagEntity>())
        private set

    private var draftId: String
        get() = handle.get<String>("draftId") ?: UUID.randomUUID().toString().also { handle["draftId"] = it }
        set(value) { handle["draftId"] = value }
    private var saveKey: String
        get() = handle.get<String>("saveKey") ?: UUID.randomUUID().toString().also { handle["saveKey"] = it }
        set(value) { handle["saveKey"] = value }

    val isEdit: Boolean get() = memoryId != null

    /** A tile capture can only see its own newly created photos and caption. */
    fun openFreshCapture() {
        if (opened) return
        opened = true
        draftId = UUID.randomUUID().toString()
        saveKey = UUID.randomUUID().toString()
        state = EditorState(loading = false)
    }

    /** Keep an unfinished capture before leaving the capture-only activity. */
    fun closeFreshCapture(onClosed: () -> Unit) {
        autosave?.cancel()
        viewModelScope.launch {
            state = state.copy(message = null)
            persistDraft()
            if (state.message == null) onClosed()
        }
    }

    /**
     * @param resumeLatest first run only: pick up the newest unfinished draft after a relaunch.
     */
    fun open(memory: String? = null, draft: String? = null, bucket: String? = null, resumeLatest: Boolean = false) {
        if (opened) return
        opened = true
        memoryId = memory?.takeIf { it.isNotBlank() }
        viewModelScope.launch {
            guard("This draft couldn’t be opened.") {
                reloadChoices()
                var next = EditorState(loading = false, bucketIds = setOfNotNull(bucket?.takeIf { it.isNotBlank() }))
                val record = memoryId?.let { services.repo.memory(it) }
                if (record != null) {
                    draftId = EDIT_DRAFT_PREFIX + record.id
                    originalBuckets = record.buckets.toSet()
                    next = EditorState(
                        loading = false,
                        title = record.title.orEmpty(),
                        body = record.body.orEmpty(),
                        story = record.story.orEmpty(),
                        transcript = record.transcript.orEmpty(),
                        eventDate = record.eventDate,
                        favorite = record.favorite,
                        bucketIds = originalBuckets,
                        personIds = record.people.map { it.id }.toSet(),
                        tagIds = record.tags.map { it.id }.toSet(),
                        existing = record.assets,
                    )
                }
                val drafts = services.repo.recoveredDraftsWithMedia()
                val wanted = draft?.takeIf { it.isNotBlank() } ?: handle.get<String>("draftId")
                val recovered = drafts.firstOrNull { it.draft.id == wanted }
                    ?: if (resumeLatest) drafts.firstOrNull { !it.draft.id.startsWith(EDIT_DRAFT_PREFIX) } else null
                if (recovered != null) {
                    val saved = recovered.draft
                    draftId = saved.id
                    saveKey = saved.clientSaveId
                    val usable = saved.media.filter { services.media.stagedFile(it.stagingId).isFile }
                    next = next.copy(
                        title = saved.title.orEmpty(),
                        body = saved.body.orEmpty(),
                        story = saved.story.orEmpty(),
                        transcript = saved.transcript.orEmpty(),
                        eventDate = saved.eventDate,
                        favorite = saved.favorite,
                        bucketIds = saved.bucketIds,
                        personIds = saved.personIds,
                        tagIds = saved.tagIds,
                        media = usable,
                        message = if (usable.size < saved.media.size) "Some items are no longer available. Please add them again." else null,
                    )
                }
                state = next
            }
            if (state.loading) state = state.copy(loading = false)
        }
    }

    private suspend fun reloadChoices() {
        buckets = services.repo.buckets()
        people = services.repo.people()
        tags = services.repo.tags()
    }

    fun edit(change: (EditorState) -> EditorState) {
        state = change(state).copy(message = null)
        autosave?.cancel()
        autosave = viewModelScope.launch { delay(500); persistDraft() }
    }

    /** Writes the draft now; used by autosave and when the screen is stopped. */
    fun flush() {
        autosave?.cancel()
        viewModelScope.launch { persistDraft() }
    }

    private fun toDraft(s: EditorState, id: String) = MemoryDraft(
        id = id,
        clientSaveId = saveKey,
        title = s.title.trim().ifEmpty { null },
        body = s.body.ifBlank { null },
        story = s.story.ifBlank { null },
        transcript = s.transcript.ifBlank { null },
        eventDate = s.eventDate,
        favorite = s.favorite,
        personIds = s.personIds,
        tagIds = s.tagIds,
        bucketIds = s.bucketIds,
        media = s.media,
    )

    private suspend fun persistDraft() = withContext(NonCancellable) {
        writeLock.withLock {
            val s = state
            if (finished || s.loading) return@withLock
            guard("Your draft couldn’t be saved yet. Keep this screen open and try again.") {
                if (s.hasContent) services.repo.saveDraft(toDraft(s, draftId)) else services.repo.deleteDraft(draftId)
            }
        }
    }

    fun addMedia(uris: List<Uri>) {
        if (uris.isEmpty()) return
        state = state.copy(importing = true, message = null)
        viewModelScope.launch {
            var failed = 0
            uris.forEach { uri ->
                try {
                    val staged = services.media.stage(getApplication<Application>().contentResolver, uri)
                    val known = state.media.any { it.sha256 == staged.sha256 } || state.existing.any { it.sha256 == staged.sha256 }
                    if (known) services.media.discardStage(staged.stagingId) else state = state.copy(media = state.media + staged)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed++
                }
            }
            persistDraft()
            state = state.copy(
                importing = false,
                message = if (failed > 0) "$failed item(s) couldn’t be added. Choose them again." else null,
            )
        }
    }

    /** Moves a camera temp file through the same validated staging path as other media. */
    fun addCameraPhoto(file: java.io.File) {
        if (state.importing || state.saving || state.media.size >= MAX_QUICK_PHOTOS) {
            file.delete()
            return
        }
        state = state.copy(importing = true, message = null)
        viewModelScope.launch {
            try {
                // The camera can finish before a freshly opened draft has loaded.
                while (state.loading) delay(20)
                val staged = services.media.stage(getApplication<Application>().contentResolver, Uri.fromFile(file), "image/jpeg")
                state = state.copy(media = state.media + staged)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = state.copy(message = "That photo couldn’t be kept. Check free space and try again.")
            } finally {
                file.delete()
            }
            persistDraft()
            state = state.copy(importing = false)
        }
    }

    fun removeMedia(item: StagedMedia) {
        edit { it.copy(media = it.media - item) }
        services.media.discardStage(item.stagingId)
    }

    fun startRecording() {
        if (recorder.isRecording) return
        try {
            recorder.start()
        } catch (_: Exception) {
            state = state.copy(message = "Recording isn’t available right now. You can write a note or add a photo.")
            return
        }
        state = state.copy(recording = true, recordingSeconds = 0, message = null)
        ticker = viewModelScope.launch {
            var ticks = 0
            while (recorder.isRecording) {
                delay(200)
                ticks++
                state = state.copy(recordingSeconds = ticks / 5, level = recorder.level)
                if (ticks >= MAX_RECORDING_SECONDS * 5) stopRecording()
            }
        }
    }

    fun stopRecording() {
        if (!recorder.isRecording) return
        ticker?.cancel()
        val file = recorder.stop()
        state = state.copy(recording = false, level = 0, importing = file != null)
        if (file == null) {
            state = state.copy(message = "That recording was too short. Try again.")
            return
        }
        viewModelScope.launch {
            try {
                val staged = services.media.stage(getApplication<Application>().contentResolver, Uri.fromFile(file), "audio/mp4")
                state = state.copy(media = state.media + staged)
                file.delete()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                state = state.copy(message = "The recording couldn’t be kept. Check free space and try again.")
            }
            persistDraft()
            state = state.copy(importing = false)
        }
    }

    fun createBucket(name: String) = create(name) { val b = services.repo.createBucket(it); edit { s -> s.copy(bucketIds = s.bucketIds + b.id) } }
    fun createPerson(name: String) = create(name) { val p = services.repo.createPerson(it); edit { s -> s.copy(personIds = s.personIds + p.id) } }
    fun createTag(name: String) = create(name) { val t = services.repo.createTag(it); edit { s -> s.copy(tagIds = s.tagIds + t.id) } }

    private fun create(name: String, block: suspend (String) -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch { guard("That couldn’t be added.") { block(name); reloadChoices() } }
    }

    /** [onSaved] runs only after the memory is durably stored. A retry reuses the same save key. */
    fun save(firstRun: Boolean = false, onSaved: (SaveReceipt) -> Unit) {
        if (!state.canSave) return
        autosave?.cancel()
        state = state.copy(saving = true, message = null)
        viewModelScope.launch {
            var receipt: SaveReceipt? = null
            writeLock.withLock {
                guard("This memory couldn’t be saved. Your input is still here. Try again.") {
                    val existing = memoryId
                    receipt = if (existing != null) {
                        services.repo.editMemory(toDraft(state, existing))
                        (state.bucketIds - originalBuckets).forEach { services.repo.addToBucket(existing, it) }
                        (originalBuckets - state.bucketIds).forEach { services.repo.removeFromBucket(existing, it) }
                        services.repo.deleteDraft(draftId)
                        SaveReceipt(existing, System.currentTimeMillis())
                    } else {
                        val draft = toDraft(state, draftId)
                        if (firstRun) services.repo.saveFirstMemory(draft, services.preferences) else services.repo.save(draft)
                    }
                    finished = true
                }
            }
            state = state.copy(saving = false)
            receipt?.let(onSaved)
        }
    }

    fun discard(onDone: () -> Unit) {
        if (state.saving || state.importing || state.recording) return
        autosave?.cancel()
        state = state.copy(saving = true, message = null)
        viewModelScope.launch {
            var removed = false
            writeLock.withLock {
                guard("The draft couldn't be removed. Your input is still here. Try again.") {
                    services.repo.deleteDraft(draftId)
                    finished = true
                    removed = true
                    state.media.forEach { services.media.discardStage(it.stagingId) }
                }
            }
            state = state.copy(saving = false)
            if (removed) onDone()
        }
    }

    private suspend fun guard(message: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state = state.copy(message = message)
        }
    }

    override fun onCleared() {
        recorder.stop()?.delete()
    }

    private companion object {
        const val MAX_RECORDING_SECONDS = 10 * 60
    }
}
