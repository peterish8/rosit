package com.peterish8.rosit.features.sharing

import android.app.Application
import androidx.room.Room
import com.peterish8.rosit.data.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChatTest {
    @Test fun mergeOverlapAndReconnect() {
        fun page(r: IntRange) = JSONArray().apply { r.forEach { put(JSONObject().put("seq", it)) } }.rows()
        assertEquals((8 downTo 1).toList(), page(1..5).mergeChat(page(4..8)).map { it.getInt("seq") })
    }

    @Test fun aReactionToAnOldPhotoLeavesNoGap() {
        fun row(seq: Int, text: String) = JSONObject().put("seq", seq).put("text", text)
        val shown = listOf(row(40, "a"), row(39, "b"))
        assertEquals("Not on screen: nothing changes", shown, shown.renewed(listOf(row(3, "old"))))
        assertEquals(listOf("a", "new"), shown.renewed(listOf(row(39, "new"))).map { it.getString("text") })
    }

    @Test fun editsChangeOnlyTheSharedFields() {
        val m = MemoryRecord("memory", "day", "words", 1, 2, 3, false, null,
            assets = listOf(AssetRecord("photo", "image/jpeg", 1, "old")))
        assertEquals(m.contentKey(), m.copy(favorite = true, updatedAt = 8).contentKey())
        for (change in listOf(m.copy(title = "new"), m.copy(body = "new"), m.copy(eventDate = 10),
            m.copy(story = "letter"), m.copy(transcript = "voice"), m.copy(assets = emptyList()),
            m.copy(assets = listOf(m.assets.first().copy(sha256 = "new"))))) {
            assertNotEquals(m.contentKey(), change.contentKey())
        }
    }

    @Test fun outboxSurvivesReopenAndIsAccountBound() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val name = operation()
        fun open() = Room.databaseBuilder(app, RositDatabase::class.java, name).build()
        val key = "out:bucket:" + operation()
        val initial = open()
        try {
            initial.sharedCacheDao().put(SharedCacheEntity("one", key, "queued", 1L))
        } finally { initial.close() }
        val db = open()
        try {
            val dao = db.sharedCacheDao()
            assertTrue(dao.prefix("two", "out:").isEmpty())
            assertTrue(dao.prefix("one", "out:other:").isEmpty())
            assertEquals(key, dao.prefix("one", "out:bucket:").single().cacheKey)
        } finally { db.close() }
    }

    @Test fun whatCannotBeSharedIsSaidBeforeAnythingLeaves() {
        val photo = AssetRecord("photo", "image/jpeg", 1, "a")
        val m = MemoryRecord("memory", "day", "words", 1, 2, 3, false, null, assets = listOf(photo))
        fun blocked(memory: MemoryRecord) = shareBlock(memory, memory.shareable { Inside.Photo })
        assertNull(blocked(m))
        assertEquals("file_too_large", blocked(m.copy(assets = listOf(photo.copy(byteCount = SharedBackend.MAX_MEDIA_BYTES + 1L)))))
        assertEquals("too_much", blocked(m.copy(assets = (1..33).map { photo.copy(id = "$it", sha256 = "$it") })))
        assertNull("The same file twice is sent once", blocked(m.copy(assets = List(40) { photo })))
        assertEquals("too_much", blocked(m.copy(body = "a".repeat(180_001))))
    }

    @Test fun pickerHasAnExplicitFallback() {
        assertTrue("google_cancelled" in pickerFailures)
        assertFalse("google_picker" in pickerFailures)
        assertFalse(sharedErrorMessage("google_cancelled").contains("was canceled"))
    }
}
