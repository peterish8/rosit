package com.peterish8.rosit.design

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape


import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peterish8.rosit.v2.*
import com.peterish8.rosit.v2.Icon as Icons

/* The shared pages are made of the same pieces as the rest of the app. */
object RositSpace {val s=10.dp;val gutter=28.dp}
object RositIcons {val More=Icons.More;val Buckets=Icons.Bucket}
enum class RositTint { Buckets }

/** A piece rises into place on a spring, as pieces do on the other pages. */
@Composable fun Modifier.rise(key: Any? = Unit, order: Int = 0): Modifier {
    val calm = LocalCalm.current; val pace = LocalPace.current
    val u = remember(key) { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(key) { if (!calm) { kotlinx.coroutines.delay((60 * order.coerceAtMost(6) / pace).toLong()); u.animateTo(1f, bounce(.82f, 220f, pace)) } }
    return graphicsLayer { alpha = u.value.coerceIn(0f, 1f); translationY = (1 - u.value) * 22.dp.toPx() }
}

/** Back and the name of the page, in the sky above the sheet, where every page has them. */
@Composable fun RositHeader(title:String,tint:RositTint,icon:ImageVector,onBack:()->Unit,content:@Composable ()->Unit) {
    // Back sits at 50 and the words below start under the top of the sheet, however tall the phone's own bar is.
    val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val top = (50.dp - bar).coerceAtLeast(4.dp)
    // This page is drawn at the phone's own text size, so the name is held to the size it has on every other page.
    val k = minOf(1f, 1.1f / LocalDensity.current.fontScale)
    Row(Modifier.fillMaxWidth().padding(top = top, bottom = (142.dp - bar - top - 48.dp).coerceAtLeast(20.dp)).rise(title), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        RositIconButton(Icons.Back, "Back", onBack)
        T(title, 24f * k, 48f * k, Modifier.weight(1f), track = -.02f, lines = 1)
        content()
    }
}
@Composable fun RositIconButton(icon:ImageVector,label:String,tap:()->Unit,enabled:Boolean=true) =
    Tap(label, tap, Modifier.size(48.dp), fill = Color.White.copy(alpha = .15f), enabled = enabled) { Glyph(icon, color = if (enabled) Color.White else DIM) }
/** The one white button. */
@Composable fun RositPrimaryButton(label:String,tap:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,loading:Boolean=false) {
    val on = enabled && !loading
    Tap(null, tap, modifier.heightIn(min=64.dp).rise(order = 1), RoundedCornerShape(32.dp), if (on) Color.White else Color.White.copy(alpha = .16f), enabled = on) {
        T(if (loading) "Working…" else label, 19f, 26f, Modifier.padding(horizontal = 24.dp, vertical = 14.dp), color = if (on) NIGHT_INK else DIM)
    }
}
/** One line of a list on the sheet. */
@Composable fun RositSecondaryButton(label:String,tap:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true) =
    Entry(label, modifier = modifier.rise(label, 2), enabled = enabled, onClick = tap)
@Composable fun RositTextButton(label:String,tap:()->Unit,enabled:Boolean=true) =
    Pill(label, fill = Color.White.copy(alpha = .1f), enabled = enabled, onClick = tap)
@Composable fun RositTextField(value:String,change:(String)->Unit,hint:String,minLines:Int,modifier:Modifier=Modifier,secret:Boolean=false,enabled:Boolean=true,
    options:androidx.compose.foundation.text.KeyboardOptions=androidx.compose.foundation.text.KeyboardOptions.Default,actions:androidx.compose.foundation.text.KeyboardActions=androidx.compose.foundation.text.KeyboardActions.Default) {
    Write(value, change, hint, modifier.fillMaxWidth().background(Color.White.copy(alpha = .1f), RoundedCornerShape(26.dp)).padding(horizontal = 20.dp, vertical = 14.dp).heightIn(min = (26 * minLines).dp),
        19f, 26f, single = minLines == 1, secret = secret, options = options, actions = actions, enabled = enabled)
}
