package com.peterish8.rosit.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.RecoveredDraft
import com.peterish8.rosit.data.ResurfacingExclusionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val memories: List<MemoryRecord> = emptyList(),
    val trash: List<MemoryRecord> = emptyList(),
    val buckets: List<BucketEntity> = emptyList(),
    val drafts: List<RecoveredDraft> = emptyList(),
    val pendingImports: Int = 0,
    val name: String = "",
    val interests: Set<String> = emptySet(),
    val theme: String = "system",
    val holdHintDismissed: Boolean = false,
    val message: String? = null,
) {
    fun memoriesIn(bucketId: String) = memories.filter { bucketId in it.buckets }
}

/** Immutable snapshot of the library, reloaded whenever any storage table changes. */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val services = Services(application)
    private val mutable = MutableStateFlow(LibraryState())
    val state = mutable.asStateFlow()
    private val retry = MutableSharedFlow<Unit>(1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        retry.tryEmit(Unit)
        viewModelScope.launch {
            val changes = services.db.invalidationTracker.createFlow(
                "memories", "assets", "memory_assets", "buckets", "memory_buckets", "people", "tags",
                "memory_people", "memory_tags", "drafts", "import_items", "settings",
                emitInitialState = false,
            )
            merge(changes, retry).collectLatest { load() }
        }
        viewModelScope.launch { runCatching { services.repo.reconcileMedia() } }
    }

    private suspend fun load() {
        try {
            val memories = services.repo.timeline()
            val trash = services.repo.trash()
            val buckets = services.repo.buckets()
            val drafts = services.repo.recoveredDraftsWithMedia()
            val pending = services.share.incompleteImports().sumOf { (_, items) -> items.count { it.state != "saved" } }
            val name = services.setting(SettingKeys.NAME).orEmpty()
            val interests = services.setting(SettingKeys.INTERESTS).orEmpty().split('|').filter { it.isNotBlank() }.toSet()
            val theme = services.setting(SettingKeys.THEME) ?: "system"
            val hint = services.setting(SettingKeys.HOLD_HINT) != null
            mutable.update {
                LibraryState(false, false, memories, trash, buckets, drafts, pending, name, interests, theme, hint, it.message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            mutable.update { it.copy(loading = false, loadFailed = true) }
        }
    }

    fun reload() {
        retry.tryEmit(Unit)
    }

    fun dismissMessage() = mutable.update { it.copy(message = null) }

    /** [onDone] reports true only after the change is durably stored. */
    private fun act(failure: String, success: String? = null, onDone: (Boolean) -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                mutable.update { it.copy(message = success) }
                onDone(true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutable.update { it.copy(message = failure) }
                onDone(false)
            }
        }
    }

    fun setFavorite(id: String, value: Boolean) = act("Favourite couldn’t be changed.") { services.repo.setFavorite(id, value) }
    fun moveToTrash(id: String) = act("That couldn’t be moved to Trash.", "Moved to Trash") { services.repo.moveToTrash(id) }
    fun restore(id: String) = act("That couldn’t be restored.", "Restored") { services.repo.restore(id) }
    fun deleteForever(id: String) = act("That couldn’t be deleted.", "Deleted permanently") { services.repo.permanentlyDelete(id) }

    /** Adds the user-confirmed story without touching media, buckets or other fields. */
    fun saveStory(memory: MemoryRecord, story: String) = act("The story couldn’t be saved. Try again.", "Story saved") {
        services.repo.editMemory(
            MemoryDraft(
                id = memory.id,
                title = memory.title,
                body = memory.body,
                story = story.ifBlank { null },
                transcript = memory.transcript,
                eventDate = memory.eventDate,
                favorite = memory.favorite,
                personIds = memory.people.map { it.id }.toSet(),
                tagIds = memory.tags.map { it.id }.toSet(),
            ),
        )
    }

    fun createBucket(name: String, color: Int, pinned: Boolean, onCreated: (String) -> Unit = {}) = act("The bucket couldn’t be created.") {
        val bucket = services.repo.createBucket(name, color)
        if (pinned) services.repo.updateBucket(bucket.id, bucket.name, color, bucket.coverAssetId, true)
        onCreated(bucket.id)
    }

    fun fileInBuckets(ids: Set<String>, add: Set<String>, remove: Set<String>, onDone: (Boolean) -> Unit) =
        act("Those couldn’t be filed. Nothing changed.", filedMessage(ids.size, add, remove), onDone) {
            services.repo.fileInBuckets(ids, add, remove)
        }

    fun removeAllFromBucket(ids: Set<String>, bucket: String) =
        act("Those couldn’t be removed.", "Removed from bucket") { services.repo.fileInBuckets(ids, emptySet(), setOf(bucket)) }

    fun setFavorites(ids: Set<String>, value: Boolean) =
        act("Favourites couldn’t be changed.", if (value) "Added to favourites" else "Removed from favourites") {
            services.repo.setFavorite(ids, value)
        }

    fun moveAllToTrash(ids: Set<String>) =
        act("Those couldn’t be moved to Trash.", "Moved to Trash") { services.repo.moveToTrash(ids) }

    private fun filedMessage(count: Int, add: Set<String>, remove: Set<String>): String {
        val what = if (count == 1) "1 memory" else "$count memories"
        val buckets = state.value.buckets.filter { it.id in add }.joinToString { it.name }
        return when {
            buckets.isNotEmpty() -> "$what put in $buckets"
            remove.isNotEmpty() -> "$what taken out"
            else -> "Buckets unchanged"
        }
    }

    fun updateBucket(
        bucket: BucketEntity,
        name: String = bucket.name,
        color: Int = bucket.color,
        cover: String? = bucket.coverAssetId,
        pinned: Boolean = bucket.pinned,
    ) = act("The bucket couldn’t be changed. Names must be unique.") {
        services.repo.updateBucket(bucket.id, name, color, cover, pinned)
    }

    fun deleteBucket(id: String) = act("The bucket couldn’t be deleted.") { services.repo.deleteBucket(id) }
    fun setSetting(key: String, value: String) = act("That preference couldn’t be saved.") { services.setSetting(key, value) }

    /** Keeps this memory out of recaps and suggestions; it stays in the library. */
    fun hideFromResurfacing(id: String) = act("That couldn’t be kept out of suggestions.") {
        val store = ResurfacingExclusionStore(getApplication())
        val current = store.current()
        store.update(current.copy(memoryIds = current.memoryIds + id))
    }

    suspend fun search(query: String): List<MemoryRecord> = services.repo.search(query)
}
