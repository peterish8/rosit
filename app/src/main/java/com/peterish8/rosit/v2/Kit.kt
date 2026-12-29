package com.peterish8.rosit.v2

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.peterish8.rosit.R
import kotlin.math.max
import kotlin.math.min

/** Three cut weights rather than one variable file: some phones draw a variable font at its default weight only. */
val hanken = FontFamily(Font(R.font.hanken_regular, FontWeight(400)), Font(R.font.hanken_medium, FontWeight(500)), Font(R.font.hanken_semibold, FontWeight(600)))

/** How large the owner has set text on this phone. The stage itself is drawn in the units of the design. */
val LocalText = compositionLocalOf { 1f }
/** False while a screen is leaving, so nothing on it can be touched on the way out. */
val LocalLive = compositionLocalOf { true }
val LocalCalm = compositionLocalOf { false }
/** How fast the small things move: the same pace as [Motion.pace]. */
val LocalPace = compositionLocalOf { 1f }
const val FAST = 2f
/** A length of time at the pace of now, and none with reduced motion. */
@Composable fun ms(time: Int): Int = if (LocalCalm.current) 0 else (time / LocalPace.current).toInt()
/** The same spring in less time: twice as fast is four times as stiff. */
fun <T> bounce(z: Float, stiff: Float, pace: Float) = androidx.compose.animation.core.spring<T>(z, stiff * pace * pace)

val DIM = Color.White.copy(alpha = .72f)
val SOFT = Color.White.copy(alpha = .86f)
val META = Color(0xFFA89BA6)
val NIGHT_META = Color(0xFFB9C5EE)
internal val EASE = CubicBezierEasing(.45f, 0f, .15f, 1f)

fun style(size: Float, line: Float, weight: Int = 600, color: Color = Color.White, track: Float = 0f, align: TextAlign = TextAlign.Unspecified, tabular: Boolean = false) = TextStyle(
    color = color, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), fontFamily = hanken, letterSpacing = track.em, textAlign = align,
    platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None), fontFeatureSettings = if (tabular) "tnum" else null)

/** Text in the design's sizes. [most] is how far it may grow with the phone's own text size before the place it sits in would break. */
@Composable fun T(text: AnnotatedString, size: Float, line: Float, modifier: Modifier = Modifier, weight: Int = 600, color: Color = Color.White, track: Float = 0f, lines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified, most: Float = 1.3f, tabular: Boolean = false, onLayout: ((TextLayoutResult) -> Unit)? = null) {
    val k = min(LocalText.current, most)
    BasicText(text, modifier, style(size * k, line * k, weight, color, track, align, tabular), onTextLayout = onLayout, overflow = TextOverflow.Ellipsis, maxLines = lines)
}
@Composable fun T(text: String, size: Float, line: Float, modifier: Modifier = Modifier, weight: Int = 600, color: Color = Color.White, track: Float = 0f, lines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified, most: Float = 1.3f, tabular: Boolean = false) = T(AnnotatedString(text), size, line, modifier, weight, color, track, lines, align, most, tabular)

/** A sentence with its quiet words dimmed: "*quiet* loud *quiet*". */
fun quiet(text: String, dim: Color = DIM): AnnotatedString = AnnotatedString.Builder().apply {
    text.split('*').forEachIndexed { i, part -> if (i % 2 == 1) { pushStyle(SpanStyle(dim)); append(part); pop() } else append(part) }
}.toAnnotatedString()

@Composable fun Glyph(icon: ImageVector, size: Float = 22f, color: Color = Color.White, modifier: Modifier = Modifier) =
    Box(modifier.size(size.dp).paint(rememberVectorPainter(icon), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(color)))

fun Modifier.at(x: Float, y: Float) = offset(x.dp, y.dp)
fun Modifier.box(w: Float, h: Float) = size(w.dp, h.dp)

internal const val WHOLE_DATE = "d MMMM yyyy"

/** Words for a wait, shown only when there is one: something that is there at once does not flash them first. */
@Composable fun Late(content: @Composable () -> Unit) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(400); late = true }
    if (late) content()
}

/** Everything that can be pressed gives a little under the finger. */
@Composable fun Tap(label: String?, onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = CircleShape, fill: Color = Color.Transparent, give: Boolean = true, enabled: Boolean = true,
    chosen: Boolean? = null, switch: Boolean? = null, align: Alignment = Alignment.Center, hold: (() -> Unit)? = null, holdLabel: String? = null, content: @Composable BoxScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState(); val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (pressed && give) .95f else 1f, tween(ms(150), easing = CubicBezierEasing(.32f, .72f, 0f, 1f)), label = "press")
    val on = enabled && LocalLive.current
    val touch = when {
        // Held as well as tapped: Android gives the small buzz, and a screen reader offers the same thing by name.
        hold != null -> Modifier.combinedClickable(source, null, on, role = Role.Button, onLongClickLabel = holdLabel, onLongClick = hold, onClick = onClick).then(if (chosen != null) Modifier.semantics { selected = chosen } else Modifier)
        chosen != null -> Modifier.selectable(chosen, source, null, on, Role.RadioButton, onClick)
        switch != null -> Modifier.toggleable(switch, source, null, on, Role.Switch) { onClick() }
        else -> Modifier.clickable(source, null, on, role = Role.Button, onClick = onClick)
    }
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }.then(if (focused) Modifier.border(3.dp, Color(0xFFFFC062), shape) else Modifier).clip(shape).background(fill).then(touch)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier), align, content = content)
}

@Composable fun Round(icon: ImageVector, label: String, x: Float, y: Float = 50f, fill: Color = Color.White.copy(alpha = .15f), modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Tap(label, onClick, modifier.at(x, y).box(48f, 48f), fill = fill, enabled = enabled) { Glyph(icon) }

/** A rounded choice: white when it is the one. */
@Composable fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, off: Color = Color.White.copy(alpha = .12f), ink: Color = WHITE_INK, side: Dp = 18.dp, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val fill by animateColorAsState(if (on) Color.White else off, tween(ms(250)), label = "chip")
    val color by animateColorAsState(if (on) ink else Color.White, tween(ms(250)), label = "chip ink")
    Tap(null, onClick, modifier.heightIn(min = 48.dp), RoundedCornerShape(28.dp), fill, chosen = on) {
        Row(Modifier.padding(horizontal = side), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { icon?.invoke(); T(text, 16f, 22f, color = color, lines = 1) }
    }
}

/** A quiet button on the night: rounded, dark, only as wide as its words. */
@Composable fun Pill(text: String, modifier: Modifier = Modifier, fill: Color = Color(4, 9, 34, 158), size: Float = 17f, enabled: Boolean = true, onClick: () -> Unit) =
    Tap(null, onClick, modifier.heightIn(min = 48.dp), RoundedCornerShape(28.dp), fill, enabled = enabled) { T(text, size, 24f, Modifier.padding(horizontal = 22.dp, vertical = 10.dp), color = if (enabled) Color.White else DIM, align = TextAlign.Center) }

@Composable fun Switch(on: Boolean, ink: Color, modifier: Modifier = Modifier) {
    val x by animateFloatAsState(if (on) 24f else 0f, tween(ms(350), easing = EASE), label = "switch")
    val fill by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = .26f), tween(ms(250)), label = "switch fill")
    val knob by animateColorAsState(if (on) ink else Color.White, tween(ms(250)), label = "switch knob")
    Box(modifier.box(56f, 32f).drawBehind {
        drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(16 * density))
        drawCircle(knob, 12 * density, androidx.compose.ui.geometry.Offset((16 + x) * density, 16 * density))
    })
}

/** One line of a list on a sheet: words on the left, what it is now on the right. */
@Composable fun Entry(text: String, value: String? = null, modifier: Modifier = Modifier, arrow: Boolean = true, switch: Boolean? = null, ink: Color = WHITE_INK, enabled: Boolean = true, onClick: () -> Unit) =
    Tap(null, onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), RoundedCornerShape(16.dp), give = false, enabled = enabled, switch = switch) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            T(text, 18f, 26f, Modifier.weight(1f), most = 1.6f, color = if (enabled) Color.White else DIM)
            if (switch != null) Switch(switch, ink) else {
                if (value != null) T(value, 16f, 22f, weight = 500, color = Color(0xFFC9BCC7), most = 1.4f, tabular = true, align = TextAlign.End)
                if (arrow) Glyph(Icon.Next, 20f, Color(0xFFC9BCC7))
            }
        }
    }

@Composable fun Write(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, size: Float = 20f, line: Float = 30f, weight: Int = 500, single: Boolean = false, secret: Boolean = false,
    track: Float = 0f, options: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, enabled: Boolean = true) {
    val k = min(LocalText.current, 1.6f)
    BasicTextField(value, onChange, modifier.semantics { contentDescription = hint }, enabled && LocalLive.current, textStyle = style(size * k, line * k, weight, track = track), singleLine = single, keyboardOptions = options, keyboardActions = actions,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None, cursorBrush = SolidColor(Color(0xFFFFC062))) { field ->
        Box { if (value.isEmpty()) T(hint, size, line, Modifier.clearAndSetSemantics { }, weight, Color.White.copy(alpha = .55f), track, most = 1.6f, lines = if (single) 1 else 3); field() }
    }
}

/** A long title is set smaller so the whole of it can be read on its line. */
fun fits(title: String?) = (33f * 19 / max(19, title?.length ?: 0)).coerceAtLeast(20f)

/** One piece of a screen. It rises in when its screen opens and is gone quickly when it leaves. */
@Composable fun Kid(st: Stage, id: String, i: Int, modifier: Modifier = Modifier, letter: Boolean = false, on: (Stage) -> Boolean, content: @Composable BoxScope.() -> Unit) {
    val k = st.kid(id, i, letter, on); val wanted = on(st)
    androidx.compose.runtime.SideEffect { k.on = on; st.show(k, wanted) }
    if (!k.shown) return
    val live = wanted && !(letter && i > 1 && st.view) && !(st.adding != null && id == "d-grid")
    androidx.compose.runtime.CompositionLocalProvider(LocalLive provides live) {
        Box(modifier.graphicsLayer {
            st.m.tick
            val away = if (letter && i > 1) st.m["vw"] else 0f; val u = k.u.x
            alpha = (u * max(0f, 1 - away * 1.5f)).coerceIn(0f, 1f)
            translationY = ((1 - u) * 16 + away * 470) * density
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }.then(if (live) Modifier else Modifier.clearAndSetSemantics { }), content = content)
    }
}
