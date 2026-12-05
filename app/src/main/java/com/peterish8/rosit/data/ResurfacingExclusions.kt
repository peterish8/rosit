package com.peterish8.rosit.data

import android.content.Context
import java.time.MonthDay

/** Privacy exclusions stored beside existing contextual preferences and included in encrypted backups. */
data class ResurfacingExclusions(
    val memoryIds: Set<String> = emptySet(),
    val personIds: Set<String> = emptySet(),
    val days: Set<MonthDay> = emptySet(),
) {
    fun union(other: ResurfacingExclusions) = ResurfacingExclusions(
        memoryIds + other.memoryIds,
        personIds + other.personIds,
        days + other.days,
    )
}

class ResurfacingExclusionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun current(): ResurfacingExclusions = ResurfacingExclusions(
        memoryIds = preferences.getStringSet(MEMORIES, emptySet()).orEmpty().toSet(),
        personIds = preferences.getStringSet(PEOPLE, emptySet()).orEmpty().toSet(),
        days = preferences.getStringSet(DAYS, emptySet()).orEmpty().mapNotNull { runCatching { MonthDay.parse(it) }.getOrNull() }.toSet(),
    )

    /** Update only privacy exclusions, preserving enabled state, topics, and dismissed prompts. */
    @Synchronized
    fun update(value: ResurfacingExclusions) {
        preferences.edit()
            .putStringSet(MEMORIES, value.memoryIds)
            .putStringSet(PEOPLE, value.personIds)
            .putStringSet(DAYS, value.days.map(MonthDay::toString).toSet())
            .apply()
    }

    companion object {
        const val PREFERENCES = "rosit_context"
        const val MEMORIES = "excluded_memories"
        const val PEOPLE = "excluded_people"
        const val DAYS = "excluded_days"
    }
}
