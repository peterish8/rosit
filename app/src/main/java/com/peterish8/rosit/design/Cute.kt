@file:OptIn(ExperimentalFoundationApi::class)

package com.peterish8.rosit.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/* The shared cute building blocks of .planning/docs/REDESIGN.md ("Component contract"). */

@Immutable
data class RositTintColors(val container: Color, val content: Color)

/** Cherry shades unify the interface; sage is reserved for secondary utility accents. */
enum class RositTint(private val light: RositTintColors, private val dark: RositTintColors) {
    Home(RositTintColors(Color(0xFFF5DCE3), Color(0xFF6E1E31)), RositTintColors(Color(0xFF502936), Color(0xFFFFD3DE))),
    Buckets(RositTintColors(Color(0xFFF1CFD9), Color(0xFF6E1E31)), RositTintColors(Color(0xFF5B303E), Color(0xFFFFD3DE))),
    Diary(RositTintColors(Color(0xFFFAE9ED), Color(0xFF6E1E31)), RositTintColors(Color(0xFF43242F), Color(0xFFFFD3DE))),
    Keepsakes(RositTintColors(Color(0xFFF3D8DF), Color(0xFF6E1E31)), RositTintColors(Color(0xFF562C3A), Color(0xFFFFD3DE))),
    Utility(RositTintColors(Color(0xFFD9E5D2), Color(0xFF2F4A29)), RositTintColors(Color(0xFF34422F), Color(0xFFD9E5D2)));

    fun colors(isDark: Boolean): RositTintColors = if (isDark) dark else light

    val container: Color
        @Composable @ReadOnlyComposable get() = colors(RositTheme.colors.isDark).container

    /** Text and icons on [container]; at least 4.5:1 in both themes (DesignTokensTest). */
    val content: Color
        @Composable @ReadOnlyComposable get() = colors(RositTheme.colors.isDark).content
}

private const val SQUISH_SCALE = 0.96f
private const val SQUISH_MS = 100

/**
 * Click (and optional long press) with a 0.96 press squish. Pass [shape] to clip the ripple; apply
 * backgrounds after this modifier so they squish too. No scale under reduced motion.
 */
@Composable
fun Modifier.squishClickable(
    onClick: () -> Unit,
    shape: Shape? = null,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val scale by animateFloatAsState(
        if (pressed && !reduced) SQUISH_SCALE else 1f,
        RositMotion.spec(SQUISH_MS, reduced),
        label = "squish",
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(if (shape != null) Modifier.clip(shape) else Modifier)
        .combinedClickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onClick = onClick,
        )
}

/** One-time staggered pop for tiles. Clicks land immediately; nothing waits for it. */
@Composable
fun Modifier.popIn(index: Int): Modifier {
    if (LocalReducedMotion.current) return this
    var shown by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!shown) {
            progress.animateTo(1f, tween(RositMotion.SELECTION, delayMillis = index * 40, easing = RositMotion.Easing))
            shown = true
        }
    }
    return graphicsLayer {
        val value = progress.value
        alpha = value
        scaleX = 0.9f + 0.1f * value
        scaleY = 0.9f + 0.1f * value
    }
}

private const val PETALS = 12
private const val BURST_MS = 650

/**
 * Bounded flower-petal burst from the centre of its bounds. Plays once each time [trigger] changes
 * to a new non-zero value (for example a save counter). Decorative: it takes no input and is not
 * announced, so announce success in text too. Nothing is drawn under reduced motion.
 */
@Composable
fun PetalBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (LocalReducedMotion.current) return
    var played by rememberSaveable { mutableStateOf(0) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger != 0 && trigger != played) {
            played = trigger
            progress.snapTo(0f)
            progress.animateTo(1f, tween(BURST_MS, easing = RositMotion.Easing))
        }
    }
    val colors = RositTheme.colors
    val petals = listOf(colors.accent, colors.rosewater, colors.buttercream, colors.lavender)
    Canvas(modifier.size(160.dp)) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val petal = Size(size.minDimension * 0.06f, size.minDimension * 0.11f)
        repeat(PETALS) { i ->
            val angle = (2 * PI * i / PETALS).toFloat()
            val reach = size.minDimension * (0.28f + 0.14f * (i % 3) / 2f) * t
            val at = Offset(center.x + cos(angle) * reach, center.y + sin(angle) * reach + size.minDimension * 0.12f * t * t)
            rotate(i * 30f + 120f * t, at) {
                drawOval(
                    petals[i % petals.size].copy(alpha = 1f - t * t),
                    Offset(at.x - petal.width / 2, at.y - petal.height / 2),
                    petal,
                )
            }
        }
    }
}

/** A round pastel sticker holding one duotone icon. Decorative. */
@Composable
fun RositSticker(@DrawableRes icon: Int, tint: RositTint, modifier: Modifier = Modifier, size: Int = 40) {
    Box(modifier.size(size.dp).background(tint.container, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size((size * 0.6f).dp), tint = tint.content)
    }
}

/**
 * The shared screen header: back (only when [onBack] is set), sticker, title, info button, then at
 * most one or two [actions]. Large font scales move info and actions to a second line.
 * It adds no horizontal padding; the screen supplies the gutter.
 */
@Composable
fun RositHeader(
    title: String,
    tint: RositTint,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    info: InfoTopic? = null,
    titleColor: Color = RositTheme.colors.ink,
    preferSingleRow: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val trailing: @Composable RowScope.() -> Unit = {
        if (info != null) RositInfoButton(info)
        actions()
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Actions get their own row on compact windows as well as at large text scales.
        val stacked = (maxWidth < 340.dp && !preferSingleRow) || LocalDensity.current.fontScale >= 1.3f
        val compactTitle = preferSingleRow && !stacked && maxWidth < 340.dp
        Column(Modifier.fillMaxWidth().padding(vertical = RositSpace.xs)) {
            Row(Modifier.fillMaxWidth().heightIn(min = RositSize.minTarget), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) RositIconButton(RositIcons.Back, "Back", onBack)
                RositSticker(icon, tint)
                Text(
                    withTamilFallback(title),
                    style = if (compactTitle) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    color = titleColor,
                    modifier = Modifier.weight(1f).padding(horizontal = RositSpace.s).semantics { heading() },
                )
                if (!stacked) trailing()
            }
            if (stacked) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    trailing()
                }
            }
        }
    }
}

/** The round "?" sticker. Opens the explanation card for [topic]; copy lives in InfoCopy.kt. */
@Composable
fun RositInfoButton(topic: InfoTopic, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val copy = infoContent(topic)
    IconButton({ open = true }, modifier.size(RositSize.minTarget)) {
        Icon(
            painterResource(RositIcons.Help),
            contentDescription = "About ${copy.title}",
            Modifier.size(28.dp),
            tint = copy.tint.content,
        )
    }
    if (open) RositInfoCard(copy) { open = false }
}

@Composable
private fun RositInfoCard(copy: InfoContent, onDismiss: () -> Unit) {
    val colors = RositTheme.colors
    Dialog(onDismiss) {
        Surface(
            shape = RositShape.bucketCard,
            color = colors.surface,
            contentColor = colors.ink,
            modifier = Modifier.widthIn(max = 420.dp).popIn(0),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(RositSpace.l),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(RositSpace.s),
            ) {
                Box(Modifier.size(64.dp).background(copy.tint.container, CircleShape), contentAlignment = Alignment.Center) {
                    RositFlower(Modifier.size(40.dp), petalColor = copy.tint.content, heartColor = copy.tint.container)
                }
                Text(
                    copy.title,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(copy.sentence, textAlign = TextAlign.Center, color = colors.mutedInk)
                copy.rows.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
                    ) {
                        RositSticker(row.icon, copy.tint, size = 36)
                        Text(row.text, Modifier.weight(1f))
                    }
                }
                RositPrimaryButton("Got it", onDismiss, Modifier.fillMaxWidth().padding(top = RositSpace.xs))
            }
        }
    }
}

/** A colourful tile: icon, name and one short line. Put pairs in a Row with equal weight. */
@Composable
fun RositFeatureTile(
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    tint: RositTint,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = tint.content
    Column(
        modifier
            .squishClickable(onClick, RositShape.bucketCard)
            .background(tint.container, RositShape.bucketCard)
            .border(1.dp, tint.content.copy(alpha = 0.12f), RositShape.bucketCard)
            .heightIn(min = 112.dp)
            .padding(RositSpace.m),
        verticalArrangement = Arrangement.spacedBy(RositSpace.xxs),
    ) {
        Box(Modifier.size(44.dp).background(RositTheme.colors.surface, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(28.dp), tint = content)
        }
        Text(withTamilFallback(title), style = MaterialTheme.typography.titleMedium, color = content)
        Text(withTamilFallback(subtitle), style = MaterialTheme.typography.bodySmall, color = content)
    }
}

/** A settings-style row that goes somewhere: sticker, title, optional line, caret. */
@Composable
fun RositListRow(
    title: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tint: RositTint = RositTint.Utility,
) {
    RowContent(title, subtitle, icon, tint, RositTheme.colors.ink, caret = true, onClick, modifier)
}

/** A menu/sheet row that does something: sticker and label. [destructive] colours the label. */
@Composable
fun RositActionRow(
    title: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tint: RositTint = RositTint.Utility,
    destructive: Boolean = false,
) {
    val color = if (destructive) RositTheme.colors.error else RositTheme.colors.ink
    RowContent(title, subtitle, icon, tint, color, caret = false, onClick, modifier)
}

@Composable
private fun RowContent(
    title: String,
    subtitle: String?,
    @DrawableRes icon: Int,
    tint: RositTint,
    titleColor: Color,
    caret: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = RositTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .squishClickable(onClick, RositShape.memoryCard)
            .heightIn(min = 56.dp)
            .padding(horizontal = RositSpace.s, vertical = RositSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        RositSticker(icon, tint, size = 36)
        Column(Modifier.weight(1f)) {
            Text(withTamilFallback(title), style = MaterialTheme.typography.titleSmall, color = titleColor)
            if (subtitle != null) {
                Text(withTamilFallback(subtitle), style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
            }
        }
        if (caret) {
            Icon(painterResource(RositIcons.CaretRight), contentDescription = null, Modifier.size(20.dp), tint = colors.mutedInk)
        }
    }
}
