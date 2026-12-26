package com.peterish8.rosit.features.sharing

import com.peterish8.rosit.data.AssetRecord
import com.peterish8.rosit.data.Inside
import com.peterish8.rosit.data.MemoryRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On Robolectric because the content key is written with Android's JSON, which a plain unit test only stubs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareableTest {
    private fun asset(name: String, mime: String, bytes: Long = 1) = AssetRecord(name, mime, bytes, name)
    private val a = asset("a", "image/jpeg")
    private val b = asset("b", "image/jpeg")
    private val c = asset("c", "image/jpeg")
    private val clip = asset("clip", "video/mp4", 90L * 1024 * 1024)
    private val disguised = asset("disguised", "audio/mp4")
    private val voice = asset("voice", "audio/wav")
    private fun memory(vararg assets: AssetRecord, story: String? = null) =
        MemoryRecord("m", "A day", null, 1, 2, 3, false, null, assets = assets.toList(), story = story)
    private fun MemoryRecord.share() = shareable {
        when (it.sha256) { "clip", "disguised" -> Inside.Moving; "voice" -> Inside.Sound; "lost" -> null; else -> Inside.Photo }
    }

    @Test fun videosStayAndTheRestKeepsItsOrder() {
        val share = memory(clip, a, disguised, b, voice, c, a).share()
        assertEquals(listOf("a", "b", "c", "voice"), share.files.map { it.sha256 })
        assertEquals(setOf("clip", "disguised"), share.videos)
        assertNull("A clip over the limit does not count", shareBlock(memory(clip, a), memory(clip, a).share()))
    }

    @Test fun nothingEmptyIsMadeFromAClipAndATitle() {
        val only = memory(clip)
        assertEquals("only_video", shareBlock(only, only.share()))
        val written = memory(clip, story = "Dear Diary, the tide came in.")
        assertNull(shareBlock(written, written.share()))
        val bare = memory()
        assertEquals("nothing_to_share", shareBlock(bare, bare.share()))
    }

    @Test fun whatCannotBeCheckedStopsTheShare() {
        val lost = memory(a, asset("lost", "audio/mp4"))
        assertEquals("unverified", shareBlock(lost, lost.share()))
        val strange = memory(a, asset("doc", "application/pdf"))
        assertEquals("unsupported", shareBlock(strange, strange.share()))
    }

    @Test fun changingOnlyAClipChangesNothingElsewhere() {
        val before = memory(a, voice)
        val withClip = memory(a, clip, voice)
        val other = memory(a, voice, disguised)
        assertEquals(before.contentKey(), withClip.contentKey(withClip.share().videos))
        assertEquals(before.contentKey(), other.contentKey(other.share().videos))
        assertNotEquals(before.contentKey(), memory(a, b, voice).contentKey())
    }
}
