package com.peterish8.rosit.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

/** The four places in the bottom bar. Capture is the raised centre button, not a destination. */
enum class RositDestination(
    val route: String,
    val label: String,
    @DrawableRes val icon: Int,
    val tint: RositTint,
) {
    Home("home", "Home", RositIcons.Home, RositTint.Home),
    Buckets("buckets", "Buckets", RositIcons.Buckets, RositTint.Buckets),
    Diary("diary", "Diary", RositIcons.Diary, RositTint.Diary),
    Keepsakes("keepsakes", "Keepsakes", RositIcons.Keepsakes, RositTint.Keepsakes),
}

private const val SLOTS = 5

/** Home · Buckets · (+) · Diary · Keepsakes. The pastel pill slides to the selected place. */
@Composable
fun RositNavigationBar(
    selected: RositDestination,
    onSelect: (RositDestination) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RositTheme.colors
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    if (density.fontScale >= 1.4f) {
        LargeTextNavigation(selected, onSelect, onAdd, modifier)
        return
    }
    // Keep the system text scale and allow destination names to wrap.
    val labels = density
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().padding(top = LIFT).background(colors.surface))
        BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            val slot = maxWidth / SLOTS
            val index = selected.ordinal.let { if (it < 2) it else it + 1 }
            val x by animateDpAsState(
                slot * index + (slot - PILL_WIDTH) / 2,
                RositMotion.spec(RositMotion.NAVIGATION, reduced),
                label = "pillPosition",
            )
            val pill by animateColorAsState(
                selected.tint.container,
                RositMotion.spec(RositMotion.NAVIGATION, reduced),
                label = "pillColor",
            )
            Box(Modifier.offset(x = x, y = LIFT + 8.dp).size(PILL_WIDTH, PILL_HEIGHT).background(pill, CircleShape))
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                RositDestination.entries.forEachIndexed { i, destination ->
                    if (i == 2) AddSlot(onAdd, labels, Modifier.weight(1f))
                    val isSelected = destination == selected
                    val interaction = remember { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    Column(
                        Modifier
                            .padding(top = LIFT)
                            .weight(1f)
                            .selectable(isSelected, interactionSource = interaction, indication = null, role = Role.Tab) { onSelect(destination) }
                            .then(if (focused) Modifier.border(2.dp, colors.focus, CircleShape) else Modifier)
                            .semantics { contentDescription = destination.label }
                            .padding(top = 8.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(PILL_HEIGHT), contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(destination.icon),
                                contentDescription = null,
                                tint = if (isSelected) destination.tint.content else colors.mutedInk,
                            )
                        }
                        NavLabel(destination.label, if (isSelected) colors.ink else colors.mutedInk, isSelected, labels)
                    }
                }
            }
        }
    }
}

/** Reflow destination labels instead of clipping them at large system text sizes. */
@Composable
private fun LargeTextNavigation(
    selected: RositDestination,
    onSelect: (RositDestination) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    val colors = RositTheme.colors
    @Composable
    fun Destination(destination: RositDestination, itemModifier: Modifier) {
        val active = selected == destination
        val interaction = remember { MutableInteractionSource() }
        val focused by interaction.collectIsFocusedAsState()
        Row(
            itemModifier.heightIn(min = 48.dp).selectable(active, interactionSource = interaction, indication = null, role = Role.Tab) { onSelect(destination) }
                .semantics { contentDescription = destination.label }
                .background(if (active) destination.tint.container else Color.Transparent)
                .then(if (focused) Modifier.border(2.dp, colors.focus, CircleShape) else Modifier)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(destination.icon), contentDescription = null,
                tint = if (active) destination.tint.content else colors.mutedInk)
            Text(destination.label, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall,
                color = if (active) colors.ink else colors.mutedInk,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
        }
    }
    Column(modifier.fillMaxWidth().background(colors.surface).windowInsetsPadding(WindowInsets.navigationBars).selectableGroup()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Destination(RositDestination.Home, Modifier.weight(1f))
            Destination(RositDestination.Buckets, Modifier.weight(1f))
            val addInteraction = remember { MutableInteractionSource() }
            val addFocused by addInteraction.collectIsFocusedAsState()
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(interactionSource = addInteraction, indication = null, role = Role.Button, onClick = onAdd)
                .then(if (addFocused) Modifier.border(2.dp, colors.focus, CircleShape) else Modifier).semantics { contentDescription = "Add memory" }
                .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(RositIcons.Add), contentDescription = null, tint = colors.accent)
                Text("Add", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall, color = colors.ink)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Destination(RositDestination.Diary, Modifier.weight(1f))
            Destination(RositDestination.Keepsakes, Modifier.weight(1f))
        }
    }
}

private val LIFT = 16.dp
private val PILL_WIDTH = 56.dp
private val PILL_HEIGHT = 32.dp

@Composable
private fun NavLabel(text: String, color: Color, bold: Boolean, density: Density) {
    CompositionLocalProvider(LocalDensity provides density) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AddSlot(onAdd: () -> Unit, density: Density, modifier: Modifier) {
    val colors = RositTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(
        modifier
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onAdd)
            .then(if (focused) Modifier.border(2.dp, colors.focus, CircleShape) else Modifier)
            .semantics { contentDescription = "Add memory" }
            .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).background(colors.accent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(RositIcons.Add), contentDescription = null, Modifier.size(28.dp), tint = colors.onAccent)
        }
        NavLabel("Add", colors.ink, true, density)
    }
}

/** Compact bottom sheet with a heading, scrollable content and keyboard insets. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RositSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RositShape.sheet,
        containerColor = RositTheme.colors.surface,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = RositSpace.gutter, end = RositSpace.gutter, bottom = RositSpace.l),
            verticalArrangement = Arrangement.spacedBy(RositSpace.s),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}
