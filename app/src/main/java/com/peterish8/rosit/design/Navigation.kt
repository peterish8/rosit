package com.peterish8.rosit.design

import androidx.annotation.DrawableRes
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

/** The four primary destinations. Capture is a separate FAB, not a destination. */
enum class RositDestination(
    val route: String,
    val label: String,
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
) {
    Home("home", "Home", RositIcons.Home, RositIcons.HomeFill),
    Buckets("buckets", "Buckets", RositIcons.Buckets, RositIcons.BucketsFill),
    Timeline("timeline", "Timeline", RositIcons.Timeline, RositIcons.TimelineFill),
    Notes("notes", "Notes", RositIcons.Notes, RositIcons.NotesFill),
}

@Composable
fun RositNavigationBar(
    selected: RositDestination,
    onSelect: (RositDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = RositTheme.colors
    NavigationBar(modifier = modifier, containerColor = colors.surface) {
        RositDestination.entries.forEach { destination ->
            val isSelected = destination == selected
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelect(destination) },
                icon = {
                    Icon(
                        painterResource(if (isSelected) destination.selectedIcon else destination.icon),
                        contentDescription = null,
                    )
                },
                label = { Text(destination.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onSoftSurface,
                    selectedTextColor = colors.ink,
                    indicatorColor = colors.softSurface,
                    unselectedIconColor = colors.mutedInk,
                    unselectedTextColor = colors.mutedInk,
                ),
            )
        }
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
