package com.peterish8.rosit.features.keepsakes

import java.util.UUID
import kotlin.math.abs

/**
 * One piece on a postcard. [x] and [y] are the centre as a fraction of the card, so a piece survives
 * any preview size and style change. Draw order is list order.
 */
data class StickerPlacement(
    val id: String,
    val kind: StickerKind,
    val x: Float,
    val y: Float,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val flipped: Boolean = false,
)

/** Pure editing rules. Every function returns a new list; [x] and [y] stay on the card. */
object StickerBoard {
    const val MAX_PIECES = 40
    const val MIN_SCALE = 0.4f
    const val MAX_SCALE = 3.5f
    const val SNAP = 0.022f
    const val NUDGE = 0.02f
    const val GROW = 1.15f
    const val TURN = 15f

    private fun StickerPlacement.bounded(): StickerPlacement = copy(
        x = x.finiteOr(0.5f).coerceIn(0f, 1f),
        y = y.finiteOr(0.5f).coerceIn(0f, 1f),
        scale = scale.finiteOr(1f).coerceIn(MIN_SCALE, MAX_SCALE),
        rotation = ((rotation.finiteOr(0f) % 360f) + 360f) % 360f,
    )

    private fun Float.finiteOr(other: Float) = if (isFinite()) this else other

    /** New pieces land near the middle, stepped so repeated taps do not hide each other. */
    fun add(pieces: List<StickerPlacement>, kind: StickerKind, id: String = UUID.randomUUID().toString()): List<StickerPlacement> {
        if (pieces.size >= MAX_PIECES) return pieces
        val step = pieces.size % 5
        return pieces + StickerPlacement(id, kind, 0.5f + (step - 2) * 0.07f, 0.5f + (step - 2) * 0.05f)
    }

    fun update(pieces: List<StickerPlacement>, id: String, change: (StickerPlacement) -> StickerPlacement): List<StickerPlacement> =
        pieces.map { if (it.id == id) change(it).bounded() else it }

    fun delete(pieces: List<StickerPlacement>, id: String) = pieces.filter { it.id != id }

    fun duplicate(pieces: List<StickerPlacement>, id: String, newId: String = UUID.randomUUID().toString()): List<StickerPlacement> {
        val source = pieces.firstOrNull { it.id == id } ?: return pieces
        if (pieces.size >= MAX_PIECES) return pieces
        val x = if (source.x > 0.9f) source.x - 0.08f else source.x + 0.08f
        val y = if (source.y > 0.9f) source.y - 0.06f else source.y + 0.06f
        return pieces + source.copy(id = newId, x = x, y = y).bounded()
    }

    fun toFront(pieces: List<StickerPlacement>, id: String): List<StickerPlacement> {
        val piece = pieces.firstOrNull { it.id == id } ?: return pieces
        return delete(pieces, id) + piece
    }

    /** Centre snap for a dragged position; the second value says whether it snapped. */
    fun snap(value: Float): Pair<Float, Boolean> = if (abs(value - 0.5f) <= SNAP) 0.5f to true else value to false

    /** The topmost piece under a point in card pixels. Small pieces keep a finger-sized target. */
    fun hit(pieces: List<StickerPlacement>, x: Float, y: Float, width: Float, height: Float, minRadius: Float): StickerPlacement? =
        pieces.lastOrNull {
            val dx = x - it.x * width
            val dy = y - it.y * height
            val radius = maxOf(StickerArt.BASE_SIZE * it.scale * 0.45f * width / KeepsakeExport.WIDTH, minRadius)
            dx * dx + dy * dy <= radius * radius
        }
}

/** Undo and redo over whole snapshots; they are tiny. */
data class StickerHistory(
    val pieces: List<StickerPlacement>,
    private val past: List<List<StickerPlacement>> = emptyList(),
    private val future: List<List<StickerPlacement>> = emptyList(),
) {
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    /** Records [next] as one undoable step. */
    fun commit(next: List<StickerPlacement>): StickerHistory =
        if (next == pieces) this else StickerHistory(next, (past + listOf(pieces)).takeLast(LIMIT))

    fun undo(): StickerHistory =
        if (past.isEmpty()) this else StickerHistory(past.last(), past.dropLast(1), future + listOf(pieces))

    fun redo(): StickerHistory =
        if (future.isEmpty()) this else StickerHistory(future.last(), past + listOf(pieces), future.dropLast(1))

    private companion object {
        const val LIMIT = 60
    }
}
