package com.peterish8.rosit.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Selectable row/chip. Selection shows a check mark and a heavier border, not just colour. */
@Composable
fun RositSelectionCard(
    text: String,
    selected: Boolean,
    onSelectedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleChoice: Boolean = false,
    supportingText: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val colors = RositTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val container by animateColorAsState(
        if (selected) colors.softSurface else colors.surface,
        RositMotion.spec(RositMotion.SELECTION, LocalReducedMotion.current),
        label = "selection",
    )
    val interaction = if (singleChoice) {
        Modifier.selectable(selected, enabled, Role.RadioButton, interactionSource = interactionSource) { onSelectedChange(true) }
    } else {
        Modifier.toggleable(selected, enabled, Role.Checkbox, interactionSource = interactionSource, onValueChange = onSelectedChange)
    }
    Surface(
        shape = RositShape.memoryCard,
        color = container,
        contentColor = when {
            !enabled -> colors.mutedInk
            selected -> colors.onSoftSurface
            else -> colors.ink
        },
        border = BorderStroke(
            when { focused -> 3.dp; selected -> 2.dp; else -> 1.dp },
            when { focused -> colors.focus; selected -> colors.accent; else -> colors.outline },
        ),
        modifier = modifier,
    ) {
        Row(
            interaction.heightIn(min = RositSize.minTarget).padding(horizontal = RositSpace.m, vertical = RositSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
        ) {
            if (selected) {
                Icon(painterResource(RositIcons.Check), contentDescription = null, Modifier.size(20.dp))
            }
            leadingContent?.invoke()
            if (supportingText == null) {
                Text(withTamilFallback(text))
            } else {
                Column(
                    if (leadingContent != null) Modifier.weight(1f) else Modifier,
                    verticalArrangement = Arrangement.spacedBy(RositSpace.xxs),
                ) {
                    Text(withTamilFallback(text), style = MaterialTheme.typography.bodyLarge)
                    Text(withTamilFallback(supportingText), style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
                }
            }
        }
    }
}

/** Clickable content choice whose semantics stay a button rather than a selection control. */
@Composable
fun RositActionCard(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: String? = null,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val colors = RositTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RositShape.memoryCard,
        color = colors.surface,
        contentColor = if (enabled) colors.ink else colors.mutedInk,
        border = BorderStroke(
            if (focused) 3.dp else 1.dp,
            if (focused) colors.focus else colors.outline,
        ),
        modifier = modifier,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = RositSize.minTarget).padding(horizontal = RositSpace.m, vertical = RositSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
        ) {
            leadingContent?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                Text(withTamilFallback(text), style = MaterialTheme.typography.bodyLarge)
                supportingText?.let {
                    Text(withTamilFallback(it), style = MaterialTheme.typography.bodySmall, color = colors.mutedInk)
                }
            }
        }
    }
}

/**
 * Memory list card. [leading] holds a photo (Coil AsyncImage, ContentScale.Crop) or null to show
 * [leadingIcon]. [typeLabel] ("Photo", "Note", "Voice note") is shown and announced as metadata.
 */
@Composable
fun MemoryCard(
    title: String,
    metadata: String,
    typeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    excerpt: String? = null,
    @DrawableRes leadingIcon: Int = RositIcons.Notes,
    favorite: Boolean = false,
    onFavoriteChange: ((Boolean) -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    /** Replaces the plain click when a caller needs hold-to-sort semantics (ui/Selection.kt). */
    clickModifier: Modifier? = null,
    selected: Boolean = false,
) {
    val colors = RositTheme.colors
    Surface(
        shape = RositShape.memoryCard,
        color = colors.surface,
        contentColor = colors.ink,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.divider),
        modifier = modifier.fillMaxWidth().then(clickModifier ?: Modifier.squishClickable(onClick, RositShape.memoryCard)),
    ) {
        Row(
            Modifier.padding(RositSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
        ) {
            Box(
                Modifier.size(72.dp).clip(RositShape.photo).background(colors.softSurface),
                contentAlignment = Alignment.Center,
            ) {
                if (leading != null) {
                    leading()
                } else {
                    Icon(painterResource(leadingIcon), contentDescription = null, tint = colors.onSoftSurface)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                Text(
                    withTamilFallback(title),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!excerpt.isNullOrBlank()) {
                    Text(withTamilFallback(excerpt), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text("$typeLabel · $metadata", style = RositTheme.type.metadata, color = colors.mutedInk)
            }
            if (onFavoriteChange != null) {
                RositIconButton(
                    icon = if (favorite) RositIcons.HeartFill else RositIcons.Heart,
                    label = if (favorite) "Remove from favourites" else "Add to favourites",
                    onClick = { onFavoriteChange(!favorite) },
                )
            }
        }
    }
}

/** Bucket card with a user [cover] or a coloured folder silhouette and a real count. */
@Composable
fun BucketCard(
    title: String,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    folderColor: Color = RositTheme.colors.rosewater,
    cover: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = RositTheme.colors
    Surface(
        shape = RositShape.bucketCard,
        color = colors.surface,
        contentColor = colors.ink,
        border = BorderStroke(1.dp, colors.divider),
        modifier = modifier.squishClickable(
            onClick,
            RositShape.bucketCard,
            onLongClick = onLongClick,
            onLongClickLabel = if (onLongClick == null) null else "Bucket options",
        ),
    ) {
        Column(Modifier.padding(RositSpace.s), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
            Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RositShape.photo)) {
                if (cover != null) cover() else FolderSilhouette(folderColor)
            }
            Text(
                withTamilFallback(title),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (count == 1) "1 memory" else "$count memories",
                style = RositTheme.type.metadata,
                color = colors.mutedInk,
            )
        }
    }
}

/** Create tile that shares the folder card's photo window, radius and text alignment. */
@Composable
fun CreateBucketCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = RositTheme.colors
    Surface(
        shape = RositShape.bucketCard,
        color = colors.surface,
        contentColor = colors.ink,
        border = BorderStroke(1.dp, colors.divider),
        modifier = modifier.squishClickable(onClick, RositShape.bucketCard),
    ) {
        Column(Modifier.padding(RositSpace.s), verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RositShape.photo)
                    .background(RositTint.Buckets.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(RositIcons.BucketAdd), null, Modifier.size(36.dp), tint = RositTint.Buckets.content)
            }
            Text("New bucket", style = MaterialTheme.typography.titleMedium)
            Text("A cosy folder for moments", style = RositTheme.type.metadata, color = colors.mutedInk)
        }
    }
}

@Composable
private fun FolderSilhouette(color: Color) {
    Canvas(Modifier.fillMaxSize().padding(RositSpace.xs)) {
        val radius = CornerRadius(size.minDimension * 0.08f)
        drawRoundRect(color, Offset(0f, size.height * 0.08f), Size(size.width * 0.46f, size.height * 0.3f), radius)
        drawRoundRect(color, Offset(0f, size.height * 0.2f), Size(size.width, size.height * 0.8f), radius)
    }
}
