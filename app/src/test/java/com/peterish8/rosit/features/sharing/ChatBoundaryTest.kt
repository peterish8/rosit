package com.peterish8.rosit.features.sharing

import android.app.Application
import android.net.Uri
import com.peterish8.rosit.data.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** The whole way out of the phone, with a transport that writes down every call and every byte. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChatBoundaryTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private class Wire : ChatWire {
        val calls = mutableListOf<Pair<String, JSONObject>>()
        val uploads = mutableListOf<ByteArray>()
        var lose = false
        private var revision = 0
        override suspend fun mutation(path: String, args: JSONObject): Any {
            calls += path to JSONObject(args.toString())
            if (lose) { lose = false; throw SharedRequestException("network") }
            return ++revision
        }
        override suspend fun uploadChat(bucketId: String, mime: String, bytes: ByteArray, operationId: String): String {
            uploads += bytes
            return "media" + uploads.size.toString().padStart(16, '0')
        }
    }

    private var legacy = false
    private val wire = Wire()
    private val repo get() = RositData.repository(app)
    private val sync get() = ChatSync(app, "me", wire)

    @Before fun emptyLibrary() {
        RositData::class.java.getDeclaredField("instance").apply { isAccessible = true; (get(null) as? RositDatabase)?.close(); set(null, null) }
        app.deleteDatabase(RositData.DATABASE_NAME)
    }

    private val fixtures = mutableMapOf<String, File>()
    private fun fixture(name: String) = fixtures.getOrPut(name) { File.createTempFile("fixture", "-" + name).apply { writeBytes(ChatBoundaryTest::class.java.getResourceAsStream("/media/$name")!!.use { it.readBytes() }); deleteOnExit() } }
    private fun picture(shade: Int) = File(app.cacheDir, "p$shade.jpg").apply {
        // Different bytes behind the end marker keep two made-up photos apart.
        writeBytes(fixture("photo.jpg").readBytes() + byteArrayOf(shade.toByte()))
    }

    private suspend fun keep(vararg files: File, story: String? = null): String {
        val media = PrivateMediaStore(app)
        val staged = files.map { file ->
            if (MediaBytes.inside(file) != Inside.Moving) media.stage(app.contentResolver, Uri.fromFile(file))
            else media.stageVideo(app.contentResolver, Uri.fromFile(file), facts = { VideoFacts(64, 48, 500) })
                // Libraries made before videos could be kept filed some clips as sound.
                .let { if (legacy) it.copy(mimeType = "audio/mp4") else it }
        }
        return repo.save(MemoryDraft(title = "A day", story = story, media = staged)).memoryId
    }

    private fun sentBytes(file: File) = wire.uploads.any { it.contentEquals(file.readBytes()) }

    @Test fun photosAndVoiceGoAndTheClipStays() = runBlocking {
        val a = picture(1); val b = picture(2); val clip = fixture("clip.mp4"); val voice = fixture("voice.mp4")
        legacy = true
        val id = keep(a, clip, b, voice)
        assertEquals("The old sniffer calls this clip sound", "audio/mp4", repo.memory(id)!!.assets[1].mimeType)
        sync.share("bucket", id); sync.flush()
        assertTrue(sentBytes(a)); assertTrue(sentBytes(b)); assertTrue(sentBytes(voice))
        assertFalse(sentBytes(clip))
        val publish = wire.calls.single { it.first == "chat:publish" }.second
        assertEquals(2, publish.getInt("photos"))
        assertEquals(3, publish.getJSONArray("files").length())

        // Taking the clip out is nothing to tell anyone.
        val calls = wire.calls.size
        repo.removeMedia(id, listOf(repo.memory(id)!!.assets[1].id))
        sync.flush()
        assertEquals(calls, wire.calls.size)
    }

    @Test fun aClipAloneSendsNothingAtAll() = runBlocking {
        val id = keep(fixture("clip.mp4"))
        sync.share("bucket", id); sync.flush()
        assertTrue(wire.calls.isEmpty()); assertTrue(wire.uploads.isEmpty())
        assertEquals(sharedErrorMessage("only_video"), ChatUpdates.errors.value["me" to "bucket"])
    }

    @Test fun aClipWithWordsSharesTheWords() = runBlocking {
        val id = keep(fixture("clip.mp4"), story = "Dear Diary, the tide came in.")
        sync.share("bucket", id); sync.flush()
        assertTrue(wire.uploads.isEmpty())
        val publish = wire.calls.single().second
        assertEquals(0, publish.getJSONArray("files").length())
        assertFalse(publish.has("cover"))
    }

    @Test fun losingTheLastPhotoTakesTheCardBack() = runBlocking {
        val id = keep(picture(1), fixture("clip.mp4"))
        sync.share("bucket", id); sync.flush()
        repo.removeMedia(id, listOf(repo.memory(id)!!.assets[0].id))
        sync.flush()
        assertEquals("chat:unshare", wire.calls.last().first)
        assertTrue(RositData.database(app).sharedCacheDao().prefix("me", "link:").isEmpty())
    }

    @Test fun aLostAnswerIsSentAgainAsItWas() = runBlocking {
        val id = keep(picture(1), fixture("clip.mp4"))
        sync.share("bucket", id)
        wire.lose = true
        assertTrue(sync.flush())
        val uploads = wire.uploads.size
        sync.flush()
        val (first, second) = wire.calls.map { it.second }.let { it[0] to it[1] }
        assertEquals(first.getString("operationId"), second.getString("operationId"))
        assertEquals(first.getJSONArray("files").toString(), second.getJSONArray("files").toString())
        assertEquals(uploads, wire.uploads.size)
    }

    /** A lost send must not put back what has since been taken out, and may not reuse what the server dropped. */
    @Test fun aReplayLeavesOutWhatWasTakenOut() = runBlocking {
        for (gone in 0..1) {
            emptyLibrary(); wire.calls.clear(); wire.uploads.clear()
            val id = keep(picture(1), picture(2))
            sync.share("bucket", id)
            wire.lose = true
            sync.flush()
            val sent = wire.calls.single().second.getJSONArray("files")
            val removed = sent.getString(gone)
            repo.removeMedia(id, listOf(repo.memory(id)!!.assets[gone].id))
            sync.flush()
            val after = wire.calls.drop(1).map { it.second.getJSONArray("files") }
            assertTrue(after.all { files -> (0 until files.length()).none { files.getString(it) == removed } })
            assertEquals(1, after.last().length())
            // Without its first photo nothing of the old send stands, so the other one is uploaded again.
            if (gone == 0) assertNotEquals(sent.getString(1), after.last().getString(0))
            else assertEquals(sent.getString(0), after.last().getString(0))
        }
    }
}
