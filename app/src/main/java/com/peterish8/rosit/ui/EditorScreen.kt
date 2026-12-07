@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.peterish8.rosit.ui

import android.Manifest
import android.content.ClipDescription
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.SaveReceipt
import com.peterish8.rosit.data.StagedMedia
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositLoadingState
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.features.craft.InlineCamera
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

enum class CaptureMode { Photo, Note, Audio, Camera }

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    mode: CaptureMode?,
    onBack: () -> Unit,
    onSaved: (SaveReceipt) -> Unit,
    firstRun: Boolean = false,
    showDetails: Boolean = false,
    header: @Composable () -> Unit = {},
) {
    val state = viewModel.state
    val context = LocalContext.current
    var details by rememberSaveable { mutableStateOf(showDetails) }
    var camera by rememberSaveable { mutableStateOf(mode == CaptureMode.Camera) }
    var autoLaunched by rememberSaveable { mutableStateOf(false) }
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) {
        viewModel.addMedia(it)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micDenied = !granted
        if (granted) viewModel.startRecording()
    }

    fun pickPhotos() {
        LockSession.shared.expectExternal()
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun record() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            micDenied = false
            viewModel.startRecording()
        } else {
            LockSession.shared.expectExternal()
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.loading) {
        if (!state.loading && !autoLaunched && !state.hasContent) {
            autoLaunched = true
            if (mode == CaptureMode.Photo) pickPhotos()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!(context as FragmentActivity).isChangingConfigurations) viewModel.stopRecording()
        viewModel.flush()
    }
    BackHandler {
        viewModel.stopRecording()
        viewModel.flush()
        onBack()
    }

    if (camera) {
        BackHandler { camera = false }
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(RositSpace.gutter),
        ) {
            InlineCamera(onCaptured = { camera = false; viewModel.addCameraPhoto(it) }, onClose = { camera = false }, onChoosePhoto = { camera = false; pickPhotos() })
        }
        return
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this draft?") },
            text = { Text("The note and attachments in this draft will be removed. This can't be undone.") },
            confirmButton = { RositTextButton("Discard draft", { confirmDiscard = false; viewModel.discard(onBack) }) },
            dismissButton = { RositTextButton("Keep draft", { confirmDiscard = false }) },
        )
    }

    // Drag content in from another app; the "Add photo" button is the tap equivalent.
    val dropTarget = remember(viewModel) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val drag = event.toAndroidDragEvent()
                val clip = drag.clipData ?: return false
                val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                    .filter { it.scheme == "content" && it.authority?.startsWith(context.packageName) != true }
                if (uris.isEmpty()) return false
                (context as FragmentActivity).requestDragAndDropPermissions(drag) ?: return false
                viewModel.addMedia(uris)
                return true
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .dragAndDropTarget(
                shouldStartDragAndDrop = { e ->
                    e.mimeTypes().any { ClipDescription.compareMimeTypes(it, "image/*") || ClipDescription.compareMimeTypes(it, "audio/*") }
                },
                target = dropTarget,
            )
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = RositSpace.gutter),
    ) {
        ScreenHeader(
            if (viewModel.isEdit) "Edit memory" else "Keep a little moment",
            onBack = { viewModel.stopRecording(); viewModel.flush(); onBack() },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(RositSpace.s),
        ) {
            header()
            if (state.loading) {
                RositLoadingState("Opening your draft")
                return@Column
            }
            state.existing.forEach { asset ->
                val file = rememberAssetFile(asset.id) ?: return@forEach
                if (asset.mimeType.startsWith("image/")) Photo(file) else AudioPlayer(file)
            }
            state.media.forEach { item -> StagedItem(viewModel, item) }
            if (state.importing) RositLoadingState("Adding to your draft")

            if (state.recording) {
                Text(
                    "Recording %d:%02d".format(state.recordingSeconds / 60, state.recordingSeconds % 60),
                    style = MaterialTheme.typography.titleMedium,
                )
                LinearProgressIndicator(progress = { (state.level / 32767f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                RositSecondaryButton("Stop recording", viewModel::stopRecording, Modifier.fillMaxWidth(), icon = RositIcons.Microphone)
            }

            if (mode == CaptureMode.Audio && !viewModel.isEdit && !state.recording && state.media.none { it.mimeType.startsWith("audio/") }) {
                Text("Record a voice note, or write instead.", style = MaterialTheme.typography.titleMedium)
                RositSecondaryButton("Record audio", ::record, Modifier.fillMaxWidth(), icon = RositIcons.Microphone)
            }

            RositTextField(
                state.body,
                { v -> viewModel.edit { it.copy(body = v) } },
                "Note",
                Modifier.fillMaxWidth(),
                minLines = if (mode == CaptureMode.Note) 6 else 2,
            )
            RositTextField(
                state.title,
                { v -> viewModel.edit { it.copy(title = v) } },
                "Title (optional)",
                Modifier.fillMaxWidth(),
                singleLine = true,
            )
            if (!viewModel.isEdit && !state.recording) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    RositSecondaryButton("Add photo", ::pickPhotos, icon = RositIcons.Photo)
                    if (hasCamera(context)) RositSecondaryButton("Take photo", { camera = true }, icon = RositIcons.Camera)
                    if (mode != CaptureMode.Audio || state.media.any { it.mimeType.startsWith("audio/") }) RositSecondaryButton("Record audio", ::record, icon = RositIcons.Microphone)
                }
            }
            if (micDenied) {
                Text("Microphone access is off. You can write a note or add a photo instead, or allow it in Android settings.")
            }

            RositTextButton(if (details) "Hide details" else "More details", { details = !details })
            if (details) Details(viewModel)

            if (!viewModel.isEdit && state.hasContent) {
                RositTextButton("Discard draft", { confirmDiscard = true }, enabled = !state.saving && !state.importing && !state.recording)
            }
        }
        state.message?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        RositPrimaryButton(
            if (!viewModel.isEdit && mode == CaptureMode.Note) "Save note" else "Save",
            { viewModel.save(firstRun, onSaved) },
            Modifier.fillMaxWidth().padding(vertical = RositSpace.s),
            enabled = state.canSave,
            loading = state.saving,
        )
    }
}

@Composable
private fun Photo(file: java.io.File) {
    AsyncImage(file, "Photo", Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RositShape.photo), contentScale = ContentScale.Fit)
}

@Composable
private fun StagedItem(viewModel: EditorViewModel, item: StagedMedia) {
    val context = LocalContext.current
    val file = remember(item.stagingId) { Services(context).media.stagedFile(item.stagingId) }
    val image = item.mimeType.startsWith("image/")
    Column {
        if (image) Photo(file) else AudioPlayer(file)
        RositTextButton(if (image) "Remove photo" else "Remove recording", { viewModel.removeMedia(item) })
    }
}

@Composable
private fun Details(viewModel: EditorViewModel) {
    val state = viewModel.state
    var pickDate by rememberSaveable { mutableStateOf(false) }

    RositSecondaryButton("Date: ${state.eventDate.displayDate()}", { pickDate = true }, Modifier.fillMaxWidth(), icon = RositIcons.Calendar)
    if (pickDate) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = state.eventDate.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                RositTextButton("Set date", {
                    pickDate = false
                    picker.selectedDateMillis?.let { utc ->
                        val date = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                        val time = Instant.ofEpochMilli(state.eventDate).atZone(ZoneId.systemDefault()).toLocalTime()
                        val value = date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        viewModel.edit { it.copy(eventDate = value) }
                    }
                })
            },
            dismissButton = { RositTextButton("Cancel", { pickDate = false }) },
        ) { DatePicker(picker) }
    }
    RositTextField(state.story, { v -> viewModel.edit { it.copy(story = v) } }, "Story (optional)", Modifier.fillMaxWidth(), minLines = 2)
    if (state.media.any { it.mimeType.startsWith("audio/") } || state.existing.any { it.mimeType.startsWith("audio/") }) {
        RositTextField(state.transcript, { v -> viewModel.edit { it.copy(transcript = v) } }, "Transcript (optional)", Modifier.fillMaxWidth(), minLines = 2)
    }
    Chooser("Buckets", "New bucket", viewModel.buckets.map { it.id to it.name }, state.bucketIds, viewModel::createBucket) { ids ->
        viewModel.edit { it.copy(bucketIds = ids) }
    }
    Chooser("People", "New person", viewModel.people.map { it.id to it.name }, state.personIds, viewModel::createPerson) { ids ->
        viewModel.edit { it.copy(personIds = ids) }
    }
    Chooser("Tags", "New tag", viewModel.tags.map { it.id to it.name }, state.tagIds, viewModel::createTag) { ids ->
        viewModel.edit { it.copy(tagIds = ids) }
    }
    RositSelectionCard("Favourite", state.favorite, { v -> viewModel.edit { it.copy(favorite = v) } })
}

@Composable
private fun Chooser(
    title: String,
    newLabel: String,
    options: List<Pair<String, String>>,
    selected: Set<String>,
    onCreate: (String) -> Unit,
    onChange: (Set<String>) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    SectionTitle(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        options.forEach { (id, label) ->
            RositSelectionCard(label, id in selected, { on -> onChange(if (on) selected + id else selected - id) })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        RositTextField(name, { name = it }, newLabel, Modifier.weight(1f), singleLine = true)
        RositTextButton("Add", { onCreate(name); name = "" }, enabled = name.isNotBlank())
    }
}

fun hasCamera(context: android.content.Context): Boolean =
    context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

private const val MAX_PICK = 10
