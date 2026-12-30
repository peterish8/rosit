package com.peterish8.rosit.v2

import android.net.Uri
import androidx.compose.ui.test.hasContentDescription
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.PrivateMediaStore
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.VideoFacts
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Finding, opening and taking out a kept clip. Playback itself needs a real phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class VideoScreensTest : Screens() {
    private fun keep(title: String, withPhoto: Boolean): String = runBlocking {
        val media = PrivateMediaStore(app)
        val clip = File(app.cacheDir, "clip.mp4").apply { writeBytes(VideoScreensTest::class.java.getResourceAsStream("/media/clip.mp4")!!.use { it.readBytes() }) }
        val photo = if (withPhoto) listOf(media.stage(app.contentResolver, Uri.fromFile(photos["sea"]!!), "image/jpeg")) else emptyList()
        val staged = photo + media.stageVideo(app.contentResolver, Uri.fromFile(clip), facts = { VideoFacts(64, 48, 500) })
        RositData.repository(app).save(MemoryDraft(title = title, media = staged)).memoryId
    }

    @Test fun aMemoryThatIsOnlyVideoOpensAndCloses() {
        open(still = true)
        val id = keep("Just the clip", false)
        wait { st.mem(id)?.videos?.size == 1 }
        go("memory/$id"); wait { st.s == "letter" }; run(1.0); shot("video-only")
        tapReady("Play video, 0:00"); wait { st.view }; run(.5); shot("video-viewer")
        assertNull(st.showing)
        tapReady("Back"); wait { !st.view }
        assertNull(st.showing); assertEquals("letter", st.s)
    }

    @Test fun aVideoCoversTheSeaOnlyAfterItsFade() {
        open(hour = 19f)
        val id = keep("Evening", true)
        wait { st.mem(id)?.videos?.size == 1 }
        go("all"); wait { st.s == "all" }; run(2.0)
        assertTrue(!st.covered)
        rule.runOnUiThread { st.showing = Showing(id) }
        wait { st.m["cl"] > 0f }
        assertTrue("The sea must stay visible during the fade: ${st.m["cl"]}", st.m["cl"] < 1f && !st.covered)
        wait { st.m["cl"] >= 1f }
        assertTrue(st.covered)
        shot("clip-controls")
        tapReady("Close video"); run(.1)
        assertTrue(st.m["cl"] < 1f && !st.covered)
        run(1.0)
        assertNull(st.showing)
        assertTrue(!st.covered)
    }

    @Test fun theViewerRisesInAndCanTurnRoundHalfway() {
        open()
        val id = keep("Coming and going", true)
        wait { st.mem(id)?.videos?.size == 1 }
        go("memory/$id"); wait { st.s == "letter" }; run(1.5)
        tapReady("More"); tapReady("Edit"); tapReady("Manage videos")
        assertTrue("Still on its way in: ${st.m["cl"]}", st.m["cl"] > 0f && st.m["cl"] < 1f)
        tapReady("Close video"); run(1.0)
        assertEquals(0f, st.m["cl"], 0f)
        assertTrue(rule.onAllNodes(hasContentDescription("Close video")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun aMixedMemoryKeepsItsPhotoAndVideoOrderInTheReel() {
        open(still = true)
        val id = keep("Between two photos", true)
        rule.runOnUiThread { st.a.addPhotos(id, listOf(Uri.fromFile(photos["auto"]!!))) }
        wait { st.mem(id)?.photos?.size == 2 }
        val memory = st.mem(id)!!
        assertEquals(
            listOf(MemorySlide.Photo::class, MemorySlide.Video::class, MemorySlide.Photo::class),
            memory.reelItems.map { it::class },
        )

        go("memory/$id"); wait { st.s == "letter" }; run(1.0)
        st.turn(1); run(.5)
        assertTrue(st.open?.reelItems?.getOrNull(st.frame) is MemorySlide.Video)
        val duration = com.peterish8.rosit.data.clipTime(memory.videos.single().millis)
        wait { rule.onAllNodes(hasContentDescription("Play video, $duration")).fetchSemanticsNodes().isNotEmpty() }
        shot("inline-video")
    }

    @Test fun aClipCanBeTakenOutAndPutBack() {
        open(still = true)
        val id = keep("By the water", true)
        wait { st.mem(id)?.videos?.size == 1 }
        go("memory/$id"); wait { st.s == "letter" }; run(1.0); shot("video-letter")
        tapReady("More"); tapReady("Edit"); tapReady("Manage videos"); tapReady("Remove video")
        wait { st.mem(id)?.videos?.isEmpty() == true }
        assertNull(st.showing); assertEquals(1, st.mem(id)!!.photos.size)
        tapReady("Undo")
        wait { st.mem(id)?.videos?.size == 1 }
        assertTrue(st.mem(id)!!.videos[0].file.exists())
    }

    @Test fun searchCanShowOnlyMemoriesWithVideo() {
        open(still = true)
        val id = keep("Clip for searching", false)
        wait { st.mem(id) != null }
        go("search"); run(1.5); tapReady("Videos"); wait { st.found.map { it.id } == listOf(id) }
    }
}
