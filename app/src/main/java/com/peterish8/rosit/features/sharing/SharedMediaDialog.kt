package com.peterish8.rosit.features.sharing

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.peterish8.rosit.design.RositTextButton
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SharedMediaDialog(service: SharedService, item: SharedContribution, cache: SessionMedia? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioFile = remember(item.id) { File(context.cacheDir, "shared-audio-${UUID.randomUUID()}") }
    var player by remember(item.id) { mutableStateOf<MediaPlayer?>(null) }
    var picture by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var audioReady by remember(item.id) { mutableStateOf(false) }
    var playing by remember(item.id) { mutableStateOf(false) }
    var loading by remember(item.id) { mutableStateOf(true) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }
    var retry by remember(item.id) { mutableStateOf(0) }
    DisposableEffect(item.id) {
        onDispose { player?.release(); audioFile.delete() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (playing) { player?.pause(); playing = false }
    }
    LaunchedEffect(item.id, retry) {
        loading = true
        error = null
        try {
            val bytes = cache?.load(service, checkNotNull(item.mediaId)) ?: service.download(checkNotNull(item.mediaId))
            if (item.kind == "photo") {
                picture = withContext(Dispatchers.Default) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)).asImageBitmap()
                }
            } else {
                withContext(Dispatchers.IO) { audioFile.writeBytes(bytes) }
                audioReady = true
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { error = "Couldn’t open this memory. Check your access and connection." }
        finally { if (!currentCoroutineContext().isActive) audioFile.delete(); loading = false }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item.kind == "photo") "Shared photo" else "Shared voice recording") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (loading) Text("Loading…")
                error?.let { Text(it); RositTextButton("Retry", { retry++ }) }
                picture?.let { Image(it, "Shared photo", Modifier.fillMaxWidth().heightIn(max = 400.dp), contentScale = ContentScale.Fit) }
                if (audioReady) RositTextButton(if (playing) "Pause recording" else "Play recording", {
                    scope.launch {
                        try {
                            if (playing) { player?.pause(); playing = false }
                            else {
                                if (player == null) player = withContext(Dispatchers.IO) {
                                    val candidate = MediaPlayer()
                                    try { candidate.setDataSource(audioFile.absolutePath); candidate.prepare(); candidate }
                                    catch (e: Exception) { candidate.release(); throw e }
                                }
                                player?.setOnCompletionListener { playing = false }
                                player?.start(); playing = true
                            }
                        } catch (e: CancellationException) { throw e } catch (_: Exception) { error = "Couldn’t play this recording." }
                    }
                })
                item.text?.let { Text(it) }
            }
        },
        confirmButton = { RositTextButton("Close", onDismiss) },
    )
}
