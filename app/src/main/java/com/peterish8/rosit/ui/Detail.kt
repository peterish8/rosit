@file:OptIn(ExperimentalMaterial3Api::class)

package com.peterish8.rosit.ui

import android.os.Build
import android.speech.SpeechRecognizer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import coil3.compose.AsyncImage
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSheet
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.withTamilFallback
import com.peterish8.rosit.features.craft.PhotoTuckReceipt
import com.peterish8.rosit.features.craft.RositPhotoViewer
import com.peterish8.rosit.features.intelligence.MemoryWhisper
import com.peterish8.rosit.features.intelligence.StoryBehindPhoto
import java.util.Locale

@Composable
fun MemoryDetailScreen(
    state: LibraryState,
    viewModel: LibraryViewModel,
    memoryId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    askStory: Boolean = false,
    onStoryDone: () -> Unit = {},
    showPhotoTuck: Boolean = false,
    photoTuckBucketId: String? = null,
    onPhotoTuckPresented: () -> Unit = {},
    onPhotoTuckDone: () -> Unit = {},
    onOpenPhotoTuckBucket: (String) -> Unit = {},
) {
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var bucketSheet by rememberSaveable { mutableStateOf(false) }
    var trashing by rememberSaveable { mutableStateOf(false) }
    var speaking by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    // Only a verified on-device recognizer is offered, so speech never leaves the phone.
    val onDeviceSpeech = remember {
        Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }
    val memory = state.memories.firstOrNull { it.id == memoryId }
    val slots = LocalRositSlots.current
    LaunchedEffect(showPhotoTuck, memory?.id) {
        if (showPhotoTuck && memory?.assets?.any { it.mimeType.startsWith("image/") } == true) {
            onPhotoTuckPresented()
        }
    }
    val photoEntries = memory?.assets
        ?.filter { it.mimeType.startsWith("image/") }
        ?.map { asset -> asset.id to rememberAssetFile(asset.id) }
        ?.filter { it.second != null }
        ?.map { it.first to it.second!! }
        .orEmpty()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        if (memory == null) {
            ScreenHeader("Memory", onBack)
            Text(if (state.loading) "Loading" else "This memory is no longer in your library.")
            return@Column
        }
        ScreenHeader(memory.title?.takeIf { it.isNotBlank() } ?: memory.eventDate.displayDate(), onBack) {
            RositIconButton(
                if (memory.favorite) RositIcons.HeartFill else RositIcons.Heart,
                if (memory.favorite) "Remove from favourites" else "Add to favourites",
                { viewModel.setFavorite(memory.id, !memory.favorite) },
            )
        }
        Text(
            "${memory.kind.label} · ${memory.eventDate.displayDate()}",
            style = RositTheme.type.metadata,
            color = RositTheme.colors.mutedInk,
        )

        memory.assets.forEach { asset ->
            val file = rememberAssetFile(asset.id)
            when {
                file == null -> Text("This file couldn’t be found on the device.")
                asset.mimeType.startsWith("image/") -> AsyncImage(
                    file,
                    "Photo. Open full screen",
                    Modifier.fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RositShape.photo)
                        .clickable(role = Role.Button) { viewing = asset.id },
                    contentScale = ContentScale.Fit,
                )
                else -> AudioPlayer(file)
            }
        }
        memory.body?.takeIf { it.isNotBlank() }?.let { Text(withTamilFallback(it), style = MaterialTheme.typography.bodyLarge) }
        memory.story?.takeIf { it.isNotBlank() }?.let { SectionTitle("Story"); Text(withTamilFallback(it)) }
        memory.transcript?.takeIf { it.isNotBlank() }?.let { SectionTitle("Transcript"); Text(withTamilFallback(it)) }
        if (memory.people.isNotEmpty()) Text("People: " + memory.people.joinToString { it.name })
        if (memory.tags.isNotEmpty()) Text("Tags: " + memory.tags.joinToString { it.name })
        val names = state.buckets.filter { it.id in memory.buckets }
        if (names.isNotEmpty()) Text("In: " + names.joinToString { it.name })
        slots.memoryExtras?.invoke(memory)
        val tuckBucket = photoTuckBucketId
            ?.takeIf { it in memory.buckets }
            ?.let { id -> state.buckets.firstOrNull { it.id == id } }
        if (showPhotoTuck && memory.assets.any { it.mimeType.startsWith("image/") }) {
            PhotoTuckReceipt(
                bucketName = tuckBucket?.name,
                onOpenBucket = tuckBucket?.let { bucket -> { onOpenPhotoTuckBucket(bucket.id) } },
                onDismiss = onPhotoTuckDone,
            )
        }
        if (askStory && memory.kind == MemoryKind.Photo && memory.story.isNullOrBlank()) {
            StoryBehindPhoto("", { viewModel.saveStory(memory, it); onStoryDone() }, onStoryDone)
        }
        if (onDeviceSpeech) {
            RositSecondaryButton("Tell the story aloud", { speaking = true }, Modifier.fillMaxWidth(), icon = RositIcons.Microphone)
        }

        RositSecondaryButton("Edit", { onEdit(memory.id) }, Modifier.fillMaxWidth())
        RositSecondaryButton("Buckets", { bucketSheet = true }, Modifier.fillMaxWidth(), icon = RositIcons.Buckets)
        RositTextButton("Move to trash", { trashing = true })
    }

    if (speaking && memory != null) {
        RositSheet("Memory Whisper", { speaking = false }) {
            MemoryWhisper(
                initialText = memory.story.orEmpty(),
                languageTag = Locale.getDefault().toLanguageTag(),
                onSaveTranscript = { viewModel.saveStory(memory, it); speaking = false; onStoryDone() },
                onCancel = { speaking = false },
            )
        }
    }

    val viewed = rememberAssetFile(viewing)
    if (viewed != null && viewing != null) {
        val close = { viewing = null }
        val custom = slots.photoViewer
        if (custom != null) custom(viewed, close) else {
            val index = photoEntries.indexOfFirst { it.first == viewing }
            val position = (index + 1).takeIf { index >= 0 && photoEntries.size > 1 }?.let { it to photoEntries.size }
            RositPhotoViewer(
                viewed,
                close,
                albumPosition = position,
                onPrevious = photoEntries.getOrNull(index - 1)?.let { previous -> { viewing = previous.first } },
                onNext = photoEntries.getOrNull(index + 1)?.let { next -> { viewing = next.first } },
            )
        }
    }
    if (bucketSheet && memory != null) {
        RositSheet("Buckets", { bucketSheet = false }) {
            if (state.buckets.isEmpty()) Text("Create a bucket from the Buckets tab first.")
            state.buckets.forEach { bucket ->
                RositSelectionCard(bucket.name, bucket.id in memory.buckets, { on ->
                    if (on) viewModel.addToBucket(memory.id, bucket.id) else viewModel.removeFromBucket(memory.id, bucket.id)
                }, Modifier.fillMaxWidth())
            }
        }
    }
    if (trashing && memory != null) {
        ConfirmDialog("Move to trash?", "You can restore it from Trash.", "Move to trash", {
            viewModel.moveToTrash(memory.id)
            onBack()
        }, { trashing = false })
    }
}
