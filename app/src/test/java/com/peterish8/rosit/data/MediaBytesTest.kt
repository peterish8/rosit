package com.peterish8.rosit.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Real tiny files made with ffmpeg: what is inside decides, not the name. */
class MediaBytesTest {
    private fun file(name: String) = File.createTempFile("fixture", "-" + name).apply { writeBytes(MediaBytesTest::class.java.getResourceAsStream("/media/$name")!!.use { it.readBytes() }); deleteOnExit() }
    private fun temp(name: String, bytes: ByteArray) = File.createTempFile("bytes", name).apply { writeBytes(bytes); deleteOnExit() }

    @Test fun videoIsFoundWhateverItIsCalled() {
        for (name in listOf("clip.mp4", "silent.mp4", "clip.webm")) {
            assertEquals(name, Inside.Moving, MediaBytes.inside(file(name)))
            assertEquals("$name renamed", Inside.Moving, MediaBytes.inside(temp(".m4a", file(name).readBytes())))
        }
    }

    @Test fun recordingsAndPhotosAreKnown() {
        for (name in listOf("voice.mp4", "voice.webm", "voice.ogg")) assertEquals(name, Inside.Sound, MediaBytes.inside(file(name)))
        assertEquals(Inside.Photo, MediaBytes.inside(file("photo.jpg")))
    }

    @Test fun whatCannotBeReadIsNeverAssumedSafe() {
        val cut = file("clip.mp4").readBytes()
        assertEquals("Cut short", Inside.Unsure, MediaBytes.inside(temp(".mp4", cut.copyOf(cut.size / 2))))
        assertEquals("Only a brand", Inside.Unsure, MediaBytes.inside(temp(".mp4", cut.copyOf(32))))
        assertEquals("Empty", Inside.Unsure, MediaBytes.inside(temp(".mp4", ByteArray(0))))
        assertEquals("Noise", Inside.Unsure, MediaBytes.inside(temp(".bin", ByteArray(64) { 7 })))
    }

    @Test fun aMotionPhotoGivesOnlyItsStill() {
        val still = file("photo.jpg").readBytes()
        val clip = file("clip.mp4").readBytes()
        assertArrayEquals(still, MediaBytes.stillOnly(still + clip))
        assertArrayEquals("Behind a vendor's marker too", still, MediaBytes.stillOnly(still + "MotionPhoto_Data".toByteArray() + clip))
        assertArrayEquals("An ordinary photo is untouched", still, MediaBytes.stillOnly(still))
    }
}
