package com.peterish8.rosit.features.sharing

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import com.peterish8.rosit.v2.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import androidx.compose.foundation.Canvas as Draw
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

internal val REACTIONS = listOf("❤️", "😂", "😮", "🥺", "🔥")

/** Upright, no larger than 1600, and drawn again so that nothing the camera wrote travels with it. */
internal fun upright(file: File, max: Int = 1600): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    file.inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    val options = BitmapFactory.Options().apply { inSampleSize = 1; while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > max) inSampleSize *= 2 }
    val raw = file.inputStream().use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val turn = Matrix()
    when (runCatching { file.inputStream().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)) {
        2 -> turn.setScale(-1f, 1f)
        3 -> turn.setRotate(180f)
        4 -> turn.setScale(1f, -1f)
        5 -> { turn.setRotate(90f); turn.postScale(-1f, 1f) }
        6 -> turn.setRotate(90f)
        7 -> { turn.setRotate(-90f); turn.postScale(-1f, 1f) }
        8 -> turn.setRotate(-90f)
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, turn, true)
}

/** The small upright picture on a memory's card, well under the server's 256 KB. */
internal fun cover(file: File): ByteArray = flatten(checkNotNull(upright(file, 440)), emptyList())

/** Lines are kept as fractions of the picture, so what was drawn on screen lands in the same place. */
internal fun flatten(photo: Bitmap, lines: List<List<Offset>>): ByteArray {
    val out = photo.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; style = Paint.Style.STROKE
        strokeWidth = out.width / 90f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    lines.forEach { line -> line.zipWithNext { a, b -> canvas.drawLine(a.x * out.width, a.y * out.height, b.x * out.width, b.y * out.height, pen) } }
    return ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 85, it); out.recycle() }.toByteArray()
}

/** The photo just taken: draw on it, add a few words, send it. */
@Composable
internal fun NewMoment(file: File, sending: Boolean, issue: String?, close: () -> Unit, send: (ByteArray, String) -> Unit) {
    var photo by remember(file) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(file) { mutableStateOf(false) }
    var caption by remember(file) { mutableStateOf("") }
    val lines = remember(file) { mutableStateListOf<List<Offset>>() }
    LaunchedEffect(file) { photo = withContext(Dispatchers.Default) { upright(file) }; failed = photo == null }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        RositHeader("New moment", RositTint.Buckets, com.peterish8.rosit.v2.Icon.Camera, close) {}
        val image = photo
        if (image == null) Surface(shape = RoundedCornerShape(20.dp), color = FROST, contentColor = Color.White) {
            Text(if (failed) "That photo didn’t open. Go back and take another." else "Opening…", Modifier.padding(16.dp))
        } else {
            var w by remember { mutableFloatStateOf(1f) }
            var h by remember { mutableFloatStateOf(1f) }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(image.width.toFloat() / image.height).clip(RoundedCornerShape(24.dp))
                    .onSizeChanged { w = it.width.toFloat(); h = it.height.toFloat() }
                    .pointerInput(image) {
                        detectDragGestures(onDragStart = { lines.add(listOf(Offset(it.x / w, it.y / h))) }) { change, _ ->
                            lines[lines.lastIndex] = lines.last() + Offset(change.position.x / w, change.position.y / h)
                        }
                    }.semantics { contentDescription = "Your photo. Draw on it with a finger." }) {
                    Image(image.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                    Draw(Modifier.matchParentSize()) {
                        lines.forEach { line -> line.zipWithNext { a, b ->
                            drawLine(Color.White, Offset(a.x * size.width, a.y * size.height), Offset(b.x * size.width, b.y * size.height), size.width / 90f, StrokeCap.Round)
                        } }
                    }
                }
            }
            Surface(Modifier.fillMaxWidth().padding(vertical = 8.dp), RoundedCornerShape(28.dp), FROST, Color.White) {
                Column(Modifier.padding(10.dp)) {
                    if (issue != null) Text(issue, Modifier.padding(6.dp))
                    Write(caption, { if (it.length <= 120) caption = it }, "Add a few words", Modifier.fillMaxWidth().background(Color.White.copy(alpha = .1f), RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
                        18f, 26f, enabled = !sending)
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Send is measured first, so large text wraps this one and never the white button.
                        Box(Modifier.weight(1f)) { RositTextButton("Undo drawing", { lines.removeLastOrNull() }, enabled = !sending && lines.isNotEmpty()) }
                        val scope = rememberCoroutineScope()
                        RositPrimaryButton(if (sending) "Sending…" else "Send", {
                            val drawn = lines.toList()
                            val words = caption
                            scope.launch { send(withContext(Dispatchers.Default) { flatten(image, drawn) }, words) }
                        }, enabled = !sending)
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberPhoto(service: SharedService, media: SessionMedia, id: String, side: Int = 1600): Pair<ImageBitmap?, Boolean> {
    var image by remember(id) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        try {
            val bytes = media.load(service, id)
            image = withContext(Dispatchers.Default) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, this); inJustDecodeBounds = false
                    inSampleSize = 1; while (maxOf(outWidth, outHeight) / inSampleSize > side) inSampleSize *= 2 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }
            failed = image == null
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    return image to failed
}

/** One moment: the photo, its words, and everyone's reactions. */
@Composable
internal fun Moment(message: JSONObject, service: SharedService, media: SessionMedia, view: (Pose?) -> Unit, react: (String) -> Unit, remove: () -> Unit) {
    val id = message.optString("photo")
    if (id.isEmpty()) { Text("Photo removed", Modifier.padding(16.dp, 10.dp)); return }
    val (image, failed) = rememberPhoto(service, media, id)
    val all = message.optJSONArray("reactions")?.rows().orEmpty()
    var open by remember { mutableStateOf(false) }
    if (image != null) Box {
        Image(image, "Photo", Modifier.opens("$GUEST:${message.getLong("seq")}", "Open photo", 22f, view).fillMaxWidth().aspectRatio((image.width.toFloat() / image.height).coerceIn(.7f, 1.6f)),
            contentScale = ContentScale.Crop)
        // A reaction pops in where it lands; with reduced motion it is simply there.
        val pop = ms(220)
        androidx.compose.animation.AnimatedContent(all.joinToString("") { it.getString("emoji") }, Modifier.align(Alignment.BottomStart).padding(10.dp), label = "reaction",
            transitionSpec = { (fadeIn(tween(pop)) + scaleIn(tween(pop, easing = EASE), .6f)) togetherWith fadeOut(tween(pop / 2)) }) { marks ->
            if (marks.isNotEmpty()) Surface(shape = RoundedCornerShape(16.dp), color = FROST, contentColor = Color.White) {
                Text(marks, Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
    }
    else if (failed) Text("This photo didn’t open.", Modifier.padding(16.dp, 10.dp))
    // A square is held for it until its own shape is known.
    else Box(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) { Text("Opening photo…") }
    message.optString("text").takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) }
    val mine = message.myReaction()
    Row(Modifier.padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        BubbleButton("React", Modifier.semantics { stateDescription = mine?.let { "You reacted $it" } ?: "No reaction from you" }) { open = !open }
        if (message.getBoolean("mine")) BubbleButton("Remove", open = remove)
    }
    Appear(open) { @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp), Arrangement.spacedBy(4.dp)) {
        REACTIONS.forEach { emoji -> Tap(null, { open = false; react(emoji) }, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), fill = LocalContentColor.current.copy(alpha = if (emoji == mine) .22f else 0f), chosen = emoji == mine) { Text(emoji, style = MaterialTheme.typography.titleLarge) } }
    } }
}

internal fun JSONObject.myReaction() = optJSONArray("reactions")?.rows()?.firstOrNull { it.getBoolean("mine") }?.getString("emoji")

/** A photo from the chat as the letter page reads it: its few words are the title, and the rest of them the letter. */
internal fun photoCopy(message: JSONObject, menu: List<Item>): Copy {
    val words = message.optString("text").trim(); val title = plainTitle(words)
    return Copy(title.ifBlank { "A photo" }, meta = if (message.getBoolean("mine")) "Sent by you." else "Sent to you.", photos = listOf(message.getString("photo")),
        story = words.takeUnless { it.trimEnd('.', ',', '…') == title }, menu = menu, cover = message.getString("photo"))
}

/** Every photo sent here, newest first, side by side like the memories of Home. Null until the first answer. */
@Composable
internal fun Moments(rows: List<JSONObject>?, back: () -> Unit, older: () -> Unit, service: SharedService, media: SessionMedia, open: (JSONObject, Pose?) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        RositHeader("Moments", RositTint.Buckets, com.peterish8.rosit.v2.Icon.Photo, back) {}
        // One whose photo was taken away leaves no gap here.
        val all = rows?.filter { it.optString("photo").isNotEmpty() }
        // Where everything fetched so far was taken away, older photos are still asked for.
        if (all?.isEmpty() == true && rows.isNotEmpty()) LaunchedEffect(rows.size) { older() }
        if (all.isNullOrEmpty()) Surface(shape = RoundedCornerShape(20.dp), color = FROST, contentColor = Color.White) {
            Text(if (rows == null) "Opening photos…" else "No photos yet. Take one with the camera in chat.", Modifier.padding(16.dp))
        } else {
            val grid = rememberLazyStaggeredGridState()
            val end by remember { derivedStateOf { !grid.canScrollForward } }
            LaunchedEffect(end, rows.size) { if (end) older() }
            LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(2), Modifier.weight(1f).fillMaxWidth(), grid, PaddingValues(bottom = 24.dp), verticalItemSpacing = 8.dp, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(all, key = { it.getLong("seq") }) { message -> Brick(message, service, media) { open(message, it) } }
            }
        }
    }
}

@Composable
private fun Brick(message: JSONObject, service: SharedService, media: SessionMedia, open: (Pose?) -> Unit) {
    val (image, failed) = rememberPhoto(service, media, message.getString("photo"), 800)
    val words = message.optString("text"); val marks = message.optJSONArray("reactions")?.rows().orEmpty().joinToString("") { it.getString("emoji") }
    val name = listOf(if (message.getBoolean("mine")) "Photo from you" else "Photo from them", words, marks).filter(String::isNotBlank).joinToString(", ")
    Box(Modifier.fillMaxWidth().height(Stage.BRICKS[Math.floorMod(message.getLong("seq"), Stage.BRICKS.size)].dp).clip(RoundedCornerShape(26.dp)).background(FROST)
        .opens("$GUEST:${message.getLong("seq")}", "Open photo", 26f, open).clearAndSetSemantics { contentDescription = name }) {
        if (image != null) Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        else Text(if (failed) "This photo didn’t open." else "Opening…", Modifier.align(Alignment.Center).padding(12.dp), Color.White)
        if (words.isNotBlank()) Text(words, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 12.dp, bottom = 13.dp), Color.White, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge.copy(shadow = LIFT))
        if (marks.isNotEmpty()) Surface(Modifier.align(Alignment.TopEnd).padding(8.dp), RoundedCornerShape(16.dp), FROST) { Text(marks, Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
    }
}
