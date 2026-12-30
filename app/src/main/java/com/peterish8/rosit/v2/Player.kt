package com.peterish8.rosit.v2

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.blur
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.peterish8.rosit.data.clipTime
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** One clip open over whatever screen asked for it. [source] is a kept memory, or null for the one being made. */
data class Showing(val source: String?, val at: Int = 0)

/** What the player is doing with the clip in front. */
internal enum class Reeling { Opening, Paused, Playing, Ended, Failed }

/**
 * Plays one clip at a time, straight from private storage. It never starts by itself, lets go of the
 * decoder whenever the picture goes away, and ignores anything an earlier clip says late.
 */
@Stable internal class Projector(context: Context) {
    var state by mutableStateOf(Reeling.Opening); private set
    var width by mutableIntStateOf(0); private set
    var height by mutableIntStateOf(0); private set
    var at by mutableLongStateOf(0L); private set
    var length by mutableLongStateOf(0L); private set
    private var player: MediaPlayer? = null
    private var ready = false
    private var surface: Surface? = null
    private var file: File? = null

    private val audio = context.getSystemService(AudioManager::class.java)
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(sound)
        .setOnAudioFocusChangeListener { if (it < 0) pause() }.build()

    fun show(next: File, millis: Long) {
        if (next == file) return
        // The old size stays until the new clip says its own, so the picture that is fading out is not pulled out of shape.
        release(); file = next; at = 0; length = millis; state = Reeling.Opening
        open()
    }
    fun surface(next: Surface?) {
        release(); surface?.release(); surface = next
        if (next != null) open()
    }
    private fun open() {
        val source = file ?: return; val on = surface ?: return
        if (!source.isFile) { state = Reeling.Failed; return }
        state = Reeling.Opening
        val next = MediaPlayer(); player = next
        try {
            next.setAudioAttributes(sound); next.setSurface(on)
            next.setOnVideoSizeChangedListener { m, w, h -> if (m === player) { width = w; height = h } }
            next.setOnPreparedListener {
                if (it === player) {
                    ready = true; length = it.duration.toLong().coerceAtLeast(0)
                    // Seeking also puts a first picture on the glass without playing anything.
                    it.seekTo(at.coerceIn(0, length), MediaPlayer.SEEK_CLOSEST); state = Reeling.Paused
                }
            }
            next.setOnCompletionListener { if (it === player) { state = Reeling.Ended; at = length; quiet() } }
            next.setOnErrorListener { m, _, _ -> if (m === player) { release(); state = Reeling.Failed }; true }
            next.setDataSource(source.path); next.prepareAsync()
        } catch (_: Exception) { release(); state = Reeling.Failed }
    }
    fun toggle() { if (state == Reeling.Playing) pause() else play() }
    fun play() {
        val now = player?.takeIf { ready } ?: return
        if (audio?.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_FAILED) return
        if (state == Reeling.Ended || at >= length - 100) { now.seekTo(0); at = 0 }
        now.start(); state = Reeling.Playing
    }
    fun pause() {
        if (state != Reeling.Playing) return
        follow(); runCatching { player?.pause() }; state = Reeling.Paused; quiet()
    }
    fun seek(to: Long) {
        val now = player?.takeIf { ready } ?: return
        at = to.coerceIn(0, length); now.seekTo(at, MediaPlayer.SEEK_CLOSEST)
        if (state == Reeling.Ended && at < length) state = Reeling.Paused
    }
    fun follow() { if (state == Reeling.Playing) player?.let { at = it.currentPosition.toLong().coerceIn(0, max(0, length)) } }
    fun retry() { release(); open() }
    private fun quiet() { audio?.abandonAudioFocusRequest(focus) }
    private fun release() {
        ready = false; player?.release(); player = null; quiet()
        if (state == Reeling.Playing) state = Reeling.Paused
    }
    fun close() { release(); surface?.release(); surface = null; file = null }
}

// Keep the video texture sharp. The translucent rim and tint need no frame readback.
@Composable private fun Modifier.playerGlass(): Modifier {
    val shape = RoundedCornerShape(26.dp)
    val tint = remember { Brush.verticalGradient(listOf(Color(0xAA45435B), Color(0xC7171930))) }
    val edge = remember { Brush.verticalGradient(listOf(Color.White.copy(alpha = .32f), Color.White.copy(alpha = .09f))) }
    return background(tint, shape).border(1.dp, edge, shape)
}

/** The clips of the memory being made, or of a kept one. */
internal fun Flow.clips(source: String?): List<Clip> =
    if (source == null) c.state.videos.map { Clip(it.stagingId, c.file(it), null, 0) }
    else st.mem(source)?.videos.orEmpty()

/** Plays a clip in the same place as its photo in a mixed-media memory. */
@Composable internal fun InlineVideoLayer(f: Flow, tape: Tape) {
    val st = f.st
    val memory = st.open ?: return
    if (st.s != "letter" || st.showing != null) return
    val clip = (memory.reelItems.getOrNull(st.reelIndex) as? MemorySlide.Video)?.clip ?: return
    val picture = st.sprites.firstOrNull { it.key == "m:${memory.id}" } ?: return
    val context = LocalContext.current
    val projector = remember(clip.id) { Projector(context.applicationContext) }
    var active by remember(clip.id) { mutableStateOf(false) }
    var startRequested by remember(clip.id) { mutableStateOf(false) }
    var controls by remember(clip.id) { mutableStateOf(false) }
    val m = st.m

    LaunchedEffect(st.view, clip.id) {
        if (st.view) {
            active = true
            controls = true
            startRequested = true
            tape.pause()
        } else {
            startRequested = false
            controls = false
            projector.pause()
        }
    }
    if (active) {
        DisposableEffect(clip.id, projector) {
            tape.pause()
            val noisy = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) { projector.pause() }
            }
            ContextCompat.registerReceiver(context, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            onDispose { runCatching { context.unregisterReceiver(noisy) }; projector.close() }
        }
        LaunchedEffect(clip.id) { projector.show(clip.file, clip.millis) }
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { startRequested = false; projector.pause() }
        LaunchedEffect(startRequested, projector.state) {
            if (st.view && startRequested && projector.state in listOf(Reeling.Paused, Reeling.Ended)) {
                startRequested = false
                projector.play()
            }
        }
        LaunchedEffect(projector.state, clip.id) {
            if (st.view && projector.state == Reeling.Ended && !st.still && !st.reelPaused && st.s == "letter") {
                delay(350)
                if (st.view) st.turn(1)
            }
        }
        LaunchedEffect(controls, projector.state) {
            if (controls && projector.state == Reeling.Playing) {
                delay(3200)
                controls = false
            }
        }
    }

    m.tick
    val ff = picture.f.x
    val vw = m["vw"]
    val up = m["sc"]
    val width = max(1f, picture.w.x)
    val height = max(1f, picture.h.x + (st.h + st.foot - 470 - st.ly) * vw * ff)
    val x = picture.x.x + st.nudgeX(picture.key)
    val y = picture.y.x - st.offset(picture.list) - up * (480 + st.ly) + st.nudgeY(picture)
    val gap = (maxOf(x, 390 - x - width, picture.y.x) / 46).coerceIn(0f, 1f)
    val round = min(picture.r.x, width / 2) * (1 - ff + ff * gap * gap * (3 - 2 * gap))
    val sourceRatio = if (projector.width > 0 && projector.height > 0) projector.width / projector.height.toFloat() else 4f / 3f
    val boxRatio = width / height
    val calm = LocalCalm.current
    Box(
        Modifier.at(x, y).box(width, height)
            .graphicsLayer { m.tick; alpha = picture.o.x; rotationZ = picture.a.x; shape = RoundedCornerShape(round.dp); this.clip = true }
    ) {
        if (active) {
            Box(Modifier.fillMaxSize().background(Color(memory.tint))) {
                clip.still?.let {
                    coil3.compose.AsyncImage(it, null, Modifier.fillMaxSize().blur(36.dp),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop, alpha = .68f)
                }
                Box(Modifier.fillMaxSize().background(Color(0x55070915)))
            }
            androidx.compose.runtime.key(clip.id) {
            AndroidView({ made ->
                TextureView(made).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { projector.surface(Surface(s)) }
                        override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = Unit
                        override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { projector.surface(null); return true }
                        override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
                    }
                }
            }, Modifier.fillMaxSize().graphicsLayer {
                m.tick
                val zoom = 1 + (m["zm"] - 1) * vw
                scaleX = min(1f, sourceRatio / boxRatio) * zoom
                scaleY = min(1f, boxRatio / sourceRatio) * zoom
                translationX = m["zx"] * vw * density
                translationY = m["zy"] * vw * density
            }, update = { it.keepScreenOn = projector.state == Reeling.Playing })
            }
        }
        if (st.view) {
            Box(Modifier.fillMaxSize().reelGestures(st, memory.reelItems.size) { controls = !controls })

        }
        androidx.compose.animation.AnimatedVisibility(
            visible = active && st.view && (controls || projector.state != Reeling.Playing),
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = (24 + st.foot).dp),
            enter = fadeIn(tween(if (calm) 0 else 180)), exit = fadeOut(tween(if (calm) 0 else 220))
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .playerGlass()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (projector.state == Reeling.Failed) {
                    T("Couldn’t play this video.", 14f, 20f, color = SOFT, lines = 2, most = 1.2f)
                    Tap("Try video again", { projector.retry(); startRequested = true }, Modifier.heightIn(min = 48.dp)) {
                        T("Try again", 15f, 20f, lines = 1, most = 1.2f)
                    }
                } else Track(projector)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Tap(if (projector.state == Reeling.Playing) "Pause video" else "Play video", {
                        if (projector.state == Reeling.Failed) { projector.retry(); startRequested = true } else projector.toggle()
                        controls = true
                    }, Modifier.size(48.dp)) {
                        Glyph(if (projector.state == Reeling.Playing) Icon.Pause else Icon.Play, 22f)
                    }
                }
            }
        }
        if (!st.view) {
            Tap("Play video, ${clipTime(clip.millis)}", {
                st.look(true)
            }, Modifier.align(Alignment.Center).size(64.dp), fill = Color(7, 10, 30, 190)) { Glyph(Icon.Play, 28f) }
        }
    }
}

/** Opens a clip. The voice stops first, so the two are never heard together. */
fun Flow.watch(source: String?, at: Int = 0) { st.menu = false; st.showing = Showing(source, at) }

@Composable fun ClipViewer(f: Flow, tape: Tape) {
    val st = f.st; val m = st.m; val asked = st.showing; val found = asked?.let { f.clips(it.source) }.orEmpty()
    if (asked != null && found.isEmpty()) LaunchedEffect(asked) { st.showing = null }
    // It comes and goes like every other piece, so what was open stays on the glass until it is gone.
    val live = asked != null && found.isNotEmpty()
    val showing = held(live, asked); val clips = held(live, found)
    if (showing == null || clips.isEmpty() || !live && !m.seen { m["cl"] > .01f }) return
    val at = showing.at.coerceIn(clips.indices); val clip = clips[at]
    val context = LocalContext.current
    val projector = remember { Projector(context.applicationContext) }
    DisposableEffect(projector) {
        tape.pause()
        // Headphones pulled out: stop, rather than carry on through the speaker.
        val noisy = object : BroadcastReceiver() { override fun onReceive(c: Context?, intent: Intent?) { projector.pause() } }
        ContextCompat.registerReceiver(context, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(noisy) }; projector.close() }
    }
    LaunchedEffect(clip.id) { projector.show(clip.file, clip.millis) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { projector.pause() }
    LaunchedEffect(live) { if (!live) projector.pause() }

    fun go(to: Int) { st.showing = showing.copy(at = to.coerceIn(clips.indices)) }
    val failed = projector.state == Reeling.Failed; val title = if (clips.size > 1) "Video ${at + 1} of ${clips.size}" else "Video"
    val shade by animateFloatAsState(if (failed || projector.state == Reeling.Opening) 0f else 1f, tween(ms(200)), label = "picture")
    CompositionLocalProvider(LocalLive provides live) { Box(Modifier.box(390f, st.h + st.foot).graphicsLayer { m.tick; alpha = m["cl"].coerceIn(0f, 1f) }.background(NIGHT_SHEET)
        .then(if (live) Modifier.semantics { paneTitle = title }.pointerInput(Unit) { detectTapGestures { } } else Modifier.clearAndSetSemantics { })) {
        Box(Modifier.fillMaxSize().graphicsLayer { m.tick; translationY = (1 - m["cl"]) * 16 * density }) {
            // From the bottom up: the last lines clear the phone's own buttons, then the controls, and the picture has the rest.
            val top = 112f; val low = st.h - 284f; val room = (low - 16 - top).coerceAtLeast(200f)
            val shape = if (projector.width > 0 && projector.height > 0) projector.width / projector.height.toFloat() else 3f / 4
            val wide = min(390f, room * shape); val high = wide / shape
            Box(Modifier.at((390f - wide) / 2, top + (room - high) / 2).box(wide, high).pointerInput(clip.id) { detectTapGestures { projector.toggle() } }) {
                // A still of the clip holds its place until the first frame is ready.
                if (!failed) clip.still?.let { coil3.compose.AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
                AndroidView({ made ->
                    TextureView(made).apply {
                        isOpaque = false
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { projector.surface(Surface(s)) }
                            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = Unit
                            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { projector.surface(null); return true }
                            override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
                        }
                    }
                    // Never wholly clear: a view that is not drawn gets no surface, and the clip could not open.
                }, Modifier.fillMaxSize().graphicsLayer { alpha = shade.coerceAtLeast(.01f) },
                    // A screen that goes dark by itself would lock Rosit in the middle of the clip.
                    update = { it.keepScreenOn = projector.state == Reeling.Playing })
            }
            if (failed) Box(Modifier.at(24f, top).box(342f, room), Alignment.Center) {
                T("Couldn’t play this video. Tap play to retry.", 20f, 29f, Modifier.width(290.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = SOFT, align = TextAlign.Center)
            }
            Tap("Close video", { st.showing = null }, Modifier.at(16f, 50f).box(48f, 48f), fill = Color.White.copy(alpha = .15f)) { Glyph(Icon.Close) }
            if (clips.size > 1) T(title, 18f, 26f, Modifier.at(72f, 61f).width(246.dp), lines = 1, most = 1.15f, tabular = true, align = TextAlign.Center)

            Column(Modifier.at(24f, low).box(342f, 160f).playerGlass().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp, Alignment.Bottom), Alignment.CenterHorizontally) {
                if (!failed) Track(projector)
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    val several = clips.size > 1
                    if (several) Tap("Previous video", { go(at - 1) }, Modifier.size(48.dp), enabled = at > 0) { Glyph(Icon.Back, color = if (at > 0) Color.White else DIM.copy(alpha = .3f)) }
                    Tap(when (projector.state) { Reeling.Playing -> "Pause"; Reeling.Ended -> "Play again"; Reeling.Failed -> "Try again"; else -> "Play" }, { if (failed) projector.retry() else projector.toggle() }, Modifier.size(72.dp),
                        fill = Color.White, enabled = projector.state != Reeling.Opening) { Glyph(if (projector.state == Reeling.Playing) Icon.Pause else Icon.Play, 30f, NIGHT_INK) }
                    if (several) Tap("Next video", { go(at + 1) }, Modifier.size(48.dp), enabled = at < clips.lastIndex) { Glyph(Icon.Next, color = if (at < clips.lastIndex) Color.White else DIM.copy(alpha = .3f)) }
                }
            }
            Box(Modifier.at(24f, st.h - 88f).width(342.dp), contentAlignment = Alignment.Center) {
                // The viewer steps aside, because the way to undo this is on the screen under it.
                Tap(null, {
                    projector.pause()
                    if (showing.source == null) {
                        val item = f.c.state.videos.getOrNull(at) ?: return@Tap
                        val place = f.c.state.draft.media.indexOf(item)
                        f.c.drop(item); f.a.say("Video taken out", "Undo") { f.c.putBack(item, place) }
                    } else st.mem(showing.source)?.let { f.a.removeVideo(it, clip); st.frame = 0 }
                    st.showing = null
                }, Modifier.size(width = 180.dp, height = 48.dp), RoundedCornerShape(24.dp)) { T("Remove video", 16f, 22f, color = Color(0xFFFF7A72), lines = 1, most = 1.2f) }
            }
        }
    } }
}

/** Where the clip is and how long it runs. Drag or tap to move; a screen reader can set it too. */
@Composable private fun Track(p: Projector) {
    // Only the visible scrubber needs a clock. Pause still reads the exact position.
    LaunchedEffect(p, p.state) {
        while (p.state == Reeling.Playing) { p.follow(); delay(100) }
    }
    var held by remember { mutableFloatStateOf(-1f) }
    val u = if (held >= 0) held else if (p.length > 0) p.at / p.length.toFloat() else 0f
    Box(Modifier.fillMaxWidth().height(48.dp)
        .semantics {
            contentDescription = "Position"; stateDescription = "${clipTime(p.at)} of ${clipTime(p.length)}"
            progressBarRangeInfo = ProgressBarRangeInfo(u.coerceIn(0f, 1f), 0f..1f)
            setProgress { p.seek((it * p.length).toLong()); true }
        }
        .pointerInput(p) { detectTapGestures { p.seek((it.x / size.width * p.length).toLong()) } }
        .pointerInput(p) {
            detectHorizontalDragGestures({ held = (it.x / size.width).coerceIn(0f, 1f) },
                { if (held >= 0) p.seek((held * p.length).toLong()); held = -1f }, { held = -1f }) { change, _ ->
                change.consume(); held = (change.position.x / size.width).coerceIn(0f, 1f)
            }
        }
        .drawBehind {
            val high = 4.dp.toPx(); val y = (size.height - high) / 2; val done = size.width * u.coerceIn(0f, 1f); val round = CornerRadius(high / 2)
            drawRoundRect(Color.White.copy(alpha = .24f), Offset(0f, y), Size(size.width, high), round)
            drawRoundRect(Color.White, Offset(0f, y), Size(done, high), round)
            drawCircle(Color.White, 8.dp.toPx(), Offset(done, size.height / 2))
        })
    Box(Modifier.fillMaxWidth()) {
        T(clipTime(if (held >= 0) (held * p.length).toLong() else p.at), 15f, 20f, Modifier.align(Alignment.CenterStart), color = SOFT, tabular = true, most = 1.2f)
        T(if (p.state == Reeling.Opening) "Opening…" else clipTime(p.length), 15f, 20f, Modifier.align(Alignment.CenterEnd), color = SOFT, tabular = true, most = 1.2f)
    }
}
