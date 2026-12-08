@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.features.keepsakes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositActionCard
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositSize
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.withTamilFallback
import com.peterish8.rosit.ui.ConfirmDialog
import com.peterish8.rosit.ui.ScreenHeader
import com.peterish8.rosit.ui.SectionTitle
import com.peterish8.rosit.ui.display
import com.peterish8.rosit.ui.displayTitle
import com.peterish8.rosit.ui.rememberAssetFile
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface PostcardRenderState {
    data object Loading : PostcardRenderState
    data class Ready(val bitmap: Bitmap) : PostcardRenderState
    data object Failed : PostcardRenderState
}
@Composable
internal fun ColumnScope.PostcardEditor(host: Host, saved: PostcardDraft, back: () -> Unit) {
    val s = host.snapshot
    val context = host.context.applicationContext
    var template by rememberSaveable(saved.id) { mutableStateOf(saved.template) }
    var message by rememberSaveable(saved.id) { mutableStateOf(saved.message) }
    var memoryId by rememberSaveable(saved.id) { mutableStateOf(saved.memoryId) }
    var photoAssetId by rememberSaveable(saved.id) { mutableStateOf(saved.photoAssetId) }
    var stickers by remember(saved.id) { mutableStateOf(saved.stickers) }
    var selectedStickerId by rememberSaveable(saved.id) { mutableStateOf(saved.stickers.lastOrNull()?.id) }
    var deleted by remember(saved.id) { mutableStateOf(false) }
    var memoryPickerOpen by rememberSaveable(saved.id) { mutableStateOf(false) }
    var stickerPickerOpen by rememberSaveable(saved.id) { mutableStateOf(false) }
    var previewAttempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(saved.template) { template = saved.template }
    LaunchedEffect(saved.id, memoryId, photoAssetId, s.eligible) {
        if (photoAssetId == null) {
            photoAssetId = s.eligible.firstOrNull { it.id == memoryId }
                ?.assets?.firstOrNull { it.mimeType.startsWith("image/") }?.id
        }
    }
    val current = saved.copy(template = template, message = message, memoryId = memoryId, photoAssetId = photoAssetId, stickers = stickers)

    // A deleted draft must not be written back, so this only replaces an existing one.
    fun replace(draft: PostcardDraft): (KeepsakeData) -> KeepsakeData = { data ->
        data.copy(postcards = data.postcards.map {
            if (it.id == draft.id) it.copy(
                template = draft.template,
                message = draft.message,
                memoryId = draft.memoryId,
                photoAssetId = draft.photoAssetId,
                stickers = draft.stickers,
                updatedAt = System.currentTimeMillis(),
            ) else it
        })
    }
    LaunchedEffect(current) {
        if (current != saved) {
            delay(500)
            host.save(replace(current))
        }
    }
    // Only unsaved edits are flushed, so an editor showing a stale copy never writes it back.
    val latest = remember(saved.id) { arrayOf(current, saved) }
    latest[0] = current
    latest[1] = saved
    fun flush() {
        val (draft, stored) = latest
        if (deleted || draft == stored) return
        // Outlives the composition so the last keystrokes survive leaving the screen.
        @OptIn(DelicateCoroutinesApi::class)
        GlobalScope.launch(Dispatchers.Main.immediate) {
            runCatching { KeepsakeStore(context).update(replace(draft)) }.onSuccess { host.refresh() }
        }
    }
    DisposableEffect(saved.id) { onDispose { flush() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { flush() }

    ScreenHeader("Postcard", back)
    val previewMemory = s.eligible.firstOrNull { it.id == memoryId }
    val liveRequest = ExportRequest(template, "A little postcard", message, listOfNotNull(previewMemory),
        postcardId = saved.id, photoAssetId = photoAssetId, stickers = stickers)
    val livePreview by produceState<PostcardRenderState>(PostcardRenderState.Loading, liveRequest, previewAttempt) {
        value = PostcardRenderState.Loading
        value = try { PostcardRenderState.Ready(render(context, liveRequest, outputWidth = 360)) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { PostcardRenderState.Failed }
    }
    Text("Changes save as you edit.", color = RositTheme.colors.mutedInk, style = MaterialTheme.typography.bodySmall)
    SectionTitle("Live preview")
    when (val preview = livePreview) {
        is PostcardRenderState.Ready -> Image(
            preview.bitmap.asImageBitmap(),
            "Postcard preview",
            Modifier.fillMaxWidth().clip(RositShape.memoryCard).border(1.dp, RositTheme.colors.outline, RositShape.memoryCard),
            contentScale = ContentScale.FillWidth,
        )
        PostcardRenderState.Loading -> Text("Preparing your postcard…", color = RositTheme.colors.mutedInk)
        PostcardRenderState.Failed -> {
            Text("The preview could not be made. Check the selected photo and try again.", color = RositTheme.colors.ink)
            RositTextButton("Retry preview", { previewAttempt++ }, Modifier.fillMaxWidth())
        }
    }

    SectionTitle("Message")
    RositTextField(message, { message = it.take(600) }, "Message", minLines = 3)
    Text("${message.length}/600", Modifier.fillMaxWidth(), color = RositTheme.colors.mutedInk, style = MaterialTheme.typography.bodySmall)

    SectionTitle("Memory")
    val photos = s.eligible
    val chosen = photos.firstOrNull { it.id == memoryId }
    if (chosen == null) {
        Text("Use a saved memory, or leave this empty for a text-only postcard.", color = RositTheme.colors.mutedInk)
        RositSecondaryButton("Choose a memory", { memoryPickerOpen = true }, Modifier.fillMaxWidth(), enabled = photos.isNotEmpty())
        if (photos.isEmpty()) Text("Your postcard can still be made from the message above.", color = RositTheme.colors.mutedInk)
    } else {
        val imageCount = chosen.assets.count { it.mimeType.startsWith("image/") }
        val memoryDescription = buildString {
            append(KeepsakeRules.dateOf(chosen, s.zone).display())
            append(" · ")
            append(if (imageCount == 0) "Text memory" else "$imageCount ${if (imageCount == 1) "photo" else "photos"}")
        }
        Surface(
            shape = RositShape.memoryCard,
            color = RositTheme.colors.softSurface,
            contentColor = RositTheme.colors.onSoftSurface,
            border = BorderStroke(1.dp, RositTheme.colors.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = RositSize.minTarget).padding(horizontal = RositSpace.m, vertical = RositSpace.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
            ) {
                MemoryThumbnail(chosen, Modifier.size(64.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                    Text(withTamilFallback(chosen.displayTitle), style = MaterialTheme.typography.bodyLarge)
                    Text(memoryDescription, style = MaterialTheme.typography.bodySmall, color = RositTheme.colors.mutedInk)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
            RositTextButton("Change memory", { memoryPickerOpen = true })
            RositTextButton("Remove memory", { memoryId = null; photoAssetId = null })
        }
    }

    if (memoryPickerOpen) {
        PostcardMemoryPickerDialog(
            memories = photos,
            selectedMemoryId = memoryId,
            zone = s.zone,
            onChoose = { memory ->
                memoryId = memory.id
                photoAssetId = memory.assets.firstOrNull { it.mimeType.startsWith("image/") }?.id
                if (memory.assets.none { it.mimeType.startsWith("image/") } && message.isBlank()) message = memory.caption().take(600)
            },
            onDismiss = { memoryPickerOpen = false },
        )
    }

    val selectedPhotos = chosen?.assets?.filter { it.mimeType.startsWith("image/") }.orEmpty()
    val selectedPhotoId = photoAssetId ?: selectedPhotos.firstOrNull()?.id
    val selectedPhotoBelongsToMemory = selectedPhotoId == null || selectedPhotos.any { it.id == selectedPhotoId }
    val photoAvailable by produceState<Boolean?>(null, selectedPhotoId, chosen?.id, selectedPhotos.map { it.id }) {
        value = null
        value = if (selectedPhotoId == null) true else if (!selectedPhotoBelongsToMemory) false else withContext(Dispatchers.IO) {
            try { RositData.repository(context).assetFile(selectedPhotoId)?.isFile == true }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { false }
        }
    }
    if (selectedPhotos.isNotEmpty()) {
        SectionTitle("Photo")
        Text("Choose the exact photo for your postcard.", color = RositTheme.colors.mutedInk)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
            items(selectedPhotos, key = { it.id }) { asset ->
                val index = selectedPhotos.indexOf(asset)
                val file = rememberAssetFile(asset.id)
                RositSelectionCard(
                    text = "Photo ${index + 1}",
                    supportingText = if ((photoAssetId ?: selectedPhotos.first().id) == asset.id) "On your postcard" else "Choose this photo",
                    selected = (photoAssetId ?: selectedPhotos.first().id) == asset.id,
                    onSelectedChange = { if (it) photoAssetId = asset.id },
                    modifier = Modifier.width(196.dp),
                    singleChoice = true,
                    leadingContent = {
                        Box(Modifier.size(64.dp).clip(RositShape.photo).background(RositTheme.colors.softSurface), contentAlignment = Alignment.Center) {
                            if (file?.isFile == true) AsyncImage(file, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Text("Photo", style = MaterialTheme.typography.labelSmall, color = RositTheme.colors.mutedInk)
                        }
                    },
                )
            }
        }
    }

    if (memoryId != null && chosen == null) {
        Text("This memory is hidden or no longer available. Your message is still here.", color = RositTheme.colors.mutedInk)
        RositTextButton("Remove unavailable memory", { memoryId = null; photoAssetId = null }, Modifier.fillMaxWidth())
    }
    if (photoAvailable == false) {
        Text("This photo is unavailable. Choose another photo or remove the memory to make a text-only card.", color = RositTheme.colors.ink)
    }

    SectionTitle("Template")
    Text("Swipe to browse the postcard styles.", color = RositTheme.colors.mutedInk)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.s)) {
        items(KeepsakeTemplate.entries, key = { it.name }) { option ->
            PostcardTemplateChoice(
                template = option,
                selected = template == option,
                request = liveRequest.copy(template = option),
                onSelected = { template = option },
            )
        }
    }

    SectionTitle("Decorations")
    Text("Add a little detail, then adjust its size, angle, or position.", color = RositTheme.colors.mutedInk)
    RositSecondaryButton(
        if (stickers.size >= StickerBoard.MAX_PIECES) "Decoration limit reached" else "Add a decoration",
        { stickerPickerOpen = true },
        Modifier.fillMaxWidth(),
        enabled = stickers.size < StickerBoard.MAX_PIECES,
    )
    if (stickers.isEmpty()) {
        Text("The selected template already has its own artwork.", color = RositTheme.colors.mutedInk)
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
            items(stickers, key = { it.id }) { sticker ->
                RositSelectionCard(
                    sticker.kind.label,
                    selectedStickerId == sticker.id,
                    { selectedStickerId = sticker.id },
                    singleChoice = true,
                    leadingContent = { StickerThumbnail(sticker.kind, Modifier.size(36.dp)) },
                )
            }
        }
        val selectedSticker = stickers.firstOrNull { it.id == selectedStickerId }
        if (selectedSticker != null) {
            Text("Adjust ${selectedSticker.kind.label}", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                RositSecondaryButton("Move left", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(x = it.x - StickerBoard.NUDGE) }
                })
                RositSecondaryButton("Move right", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(x = it.x + StickerBoard.NUDGE) }
                })
                RositSecondaryButton("Move up", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(y = it.y - StickerBoard.NUDGE) }
                })
                RositSecondaryButton("Move down", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(y = it.y + StickerBoard.NUDGE) }
                })
                RositSecondaryButton("Smaller", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(scale = (it.scale / StickerBoard.GROW).coerceAtLeast(StickerBoard.MIN_SCALE)) }
                })
                RositSecondaryButton("Larger", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(scale = (it.scale * StickerBoard.GROW).coerceAtMost(StickerBoard.MAX_SCALE)) }
                })
                RositSecondaryButton("Rotate left", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(rotation = it.rotation - StickerBoard.TURN) }
                })
                RositSecondaryButton("Rotate right", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(rotation = it.rotation + StickerBoard.TURN) }
                })
                RositSecondaryButton(if (selectedSticker.flipped) "Flip back" else "Flip", {
                    stickers = StickerBoard.update(stickers, selectedSticker.id) { it.copy(flipped = !it.flipped) }
                })
                RositTextButton("Remove decoration", {
                    stickers = StickerBoard.delete(stickers, selectedSticker.id)
                    selectedStickerId = stickers.lastOrNull()?.id
                })
            }
        }
    }
    if (stickerPickerOpen) {
        StickerPickerDialog(
            onPick = { kind ->
                if (stickers.size < StickerBoard.MAX_PIECES) {
                    val next = StickerBoard.add(stickers, kind)
                    val sticker = next.last()
                    val anchors = listOf(0.12f to 0.14f, 0.88f to 0.14f, 0.88f to 0.86f, 0.12f to 0.86f, 0.5f to 0.12f, 0.5f to 0.88f)
                    val (x, y) = anchors[stickers.size % anchors.size]
                    stickers = StickerBoard.update(next, sticker.id) { it.copy(x = x, y = y) }
                    selectedStickerId = sticker.id
                }
                stickerPickerOpen = false
            },
            onDismiss = { stickerPickerOpen = false },
        )
    }

    val photoReady = selectedPhotoId == null || photoAvailable == true
    val canPreview = photoReady && (message.isNotBlank() || (selectedPhotoId != null && photoAvailable == true))
    RositPrimaryButton("Preview", {
        host.export(liveRequest)
    }, Modifier.fillMaxWidth(), enabled = canPreview)
    var confirming by remember { mutableStateOf(false) }
    RositTextButton("Delete draft", { confirming = true })
    if (confirming) {
        ConfirmDialog("Delete this draft?", "Your memories stay in the library.", "Delete", {
            deleted = true
            host.save { it.copy(postcards = it.postcards.filter { p -> p.id != saved.id }) }
            host.go("postcards")
        }, { confirming = false })
    }
}

@Composable
private fun PostcardTemplateChoice(
    template: KeepsakeTemplate,
    selected: Boolean,
    request: ExportRequest,
    onSelected: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val colors = RositTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val preview by produceState<PostcardRenderState>(PostcardRenderState.Loading, request) {
        value = PostcardRenderState.Loading
        value = try { PostcardRenderState.Ready(render(context, request, outputWidth = 144)) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { PostcardRenderState.Failed }
    }
    Surface(
        shape = RositShape.memoryCard,
        color = colors.surface,
        contentColor = colors.ink,
        border = BorderStroke(
            when { focused -> 3.dp; selected -> 2.dp; else -> 1.dp },
            when { focused -> colors.focus; selected -> colors.accent; else -> colors.outline },
        ),
        modifier = Modifier.width(152.dp).selectable(
            selected = selected,
            role = Role.RadioButton,
            interactionSource = interactionSource,
            onClick = onSelected,
        ),
    ) {
        Column(Modifier.padding(RositSpace.xs), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RositShape.photo).background(colors.softSurface),
                contentAlignment = Alignment.Center,
            ) {
                when (val state = preview) {
                    is PostcardRenderState.Ready -> Image(state.bitmap.asImageBitmap(), "${template.label} postcard design", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    PostcardRenderState.Loading -> Text("Previewing…", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
                    PostcardRenderState.Failed -> Text("Preview unavailable", style = MaterialTheme.typography.labelSmall, color = colors.mutedInk)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                if (selected) Icon(painterResource(RositIcons.Check), contentDescription = null, Modifier.size(18.dp), tint = colors.accent)
                Text(template.label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PostcardMemoryPickerDialog(
    memories: List<MemoryRecord>,
    selectedMemoryId: String?,
    zone: ZoneId,
    onChoose: (MemoryRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var photosOnly by remember { mutableStateOf(false) }
    val filtered = remember(memories, query, photosOnly) {
        memories.asSequence()
            .filter { !photosOnly || it.assets.any { asset -> asset.mimeType.startsWith("image/") } }
            .filter { query.isBlank() || "${it.displayTitle} ${it.caption()}".contains(query, ignoreCase = true) }
            .sortedByDescending { it.eventDate }
            .toList()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a memory") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                RositTextField(query, { query = it }, "Find a memory", minLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    RositSelectionCard("All", !photosOnly, { if (it) photosOnly = false }, Modifier.weight(1f), singleChoice = true)
                    RositSelectionCard("With photos", photosOnly, { if (it) photosOnly = true }, Modifier.weight(1f), singleChoice = true)
                }
                if (filtered.isEmpty()) {
                    Text(if (memories.isEmpty()) "Save a memory first, or make a text-only postcard." else "No matching memories.", color = RositTheme.colors.mutedInk)
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                        items(filtered, key = { it.id }) { memory ->
                            val imageCount = memory.assets.count { it.mimeType.startsWith("image/") }
                            val metadata = "${KeepsakeRules.dateOf(memory, zone).display()} · ${if (imageCount == 0) "Text memory" else "$imageCount ${if (imageCount == 1) "photo" else "photos"}"}"
                            RositSelectionCard(
                                text = memory.displayTitle,
                                supportingText = metadata,
                                selected = selectedMemoryId == memory.id,
                                onSelectedChange = { if (it) { onChoose(memory); onDismiss() } },
                                modifier = Modifier.fillMaxWidth(),
                                singleChoice = true,
                                leadingContent = { MemoryThumbnail(memory, Modifier.size(56.dp)) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { RositTextButton("Cancel", onDismiss) },
    )
}

@Composable
private fun MemoryThumbnail(memory: MemoryRecord, modifier: Modifier = Modifier) {
    val image = memory.assets.firstOrNull { it.mimeType.startsWith("image/") }
    Box(modifier.clip(RositShape.photo).background(RositTheme.colors.softSurface), contentAlignment = Alignment.Center) {
        if (image == null) {
            Text("Note", style = MaterialTheme.typography.labelSmall, color = RositTheme.colors.mutedInk)
        } else {
            AssetThumbnail(image.id, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun AssetThumbnail(assetId: String, modifier: Modifier = Modifier) {
    val file = rememberAssetFile(assetId)
    if (file?.isFile == true) AsyncImage(file, null, modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(RositTheme.colors.softSurface), contentAlignment = Alignment.Center) {
        Text("Photo", style = MaterialTheme.typography.labelSmall, color = RositTheme.colors.mutedInk)
    }
}

@Composable
private fun StickerPickerDialog(onPick: (StickerKind) -> Unit, onDismiss: () -> Unit) {
    var category by remember { mutableStateOf(StickerCategory.Flowers) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a decoration") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    StickerCategory.entries.forEach { option ->
                        RositSelectionCard(option.label, category == option, { if (it) category = option }, singleChoice = true)
                    }
                }
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                    items(StickerKind.entries.filter { it.category == category }, key = { it.name }) { kind ->
                        RositActionCard(
                            text = kind.label,
                            supportingText = "Add to your postcard",
                            onClick = { onPick(kind) },
                            modifier = Modifier.fillMaxWidth(),
                            leadingContent = { StickerThumbnail(kind, Modifier.size(48.dp)) },
                        )
                    }
                }
            }
        },
        confirmButton = { RositTextButton("Cancel", onDismiss) },
    )
}

@Composable
private fun StickerThumbnail(kind: StickerKind, modifier: Modifier = Modifier) {
    val bitmap = remember(kind) {
        createBitmap(96, 96).also { bitmap ->
            AndroidCanvas(bitmap).withSave {
                translate(48f, 48f)
                scale(0.44f, 0.44f)
                StickerArt.draw(this, kind)
            }
        }
    }
    Image(bitmap.asImageBitmap(), kind.label, modifier)
}
