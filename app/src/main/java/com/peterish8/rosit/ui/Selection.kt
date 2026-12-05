package com.peterish8.rosit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.LocalReducedMotion
import com.peterish8.rosit.design.PetalBurst
import com.peterish8.rosit.design.RositIconButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSheet
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.squishClickable
import com.peterish8.rosit.design.withTamilFallback
import kotlinx.coroutines.delay

/** Which memories are held for sorting. Empty means selection mode is off. */
@Stable
class SelectionState(initial: Set<String> = emptySet()) {
    var ids by mutableStateOf(initial)
        private set
    val active: Boolean get() = ids.isNotEmpty()

    operator fun contains(id: String): Boolean = id in ids

    fun toggle(id: String) {
        ids = if (id in ids) ids - id else ids + id
    }

    /** Drops memories that left the library (trashed, deleted, restored over). */
    fun retain(existing: Set<String>) {
        if (!existing.containsAll(ids)) ids = ids intersect existing
    }

    fun clear() {
        ids = emptySet()
    }

    companion object {
        val Saver: Saver<SelectionState, Any> = listSaver({ it.ids.toList() }, { SelectionState(it.toSet()) })
    }
}

/** Null outside a screen that supports hold-to-sort. */
val LocalSelection = staticCompositionLocalOf<SelectionState?> { null }

@Composable
fun rememberSelectionState(): SelectionState = rememberSaveable(saver = SelectionState.Saver) { SelectionState() }

/** How the selected memories sit in one bucket: every one, only some, or none. */
fun bucketCheck(selected: List<MemoryRecord>, bucketId: String): ToggleableState {
    val inside = selected.count { bucketId in it.buckets }
    return when {
        inside == 0 -> ToggleableState.Off
        inside == selected.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
}

/** Tap cycle. A bucket that started partial can return to partial, meaning "leave as it is". */
fun nextCheck(current: ToggleableState, initial: ToggleableState): ToggleableState = when (current) {
    ToggleableState.Indeterminate -> ToggleableState.On
    ToggleableState.On -> ToggleableState.Off
    ToggleableState.Off -> if (initial == ToggleableState.Indeterminate) ToggleableState.Indeterminate else ToggleableState.On
}

/** Buckets to add to and remove from, given only what the user changed. */
fun bucketChanges(initial: Map<String, ToggleableState>, chosen: Map<String, ToggleableState>): Pair<Set<String>, Set<String>> {
    val changed = chosen.filter { (id, state) -> state != (initial[id] ?: ToggleableState.Off) }
    return changed.filterValues { it == ToggleableState.On }.keys to changed.filterValues { it == ToggleableState.Off }.keys
}

/** Click behaviour of a memory card: open normally, toggle while selecting, hold to start. */
@Composable
fun Modifier.memoryCardClick(memory: MemoryRecord, shape: androidx.compose.ui.graphics.Shape, selectable: Boolean, onOpen: () -> Unit): Modifier {
    val selection = LocalSelection.current.takeIf { selectable }
    if (selection == null) return squishClickable(onOpen, shape)
    val haptics = LocalHapticFeedback.current
    val picked = memory.id in selection
    fun hold() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!picked) selection.toggle(memory.id)
    }
    return squishClickable(
        onClick = { if (selection.active) selection.toggle(memory.id) else onOpen() },
        shape = shape,
        onLongClick = ::hold,
        onLongClickLabel = "Select",
    ).semantics {
        if (selection.active) {
            selected = picked
            stateDescription = if (picked) "Selected" else "Not selected"
        } else {
            customActions = listOf(CustomAccessibilityAction("Select") { hold(); true })
        }
    }
}

/** The round check mark shown on cards while selecting. Decorative: state is announced by the card. */
@Composable
fun SelectionMark(picked: Boolean, modifier: Modifier = Modifier) {
    val colors = RositTheme.colors
    Box(
        modifier.size(28.dp).shadow(2.dp, CircleShape).background(if (picked) colors.accent else colors.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (picked) Icon(painterResource(RositIcons.Tick), contentDescription = null, Modifier.size(18.dp), tint = colors.onAccent)
    }
}

/** Replaces the screen header while selecting. */
@Composable
fun SelectionTopBar(selection: SelectionState) {
    BackHandler(onBack = selection::clear)
    Row(
        Modifier.fillMaxWidth().background(RositTheme.colors.surface).windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = RositSpace.s, vertical = RositSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
    ) {
        RositIconButton(RositIcons.Close, "Close", selection::clear)
        Text(
            "${selection.ids.size} selected",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Takes the place of the bottom bar. [onRemove] is offered only inside a bucket. */
@Composable
fun SelectionBar(
    allFavorite: Boolean,
    onPutInBucket: () -> Unit,
    onFavorite: () -> Unit,
    onRemove: (() -> Unit)?,
    onTrash: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(RositTheme.colors.surface).windowInsetsPadding(WindowInsets.navigationBars)
            .height(IntrinsicSize.Min).padding(horizontal = RositSpace.xxs, vertical = RositSpace.xs),
    ) {
        val slot = Modifier.weight(1f).fillMaxHeight()
        BarAction("Put in bucket", RositIcons.BucketAdd, onPutInBucket, slot)
        BarAction(if (allFavorite) "Unfavourite" else "Favourite", if (allFavorite) RositIcons.HeartFill else RositIcons.Heart, onFavorite, slot)
        if (onRemove != null) BarAction("Remove from bucket", RositIcons.BucketRemove, onRemove, slot)
        BarAction("Move to trash", RositIcons.Trash, onTrash, slot)
    }
}

@Composable
private fun BarAction(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.squishClickable(onClick, RositShape.memoryCard).heightIn(min = 56.dp).padding(RositSpace.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

/**
 * Colourful bucket tiles with check marks for one or several memories. Nothing is confirmed until the
 * change is stored; then petals burst from the chosen buckets and [onFiled] closes the flow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PutInBucketSheet(
    state: LibraryState,
    viewModel: LibraryViewModel,
    memoryIds: Set<String>,
    onDismiss: () -> Unit,
    onFiled: () -> Unit,
) {
    val selected = state.memories.filter { it.id in memoryIds }
    val initial = state.buckets.associate { it.id to bucketCheck(selected, it.id) }
    // Only what the user touched; untouched buckets keep following the library.
    var touched by rememberSaveable(stateSaver = checksSaver) { mutableStateOf(emptyMap<String, ToggleableState>()) }
    var saving by remember { mutableStateOf(false) }
    var filed by remember { mutableStateOf(emptySet<String>()) }
    var finished by remember { mutableIntStateOf(0) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current

    LaunchedEffect(finished) {
        if (finished == 0) return@LaunchedEffect
        if (!reduced && filed.isNotEmpty()) delay(700)
        onFiled()
    }

    val columns = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2
    RositSheet("Put in bucket", onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        if (state.buckets.isEmpty()) Text("Make your first bucket and it will appear here.")
        state.buckets.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                row.forEach { bucket ->
                    val start = initial.getValue(bucket.id)
                    val check = touched[bucket.id] ?: start
                    CheckTile(
                        bucket,
                        check,
                        { if (!saving) touched = touched + (bucket.id to nextCheck(check, start)) },
                        burst = if (bucket.id in filed) finished else 0,
                        Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        RositSecondaryButton("New bucket", { creating = true }, Modifier.fillMaxWidth(), icon = RositIcons.BucketAdd)
        RositPrimaryButton(
            "Done",
            {
                val (add, remove) = bucketChanges(initial, touched)
                if (add.isEmpty() && remove.isEmpty()) {
                    onDismiss()
                } else {
                    saving = true
                    viewModel.fileInBuckets(memoryIds, add, remove) { ok ->
                        if (ok) {
                            filed = add
                            finished++
                        } else {
                            saving = false
                        }
                    }
                }
            },
            Modifier.fillMaxWidth(),
            loading = saving && finished == 0,
        )
        state.message?.takeIf { !saving }?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
    if (creating) {
        BucketDialog(null, { creating = false }) { name, color, pinned ->
            viewModel.createBucket(name, color, pinned) { id -> touched = touched + (id to ToggleableState.On) }
        }
    }
}

private val checksSaver: Saver<Map<String, ToggleableState>, Any> = listSaver(
    { map -> map.map { "${it.key}=${it.value.name}" } },
    { list -> list.associate { it.substringBefore('=') to ToggleableState.valueOf(it.substringAfter('=')) } },
)

@Composable
private fun CheckTile(bucket: BucketEntity, check: ToggleableState, onClick: () -> Unit, burst: Int, modifier: Modifier) {
    val colors = RositTheme.colors
    Box(modifier, contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().fillMaxHeight()
                .clip(RositShape.bucketCard)
                .background(bucketColor(bucket.color))
                .triStateToggleable(check, role = Role.Checkbox, onClick = onClick)
                .heightIn(min = 72.dp)
                .padding(RositSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
        ) {
            Box(
                Modifier.size(28.dp).background(if (check == ToggleableState.Off) colors.surface else colors.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val icon = when (check) {
                    ToggleableState.On -> RositIcons.Tick
                    ToggleableState.Indeterminate -> RositIcons.Minus
                    ToggleableState.Off -> null
                }
                if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp), tint = colors.onAccent)
            }
            Column(Modifier.weight(1f)) {
                Text(withTamilFallback(bucket.name), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                if (check == ToggleableState.Indeterminate) {
                    Text("Some are here", style = MaterialTheme.typography.bodySmall, color = colors.ink)
                }
            }
        }
        PetalBurst(burst, Modifier.size(96.dp))
    }
}
