@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositEmptyState
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTint

@Composable
fun BucketsScreen(state: LibraryState, viewModel: LibraryViewModel, onBucket: (String) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    // Falls back to a single column when large text would not fit two.
    val minCell = 140.dp * LocalDensity.current.fontScale
    LazyVerticalGrid(
        GridCells.Adaptive(minCell),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            RositHeader("Buckets", RositTint.Buckets, RositIcons.Buckets, info = InfoTopic.Buckets) {
                if (state.buckets.isNotEmpty()) RositTextButton("New bucket", { creating = true })
            }
        }
        if (state.buckets.isEmpty() && !state.loading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                RositEmptyState("No buckets yet", "Gather memories that belong together.", "New bucket", { creating = true })
            }
        }
        items(state.buckets, key = { it.id }) { bucket ->
            BucketTile(bucket, state.memoriesIn(bucket.id).size, { onBucket(bucket.id) })
        }
    }
    if (creating) {
        BucketDialog(null, { creating = false }) { name, color, pinned -> viewModel.createBucket(name, color, pinned) }
    }
}

@Composable
private fun BucketDialog(bucket: BucketEntity?, onDismiss: () -> Unit, onSave: (String, Int, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf(bucket?.name.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(bucket?.color?.mod(5) ?: 0) }
    var pinned by rememberSaveable { mutableStateOf(bucket?.pinned ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (bucket == null) "New bucket" else "Edit bucket") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                RositTextField(name, { name = it }, "Name", Modifier.fillMaxWidth(), singleLine = true)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
                    verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
                ) {
                    bucketColorNames.forEachIndexed { i, label ->
                        RositSelectionCard(label, color == i, { color = i }, singleChoice = true)
                    }
                }
                RositSelectionCard("Pin to the front", pinned, { pinned = it })
            }
        },
        confirmButton = { RositTextButton("Save bucket", { onSave(name, color, pinned); onDismiss() }, enabled = name.isNotBlank()) },
        dismissButton = { RositTextButton("Cancel", onDismiss) },
    )
}

@Composable
fun BucketDetailScreen(
    state: LibraryState,
    viewModel: LibraryViewModel,
    bucketId: String,
    onBack: () -> Unit,
    onMemory: (String) -> Unit,
    onCapture: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var managing by rememberSaveable { mutableStateOf(false) }
    val bucket = state.buckets.firstOrNull { it.id == bucketId }
    if (bucket == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = RositSpace.gutter)) {
            ScreenHeader("Bucket", onBack)
            Text(if (state.loading) "Loading" else "This bucket is no longer here.")
        }
        return
    }
    val memories = state.memoriesIn(bucket.id)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        item {
            ScreenHeader(bucket.name, onBack)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                RositTextButton("Edit bucket", { editing = true })
                if (memories.isNotEmpty()) RositTextButton(if (managing) "Done" else "Manage items", { managing = !managing })
                RositTextButton("Delete bucket", { deleting = true })
            }
        }
        if (memories.isEmpty()) {
            item { RositEmptyState("Nothing here yet", "Add a memory to this bucket.", "Add memory", onCapture) }
        } else {
            item { RositPrimaryButton("Add memory", onCapture, Modifier.fillMaxWidth()) }
        }
        items(memories, key = { it.id }) { memory ->
            Column {
                MemoryItem(memory, { onMemory(memory.id) }, { viewModel.setFavorite(memory.id, it) })
                if (managing) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                        RositSecondaryButton("Remove from bucket", { viewModel.removeFromBucket(memory.id, bucket.id) })
                        memory.assets.firstOrNull { it.mimeType.startsWith("image/") }?.let { photo ->
                            RositTextButton("Use as cover", { viewModel.updateBucket(bucket, cover = photo.id) })
                        }
                    }
                }
            }
        }
    }
    if (editing) {
        BucketDialog(bucket, { editing = false }) { name, color, pinned ->
            viewModel.updateBucket(bucket, name = name, color = color, pinned = pinned)
        }
    }
    if (deleting) {
        ConfirmDialog("Delete this bucket?", "Its memories stay in your library.", "Delete bucket", {
            viewModel.deleteBucket(bucket.id)
            onBack()
        }, { deleting = false })
    }
}
