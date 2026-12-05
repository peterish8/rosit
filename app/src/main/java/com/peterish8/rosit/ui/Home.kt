package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.design.BucketCard
import com.peterish8.rosit.design.RositEmptyState
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.features.keepsakes.KeepsakesHomeEntry

val bucketColorNames = listOf("Rosewater", "Sage", "Buttercream", "Lavender", "Dusty blue")

@Composable
fun bucketColor(index: Int) = with(RositTheme.colors) {
    listOf(rosewater, sage, buttercream, lavender, dustyBlue)[index.mod(5)]
}

@Composable
fun BucketTile(bucket: BucketEntity, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cover = rememberAssetFile(bucket.coverAssetId)
    BucketCard(
        title = bucket.name,
        count = count,
        onClick = onClick,
        modifier = modifier,
        folderColor = bucketColor(bucket.color),
        cover = cover?.let { f -> { AsyncImage(f, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } },
    )
}

@Composable
fun HomeScreen(
    state: LibraryState,
    onCapture: () -> Unit,
    onMemory: (String) -> Unit,
    onBucket: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onImports: () -> Unit,
    onKeepsakes: () -> Unit = {},
) {
    val prompt = LocalRositSlots.current.homePrompt
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        item {
            ScreenHeader("rosit") {
                RositIconButton(RositIcons.Search, "Search", onSearch)
                RositTextButton("Settings", onSettings)
            }
            Text(
                if (state.name.isBlank()) "Hello again." else "Hello, ${state.name}.",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (state.pendingImports > 0) {
            item { RositSecondaryButton("${state.pendingImports} shared item(s) need attention", onImports, Modifier.fillMaxWidth()) }
        }
        val featured = state.memories.firstOrNull()
        if (featured == null) {
            if (!state.loading) {
                item { RositEmptyState("Your scrapbook is ready", "Keep a photo, a note or a voice.", "Add memory", onCapture) }
            }
        } else {
            item { RositPrimaryButton("Add memory", onCapture, Modifier.fillMaxWidth(), icon = RositIcons.Add) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    val photo = rememberAssetFile(featured.assets.firstOrNull { it.mimeType.startsWith("image/") }?.id)
                    if (photo != null) {
                        AsyncImage(
                            photo,
                            null,
                            Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RositShape.photo),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    MemoryItem(featured, { onMemory(featured.id) }, { onFavorite(featured.id, it) })
                }
            }
            if (prompt != null) item { prompt(state.memories) }
            item { KeepsakesHomeEntry(onKeepsakes, Modifier.fillMaxWidth()) }
        }
        if (state.buckets.isNotEmpty()) {
            item { SectionTitle("Buckets") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                    items(state.buckets.take(8), key = { it.id }) { bucket ->
                        BucketTile(bucket, state.memoriesIn(bucket.id).size, { onBucket(bucket.id) }, Modifier.width(150.dp))
                    }
                }
            }
        }
        if (state.memories.size > 1) {
            item { SectionTitle("Recent") }
            items(state.memories.drop(1).take(10), key = { it.id }) { memory ->
                MemoryItem(memory, { onMemory(memory.id) }, { onFavorite(memory.id, it) })
            }
        }
    }
}
