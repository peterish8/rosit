package com.peterish8.rosit.features.keepsakes

import android.content.Context
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.ResurfacingExclusionStore
import com.peterish8.rosit.data.ResurfacingExclusions
import com.peterish8.rosit.data.RositDatabase
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

/** What may be brought back, and when. Everything hidden was hidden by the owner, some of it in 1.x. */
object KeepsakeRules {
    /**
     * 1.x kept hidden days in its `keepsakes_v1` settings row, next to postcards and quotes that only backups
     * still carry. Throws when that row cannot be read, so nothing hidden is shown by mistake.
     */
    suspend fun hidden(context: Context, db: RositDatabase): ResurfacingExclusions {
        val old = db.settingsDao().get("keepsakes_v1")?.let { JSONObject(it).optJSONArray("hiddenDays") } ?: JSONArray()
        val store = ResurfacingExclusionStore(context); val now = store.current()
        val all = now.copy(days = now.days + (0 until old.length()).map { MonthDay.parse(old.getString(it)) })
        if (all != now) store.update(all)
        return all
    }

    private fun dateOf(memory: MemoryRecord, zone: ZoneId): LocalDate = Instant.ofEpochMilli(memory.eventDate).atZone(zone).toLocalDate()

    /**
     * Anything trashed, excluded, tagged with a hidden person or dated on a hidden day never
     * resurfaces. One hidden person hides the whole memory, even when others are tagged too.
     */
    fun eligible(memories: List<MemoryRecord>, hidden: ResurfacingExclusions, zone: ZoneId): List<MemoryRecord> =
        memories.filter { memory ->
            memory.trashedAt == null &&
                memory.id !in hidden.memoryIds &&
                memory.people.none { it.id in hidden.personIds } &&
                MonthDay.from(dateOf(memory, zone)) !in hidden.days
        }

    /** 29 February is observed on 28 February in other years. */
    private fun fallsOn(day: MonthDay, date: LocalDate): Boolean =
        MonthDay.from(date) == day ||
            (day == MonthDay.of(Month.FEBRUARY, 29) && !date.isLeapYear && date.month == Month.FEBRUARY && date.dayOfMonth == 28)

    /** [eligible] memories from this calendar day in earlier years, newest first. */
    fun onThisDay(eligible: List<MemoryRecord>, today: LocalDate, hiddenDays: Set<MonthDay>, zone: ZoneId): List<MemoryRecord> {
        if (MonthDay.from(today) in hiddenDays) return emptyList()
        return eligible.filter {
            val date = dateOf(it, zone)
            date.year < today.year && fallsOn(MonthDay.from(date), today)
        }.sortedByDescending { it.eventDate }
    }
}
