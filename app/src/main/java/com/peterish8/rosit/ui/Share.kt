@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.ImportItemEntity
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositLoadingState
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTint
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ImportState(
    val working: Boolean = false,
    val saved: List<String> = emptyList(),
    val pending: List<ImportItemEntity> = emptyList(),
    val buckets: List<BucketEntity> = emptyList(),
    val filedIn: Set<String> = emptySet(),
    val message: String? = null,
)

/** Copies shared content into private storage and tracks what saved, what failed and what can retry. */
class ImportViewModel(application: Application, private val handle: SavedStateHandle) : AndroidViewModel(application) {
    private val services = Services(application)
    private val lock = Mutex()
    var state by mutableStateOf(ImportState())
        private set

    init {
        state = state.copy(saved = handle.get<ArrayList<String>>("saved").orEmpty())
        work { refresh() }
    }

    /** Runs immediately, before any unlock, while the temporary URI grant is still valid. */
    fun ingest(intent: Intent) {
        if (handle.get<Boolean>("ingested") == true) return
        handle["ingested"] = true
        work {
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain" && !text.isNullOrBlank()) {
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.take(200)
                val receipt = services.repo.save(
                    MemoryDraft(clientSaveId = "share-text:" + sha256(text), title = subject, body = text.take(MAX_TEXT)),
                )
                addSaved(listOf(receipt.memoryId))
            } else {
                val result = services.share.importIntent(intent)
                addSaved(result.savedMemoryIds)
            }
        }
    }

    fun retrySavedCopies() = work { addSaved(services.share.resumeStagedImports().savedMemoryIds) }

    fun reselect(batchId: String, ordinal: Int, uri: android.net.Uri) = work {
        addSaved(listOf(services.share.retryWithReselectedUri(batchId, ordinal, uri).memoryId))
    }

    /** Suggestions only: nothing is filed until a bucket is tapped. */
    fun fileInto(bucketId: String) = work {
        state.saved.forEach { services.repo.addToBucket(it, bucketId) }
        state = state.copy(filedIn = state.filedIn + bucketId)
    }

    private fun addSaved(ids: List<String>) {
        val all = (state.saved + ids).distinct()
        handle["saved"] = ArrayList(all)
        state = state.copy(saved = all)
    }

    private suspend fun refresh() {
        val pending = services.share.incompleteImports().flatMap { it.second }.filter { it.state != "saved" }
        val buckets = services.repo.buckets()
        val recent = services.repo.timeline().sortedByDescending { it.updatedAt }.flatMap { it.buckets }.distinct()
        val ordered = buckets.sortedWith(
            compareByDescending<BucketEntity> { it.pinned }.thenBy { recent.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } },
        )
        state = state.copy(pending = pending, buckets = ordered)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            lock.withLock {
                state = state.copy(working = true, message = null)
                var message: String? = null
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    message = "That couldn’t be saved. Items already saved are safe."
                }
                runCatching { refresh() }
                state = state.copy(working = false, message = message)
            }
        }
    }

    private fun sha256(text: String) =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MAX_TEXT = 100_000
    }
}

@Composable
fun ImportScreen(viewModel: ImportViewModel, doneLabel: String, onDone: () -> Unit) {
    val state = viewModel.state
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val key = target
        target = null
        if (uri != null && key != null) viewModel.reselect(key.substringBeforeLast('#'), key.substringAfterLast('#').toInt(), uri)
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        RositHeader("Shared items", RositTint.Utility, RositIcons.Share, info = InfoTopic.Imports)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
            if (state.working) RositLoadingState("Keeping your shared items")
            Text(
                when {
                    state.saved.isEmpty() && state.pending.isEmpty() && !state.working -> "Nothing is waiting."
                    state.pending.isEmpty() -> "${state.saved.size} saved to your scrapbook"
                    else -> "${state.saved.size} saved · ${state.pending.size} not saved yet"
                },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            state.message?.let { Text(it) }
            state.pending.forEachIndexed { i, item ->
                Text("Item ${i + 1} couldn’t be saved. Choose it again.")
                RositSecondaryButton("Choose item ${i + 1} again", {
                    target = "${item.batchId}#${item.ordinal}"
                    LockSession.shared.expectExternal()
                    picker.launch(arrayOf("image/*", "audio/*"))
                }, Modifier.fillMaxWidth(), enabled = !state.working)
            }
            if (state.pending.any { it.stagingId != null }) {
                RositSecondaryButton("Retry copied items", viewModel::retrySavedCopies, Modifier.fillMaxWidth(), enabled = !state.working)
            }
            if (state.saved.isNotEmpty() && state.buckets.isNotEmpty()) {
                SectionTitle("Add to a bucket (optional)")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
                    verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
                ) {
                    state.buckets.take(8).forEach { bucket ->
                        RositSelectionCard(
                            if (bucket.pinned) "${bucket.name} (pinned)" else bucket.name,
                            bucket.id in state.filedIn,
                            { viewModel.fileInto(bucket.id) },
                        )
                    }
                }
            }
        }
        RositPrimaryButton(doneLabel, onDone, Modifier.fillMaxWidth())
    }
}

/**
 * Exported share target. It runs in the sharing app's task, so finishing returns there. Content is
 * copied straight away; nothing from the library is drawn until the lock gate allows it.
 */
class ShareActivity : FragmentActivity() {
    private val imports: ImportViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) imports.ingest(intent)
        setContent {
            RositGate { ImportScreen(viewModel(), "Done", ::finish) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) LockSession.shared.onWindowFocused()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        LockSession.shared.onInteraction()
    }
}
