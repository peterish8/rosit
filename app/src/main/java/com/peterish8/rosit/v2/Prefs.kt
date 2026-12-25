package com.peterish8.rosit.v2

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Choices that are new in v2. Everything the old app stored stays in its own place, untouched. */
data class V2Prefs(
    /** 0 follows the clock, 1 to 4 are the named lights, -1 is the hour below. */
    val light: Int = 0,
    val hour: Float = 12f,
    val movement: Float = 0.5f,
    val voice: Int = 0,
    val nightly: Boolean = false,
    val from: Int = 21 * 60 + 30,
    val until: Int = 22 * 60 + 30,
    val callAt: Long = 0,
    val again: Boolean = false,
    val pinLength: Int = 0,
    /** Off until the owner turns it on: a letter's words may then leave the phone to be written. */
    val online: Boolean = false,
    /** Also off: other services may be asked when the first one fails. */
    val helpers: Boolean = false,
    /** Memories held at the top of Home, by id, in the order they were pinned. They never leave the phone. */
    val pins: List<String> = emptyList(),
    /** A place for books beside the bar. Off until the owner wants one. */
    val books: Boolean = false,
    /** A place on the other side of the bar, once its door has been opened. */
    val beside: Boolean = false,
    /** When the photo shown on the call was chosen, which also names its file. 0 leaves the moon there. */
    val callPhoto: Long = 0,
    /** Who is calling. Empty is Rosit. */
    val callName: String = "",
    /** Screens and buttons move twice as fast, along the same curves. */
    val fast: Boolean = false,
    /** A small tick in the hand when something lands. */
    val touch: Boolean = true,
    /** The account that has already given the password on this phone, so it is not asked again. */
    val door: String = "",
)
/** The name on the call. */
val V2Prefs.callerName get() = callName.trim().ifEmpty { "Rosit" }
/** How many memories the top of Home holds. */
const val MOST_PINS = 5

/** How long a deleted memory waits before it is gone for good. */
const val BIN_DAYS = 10
private const val DAY = 24 * 60 * 60 * 1000L
/** Whole days a memory still has in the bin; 0 once its time is up. What was binned before the rule existed gets the full time from [since]. */
fun daysLeft(binned: Long, since: Long, now: Long = System.currentTimeMillis()): Int = ((maxOf(binned, since) + BIN_DAYS * DAY - now + DAY - 1) / DAY).coerceIn(0L, BIN_DAYS.toLong()).toInt()

object V2Store {
    @Volatile private var flow: MutableStateFlow<V2Prefs>? = null
    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("rosit_v2", Context.MODE_PRIVATE)

    private fun state(context: Context) = flow ?: synchronized(this) {
        flow ?: MutableStateFlow(prefs(context).run {
            val d = V2Prefs()
            V2Prefs(getInt("light", d.light), getFloat("hour", d.hour), getFloat("movement", d.movement), getInt("voice", d.voice), getBoolean("nightly", d.nightly),
                getInt("from", d.from), getInt("until", d.until), getLong("call_at", 0), getBoolean("again", false), getInt("pin_length", 0), getBoolean("online", false), getBoolean("helpers", false),
                getString("pins", "").orEmpty().split(',').filter(String::isNotBlank).take(MOST_PINS), getBoolean("books", false), getBoolean("beside", false), getLong("call_photo", 0), getString("call_name", "").orEmpty(), getBoolean("fast", false), getBoolean("touch", true), getString("door", "").orEmpty())
        }).also { flow = it }
    }

    fun watch(context: Context): StateFlow<V2Prefs> = state(context)
    fun now(context: Context): V2Prefs = state(context).value

    /** When this phone began to empty the bin by itself. */
    @Synchronized fun binSince(context: Context): Long = prefs(context).run { getLong("bin_since", 0).takeIf { it > 0 } ?: System.currentTimeMillis().also { edit { putLong("bin_since", it) } } }

    /** What a backup brings back into the bin gets the full time too. */
    @Synchronized fun renewBin(context: Context) = prefs(context).edit(commit = true) { putLong("bin_since", System.currentTimeMillis()) }

    /** A day the owner chose for a draft. It must win over the date inside a photo, also after the app was closed. */
    fun chosenDay(context: Context, draft: String): Boolean = context.applicationContext.getSharedPreferences("rosit_days", Context.MODE_PRIVATE).contains(draft)
    fun chooseDay(context: Context, draft: String, on: Boolean) = context.applicationContext.getSharedPreferences("rosit_days", Context.MODE_PRIVATE).edit { if (on) putBoolean(draft, true) else remove(draft) }

    @Synchronized fun update(context: Context, change: (V2Prefs) -> V2Prefs) {
        val next = change(now(context))
        state(context).value = next
        prefs(context).edit {
            putInt("light", next.light); putFloat("hour", next.hour); putFloat("movement", next.movement); putInt("voice", next.voice)
            putBoolean("nightly", next.nightly); putInt("from", next.from); putInt("until", next.until)
            putLong("call_at", next.callAt); putBoolean("again", next.again); putInt("pin_length", next.pinLength); putBoolean("online", next.online); putBoolean("helpers", next.helpers); putString("pins", next.pins.joinToString(",")); putBoolean("books", next.books); putBoolean("beside", next.beside); putString("door", next.door); putLong("call_photo", next.callPhoto); putString("call_name", next.callName); putBoolean("fast", next.fast); putBoolean("touch", next.touch)
        }
    }
}
