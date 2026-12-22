package com.peterish8.rosit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.peterish8.rosit.data.MemoryRecord
import java.io.File

/** An extra entry in the capture sheet (for example the inline camera of Phase 04). */
data class CaptureAction(val label: String, val icon: Int, val onSelect: () -> Unit)

/**
 * Integration points for later phases. Each slot renders only behind the lock gate and has a
 * working default, so a later feature plugs in by providing [LocalRositSlots] in RositRoot.
 */
class RositSlots(
    /** Phase 03: at most one contextual question on a populated Home. */
    val homePrompt: (@Composable (memories: List<MemoryRecord>) -> Unit)? = null,
    /** Phase 03/05: story, transcript or collection content below a memory. */
    val memoryExtras: (@Composable (memory: MemoryRecord) -> Unit)? = null,
    /** Phase 04: shared photo viewer. Null uses the built-in zoomable viewer. */
    val photoViewer: (@Composable (file: File, onClose: () -> Unit) -> Unit)? = null,
    /** Phase 04: camera and other capture modes. */
    val captureActions: List<CaptureAction> = emptyList(),
    /** Phase 05: reminders and widgets settings rows. */
    val settingsExtras: (@Composable () -> Unit)? = null,
)

val LocalRositSlots = staticCompositionLocalOf { RositSlots() }

/**
 * Private destinations reachable from outside the app (deep links, later reminders and widgets).
 * Pass through MainActivity with [EXTRA] or a rosit:// URI; both wait behind the lock gate.
 */
object RositRoutes {
    const val EXTRA = "com.peterish8.rosit.extra.ROUTE"

    private val fixed = setOf("home", "buckets", "diary", "search", "settings", "trash", "imports", "keepsakes")
    /** Older widgets, notifications and links: Timeline and Notes are now the Diary. */
    private val moved = mapOf("timeline" to "diary", "notes" to "diary")
    private val id = Regex("[A-Za-z0-9-]{1,64}")

    /** Returns a known navigation route, or null for anything else. */
    fun parse(raw: String?): String? {
        if (raw == null) return null
        val path = raw.removePrefix("rosit://").trim('/')
        if (path in fixed) return path
        moved[path]?.let { return it }
        if (path == "capture") return "editor?mode=note"
        val parts = path.split('/')
        if (parts.size == 2 && parts[0] in setOf("memory", "bucket") && id.matches(parts[1])) return path
        return null
    }
}
