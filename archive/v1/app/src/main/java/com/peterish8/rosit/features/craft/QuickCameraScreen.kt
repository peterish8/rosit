package com.peterish8.rosit.features.craft

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import com.peterish8.rosit.R
import com.peterish8.rosit.data.SaveReceipt
import com.peterish8.rosit.design.LocalReducedMotion
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.ui.EditorViewModel
import com.peterish8.rosit.ui.Services
import kotlinx.coroutines.launch

internal const val MAX_QUICK_PHOTOS = 20

@Composable
internal fun QuickCameraScreen(
    editor: EditorViewModel,
    onClose: () -> Unit,
    onSaved: (SaveReceipt) -> Unit,
) {
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val state = editor.state
    val count = state.media.size
    val photoCount = if (count == 1) "1 photo" else "$count photos"
    val context = LocalContext.current
    val media = remember(context) { Services(context).media }
    val reduced = LocalReducedMotion.current

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { editor.flush() }
    fun close() {
        if (!state.importing && !state.saving) {
            editor.flush()
            onClose()
        }
    }

    if (!reviewing) {
        val window = LocalActivity.current?.window
        DisposableEffect(window) {
            val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
            val lightStatus = controller?.isAppearanceLightStatusBars
            val lightNavigation = controller?.isAppearanceLightNavigationBars
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
            onDispose {
                if (lightStatus != null) controller?.isAppearanceLightStatusBars = lightStatus
                if (lightNavigation != null) controller?.isAppearanceLightNavigationBars = lightNavigation
            }
        }
        RositTheme(darkTheme = true, reducedMotion = reduced) {
            CompositionLocalProvider(LocalContentColor provides RositTheme.colors.ink) {
                CameraCapture(editor::addCameraPhoto, requestOnOpen = true) { preview, shoot, flip, takingPhoto, cameraMessage ->
                    val busy = takingPhoto || state.importing || state.saving
                    val colors = RositTheme.colors
                    val printScale = remember { Animatable(1f) }
                    var previousCount by remember { mutableIntStateOf(count) }
                    LaunchedEffect(count, reduced) {
                        val added = count > previousCount
                        previousCount = count
                        if (added && !reduced) {
                            printScale.snapTo(0.84f)
                            printScale.animateTo(1f, tween(180))
                        } else printScale.snapTo(1f)
                    }
                    BackHandler { if (!busy) close() }
                    Column(
                        Modifier.fillMaxSize().background(colors.canvas).safeDrawingPadding()
                            .padding(horizontal = RositSpace.gutter, vertical = RositSpace.s),
                        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RositIconButton(RositIcons.Back, "Close camera", ::close, enabled = !busy)
                            Text("Quick Camera", Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.titleLarge)
                            RositTextButton("Done", { reviewing = true }, enabled = count > 0 && !busy)
                        }
                        preview(Modifier.fillMaxWidth().weight(1f).clip(RositShape.photo)
                            .background(colors.surface))
                        val status = state.message ?: cameraMessage ?: if (count >= MAX_QUICK_PHOTOS) {
                            "This memory has $MAX_QUICK_PHOTOS photos. Tap Done to review."
                        } else null
                        status?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodySmall) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                Modifier.weight(1f).clickable(
                                    enabled = count > 0 && !busy, role = Role.Button,
                                    onClickLabel = "Review photos", onClick = { reviewing = true },
                                ).heightIn(min = 48.dp).padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                state.media.lastOrNull()?.let { last ->
                                    Box(Modifier.size(52.dp).graphicsLayer {
                                        scaleX = printScale.value
                                        scaleY = printScale.value
                                    }) {
                                        if (count > 1) {
                                            Box(Modifier.align(Alignment.TopEnd).size(42.dp)
                                                .clip(RositShape.photo).background(colors.softSurface)
                                                .border(1.dp, colors.accent, RositShape.photo))
                                        }
                                        AsyncImage(media.stagedFile(last.stagingId), null,
                                            Modifier.align(Alignment.BottomStart).size(44.dp)
                                                .clip(RositShape.photo).border(2.dp, colors.ink, RositShape.photo),
                                            contentScale = ContentScale.Crop)
                                    }
                                }
                                Text(photoCount, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.labelMedium)
                            }
                            val ready = shoot != null && !busy && !state.loading && count < MAX_QUICK_PHOTOS
                            Box(
                                Modifier.size(76.dp).clip(CircleShape)
                                    .border(2.dp, colors.accent, CircleShape)
                                    .clickable(enabled = ready, role = Role.Button, onClick = { shoot?.invoke() })
                                    .semantics { contentDescription = "Take photo" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(61.dp).clip(CircleShape)
                                    .background(colors.ink.copy(alpha = if (ready) 1f else 0.45f)))
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                RositIconButton(R.drawable.ic_quick_camera_flip, "Switch camera",
                                    { flip?.invoke() }, enabled = flip != null && !busy)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    BackHandler { if (!state.saving) reviewing = false }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = state.media.firstOrNull { it.stagingId == selectedId } ?: state.media.lastOrNull()
    val photoStrip = rememberLazyListState()
    LaunchedEffect(selected?.stagingId, count, reduced) {
        val index = state.media.indexOfFirst { it == selected }
        if (index >= 0 && photoStrip.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            if (reduced) photoStrip.scrollToItem(index) else photoStrip.animateScrollToItem(index)
        }
    }
    var dictating by remember { mutableStateOf(false) }
    val reviewScroll = rememberScrollState()
    val reviewScope = rememberCoroutineScope()
    val entrance = remember { Animatable(if (reduced) 1f else 0f) }
    val lift = with(LocalDensity.current) { 12.dp.toPx() }
    LaunchedEffect(reduced) {
        if (reduced) entrance.snapTo(1f) else entrance.animateTo(1f, tween(200))
    }
    Column(
        Modifier.fillMaxSize().background(RositTheme.colors.canvas).safeDrawingPadding()
            .imePadding().padding(RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(reviewScroll),
            verticalArrangement = Arrangement.spacedBy(RositSpace.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RositIconButton(RositIcons.Back, "Back to camera", { reviewing = false }, enabled = !state.saving)
                Column(Modifier.weight(1f)) {
                    Text("Review memory", Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall)
                    Text(if (count == 1) "1 photo · One memory" else "$count photos · One memory",
                        style = MaterialTheme.typography.bodySmall, color = RositTheme.colors.mutedInk)
                }
            }
            RositTextField(
                state.body, { body -> editor.edit { it.copy(body = body) } },
                "Caption (optional)",
                Modifier.fillMaxWidth().onFocusChanged { focus ->
                    if (focus.hasFocus) reviewScope.launch {
                        if (reduced) reviewScroll.scrollTo(0) else reviewScroll.animateScrollTo(0)
                    }
                },
                enabled = !state.saving, minLines = 3, maxLines = 6,
            )
            CameraDictation(enabled = !state.saving, onListening = { dictating = it }) { words ->
                editor.edit { it.copy(body = listOf(it.body.trimEnd(), words).filter(String::isNotBlank).joinToString(" ")) }
            }
            selected?.let { photo ->
                val index = state.media.indexOf(photo) + 1
                Box(
                    Modifier.fillMaxWidth().height(220.dp).graphicsLayer {
                        alpha = entrance.value
                        translationY = (1f - entrance.value) * lift
                    }.clip(RositShape.photo).background(RositTheme.colors.paperShade)
                        .border(1.dp, RositTheme.colors.outline, RositShape.photo).padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (reduced) {
                        AsyncImage(media.stagedFile(photo.stagingId), "Photo $index of $count",
                            Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    } else {
                        Crossfade(selected, animationSpec = tween(160), label = "Photo preview") { current ->
                            current?.let {
                                val position = state.media.indexOf(it) + 1
                                AsyncImage(media.stagedFile(it.stagingId), "Photo $position of $count",
                                    Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Photo $index of $count", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    RositTextButton("Remove photo $index", { editor.removeMedia(photo) }, enabled = !state.saving)
                }
            }
            androidx.compose.foundation.lazy.LazyRow(state = photoStrip, horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                items(count, key = { state.media[it].stagingId }) { index ->
                    val photo = state.media[index]
                    val chosen = photo == selected
                    val colors = RositTheme.colors
                    Box(
                        Modifier.size(56.dp).clip(RositShape.photo).background(colors.paper)
                            .border(if (chosen) 2.dp else 1.dp, if (chosen) colors.accent else colors.outline, RositShape.photo)
                            .clickable(role = Role.Button, onClick = { selectedId = photo.stagingId })
                            .semantics { contentDescription = "Photo ${index + 1} of $count"; this.selected = chosen }
                            .padding(4.dp),
                    ) {
                        AsyncImage(media.stagedFile(photo.stagingId), null, Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop)
                    }
                }
            }
        }
        state.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error) }
        RositPrimaryButton(if (state.saving) "Saving…" else "Save memory",
            { editor.save(onSaved = onSaved) }, Modifier.fillMaxWidth(),
            enabled = state.canSave && count > 0 && !dictating)
    }
}

@Composable
private fun CameraDictation(enabled: Boolean, onListening: (Boolean) -> Unit, onWords: (String) -> Unit) {
    val context = LocalContext.current
    val latestWords by rememberUpdatedState(onWords)
    val latestListening by rememberUpdatedState(onListening)
    val available = remember(context) {
        Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }
    var service by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var stopping by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun finish() {
        val active = service
        service = null
        active?.destroy()
        stopping = false
        latestListening(false)
    }

    fun start() {
        if (Build.VERSION.SDK_INT < 31 || !available || service != null) return
        message = null
        try {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            service = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { if (service === recognizer) message = "Listening…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) {
                    if (service !== recognizer) return
                    finish()
                    message = "Dictation couldn’t finish. Try again or type your caption."
                }
                override fun onResults(results: Bundle?) {
                    if (service !== recognizer) return
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!words.isNullOrBlank()) latestWords(words)
                    finish()
                    message = if (words.isNullOrBlank()) "No speech was recognized." else "Dictation added. You can edit it."
                }
            })
            latestListening(true)
            message = "Starting dictation…"
            recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
        } catch (_: RuntimeException) {
            finish()
            message = "Dictation is unavailable. You can type your caption."
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) start() else message = "Microphone permission was declined. You can type your caption."
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (service != null) {
            finish()
            message = "Dictation stopped. Your caption is still here."
        }
    }
    DisposableEffect(Unit) { onDispose { if (service != null) finish() } }

    if (available) {
        RositTextButton(
            when {
                stopping -> "Finishing dictation…"
                service != null -> "Stop dictation"
                else -> "Dictate"
            },
            {
                val active = service
                if (active != null) {
                    stopping = true
                    active.stopListening()
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) start() else permission.launch(Manifest.permission.RECORD_AUDIO)
            },
            enabled = enabled && !stopping,
        )
    } else {
        Text("On-device dictation isn’t available here. You can type your caption.",
            style = MaterialTheme.typography.bodySmall)
    }
    message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall) }
}
