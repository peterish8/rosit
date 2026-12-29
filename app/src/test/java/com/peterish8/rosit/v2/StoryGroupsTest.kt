package com.peterish8.rosit.v2

import com.peterish8.rosit.data.StoryRow
import com.peterish8.rosit.data.JournalRow
import com.peterish8.rosit.data.MemoryRecord
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoryGroupsTest {
    private fun item(ref: String, date: String) = StoryItem(ref, "Quiet", LocalDate.parse(date), themes = mapOf("b" to "Books"))

    @Test fun stablePeriodsLeaveKeptMembershipUntouched() {
        val first = item("memory:a", "2026-12-28")
        val second = item("day:2026-12-30", "2026-12-30")
        val original = listOf(second, first)
        val choices = storyProposals(original, true, true, true)
        assertEquals(setOf("week:2026-12-28", "month:2026-12-01", "theme:b"), choices.map { it.story.id }.toSet())
        val kept = choices.single { it.story.kind == "week" }.story
        val next = storyProposals(original + item("memory:c", "2027-01-01"), true, false, false).single().story
        assertEquals(kept.id, next.id)
        assertEquals(listOf(first.ref, second.ref), kept.members())
        assertEquals(3, next.members().size)
        assertTrue(storyProposals(original, false, false, false).isEmpty())
        assertTrue(storyProposals(listOf(first, first.copy(ref = "memory:b")), true, true, true).isEmpty())
    }

    @Test fun validatesChapterDatesAndReordersOnlyReferences() {
        val source = StoryRow("collection", "collection", "Quiet", "", null, null, "[]", 1, 1).withMembers(listOf("memory:a"))
        val chapter = StoryRow("chapter", "chapter", "Books", "", "2026-01-01", null, "[]", 1, 1)
            .withMembers(listOf("collection:collection", "memory:a", "memory:a"))
        val closed = chapter.copy(end = "2026-02-01")
        assertNull(closed.dateProblem())
        assertNotNull(chapter.copy(end = "2025-01-01").dateProblem())
        assertEquals(listOf("memory:a", "collection:collection"), chapter.withMembers(chapter.members().reversed()).members())
        assertTrue(chapter.withMembers(emptyList()).members().isEmpty())
        assertEquals(listOf("memory:a"), source.members())
    }

    @Test fun journalDaySlidesKeepEachMemoriesPhotoWordsVideoAndRouteTogether() {
        val date = LocalDate.parse("2026-12-20")
        fun file(name: String) = File.createTempFile("story-$name", ".jpg").apply { deleteOnExit() }
        fun memory(id: String, title: String, words: String, photo: File?, video: Clip? = null): Mem {
            val at = date.atTime(12, 0).atZone(ZoneId.systemDefault())
            val record = MemoryRecord(id, title, null, at.toInstant().toEpochMilli(), 1, 1, false, null, story = words)
            return Mem(id, title, words, at, listOfNotNull(photo), null, emptyList(), DEFAULT_TINT, record,
                videos = listOfNotNull(video))
        }
        val movingPhoto = file("moving")
        val stillPhoto = file("still")
        val moving = memory("journal-video", "A clip and a photo", "Words for the clip.", movingPhoto,
            Clip("video", File("video.mp4"), null, 1_000))
        val still = memory("journal-still", "A still photo", "Words for the still.", stillPhoto)
        val dayRef = "day:$date"
        val library = Library(memories = listOf(still, moving), journals = mapOf(
            still.id to JournalRow(still.id, date.toString(), 2, "UTC"),
            moving.id to JournalRow(moving.id, date.toString(), 1, "UTC"),
        ))
        val aggregate = StoryItem(dayRef, "Journal", date, movingPhoto, "journal/$date", hasVideo = true,
            photos = listOf(movingPhoto, stillPhoto))

        val slides = library.storySlides(dayRef, emptyMap(), mapOf(dayRef to aggregate))

        assertEquals(listOf("memory:${moving.id}", "memory:${still.id}"), slides.map { it.item.ref }.distinct())
        assertEquals(listOf(movingPhoto, stillPhoto), slides.mapNotNull { it.photo })
        val clipPhoto = slides.first { it.item.ref == "memory:${moving.id}" && it.photo != null }
        val clipSlide = slides.first { it.item.ref == "memory:${moving.id}" && it.photo == null }
        val stillSlide = slides.first { it.item.ref == "memory:${still.id}" }
        assertFalse(clipPhoto.item.hasVideo)
        assertTrue(clipSlide.item.hasVideo)
        assertFalse(stillSlide.item.hasVideo)
        assertEquals("memory/${moving.id}", clipSlide.item.route)
        assertEquals("memory/${still.id}", stillSlide.item.route)
        assertEquals("Words for the clip.", library.memories.first { it.id == clipSlide.item.ref.removePrefix("memory:") }.letter)
        assertEquals("Words for the still.", library.memories.first { it.id == stillSlide.item.ref.removePrefix("memory:") }.letter)

        val collection = StoryRow("nested", "collection", "Nested", "", null, null, "[]", 1, 1).withMembers(listOf(dayRef))
        val nestedSlides = library.storySlides("collection:${collection.id}", mapOf(collection.id to collection), mapOf(dayRef to aggregate))
        assertEquals(slides.map { it.item.ref to it.photo }, nestedSlides.map { it.item.ref to it.photo })
        assertEquals(listOf(false, true, false), nestedSlides.map { it.item.hasVideo })
    }

    @Test fun videoOnlySlideDoesNotPromoteItsPosterToStoryPlayback() {
        val date = LocalDate.parse("2026-12-20")
        val poster = File.createTempFile("story-poster", ".jpg").apply { deleteOnExit() }
        val at = date.atTime(12, 0).atZone(ZoneId.systemDefault())
        val memory = Mem("video-only", "A clip", "Words.", at, emptyList(), null, emptyList(), DEFAULT_TINT,
            MemoryRecord("video-only", "A clip", null, at.toInstant().toEpochMilli(), 1, 1, false, null),
            videos = listOf(Clip("clip", File("clip.mp4"), poster, 1_000)))
        val library = Library(memories = listOf(memory), journals = mapOf(memory.id to JournalRow(memory.id, date.toString(), 1, "UTC")))

        val slide = library.storySlides("day:$date", emptyMap(), emptyMap()).single()

        assertEquals("memory/${memory.id}", slide.item.route)
        assertTrue(slide.item.hasVideo)
        assertTrue(slide.item.photos.isEmpty())
        assertNull(slide.photo)
        assertEquals(poster, slide.item.photo)
    }
}
