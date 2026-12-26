package com.peterish8.rosit.data

import android.app.Application
import android.net.Uri
import com.peterish8.rosit.v2.MOST_PHOTOS
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VideoImportTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val media get() = PrivateMediaStore(app)
    private val playable: (File) -> VideoFacts? = { VideoFacts(64, 48, 500) }

    private fun fixture(name: String) = File.createTempFile("fixture", "-$name").apply {
        writeBytes(VideoImportTest::class.java.getResourceAsStream("/media/$name")!!.use { it.readBytes() }); deleteOnExit()
    }
    private fun import(file: File, max: Long = PrivateMediaStore.DEFAULT_MAX_BYTES) = runBlocking { media.stageVideo(app.contentResolver, Uri.fromFile(file), playable, max) }
    private fun refusal(run: () -> Unit) = runCatching(run).exceptionOrNull()?.message
    private fun left() = File(app.filesDir, "rosit-media/staging").listFiles().orEmpty().size

    @Test fun aClipIsKeptWholeAndSilentOnesToo() {
        for (name in listOf("clip.mp4", "silent.mp4", "clip.webm")) {
            val source = fixture(name); val kept = import(source)
            assertTrue(name, kept.mimeType.startsWith("video/"))
            assertArrayEquals(name, source.readBytes(), media.stagedFile(kept.stagingId).readBytes())
        }
    }

    @Test fun whatIsNotAVideoIsRefusedAndLeavesNothing() {
        val before = left()
        for (name in listOf("photo.jpg", "voice.mp4", "voice.webm", "voice.ogg"))
            assertEquals(name, "Unsupported video", refusal { import(fixture(name)) })
        assertEquals("Unplayable video", refusal { runBlocking { media.stageVideo(app.contentResolver, Uri.fromFile(fixture("clip.mp4")), { null }) } })
        assertEquals(before, left())
    }

    @Test fun theSizeLimitCountsWhatIsActuallyRead() {
        val source = fixture("clip.mp4"); val before = left()
        assertEquals("Media exceeds the allowed size", refusal { import(source, source.length() - 1) })
        assertEquals(before, left())
        assertEquals(source.length(), import(source, source.length()).byteCount)
    }

    @Test fun aPhotoPickNeverFilesAClipAsSoundOrPicture() {
        assertEquals("Unsupported media type", refusal { runBlocking { media.stage(app.contentResolver, Uri.fromFile(fixture("clip.mp4"))) } })
    }

    @Test fun aClipStaysWithItsMemoryAlongsideAFullSetOfPhotos() = runBlocking {
        RositData::class.java.getDeclaredField("instance").apply { isAccessible = true; (get(null) as? RositDatabase)?.close(); set(null, null) }
        app.deleteDatabase(RositData.DATABASE_NAME)
        val repo = RositData.repository(app)
        val photos = (1..MOST_PHOTOS).map { n -> File(app.cacheDir, "full$n.jpg").apply { writeBytes(fixture("photo.jpg").readBytes() + byteArrayOf(n.toByte())) } }
        val staged = photos.map { media.stage(app.contentResolver, Uri.fromFile(it)) } + import(fixture("clip.mp4"))
        val id = repo.save(MemoryDraft(title = "Full", media = staged)).memoryId
        val kept = repo.memory(id)!!
        assertEquals(MOST_PHOTOS + 1, kept.assets.size)
        assertEquals(1, kept.assets.count { it.mimeType.startsWith("video/") })
    }
}
