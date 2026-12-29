package com.peterish8.rosit.v2

import androidx.test.platform.app.InstrumentationRegistry
import com.peterish8.rosit.data.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

class LastLightTest {
    @Test fun savedRewriteUsesExactTextAndCachesEachStyle() = runBlocking {
        val retell = Retell(Motion().apply { calm = true })
        val original = "The recording said the cup was red."
        val asked = mutableListOf<Pair<String, Int>>()
        val writer = LetterWriter { words, style ->
            asked += words to style
            plainLetter(words, style)
        }
        var saved = "The cup was blue."
        fun open() = retell.begin(SavedRewrite("sample", saved, original), original, saved, preserveOriginal = true)
        suspend fun show(style: Int): String {
            var result = retell.preview ?: saved
            kotlinx.coroutines.coroutineScope {
                retell.tell(style, saved, result, this, writer) {
                    result = it
                    retell.preview = it
                }
            }
            return result
        }
        open()
        for (style in 0..2) assertEquals(plainLetter(saved, style).body, show(style))
        assertEquals(original, show(EXACT))
        assertEquals(plainLetter(saved, 0).body, show(0))
        retell.close()
        retell.clear(keepSaved = true)
        open()
        for (style in 0..2) show(style)
        assertEquals((0..2).map { saved to it }, asked)
        saved = "The cup was Blue."
        open()
        assertEquals(plainLetter(saved, 0).body, show(0))
        assertEquals((0..2).map { "The cup was blue." to it } + ("The cup was Blue." to 0), asked)
    }

    @Test fun whoWasThere() { assertEquals("Meera" to null,company(listOf("Meera"))); assertEquals("Meera" to "Arun",company(listOf("Meera","Arun"))); assertEquals("Meera" to "3 others",company(listOf("Meera","Arun","Divya","Kabir"))) }
    @Test fun timeInTheSentence() {
        val now=java.time.LocalDate.of(2026,12,23)
        for((then,said) in listOf(now to "Today",now.minusDays(1) to "Yesterday",now.minusDays(4) to "4 days ago",now.minusDays(7) to "A week ago today",now.minusDays(23) to "3 weeks ago",now.minusMonths(1) to "A month ago today",
            now.minusMonths(3) to "3 months ago today",now.minusDays(100) to "100 days ago today",now.minusMonths(6) to "6 months ago today",now.minusMonths(6).minusDays(2) to "6 months ago",now.minusMonths(9) to "9 months ago today",
            now.minusDays(200) to "200 days ago today",now.minusYears(1) to "A year ago today",now.minusMonths(13).minusDays(3) to "A year and a month ago",now.minusMonths(18) to "A year and 6 months ago today",now.minusDays(1000) to "1000 days ago today",now.minusYears(3) to "3 years ago today",now.minusMonths(30) to "2 and a half years ago today",now.minusMonths(27) to "2 years ago")) assertEquals("$then",said,agoText(then,now))
    }
    @Test fun everyWayOfTellingIt() {
        val said="um we had chai near the station and then it rained, so we waited"
        assertEquals(said, plainLetter(said, EXACT).body)
        assertEquals("Dear Diary, we had chai near the station and then it rained, so we waited.", plainLetter(said, 0).body)
        assertEquals("we had chai near the station and then it rained, so we waited", plainLetter(said, 1).body)
        assertEquals("We had chai near the station. It rained. We waited.", plainLetter(said, 2).body)
        assertEquals("", plainLetter("", 2).body)
    }
    @Test fun aRestyleSaysWhenItFailsInsteadOfPassingOffTheOldWords() { kotlinx.coroutines.runBlocking {
        val said="um we had chai near the station and then it rained, so we waited"
        val written=LetterWriter { _,_ -> Letter("Chai","We had chai.") }
        assertEquals("We had chai.", LetterWriters.restyle(said, 2, written).body)
        val down=LetterWriter { _,_ -> throw CloudProblem("wait") }
        assertEquals("wait", runCatching { LetterWriters.restyle(said, 2, down) }.exceptionOrNull()?.message)
    } }
    @Test fun lightFollowsTheHour() {
        assertEquals(1f,lightAt(23f,500f,52f).night)
        assertEquals(0f,lightAt(8f,500f,52f).night)
        assertEquals(1f,lightAt(12.4f,500f,52f).noon)
        assertTrue(lightAt(17.5f,500f,52f).glow>0f)
        for(h in listOf(6f,9f,12.4f,18f,21.5f,2f)) assertEquals(h,slideToHour(hourToSlide(h)),.01f)
    }
    @Test fun callTomorrow() {
        val now=LocalDateTime.parse("2026-12-22T22:29:00")
        assertEquals(now.plusDays(1).withHour(21).withMinute(30),nextCall(now,1290,1350,false){0})
        assertEquals(Again(1460),understand("call me in thirty minutes",1430))
        assertNull(understand("We walked for thirty minutes",1430))
    }
    @Test fun aPostscriptIsItsOwn() {
        assertEquals("One day" to "And cake",splitPs(withPs(" One day ","And cake ")))
        assertEquals("" to "Only this",splitPs(withPs("","Only this")))
        assertEquals("One day",withPs("One day"," "));assertEquals("A letter\n\nP.S. typed by hand" to "",splitPs("A letter\n\nP.S. typed by hand"))
    }
    @Test fun theBinWaitsTenDays() {
        val day=86_400_000L;val now=100*day
        assertEquals(10,daysLeft(now,0,now));assertEquals(1,daysLeft(now-10*day+1,0,now));assertEquals(0,daysLeft(now-10*day,0,now))
        assertEquals("An old one gets the full time after the update",10,daysLeft(5*day,now,now))
    }
    @Test fun localLetterKeepsTamil() {
        assertTrue(plainLetter("இன்று ஒரு நல்ல நாள்",0).body.contains("இன்று ஒரு நல்ல நாள்"))
    }
    @Test fun aTitleIsNotTheFirstLine() {
        fun title(said:String)=plainLetter(said,0).let { assertFalse(it.title,echoes(it.title,it.body)); it.title }
        assertEquals("The long way home",title("the auto uncle took the long way home and nobody complained, it was raining a little"))
        assertEquals("Chai near the station",title("it was fine we had chai near the station and then it rained"))
        assertEquals("Chai near the station",title("we had chai near the station"))
        assertTrue(echoes("We had chai","We had chai."))
        assertEquals("Fuimos a la playa y comimos",plainLetter("fuimos a la playa y comimos maíz con mucho chile en la arena",1).title)
        assertEquals("Rain",plainLetter("rain",0).title)
        assertTrue(echoes("We went to the sea","Dear Diary, we went to the sea and sat there."))
        assertFalse(echoes("A ship by the sea","Dear Diary, we went to the sea."))
        kotlinx.coroutines.runBlocking {
            val before=LetterWriters.inFront
            try {
                LetterWriters.inFront=listOf(LetterWriter { _,_ -> Letter("We had chai","Dear Diary, we had chai near the station.") })
                assertEquals("Chai near the station",LetterWriters.write("well we had chai near the station and then it rained",0).title)
            } finally { LetterWriters.inFront=before }
        }
    }
}

/** What one phone packs, a new one unpacks: one memory in two buckets stays one memory, with one copy of its photo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class BackupTest {
    private val ctx get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun fresh() { RositData::class.java.getDeclaredField("instance").apply { isAccessible=true;(get(null) as? RositDatabase)?.close();set(null,null) };ctx.deleteDatabase(RositData.DATABASE_NAME) }
    @Test fun journalDaySurvivesDraftAndRepeatedSave() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val db = RositData.database(ctx)
        val day = "2026-12-25"
        val base = java.time.Instant.parse("2026-12-27T23:59:59Z").toEpochMilli()
        val drafts = List(3) { n ->
            val item = MemoryDraft(story = "Thought $n")
            item.copy(journal = JournalRow(item.id, day, base + n, "UTC", base, base + 60000))
        }
        drafts.forEach { repo.saveDraft(it) }
        val recovered = repo.recoveredDraftsWithMedia().map { it.draft }.filter { it.journal?.day == day }
        assertEquals(3, recovered.size)
        val jobs = recovered.map { draft -> async { assertEquals(repo.save(draft).memoryId, repo.save(draft).memoryId) } }
        jobs.forEach { it.await() }
        val entries = db.stories().entries().filter { it.day == day }
        assertEquals(drafts.map { it.id }, entries.map { it.id })
        assertTrue(entries.all { it.ended == base + 60000 && it.zone == "UTC" })
        assertTrue(repo.recoveredDraftsWithMedia().none { it.draft.journal?.day == day })
    }

    @Test fun anotherRecordingKeepsTheLetterAndFirstVoice() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val media = PrivateMediaStore(ctx)
        suspend fun sound(n: Int): StagedMedia {
            val file = java.io.File(ctx.cacheDir, "voice-$n.wav")
            file.writeBytes(ByteArray(7000) { (it % n).toByte() })
            return media.stage(ctx.contentResolver, android.net.Uri.fromFile(file), "audio/wav")
        }
        val first = sound(91)
        val id = repo.save(MemoryDraft(story = "A quiet walk", transcript = "first", media = listOf(first))).memoryId
        val next = MemoryDraft(transcript = "second", recordingTargetId = id, media = listOf(sound(93)))
        repo.saveDraft(next)
        repo.addMedia(id, next.media, voiceDraft = next)
        val saved = checkNotNull(repo.memory(id))
        assertEquals("A quiet walk", saved.story)
        assertEquals("first\n\nsecond", saved.transcript)
        assertEquals(listOf(first.sha256, next.media.single().sha256), saved.assets.map { it.sha256 })
        assertFalse(repo.recoveredDraftsWithMedia().any { it.draft.id == next.id })
    }

    @Test fun interruptedAdditionalRecordingKeepsTargetAndCommitsExactlyOnce() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val target = repo.save(MemoryDraft(title = "The kept memory", story = "Its letter stays."))
        val interruptedDraftId = "interrupted-add-recording"
        val recording = MemoryDraft(id = interruptedDraftId, transcript = "Recovered words", recordingTargetId = target.memoryId)
        repo.saveDraft(recording)
        voiceFile(ctx, interruptedDraftId).apply {
            WavFile(this).use { it.write(ByteArray(WavFile.BYTES_PER_SECOND), WavFile.BYTES_PER_SECOND) }
            setLastModified(System.currentTimeMillis() - 120_000)
        }
        // This is the startup recovery path after Android kills Rosit mid-recording.
        recoverVoices(ctx)
        val recovered = repo.recoveredDraftsWithMedia().single { it.draft.id == interruptedDraftId }
        assertTrue(recovered.draft.media.any { it.mimeType == "audio/wav" })
        assertEquals(target.memoryId, recovered.draft.recordingTargetId)
        assertEquals("The kept letter is untouched", "Its letter stays.", repo.memory(target.memoryId)?.story)
        repo.addMedia(target.memoryId, recovered.draft.media, voiceDraft = recovered.draft)
        val saved = checkNotNull(repo.memory(target.memoryId))
        assertEquals("Its letter stays.", saved.story)
        assertEquals("Recovered words", saved.transcript)
        assertEquals(1, saved.assets.count { it.mimeType.startsWith("audio/") })
        assertFalse(repo.recoveredDraftsWithMedia().any { it.draft.id == interruptedDraftId })
        assertTrue("Retry after commit must not append the transcript again", runCatching { repo.addMedia(target.memoryId, recovered.draft.media, voiceDraft = recovered.draft) }.isFailure)
        assertEquals("Recovered words", checkNotNull(repo.memory(target.memoryId)).transcript)
        assertEquals(1, checkNotNull(repo.memory(target.memoryId)).assets.count { it.mimeType.startsWith("audio/") })
    }

    @Test fun shortInterruptedRecordingIsKeptInItsDraft() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val target = repo.save(MemoryDraft(title = "The kept memory", story = "Its letter stays."))
        val id = "short-interrupted-add-recording"
        repo.saveDraft(MemoryDraft(id = id, transcript = "A few words", recordingTargetId = target.memoryId))
        val raw = voiceFile(ctx, id)
        WavFile(raw).use { it.write(ByteArray(200) { (it % 11).toByte() }, 200) }
        raw.setLastModified(System.currentTimeMillis() - 120_000)

        recoverVoices(ctx)

        val recovered = repo.recoveredDraftsWithMedia().single { it.draft.id == id }.draft
        assertEquals(target.memoryId, recovered.recordingTargetId)
        assertEquals(244L, recovered.media.single { it.mimeType == "audio/wav" }.byteCount)
        assertEquals("Its letter stays.", repo.memory(target.memoryId)?.story)
    }

    @Test fun aVoiceFromAMomentAgoComesBackAtOnceAndOneStillBeingRecordedIsLeftAlone() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val folder = checkNotNull(voiceFile(ctx, "x").parentFile).apply { deleteRecursively(); mkdirs() }
        val kept = repo.save(MemoryDraft(id = "already-kept", story = "Kept"))
        // What a process killed in the middle leaves: the header is a second old and half a sample is at the end.
        val dead = voiceFile(ctx, "ended"); WavFile(dead).use { it.write(ByteArray(300) { 1 }, 300) }; dead.appendBytes(ByteArray(151) { 2 })
        val empty = voiceFile(ctx, "empty"); WavFile(empty).close()
        val stuck = java.io.File(folder, "a-stuck.wav").apply { mkdirs() }
        val leftover = voiceFile(ctx, kept.memoryId); WavFile(leftover).use { it.write(ByteArray(200) { 3 }, 200) }
        val live = voiceFile(ctx, "live"); val writer = WavFile(live); writer.write(ByteArray(500) { 4 }, 500)
        LiveVoices.hold(live); val bytes = live.readBytes()
        try {
            recoverVoices(ctx)
            val drafts = repo.recoveredDraftsWithMedia().associate { it.draft.id to it.draft }
            assertEquals(44L + 451, drafts.getValue("ended").media.single().byteCount)
            assertFalse(dead.exists()); assertFalse(empty.exists())
            assertTrue("One that can not be read does not stop the others, and stays", stuck.exists())
            assertArrayEquals("Not repaired, moved or deleted", bytes, live.readBytes()); assertFalse("live" in drafts)
            assertFalse(kept.memoryId in drafts); assertTrue(drafts.values.any { d -> d.media.singleOrNull()?.byteCount == 244L })
        } finally { writer.close(); LiveVoices.release(live) }
        recoverVoices(ctx)
        assertTrue(repo.recoveredDraftsWithMedia().any { it.draft.id == "live" }); assertFalse(live.exists())
        stuck.delete(); Unit
    }

    @Test fun aFailedAttachmentLeavesTheDraftAndNoCopy() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx); val media = PrivateMediaStore(ctx); val sql = RositData.database(ctx).openHelper.writableDatabase
        val wav = java.io.File(ctx.cacheDir, "attach-fails.wav"); wav.delete()
        WavFile(wav).use { it.write(ByteArray(600) { 12 }, 600) }
        val item = media.stage(ctx.contentResolver, android.net.Uri.fromFile(wav), "audio/wav")
        val target = repo.save(MemoryDraft(story = "Keep me")).memoryId
        val draft = MemoryDraft(transcript = "Words", recordingTargetId = target, media = listOf(item)); repo.saveDraft(draft)
        val originals = java.io.File(ctx.filesDir, "rosit-media/originals"); val before = originals.list().orEmpty().toSet()
        assertTrue(runCatching { repo.addMedia(target, draft.media, voiceDraft = draft.copy(recordingTargetId = "another")) }.isFailure)
        assertEquals("A wrong target is refused before anything is copied", before, originals.list().orEmpty().toSet())
        sql.execSQL("CREATE TEMP TRIGGER full BEFORE INSERT ON memory_assets BEGIN SELECT RAISE(ABORT,'full'); END")
        try { assertTrue(runCatching { repo.addMedia(target, draft.media, voiceDraft = draft) }.isFailure) } finally { sql.execSQL("DROP TRIGGER full") }
        assertEquals(before, originals.list().orEmpty().toSet())
        assertTrue(media.stagedFile(item.stagingId).isFile)
        assertNull(repo.memory(target)?.transcript)
        assertEquals(target, repo.recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft.recordingTargetId)
        repo.addMedia(target, draft.media, voiceDraft = draft)
        assertEquals("Words", repo.memory(target)?.transcript); assertFalse(media.stagedFile(item.stagingId).exists())
        // The same sound twice: the words are added and the draft is done with.
        val again = media.stage(ctx.contentResolver, android.net.Uri.fromFile(wav), "audio/wav"); val same = draft.copy(id = "same-sound", clientSaveId = "same-sound", transcript = "More", media = listOf(again))
        repo.saveDraft(same); repo.addMedia(target, same.media, voiceDraft = same)
        assertEquals(1, repo.memory(target)?.assets?.size); assertEquals("Words\n\nMore", repo.memory(target)?.transcript)
        assertFalse(repo.recoveredDraftsWithMedia().any { it.draft.id == same.id })
    }

    @Test fun additionalRecordingTargetFollowsItsMemoryIdDuringAdditiveRestore() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val media = PrivateMediaStore(ctx)
        val targetId = "recording-target-collision"
        repo.save(MemoryDraft(id = targetId, story = "From the backup"))
        val wav = java.io.File(ctx.cacheDir, "remap-voice.wav")
        WavFile(wav).use { it.write(ByteArray(WavFile.BYTES_PER_SECOND) { 7 }, WavFile.BYTES_PER_SECOND) }
        val staged = media.stage(ctx.contentResolver, android.net.Uri.fromFile(wav), "audio/wav")
        val draft = MemoryDraft(id = "pending-recording", title = "Recovered voice", transcript = "Still in the draft",
            recordingTargetId = targetId, media = listOf(staged))
        repo.saveDraft(draft)
        val pack = java.io.File(ctx.cacheDir, "recording-target-remap.rosit")
        EncryptedBackup(ctx, RositData.database(ctx)).export(pack, "a made up password".toCharArray())

        fresh()
        media.stagedFile(staged.stagingId).delete()
        val local = RositData.repository(ctx)
        local.save(MemoryDraft(id = targetId, story = "Already on this phone"))
        EncryptedBackup(ctx, RositData.database(ctx)).restore(pack, "a made up password".toCharArray(), RestoreMode.ADDITIVE)

        val restored = local.recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft
        val remappedTarget = checkNotNull(restored.recordingTargetId)
        assertNotEquals(targetId, remappedTarget)
        assertEquals("From the backup", local.memory(remappedTarget)?.story)
        assertEquals("Already on this phone", local.memory(targetId)?.story)
        assertEquals("Still in the draft", restored.transcript)
        assertEquals(1, restored.media.count { it.mimeType.startsWith("audio/") })
    }

    @Test fun missingRecordingTargetDoesNotCollideWithAnUnrelatedLocalMemoryOnRestore() = kotlinx.coroutines.runBlocking {
        fresh()
        val targetId = "target-missing-from-backup"
        val draft = MemoryDraft(id = "orphaned-recording", transcript = "Keep these words", recordingTargetId = targetId)
        RositData.repository(ctx).saveDraft(draft)
        val pack = java.io.File(ctx.cacheDir, "missing-recording-target.rosit")
        EncryptedBackup(ctx, RositData.database(ctx)).export(pack, "a made up password".toCharArray())

        fresh()
        val local = RositData.repository(ctx)
        local.save(MemoryDraft(id = targetId, story = "Unrelated local memory"))
        EncryptedBackup(ctx, RositData.database(ctx)).restore(pack, "a made up password".toCharArray(), RestoreMode.ADDITIVE)

        val restored = local.recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft
        assertNull("A missing backup target must be cleared, never rebound by ID", restored.recordingTargetId)
        assertEquals("Keep these words", restored.transcript)
        assertEquals("Unrelated local memory", local.memory(targetId)?.story)
    }

    @Test fun trashedTargetRejectsAttachmentAndKeepsTheRecoveredVoiceDraft() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val media = PrivateMediaStore(ctx)
        val wav = java.io.File(ctx.cacheDir, "trashed-target.wav")
        WavFile(wav).use { it.write(ByteArray(WavFile.BYTES_PER_SECOND) { 3 }, WavFile.BYTES_PER_SECOND) }
        val item = media.stage(ctx.contentResolver, android.net.Uri.fromFile(wav), "audio/wav")
        val target = repo.save(MemoryDraft(story = "Keep me"))
        val draft = MemoryDraft(title = "Voice", transcript = "Words", recordingTargetId = target.memoryId, media = listOf(item))
        repo.saveDraft(draft)
        repo.moveToTrash(target.memoryId)
        assertTrue(runCatching { repo.addMedia(target.memoryId, draft.media, voiceDraft = draft) }.isFailure)
        assertEquals(target.memoryId, repo.recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft.recordingTargetId)
        assertTrue(checkNotNull(repo.memory(target.memoryId)).trashedAt != null)
        assertTrue(checkNotNull(repo.memory(target.memoryId)).assets.none { it.mimeType.startsWith("audio/") })
    }

    @Test fun permanentlyMissingTargetLeavesDraftAvailableToKeepSeparately() = kotlinx.coroutines.runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val target = repo.save(MemoryDraft(story = "This will be removed"))
        val draft = MemoryDraft(title = "Recovered voice", transcript = "Still here", recordingTargetId = target.memoryId)
        repo.saveDraft(draft)
        repo.permanentlyDelete(target.memoryId)
        assertNull(repo.memory(target.memoryId))
        assertEquals(target.memoryId, repo.recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft.recordingTargetId)
        assertTrue(repo.clearRecordingTarget(draft.id, target.memoryId))
        val keptSeparately = repo.recoveredDraftsWithMedia().single { it.draft.id == draft.id }.draft
        assertNull(keptSeparately.recordingTargetId)
        assertEquals("Still here", keptSeparately.transcript)
    }


    @Test fun removingAJournalLinkDoesNotDeleteSharedMedia() = runBlocking {
        fresh()
        val repo = RositData.repository(ctx)
        val db = RositData.database(ctx)
        val media = PrivateMediaStore(ctx)
        val image = java.io.File(ctx.cacheDir, "shared-sample.jpg")
        image.writeBytes(ByteArray(4096) { (it % 97).toByte() })
        suspend fun photo() = media.stage(ctx.contentResolver, android.net.Uri.fromFile(image), "image/jpeg")
        val day = "2026-12-24"
        val reflection = MemoryDraft(story = "An evening thought", media = listOf(photo()))
        val journal = reflection.copy(journal = JournalRow(reflection.id, day, 1L, "UTC"))
        repo.save(journal)
        val memory = repo.save(MemoryDraft(story = "An ordinary moment", media = listOf(photo()))).memoryId
        val asset = checkNotNull(repo.memory(memory)).assets.single()
        val photoFile = media.file(checkNotNull(db.memoryDao().asset(asset.id)).relativePath)
        assertEquals(asset.id, checkNotNull(repo.memory(journal.id)).assets.single().id)
        db.stories().put(StoryRow("linked-day", "collection", "A few evenings", "", null, null, "[]", 1L, 1L)
            .withMembers(listOf("day:$day")))
        repo.moveToTrash(journal.id)
        assertTrue(runCatching { repo.permanentlyDelete(journal.id) }.isFailure)
        assertTrue(photoFile.isFile)
        db.stories().remove("linked-day")
        assertTrue(photoFile.isFile)
        repo.permanentlyDelete(journal.id)
        assertNull(db.stories().entry(journal.id))
        assertEquals(asset.id, checkNotNull(repo.memory(memory)).assets.single().id)
        assertArrayEquals(image.readBytes(), photoFile.readBytes())
    }

    @Test fun missingTemporaryPhotoFallsBack() {
        val missing = java.io.File("missing-" + java.util.UUID.randomUUID())
        assertEquals(DEFAULT_TINT, tintOf(missing))
        assertEquals(null, com.peterish8.rosit.features.sharing.upright(missing))
    }

    @Test fun everythingComesBackOnce()=kotlinx.coroutines.runBlocking {
        fresh();val repo=RositData.repository(ctx);val media=PrivateMediaStore(ctx)
        fun file(name:String,n:Int)=java.io.File(ctx.cacheDir,name).also { it.writeBytes(ByteArray(n) { i->(i%97).toByte() }) }
        val photo=media.stage(ctx.contentResolver,android.net.Uri.fromFile(file("p.jpg",5000)),"image/jpeg");val voice=media.stage(ctx.contentResolver,android.net.Uri.fromFile(file("v.wav",7000)),"audio/wav")
        val sea=repo.createBucket("Sea");val chai=repo.createBucket("Chai");assertEquals(chai.id,repo.createBucket("chai").id)
        val id=repo.save(MemoryDraft(title="Both",story="One day",sourceText="The original words",eventDate=100,media=listOf(photo,voice),bucketIds=setOf(sea.id,chai.id))).memoryId
        val draft=MemoryDraft(story="Half",sourceText="Typed source",eventDate=200);repo.saveDraft(draft);V2Store.chooseDay(ctx,draft.id,true);V2Store.update(ctx) { it.copy(pins=listOf(id)) }
        val books=BookStore(ctx,RositData.database(ctx));books.save(BookEntity("bk","Tea","Two sisters","Calm",1,1,true),listOf(books.take(android.net.Uri.fromFile(file("b.jpg",4000)),"image/jpeg","bk",BookStore.PHOTO,0),books.take(android.net.Uri.fromFile(file("b.wav",3000)),"audio/wav","bk",BookStore.SAID,0)),listOf(com.peterish8.rosit.data.BookNoteEntity("bk","note-1","A year later it means more",9)))
        val stories = RositData.database(ctx).stories()
        stories.journal(JournalRow(id, "2026-12-25", 100L, "UTC"))
        stories.put(StoryRow("c1", "collection", "Winter", "", null, null, org.json.JSONArray().put("memory:$id").toString(), 1L, 1L))
        stories.put(StoryRow("c2", "chapter", "School", "", null, null, org.json.JSONArray().put("collection:c1").toString(), 2L, 2L))
        val pack=java.io.File(ctx.cacheDir,"all.rosit");assertEquals(1,EncryptedBackup(ctx,RositData.database(ctx)).export(pack,"a made up one".toCharArray()))
        fresh();media.file("x").parentFile!!.deleteRecursively();media.file("books/x").parentFile!!.deleteRecursively();V2Store.chooseDay(ctx,draft.id,false);V2Store.update(ctx) { it.copy(pins=emptyList()) }
        try { EncryptedBackup(ctx,RositData.database(ctx)).restore(pack,"not that one at all".toCharArray(),RestoreMode.ADDITIVE);fail("A wrong password opened it") } catch (_:IllegalArgumentException) { }
        ctx.getSharedPreferences("rosit_v2",0).edit().putLong("bin_since",1).commit()
        val preview = EncryptedBackup(ctx, RositData.database(ctx)).preview(pack, "a made up one".toCharArray())
        assertEquals(EncryptedBackup.Contents(1, 1, 1), preview)
        assertEquals(1L, V2Store.binSince(ctx))
        RositData.database(ctx).openHelper.readableDatabase.query("SELECT COUNT(*) FROM memories").use {
            it.moveToFirst(); assertEquals(0, it.getInt(0))
        }
        repeat(2) { EncryptedBackup(ctx,RositData.database(ctx)).restore(pack,"a made up one".toCharArray(),RestoreMode.ADDITIVE) }
        val restored = RositData.database(ctx).stories()
        assertEquals("2026-12-25", restored.entry(id)?.day)
        assertEquals(setOf("c1", "c2"), restored.all().map { it.id }.toSet())
        assertTrue(restored.all().single { it.id == "c1" }.refs.contains(id))
        assertEquals("What comes back into the bin gets its ten days",10,daysLeft(100,V2Store.binSince(ctx)))
        val db=RositData.database(ctx).openHelper.readableDatabase;fun count(t:String)=db.query("SELECT COUNT(*) FROM $t").use { it.moveToFirst();it.getInt(0) }
        assertEquals(listOf(1,2,2,2,2),listOf("memories","assets","buckets","memory_buckets","memory_assets").map(::count))
        assertEquals("Half",db.query("SELECT story FROM drafts WHERE id='${draft.id}'").use { assertTrue(it.moveToFirst());it.getString(0) })
        assertEquals("Typed source", db.query("SELECT sourceText FROM drafts WHERE id='${draft.id}'").use { assertTrue(it.moveToFirst()); it.getString(0) })
        assertEquals("The original words", db.query("SELECT sourceText FROM memories WHERE id='$id'").use { assertTrue(it.moveToFirst()); it.getString(0) })
        assertEquals("The original words", RositData.repository(ctx).memory(id)?.sourceText)
        db.query("SELECT relativePath,byteCount FROM assets").use { while(it.moveToNext()) assertEquals(it.getLong(1),media.file(it.getString(0)).length()) }
        val back=BookStore(ctx,RositData.database(ctx)).all().single();assertEquals("Two sisters",back.first.said);assertEquals("A year later it means more",back.third.single().text);assertEquals(2,back.second.size);back.second.forEach { assertEquals(it.sha256,PrivateMediaStore.sha256(media.file(it.relativePath))) }
        RositData.repository(ctx).reconcileMedia();back.second.forEach { assertTrue("Tidying memories leaves books alone",media.file(it.relativePath).isFile) }
        assertEquals(listOf(id),V2Store.now(ctx).pins);assertTrue(V2Store.chosenDay(ctx,draft.id))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class UpgradeTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()

    @Test fun versionTwelveDraftsUpgradeWithoutLosingDataOrInventingATarget() {
        val ctx = instrumentation.targetContext
        val name = RositData.DATABASE_NAME
        RositData::class.java.getDeclaredField("instance").apply { isAccessible = true; (get(null) as? RositDatabase)?.close(); set(null, null) }
        ctx.deleteDatabase(name)
        ctx.openOrCreateDatabase(name, 0, null).apply {
            val schema = java.io.File("schemas/com.peterish8.rosit.data.RositDatabase/12.json").readText()
            val entities = org.json.JSONObject(schema).getJSONObject("database").getJSONArray("entities")
            repeat(entities.length()) { i ->
                val entity = entities.getJSONObject(i)
                fun sql(item: org.json.JSONObject) = execSQL(item.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
                sql(entity)
                entity.optJSONArray("indices")?.let { indices -> repeat(indices.length()) { sql(indices.getJSONObject(it)) } }
            }
            version = 12
            execSQL("INSERT INTO drafts(id,clientSaveId,title,eventDate,favorite,updatedAt,story) VALUES('old-draft','old-save','Before the upgrade',123,0,456,'Still here')")
            close()
        }
        val room = androidx.room.Room.databaseBuilder(ctx, RositDatabase::class.java, name)
            .allowMainThreadQueries().addMigrations(RositDatabase.MIGRATION_12_13).build()
        room.openHelper.readableDatabase.use { db ->
            db.query("SELECT title,story,recordingTargetId FROM drafts WHERE id='old-draft'").use {
                assertTrue(it.moveToFirst())
                assertEquals("Before the upgrade", it.getString(0))
                assertEquals("Still here", it.getString(1))
                assertTrue(it.isNull(2))
            }
            assertEquals(13, db.version)
        }
        room.close()
    }


    @Test fun oldLibraryAndSafetyCopy() {
        val ctx=instrumentation.targetContext
        val name=RositData.DATABASE_NAME
        ctx.openOrCreateDatabase(name,0,null).apply {
            val schema=java.io.File("schemas/com.peterish8.rosit.data.RositDatabase/7.json").readText()
            val entities=org.json.JSONObject(schema).getJSONObject("database").getJSONArray("entities")
            repeat(entities.length()) { i ->
                val entity=entities.getJSONObject(i)
                fun sql(item:org.json.JSONObject) = execSQL(item.getString("createSql").replace("\${TABLE_NAME}",entity.getString("tableName")))
                sql(entity)
                entity.optJSONArray("indices")?.let { indices -> repeat(indices.length()) { sql(indices.getJSONObject(it)) } }
            }
            version=7
            execSQL("INSERT INTO memories(id,clientSaveId,title,eventDate,createdAt,updatedAt,favorite) VALUES('m','s','Sunset',100,100,100,1)")
            execSQL("UPDATE memories SET story='The old letter' WHERE id='m'")
            execSQL("INSERT INTO assets VALUES('photo','hash','image/jpeg',3,'photos/test.jpg',100)")
            execSQL("INSERT INTO memory_assets VALUES('m','photo',0)")
            execSQL("INSERT INTO buckets VALUES('b','Sea',0,NULL,1,100,100)")
            execSQL("INSERT INTO memory_buckets VALUES('m','b')")
            execSQL("INSERT INTO drafts(id,clientSaveId,title,eventDate,favorite,updatedAt) VALUES('d','sd','Unfinished',100,0,100)")
            execSQL("UPDATE drafts SET story='The old draft' WHERE id='d'")
            execSQL("INSERT INTO settings VALUES('sample','preserved')")
            close()
        }
        PreUpgradeCopy.make(ctx)
        val copy=java.io.File(PreUpgradeCopy.folder(ctx),name)
        assertTrue(copy.isFile)
        val room=androidx.room.Room.databaseBuilder(ctx,RositDatabase::class.java,name).allowMainThreadQueries().addMigrations(RositDatabase.MIGRATION_7_8,RositDatabase.MIGRATION_8_9,RositDatabase.MIGRATION_9_10,RositDatabase.MIGRATION_10_11, RositDatabase.MIGRATION_11_12, RositDatabase.MIGRATION_12_13).build()
        room.openHelper.writableDatabase.use { db ->
            fun read(q:String)=db.query(q).use { assertTrue(it.moveToFirst());it.getString(0) }
            assertEquals("Sunset",read("SELECT title FROM memories JOIN memory_assets ON id=memoryId WHERE assetId='photo'"))
            assertEquals("Sea",read("SELECT name FROM buckets JOIN memory_buckets ON id=bucketId WHERE memoryId='m'"))
            assertEquals("Unfinished",read("SELECT title FROM drafts"))
            assertEquals("The old letter",read("SELECT story FROM memories WHERE id='m'"))
            assertEquals("The old draft",read("SELECT story FROM drafts WHERE id='d'"))
            assertEquals("0",read("SELECT count(sourceText) FROM memories"));assertEquals("0",read("SELECT count(sourceText) FROM drafts"))
            assertEquals("preserved",read("SELECT value FROM settings"))
            assertEquals("0",read("SELECT count(*) FROM jobs"));assertEquals("0",read("SELECT (SELECT count(*) FROM books)+(SELECT count(*) FROM book_files)+(SELECT count(*) FROM book_notes)+(SELECT count(*) FROM meaning)"))
        }
        android.database.sqlite.SQLiteDatabase.openDatabase(copy.path,null,0).use { assertEquals(7,it.version) }
    }
}

