package com.peterish8.rosit.design

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** Soft Physics starting points in milliseconds. Review on a device before tuning. */
object RositMotion {
    const val PRESS = 120
    const val SELECTION = 220
    const val NAVIGATION = 260
    const val EXPAND = 350
    const val PHOTO_TUCK = 560
    const val ENVELOPE = 700

    val Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** A tween that collapses to an immediate state change under reduced motion. */
    fun <T> spec(durationMillis: Int, reducedMotion: Boolean): AnimationSpec<T> =
        if (reducedMotion) snap() else tween(durationMillis, easing = Easing)
}

/** True when travel, rotation and overshoot should be replaced by direct state changes. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** Follows the system "Remove animations" setting (animator duration scale 0). */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var reduced by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = read()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer,
        )
        reduced = read()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}
