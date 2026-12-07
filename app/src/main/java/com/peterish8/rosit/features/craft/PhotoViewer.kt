package com.peterish8.rosit.features.craft

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTheme
import java.io.File

/** Full screen photo with bounded zoom, pan and tap-accessible/system Back close. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RositPhotoViewer(
    file: File,
    onClose: () -> Unit,
    albumPosition: Pair<Int, Int>? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onZoomChanged: (Boolean) -> Unit = {},
) {
    var scale by remember(file) { mutableFloatStateOf(1f) }
    var offsetX by remember(file) { mutableFloatStateOf(0f) }
    var offsetY by remember(file) { mutableFloatStateOf(0f) }
    LaunchedEffect(scale) { onZoomChanged(scale > 1f) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = file, contentDescription = "Photo. Pinch to zoom and drag to look around.", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().pointerInput(file) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val transform = event.changes.count { it.pressed } >= 2 || scale > 1f
                        if (transform) {
                            val pan = event.calculatePan()
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            val boundX = size.width * (scale - 1f) / 2f
                            val boundY = size.height * (scale - 1f) / 2f
                            offsetX = (offsetX + pan.x).coerceIn(-boundX, boundX)
                            offsetY = (offsetY + pan.y).coerceIn(-boundY, boundY)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX; translationY = offsetY }
        )
        RositTextButton("Close photo", onClose, Modifier.align(Alignment.TopEnd).padding(16.dp))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(RositTheme.colors.surface).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RositTextButton("Zoom out", {
                    scale = (scale / 1.5f).coerceAtLeast(1f)
                    offsetX = 0f; offsetY = 0f
                }, enabled = scale > 1f)
                RositTextButton("Zoom in", { scale = (scale * 1.5f).coerceAtMost(5f) }, enabled = scale < 5f)
                RositTextButton("Reset zoom", { scale = 1f; offsetX = 0f; offsetY = 0f }, enabled = scale > 1f)
            }
            if (albumPosition != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onPrevious != null) RositTextButton("Previous photo", onPrevious)
                    androidx.compose.material3.Text("${albumPosition.first} of ${albumPosition.second}")
                    if (onNext != null) RositTextButton("Next photo", onNext)
                }
            }
        }
    }
}
