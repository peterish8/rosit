@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.peterish8.rosit.ui

import android.os.Build
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositActionRow
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSheet
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositTint
import com.peterish8.rosit.design.squishClickable
import com.peterish8.rosit.design.withTamilFallback
import com.peterish8.rosit.features.craft.RositPhotoViewer
import com.peterish8.rosit.features.craft.PhotoTuckReceipt
import com.peterish8.rosit.features.intelligence.MemoryWhisper
import com.peterish8.rosit.features.intelligence.StoryBehindPhoto
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * One little moment, up close: Back and three dots only, then the photos as a cute pager with dots
 * and "2 of 5", then the words. The three dots hold every action; nothing else stacks below.
 */
@Composable
fun MemoryDetailScreen(
    state: LibraryState,
    viewModel: LibraryViewModel,
    memoryId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onPostcard: (String) -> Unit = {},
    askStory: Boolean = false,
    onStoryDone: () -> Unit = {},
    showPhotoTuck: Boolean = false,
    photoTuckBucketId: String? = null,
    onPhotoTuckPresented: () -> Unit = {},
    onPhotoTuckDone: () -> Unit = {},
    onOpenPhotoTuckBucket: (String) -> Unit = {},
) {
    var viewer by rememberSaveable { mutableStateOf(-1) }
    var menu by rememberSaveable { mutableStateOf(false) }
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
    if (memory == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = RositSpace.gutter)) {
            ScreenTopBar(onBack)
            Text(if (state.loading) "Loading" else "This memory is no longer in your library.")
        }
        return
    }
    LaunchedEffect(showPhotoTuck, memory.id) {
        if (showPhotoTuck && memory.assets.any { it.mimeType.startsWith("image/") }) {
            onPhotoTuckPresented()
        }
    }
    val photoIds = memory.assets.filter { it.mimeType.startsWith("image/") }.map { it.id }
    val resolvedPhotos by produceState<List<Pair<String, File?>>?>(null, photoIds) {
        value = photoIds.map { id -> id to runCatching { Services(context).repo.assetFile(id) }.getOrNull() }
    }
    val photos = resolvedPhotos.orEmpty().mapNotNull { (id, file) -> file?.let { id to it } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        ScreenTopBar(onBack, onMore = { menu = true })
        if (photos.isNotEmpty()) {
            PhotoPager(photos) { viewer = it }
        }
        if (resolvedPhotos == null && photoIds.isNotEmpty()) Text("Loading photos...")
        val missingPhotos = resolvedPhotos?.count { it.second == null } ?: 0
        if (missingPhotos > 0) Text("$missingPhotos photo(s) could not be found on this device.")
        memory.assets.filter { it.mimeType.startsWith("audio/") }.forEach { asset ->
            val file = rememberAssetFile(asset.id)
            if (file == null) Text("This file couldn’t be found on the device.") else AudioPlayer(file)
        }

        memory.title?.takeIf { it.isNotBlank() }?.let {
            Text(
                withTamilFallback(it),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        val hasMedia = photos.isNotEmpty() || memory.assets.any { it.mimeType.startsWith("audio/") }
        val noteBody = memory.body?.takeIf { it.isNotBlank() }
        if (!hasMedia && noteBody != null) PaperNote(noteBody)
        else noteBody?.let { Text(withTamilFallback(it), style = MaterialTheme.typography.bodyLarge) }
        memory.story?.takeIf { it.isNotBlank() }?.let {
            SectionTitle("Story")
            Text(withTamilFallback(it))
        }
        if (memory.people.isNotEmpty()) {
            Text("People: " + memory.people.joinToString { it.name }, style = RositTheme.type.metadata, color = RositTheme.colors.mutedInk)
        }
        if (memory.tags.isNotEmpty()) {
            Text("Tags: " + memory.tags.joinToString { it.name }, style = RositTheme.type.metadata, color = RositTheme.colors.mutedInk)
        }
        val names = state.buckets.filter { it.id in memory.buckets }
        if (names.isNotEmpty()) {
            Text("In: " + names.joinToString { it.name }, style = RositTheme.type.metadata, color = RositTheme.colors.mutedInk)
        }
        slots.memoryExtras?.invoke(memory)

        // Optional prompts wait below the content, never on top of the pictures.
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
    }

    if (menu) {
        RositSheet("More options", { menu = false }) {
            RositActionRow("Edit", RositIcons.Edit, { menu = false; onEdit(memory.id) }, tint = RositTint.Home)
            RositActionRow("Put in bucket", RositIcons.Bucket, { menu = false; bucketSheet = true }, tint = RositTint.Buckets)
            RositActionRow(
                if (memory.favorite) "Remove from favourites" else "Favourite",
                if (memory.favorite) RositIcons.HeartFill else RositIcons.Heart,
                { menu = false; viewModel.setFavorite(memory.id, !memory.favorite) },
                tint = RositTint.Home,
            )
            RositActionRow("Make a postcard", RositIcons.Postcard, { menu = false; onPostcard(memory.id) }, tint = RositTint.Keepsakes)
            if (onDeviceSpeech || memory.story.isNullOrBlank()) {
                RositActionRow("Tell the story", RositIcons.Microphone, { menu = false; speaking = true }, tint = RositTint.Keepsakes)
            }
            RositActionRow(
                "Don’t remind me of this",
                RositIcons.Hide,
                { menu = false; viewModel.hideFromResurfacing(memory.id) },
                tint = RositTint.Utility,
            )
            RositActionRow("Move to trash", RositIcons.Trash, { menu = false; trashing = true }, tint = RositTint.Utility, destructive = true)
        }
    }
    if (bucketSheet) {
        RositSheet("Put in bucket", { bucketSheet = false }) {
            if (state.buckets.isEmpty()) Text("Create a bucket from the Buckets tab first.")
            state.buckets.forEach { bucket ->
                RositSelectionCard(
                    bucket.name,
                    bucket.id in memory.buckets,
                    { on ->
                        if (on) {
                            viewModel.fileInBuckets(setOf(memory.id), setOf(bucket.id), emptySet()) {}
                        } else {
                            viewModel.fileInBuckets(setOf(memory.id), emptySet(), setOf(bucket.id)) {}
                        }
                    },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (speaking) {
        RositSheet("Memory Whisper", { speaking = false }) {
            MemoryWhisper(
                initialText = memory.story.orEmpty(),
                languageTag = Locale.getDefault().toLanguageTag(),
                onSaveTranscript = { viewModel.saveStory(memory, it); speaking = false; onStoryDone() },
                onCancel = { speaking = false },
            )
        }
    }
    if (trashing) {
        ConfirmDialog("Move to trash?", "You can restore it from Trash.", "Move to trash", {
            viewModel.moveToTrash(memory.id)
            onBack()
        }, { trashing = false })
    }
    if (viewer >= 0 && photos.isNotEmpty()) {
        MemoryViewer(photos, viewer) { viewer = -1 }
    }
}

/** Back on the left and the three dots on the right, and nothing else. */
@Composable
private fun ScreenTopBar(onBack: () -> Unit, onMore: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = RositSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RositIconButton(RositIcons.Back, "Back", onBack)
        Spacer(Modifier.weight(1f))
        if (onMore != null) RositIconButton(RositIcons.More, "More options", onMore)
    }
}

/** Swipeable instant-photo frame with page dots and "2 of 5". Tap to open it full screen. */
@Composable
private fun PhotoPager(photos: List<Pair<String, File>>, onOpen: (Int) -> Unit) {
    val pager = rememberPagerState { photos.size }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
    ) {
        HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = RositSpace.s) { page ->
            AsyncImage(
                photos[page].second,
                "Photo ${page + 1} of ${photos.size}. Open full screen",
                Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RositShape.photo)
                    .squishClickable({ onOpen(page) }, RositShape.photo),
                contentScale = ContentScale.Crop,
            )
        }
        if (photos.size > 1) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RositSpace.xxs),
            ) {
                photos.indices.forEach { index -> PageDot(index == pager.currentPage) }
                Text(
                    "${pager.currentPage + 1} of ${photos.size}",
                    Modifier.padding(start = RositSpace.xs),
                    style = RositTheme.type.metadata,
                    color = RositTheme.colors.mutedInk,
                )
            }
        }
    }
}

/** Decorative; the "2 of 5" line carries the state. */
@Composable
private fun PageDot(selected: Boolean) {
    val colors = RositTheme.colors
    Box(
        Modifier.size(if (selected) 8.dp else 6.dp)
            .background(if (selected) colors.accent else colors.divider, CircleShape),
    )
}

/** A text-only note keeps the paper surface while using the clear reading face for its full text. */
@Composable
private fun PaperNote(words: String) {
    Box(
        Modifier.fillMaxWidth().background(RositTint.Diary.container, RositShape.photo).padding(RositSpace.l),
    ) {
        Text(
            withTamilFallback(words),
            style = MaterialTheme.typography.bodyLarge,
            color = RositTint.Diary.content,
        )
    }
}

/**
 * Full screen album that swipes between the memory's photos. Bounded to inspect and close: system Back
 * and the Close button both return here.
 */
@Composable
private fun MemoryViewer(photos: List<Pair<String, File>>, start: Int, onClose: () -> Unit) {
    if (photos.isEmpty()) return
    val pager = rememberPagerState(initialPage = start.coerceIn(0, photos.lastIndex)) { photos.size }
    val scope = rememberCoroutineScope()
    val zoomStates = remember { mutableStateMapOf<String, Boolean>() }
    val zoomed = photos.getOrNull(pager.currentPage)?.first?.let { zoomStates[it] } == true
    BackHandler(onBack = onClose)
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(RositTheme.colors.canvas).safeDrawingPadding()) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !zoomed,
                key = { index -> photos.getOrNull(index)?.first ?: "missing-$index" },
            ) { page ->
                val photo = photos.getOrNull(page)
                if (photo != null) RositPhotoViewer(
                    file = photo.second,
                    onClose = onClose,
                    albumPosition = (page + 1) to photos.size,
                    onPrevious = if (page > 0) ({ scope.launch { pager.animateScrollToPage(page - 1) } }) else null,
                    onNext = if (page + 1 < photos.size) ({ scope.launch { pager.animateScrollToPage(page + 1) } }) else null,
                    onZoomChanged = { zoomStates[photo.first] = it },
                )
            }
        }
    }
}
