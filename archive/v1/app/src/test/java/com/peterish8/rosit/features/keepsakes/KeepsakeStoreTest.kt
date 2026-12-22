package com.peterish8.rosit.features.keepsakes

import androidx.room.Room
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.RositDatabase
import com.peterish8.rosit.data.ResurfacingExclusionStore
import com.peterish8.rosit.data.ResurfacingExclusions
import com.peterish8.rosit.data.SettingEntity
import com.peterish8.rosit.features.intelligence.ContextPreferenceStore
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KeepsakeStoreTest {
    private val data = KeepsakeData(
        quotes = listOf(Quote("q", "“வணக்கம்” she said", true, null, 1)),
        capsules = listOf(TimeCapsule("c", "Later", "Open me", LocalDate.of(2030, 1, 2), "m", 2)),
        postcards = listOf(PostcardDraft("p", KeepsakeTemplate.Scrapbook, "Hi\nthere", null, 3)),
        birthdays = mapOf("person" to MonthDay.of(2, 29)),
        hiddenDays = setOf(MonthDay.of(5, 5)),
        recaps = listOf(RecapDraft(YearMonth.of(2026, 2), listOf("a", "b"), KeepsakeTemplate.Polaroid)),
    )

    @Test fun draftsAndCapsulesSurviveReopeningTheDatabase() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        fun open() = Room.databaseBuilder(context, RositDatabase::class.java, "keepsake-test.db").allowMainThreadQueries().build()
        val first = open()
        KeepsakeStore(first).update { data }
        first.close()
        val second = open()
        assertEquals(data, KeepsakeStore(second).load())
        second.close()
    }

    @Test fun postcardPhotoAndDecorationsSurviveCodecRoundTripAndOldDraftsRemainReadable() {
        val sticker = StickerPlacement("sticker-1", StickerKind.Heart, 0.12f, 0.88f, 1.2f, 30f, flipped = true)
        val draft = PostcardDraft("p", KeepsakeTemplate.Letter, "hello", "m", 3, stickers = listOf(sticker), photoAssetId = "photo-2")
        assertEquals(draft, KeepsakeCodec.decode(KeepsakeCodec.encode(KeepsakeData(postcards = listOf(draft)))).postcards.single())
        val old = """{"postcards":[{"id":"p","template":"Letter","message":"hello","memory":"m","at":3}]}"""
        assertEquals(null, KeepsakeCodec.decode(old).postcards.single().photoAssetId)
    }

    @Test fun preparingRecapsTwiceSavesOneDraftPerEndedMonth() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), RositDatabase::class.java).allowMainThreadQueries().build()
        val memories = listOf("2026-02-01", "2026-02-02", "2026-02-03").map { date ->
            val at = LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            MemoryRecord(date, null, "note", at, at, at, false, null)
        }
        suspend fun prepare() = KeepsakeRecaps.prepare(KeepsakeStore(db), memories, LocalDate.of(2026, 3, 1), ZoneOffset.UTC) { Exclusions() }
        val first = prepare()
        assertEquals(listOf(YearMonth.of(2026, 2)), first.recaps.map { it.month })
        assertEquals(first, prepare())
        assertEquals(first.recaps, KeepsakeStore(db).load().recaps)
        db.close()
    }

    @Test fun unreadableDataIsNeverOverwritten() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), RositDatabase::class.java).allowMainThreadQueries().build()
        db.settingsDao().set(SettingEntity(KeepsakeStore.KEY, "not json"))
        assertTrue(runCatching { KeepsakeStore(db).update { KeepsakeData() } }.isFailure)
        assertEquals("not json", db.settingsDao().get(KeepsakeStore.KEY))
        db.close()
    }

    @Test fun hiddenDaysAreMirroredToTheSharedPromptExclusionStore() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, RositDatabase::class.java).allowMainThreadQueries().build()
        ResurfacingExclusionStore(context).update(ResurfacingExclusions())
        KeepsakeStore(db).update { it.copy(hiddenDays = setOf(MonthDay.of(5, 5))) }
        val store = KeepsakeStore(db, context)

        assertEquals(setOf(MonthDay.of(5, 5)), store.load().hiddenDays)
        assertEquals(setOf(MonthDay.of(5, 5)), ContextPreferenceStore(context).current().excludedDays)

        db.close()
    }
}
