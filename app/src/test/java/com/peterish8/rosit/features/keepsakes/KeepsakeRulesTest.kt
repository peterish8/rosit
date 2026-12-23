package com.peterish8.rosit.features.keepsakes

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.PersonEntity
import com.peterish8.rosit.data.ResurfacingExclusionStore
import com.peterish8.rosit.data.ResurfacingExclusions
import com.peterish8.rosit.data.RositDatabase
import com.peterish8.rosit.data.SettingEntity
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What someone hid in 1.x must stay hidden. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class KeepsakeRulesTest {
    private fun memory(id: String, day: String, vararg people: PersonEntity) =
        MemoryRecord(id, id, null, LocalDate.parse(day).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), 0, 0, false, null, people = people.toList())

    @Test fun oldHiddenDaysAreStillRead() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, RositDatabase::class.java).build()
        try {
            ResurfacingExclusionStore(context).update(ResurfacingExclusions(setOf("m"), setOf("p"), setOf(MonthDay.of(1, 2))))
            val row = """{"quotes":[{"id":"q"}],"postcards":[{"template":"gone"}],"hiddenDays":["--03-04"]}"""
            db.settingsDao().set(SettingEntity("keepsakes_v1", row))
            val all = ResurfacingExclusions(setOf("m"), setOf("p"), setOf(MonthDay.of(1, 2), MonthDay.of(3, 4)))
            assertEquals(all, KeepsakeRules.hidden(context, db)); assertEquals(all, ResurfacingExclusionStore(context).current())
            assertEquals("what was made in 1.x is not rewritten", row, db.settingsDao().get("keepsakes_v1"))
            db.settingsDao().set(SettingEntity("keepsakes_v1", "torn"))
            assertTrue("unreadable never counts as nothing hidden", runCatching { KeepsakeRules.hidden(context, db) }.isFailure)
        } finally { db.close() }
    }

    @Test fun hiddenThingsNeverComeBack() {
        val her = PersonEntity(id = "p", name = "Made up"); val zone = ZoneOffset.UTC
        val all = listOf(memory("shown", "2024-02-29"), memory("hidden", "2023-02-28"), memory("tagged", "2022-02-28", her), memory("day", "2023-03-04"))
        val open = KeepsakeRules.eligible(all, ResurfacingExclusions(setOf("hidden"), setOf("p"), setOf(MonthDay.of(3, 4))), zone)
        assertEquals(listOf("shown"), open.map { it.id })
        val today = LocalDate.parse("2026-02-28")
        assertEquals("29 February comes back on the 28th", listOf("shown"), KeepsakeRules.onThisDay(open, today, emptySet(), zone).map { it.id })
        assertTrue(KeepsakeRules.onThisDay(open, today, setOf(MonthDay.of(2, 28)), zone).isEmpty())
    }
}
