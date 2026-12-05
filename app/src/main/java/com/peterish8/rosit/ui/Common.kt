package com.peterish8.rosit.ui

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.MemoryCard
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.features.craft.RositPhotoViewer
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

fun LocalDate.display(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

fun Long.displayDate(): String = toLocalDate().display()

enum class MemoryKind(val label: String, val icon: Int) {
    Photo("Photo", RositIcons.Photo),
    Voice("Voice note", RositIcons.Microphone),
    Note("Note", RositIcons.Notes),
}

val MemoryRecord.kind: MemoryKind
    get() = when {
        assets.any { it.mimeType.startsWith("image/") } -> MemoryKind.Photo
        assets.any { it.mimeType.startsWith("audio/") } -> MemoryKind.Voice
        else -> MemoryKind.Note
    }

val MemoryRecord.displayTitle: String
    get() = title?.takeIf { it.isNotBlank() }
        ?: body?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(60)
        ?: kind.label

/** Resolves a private asset to its file off the main thread. */
@Composable
fun rememberAssetFile(assetId: String?): File? {
    val context = LocalContext.current
    val services = remember { Services(context) }
    return produceState<File?>(null, assetId) { value = assetId?.let { runCatching { services.repo.assetFile(it) }.getOrNull() } }.value
}

/** A memory row. Where hold-to-sort is hosted it gains long press, tap-to-toggle and a check mark. */
@Composable
fun MemoryItem(
    memory: MemoryRecord,
    onOpen: () -> Unit,
    onFavorite: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    selectable: Boolean = false,
) {
    val photo = memory.assets.firstOrNull { it.mimeType.startsWith("image/") }
    val file = rememberAssetFile(photo?.id)
    MemoryCard(
        title = memory.displayTitle,
        metadata = memory.eventDate.displayDate(),
        typeLabel = memory.kind.label,
        onClick = onOpen,
        modifier = modifier,
        excerpt = memory.body?.takeIf { it.isNotBlank() && it.take(60) != memory.displayTitle },
        leadingIcon = memory.kind.icon,
        favorite = memory.favorite,
        onFavoriteChange = onFavorite,
        leading = file?.let { f -> { AsyncImage(f, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } },
        clickModifier = Modifier.memoryCardClick(memory, RositShape.memoryCard, selectable, onOpen),
        selected = LocalSelection.current?.contains(memory.id) == true,
    )
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = RositSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
    ) {
        if (onBack != null) RositIconButton(RositIcons.Back, "Back", onBack)
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { RositTextButton(confirm, { onDismiss(); onConfirm() }) },
        dismissButton = { RositTextButton("Cancel", onDismiss) },
    )
}

private fun timeLabel(ms: Int): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/** Plays a private recording. Playback stops when the screen leaves the foreground. */
@Composable
fun AudioPlayer(file: File, modifier: Modifier = Modifier) {
    var player by remember(file) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(file) { mutableStateOf(false) }
    var position by remember(file) { mutableStateOf(0) }
    var failed by remember(file) { mutableStateOf(false) }

    DisposableEffect(file) {
        onDispose { player?.release(); player = null }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (playing) { player?.pause(); playing = false }
    }
    LaunchedEffect(playing) {
        while (playing) { position = player?.currentPosition ?: 0; delay(250) }
    }

    Column(modifier) {
        RositSecondaryButton(
            if (playing) "Pause ${timeLabel(position)}" else "Play recording",
            {
                if (playing) {
                    player?.pause(); playing = false
                } else {
                    val ready = player ?: runCatching {
                        MediaPlayer().apply {
                            setDataSource(file.absolutePath)
                            prepare()
                            setOnCompletionListener { playing = false; position = 0 }
                        }
                    }.getOrNull()
                    player = ready
                    failed = ready == null
                    if (ready != null) { ready.start(); playing = true }
                }
            },
            Modifier.fillMaxWidth(),
            icon = RositIcons.Microphone,
        )
        if (failed) Text("This recording couldn’t be played.", color = MaterialTheme.colorScheme.error)
    }
}

/** Focused full-screen viewer; the dialog window inherits the screenshot protection of app lock. */
@Composable
fun PhotoViewer(file: File, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
            RositPhotoViewer(file, onClose)
        }
    }
}
