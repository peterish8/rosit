package com.peterish8.rosit.features.craft

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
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
import java.io.File

/** Full screen photo with bounded zoom, pan and tap-accessible/system Back close. */
@Composable
fun RositPhotoViewer(
    file: File,
    onClose: () -> Unit,
    albumPosition: Pair<Int, Int>? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
) {
    var scale by remember(file) { mutableFloatStateOf(1f) }
    var offsetX by remember(file) { mutableFloatStateOf(0f) }
    var offsetY by remember(file) { mutableFloatStateOf(0f) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = file, contentDescription = "Photo. Pinch to zoom and drag to look around.", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().pointerInput(file) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    val boundX = size.width * (scale - 1f) / 2f
                    val boundY = size.height * (scale - 1f) / 2f
                    offsetX = (offsetX + pan.x).coerceIn(-boundX, boundX)
                    offsetY = (offsetY + pan.y).coerceIn(-boundY, boundY)
                }
            }.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX; translationY = offsetY }
        )
        RositTextButton("Close photo", onClose, Modifier.align(Alignment.TopEnd).padding(16.dp))
        if (albumPosition != null) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (onPrevious != null) RositSecondaryButton("Previous photo", onPrevious, Modifier.weight(1f))
                androidx.compose.material3.Text("${albumPosition.first} of ${albumPosition.second}", Modifier.align(Alignment.CenterVertically))
                if (onNext != null) RositSecondaryButton("Next photo", onNext, Modifier.weight(1f))
            }
        }
    }
}
