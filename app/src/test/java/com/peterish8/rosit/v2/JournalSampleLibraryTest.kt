package com.peterish8.rosit.v2

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.peterish8.rosit.data.EncryptedBackup
import com.peterish8.rosit.data.JournalRow
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.PrivateMediaStore
import com.peterish8.rosit.data.RestoreMode
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.RositDatabase
import com.peterish8.rosit.data.StoryRow
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JournalSampleLibraryTest {
    @Test fun twoMonthsOfSyntheticUse() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun cleanDatabase() {
            RositData::class.java.getDeclaredField("instance").apply {
                isAccessible = true
                (get(null) as? RositDatabase)?.close()
                set(null, null)
            }
            context.deleteDatabase(RositData.DATABASE_NAME)
        }
        cleanDatabase()
        val db = RositData.database(context)
        val repository = RositData.repository(context)
        val media = PrivateMediaStore(context)
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val walks = repository.createBucket("Evening walks")
        val kitchen = repository.createBucket("The kitchen")
        val notes = listOf(
            "It rained just as the kettle clicked. I stayed by the window until the cup went cold.",
            "I took the long way home and found a bench that catches the last bit of sun.",
            "The bread came out a little crooked. We ate the warm middle first.",
            "I finally learned which turn leads down to the water.",
            "The market had only three stalls open. I bought pears and carried them home in my coat.",
            "A quiet morning. I listened to the pipes in the wall and read another chapter.",
            "We ran out of chairs, so we sat on the steps and watched the street get dark.",
            "The sky turned the color of the inside of a peach. It lasted until the next crossing.",
        )
        fun millis(date: LocalDate, hour: Int) = date.atTime(hour, 15).atZone(zone).toInstant().toEpochMilli()
        suspend fun photo(index: Int) = media.stage(context.contentResolver,
            Uri.fromFile(samplePhoto(context.cacheDir, index)), "image/jpeg")
        val ordinary = mutableListOf<String>()
        val days = mutableListOf<String>()
        for (offset in 59 downTo 0) {
            val date = today.minusDays(offset.toLong())
            if (offset % 4 != 1) {
                days += "day:$date"
                val thoughts = if (offset % 6 == 0) 3 else 1
                repeat(thoughts) { thought ->
                    val written = millis(if (offset == 3) today else date, 8 + thought * 4)
                    val draft = MemoryDraft(story = notes[(offset + thought) % notes.size],
                        eventDate = millis(date, 8 + thought * 4),
                        media = if (thought == 0 && offset % 5 == 0) listOf(photo(offset)) else emptyList())
                    repository.save(draft.copy(journal = JournalRow(draft.id, date.toString(), written, zone.id)))
                }
            }
            if (offset % 3 == 0) {
                val bucket = if (offset % 2 == 0) walks else kitchen
                ordinary += repository.save(MemoryDraft(title = if (bucket == walks) "A little more daylight" else "Something warm",
                    story = notes[(offset + 2) % notes.size], eventDate = millis(date, 17),
                    media = listOf(photo(offset + 64)), bucketIds = setOf(bucket.id))).memoryId
            }
        }
        for (offset in listOf(0L, 2L, 5L)) {
            val date = today.minusDays(offset)
            val draft = MemoryDraft(story = "A few words for later…", eventDate = millis(date, 15))
            repository.saveDraft(draft.copy(journal = JournalRow(draft.id, date.toString(), millis(today, 15), zone.id)))
        }
        val collection = StoryRow("sample-small-evenings", "collection", "Small evenings", "Days that stayed with me.",
            null, null, "[]", 1L, 1L).withMembers(days.takeLast(4) + ordinary.takeLast(3).map { "memory:$it" })
        db.stories().put(collection)
        db.stories().put(StoryRow("sample-a-new-routine", "chapter", "A new routine", "The first two months here.",
            today.minusDays(59).toString(), null, "[]", 2L, 2L).withMembers(listOf("collection:${collection.id}", days.first())))
        val expected = repository.timeline().size
        val file = File(System.getProperty("rosit.shots") ?: "build/shots", "rosit-two-month-sample.rosit")
        file.parentFile?.mkdirs()
        val password = "sample-library"
        assertEquals(expected, EncryptedBackup(context, db).export(file, password.toCharArray()))
        cleanDatabase()
        val fresh = RositData.database(context)
        val destination = RositData.repository(context)
        val taken = ordinary.last()
        destination.save(MemoryDraft(id = taken, story = "Already on this phone"))
        fresh.stories().put(collection.copy(title = "A different collection", refs = "[]", updated = 3L))
        repeat(2) { EncryptedBackup(context, fresh).restore(file, password.toCharArray(), RestoreMode.ADDITIVE) }
        assertEquals(expected + 1, destination.timeline().size)
        assertEquals("Already on this phone", destination.memory(taken)?.story)
        assertEquals(3, destination.recoveredDraftsWithMedia().size)
        val stories = fresh.stories().all()
        assertEquals(3, stories.size)
        val imported = stories.single { it.title == collection.title }
        assertEquals(listOf("collection:${imported.id}", days.first()), stories.single { it.kind == "chapter" }.members())
        assertEquals(false, "memory:$taken" in imported.members())
    }

    private fun samplePhoto(directory: File, index: Int): File {
        val file = File(directory, "sample-scene-$index.jpg")
        val bitmap = Bitmap.createBitmap(360, 440, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val skies = intArrayOf(0xff414f78.toInt(), 0xff786178.toInt(), 0xff385861.toInt())
            paint.shader = LinearGradient(0f, 0f, 0f, 355f, skies[index % skies.size],
                0xffe1ad8d.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, 360f, 440f, paint)
            paint.shader = null
            paint.color = 0xfff8d6a5.toInt()
            canvas.drawCircle(45f + (index * 19) % 270, 158f + (index % 4) * 17f, 29f, paint)
            paint.color = 0xff283c54.toInt()
            canvas.drawOval(-90f, 255f - (index % 7) * 10f, 440f, 550f, paint)
            paint.color = 0xff1e263e.toInt()
            canvas.drawOval(-100f, 326f, 498f, 570f, paint)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        } finally { bitmap.recycle() }
        return file
    }
}
