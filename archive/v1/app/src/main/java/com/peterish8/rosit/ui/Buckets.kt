@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositActionRow
import com.peterish8.rosit.design.RositEmptyState
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositSheet
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTint
import com.peterish8.rosit.design.CreateBucketCard
import com.peterish8.rosit.design.squishClickable
import com.peterish8.rosit.design.RositShape

@Composable
fun BucketsScreen(state: LibraryState, viewModel: LibraryViewModel, onBucket: (String) -> Unit, onShared: () -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val selection = LocalSelection.current
    val editingBucket = state.buckets.firstOrNull { it.id == editing }
    val menuBucket = state.buckets.firstOrNull { it.id == menu }
    val deletingBucket = state.buckets.firstOrNull { it.id == deleting }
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
            if (selection?.active == true) {
                SelectionTopBar(selection)
            } else {
                RositHeader("Buckets", RositTint.Buckets, RositIcons.Buckets, info = InfoTopic.Buckets)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            RositTextButton("Shared buckets", onShared)
        }
        if (state.buckets.isEmpty() && !state.loading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                    Text("No buckets yet", style = MaterialTheme.typography.titleMedium)
                    Text("Gather memories that belong together.")
                    RositPrimaryButton("New bucket", { creating = true })
                }
            }
        }
        items(state.buckets, key = { it.id }) { bucket ->
            BucketTile(
                bucket,
                state.memoriesIn(bucket.id).size,
                { onBucket(bucket.id) },
                onLongClick = { menu = bucket.id },
            )
        }
        if (state.buckets.isNotEmpty()) {
            item {
                CreateBucketCard({ creating = true }, Modifier.fillMaxWidth())
            }
        }
    }
    if (creating) {
        BucketDialog(null, { creating = false }) { name, color, pinned -> viewModel.createBucket(name, color, pinned) }
    }
    if (editingBucket != null) {
        BucketDialog(editingBucket, { editing = null }) { name, color, pinned ->
            viewModel.updateBucket(editingBucket, name = name, color = color, pinned = pinned)
        }
    }
    if (menuBucket != null) {
        BucketMenuSheet(
            menuBucket,
            viewModel,
            onEdit = { editing = menuBucket.id },
            onDelete = { deleting = menuBucket.id },
            onDismiss = { menu = null },
        )
    }
    if (deletingBucket != null) {
        ConfirmDialog(
            "Delete this bucket?",
            "Its memories stay in your library.",
            "Delete bucket",
            { viewModel.deleteBucket(deletingBucket.id); deleting = null },
            { deleting = null },
        )
    }
}

/** Hold a bucket tile: the three little things you can do to it. */
@Composable
fun BucketMenuSheet(
    bucket: BucketEntity,
    viewModel: LibraryViewModel,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    RositSheet(bucket.name, onDismiss) {
        RositActionRow("Edit bucket", RositIcons.Edit, { onDismiss(); onEdit() }, tint = RositTint.Buckets)
        RositActionRow(
            if (bucket.pinned) "Unpin" else "Pin to the front",
            RositIcons.Pin,
            { viewModel.updateBucket(bucket, pinned = !bucket.pinned); onDismiss() },
            tint = RositTint.Buckets,
        )
        RositActionRow("Delete bucket", RositIcons.Trash, { onDismiss(); onDelete() }, tint = RositTint.Buckets, destructive = true)
    }
}

@Composable
fun BucketDialog(bucket: BucketEntity?, onDismiss: () -> Unit, onSave: (String, Int, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf(bucket?.name.orEmpty()) }
    var color by rememberSaveable(bucket) { mutableStateOf(bucket?.color?.mod(5) ?: 0) }
    var pinned by rememberSaveable(bucket) { mutableStateOf(bucket?.pinned ?: false) }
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
        confirmButton = {
            RositTextButton("Save bucket", { onSave(name, color, pinned); onDismiss() }, enabled = name.isNotBlank())
        },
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
    var menu by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var covering by rememberSaveable { mutableStateOf(false) }
    val selection = LocalSelection.current
    val bucket = state.buckets.firstOrNull { it.id == bucketId }
    if (bucket == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = RositSpace.gutter)) {
            RositHeader("Bucket", RositTint.Buckets, RositIcons.Bucket, onBack = onBack, info = InfoTopic.BucketDetail)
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
            if (selection?.active == true) {
                SelectionTopBar(selection)
            } else {
                RositHeader(bucket.name, RositTint.Buckets, RositIcons.Bucket, onBack = onBack, info = InfoTopic.BucketDetail) {
                    RositIconButton(RositIcons.More, "More options", { menu = true })
                }
            }
        }
        if (memories.isEmpty()) {
            item { RositEmptyState("Nothing here yet", "Add a memory to this bucket.", "Add memory", onCapture) }
        } else if (selection?.active != true) {
            item { RositPrimaryButton("Add memory", onCapture, Modifier.fillMaxWidth()) }
        }
        items(memories, key = { it.id }) { memory ->
            MemoryItem(memory, { onMemory(memory.id) }, { viewModel.setFavorite(memory.id, it) }, selectable = true)
        }
    }
    if (menu) {
        RositSheet(bucket.name, { menu = false }) {
            RositActionRow("Edit bucket", RositIcons.Edit, { menu = false; editing = true }, tint = RositTint.Buckets)
            if (memories.any { memory -> memory.assets.any { it.mimeType.startsWith("image/") } }) {
                RositActionRow("Pick a cover", RositIcons.Photo, { menu = false; covering = true }, tint = RositTint.Buckets)
            }
            RositActionRow("Delete bucket", RositIcons.Trash, { menu = false; deleting = true }, tint = RositTint.Buckets, destructive = true)
        }
    }
    if (editing) {
        BucketDialog(bucket, { editing = false }) { name, color, pinned ->
            viewModel.updateBucket(bucket, name = name, color = color, pinned = pinned)
        }
    }
    if (covering) {
        CoverSheet(bucket, memories, { asset -> viewModel.updateBucket(bucket, cover = asset); covering = false }, { covering = false })
    }
    if (deleting) {
        ConfirmDialog(
            "Delete this bucket?",
            "Its memories stay in your library.",
            "Delete bucket",
            { viewModel.deleteBucket(bucket.id); deleting = false; onBack() },
            { deleting = false },
        )
    }
}

/** Photos already in this bucket, each one a possible folder cover. */
@Composable
private fun CoverSheet(bucket: BucketEntity, memories: List<MemoryRecord>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val photos = memories.flatMap { it.assets }
        .filter { it.mimeType.startsWith("image/") }
        .distinctBy { it.id }
        .take(16)
    RositSheet("Pick a cover", onDismiss) {
        if (photos.isEmpty()) Text("Add a photo to this bucket first.")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
            verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
        ) {
            photos.forEach { asset ->
                val file = rememberAssetFile(asset.id)
                if (file != null) {
                    Box(
                        Modifier.size(88.dp).clip(RositShape.photo)
                            .squishClickable({ onPick(asset.id) }, RositShape.photo)
                            .semantics { selected = asset.id == bucket.coverAssetId },
                    ) {
                        AsyncImage(file, "Use this photo as the cover", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
    }
}
