package com.peterish8.rosit.data

import android.net.Uri
import androidx.room.Room
import android.content.Context
import com.peterish8.rosit.features.intelligence.ContextPreferenceStore
import com.peterish8.rosit.features.keepsakes.KeepsakeCodec
import com.peterish8.rosit.features.keepsakes.KeepsakeStore
import java.time.MonthDay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MemoryRepositoryTest {
    private lateinit var context: Context
    private lateinit var db: RositDatabase
    private lateinit var repo: MemoryRepository

    @Before fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, RositDatabase::class.java).allowMainThreadQueries().build()
        repo = MemoryRepository(context, db)
    }
    @After fun tearDown() { db.close() }

    @Test fun retryReturnsSameReceiptAndDoesNotDuplicateMemory() = runBlocking {
        val draft = MemoryDraft(clientSaveId = "first-save", body = "A note to keep")
        val first = repo.save(draft)
        val retry = repo.save(draft)
        assertEquals(first, retry)
        assertEquals(1, repo.timeline().size)
    }

    @Test fun bucketMembershipTrashAndRestoreAreIndependent() = runBlocking {
        val first = repo.createBucket("Trip")
        val second = repo.createBucket("Family")
        val saved = repo.save(MemoryDraft(body = "A little moment", bucketIds = setOf(first.id, second.id)))
        assertEquals(setOf(first.id, second.id), repo.memory(saved.memoryId)?.buckets?.toSet())
        repo.removeFromBucket(saved.memoryId, first.id)
        assertEquals(listOf(second.id), repo.memory(saved.memoryId)?.buckets)
        repo.moveToTrash(saved.memoryId)
        assertTrue(repo.timeline().isEmpty())
        assertEquals(saved.memoryId, repo.trash().single().id)
        repo.restore(saved.memoryId)
        assertEquals(saved.memoryId, repo.timeline().single().id)
    }

    @Test fun mediaStagingHashesAndDeduplicatesAssetAcrossMemories() = runBlocking {
        val source = File(context.cacheDir, "source.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val store = PrivateMediaStore(context)
        val staged = store.stage(context.contentResolver, Uri.fromFile(source), "image/png")
        val one = repo.save(MemoryDraft(media = listOf(staged)))
        val stagedAgain = store.stage(context.contentResolver, Uri.fromFile(source), "image/png")
        val two = repo.save(MemoryDraft(media = listOf(stagedAgain)))
        assertNotEquals(one.memoryId, two.memoryId)
        assertEquals(repo.memory(one.memoryId)?.assets?.single()?.id, repo.memory(two.memoryId)?.assets?.single()?.id)
    }

    @Test fun severalPhotosOfOneMemorySaveAndReopenInOrder() = runBlocking {
        val store = PrivateMediaStore(context)
        val staged = (1..3).map { index ->
            val source = File(context.cacheDir, "several-$index.png").apply { writeBytes(byteArrayOf(index.toByte(), 7, 1)) }
            store.stage(context.contentResolver, Uri.fromFile(source), "image/png")
        }
        val receipt = repo.save(MemoryDraft(title = "A day out", media = staged))
        val assets = repo.memory(receipt.memoryId)?.assets.orEmpty()
        assertEquals(3, assets.size)
        assertEquals(staged.map { it.sha256 }, assets.map { it.sha256 })
        assets.forEach { asset -> assertNotNull(repo.assetFile(asset.id)) }
    }

    @Test fun rejectedSaveRetainsDraftPhotoThroughReconciliationAndRetry() = runBlocking {
        val source = File(context.cacheDir, "retry.png").apply { writeBytes(byteArrayOf(2, 6, 9)) }
        val store = PrivateMediaStore(context)
        val photo = store.stage(context.contentResolver, Uri.fromFile(source), "image/png")
        val draft = MemoryDraft(title = "Photo to keep", media = listOf(photo), bucketIds = setOf("removed-bucket"))
        repo.saveDraft(draft)

        val rejected = runCatching { repo.save(draft) }

        assertTrue(rejected.isFailure)
        assertTrue(repo.timeline().isEmpty())
        repo.reconcileMedia()
        val recovered = repo.recoveredDraftsWithMedia().single().draft
        assertArrayEquals(source.readBytes(), store.stagedFile(photo.stagingId).readBytes())
        val receipt = repo.save(recovered.copy(bucketIds = emptySet()))
        val asset = repo.memory(receipt.memoryId)!!.assets.single()
        assertArrayEquals(source.readBytes(), repo.assetFile(asset.id)!!.readBytes())
        assertFalse(store.stagedFile(photo.stagingId).exists())
    }

    @Test fun filingSeveralMemoriesIntoTwoBucketsLandsTogether() = runBlocking {
        val trip = repo.createBucket("Trip")
        val family = repo.createBucket("Family")
        val ids = (1..3).map { repo.save(MemoryDraft(title = "Moment $it")).memoryId }.toSet()

        repo.fileInBuckets(ids, setOf(trip.id, family.id))
        ids.forEach { id -> assertEquals(setOf(trip.id, family.id), repo.memory(id)?.buckets?.toSet()) }

        repo.fileInBuckets(ids, emptySet(), setOf(trip.id))
        ids.forEach { id -> assertEquals(listOf(family.id), repo.memory(id)?.buckets) }

        repo.setFavorite(ids, true)
        ids.forEach { id -> assertTrue(repo.memory(id)!!.favorite) }

        repo.moveToTrash(ids)
        assertTrue(repo.timeline().isEmpty())
        assertEquals(3, repo.trash().size)
    }

    @Test fun encryptedBackupRejectsWrongPasswordWithoutChangingLibrary() = runBlocking {
        val receipt = repo.save(MemoryDraft(title = "Kept"))
        val backup = File(context.cacheDir, "test.rositbackup")
        EncryptedBackup(context, db).export(backup, "a long recovery phrase".toCharArray())
        try {
            EncryptedBackup(context, db).restore(backup, "wrong recovery password".toCharArray(), RestoreMode.REPLACE_LIBRARY)
            fail("Expected authentication failure")
        } catch (_: Exception) { }
        assertEquals(receipt.memoryId, repo.timeline().single().id)
    }

    @Test fun encryptedBackupRestoresLibraryWithRecoveryPassword() = runBlocking {
        val first = repo.save(MemoryDraft(title = "First"))
        val backup = File(context.cacheDir, "valid.rositbackup")
        val password = "another long recovery phrase".toCharArray()
        EncryptedBackup(context, db).export(backup, password)
        repo.permanentlyDelete(first.memoryId)
        assertTrue(repo.timeline().isEmpty())
        EncryptedBackup(context, db).restore(backup, "another long recovery phrase".toCharArray(), RestoreMode.REPLACE_LIBRARY)
        assertEquals("First", repo.timeline().single().title)
    }

    @Test fun replacementBackupRestoresExclusionsAndKeepsOtherInstalledPreferences() = runBlocking {
        val person = repo.createPerson("Mina")
        val memory = repo.save(MemoryDraft(id = "private-memory", title = "A walk", personIds = setOf(person.id)))
        val hiddenDay = MonthDay.of(5, 5)
        KeepsakeStore(db).update { it.copy(hiddenDays = setOf(hiddenDay)) }
        val preferences = ContextPreferenceStore(context)
        preferences.update(preferences.current().copy(
            enabled = false,
            preferredTopics = setOf("tea"),
            excludedMemoryIds = setOf(memory.memoryId, "missing-memory"),
            excludedPersonIds = setOf(person.id, "missing-person"),
        ))
        val backup = File(context.cacheDir, "privacy-replace.rositbackup")
        EncryptedBackup(context, db).export(backup, "a long recovery phrase".toCharArray())

        // Simulate a fresh install's empty privacy lists without disturbing other preferences.
        ResurfacingExclusionStore(context).update(ResurfacingExclusions())
        EncryptedBackup(context, db).restore(backup, "a long recovery phrase".toCharArray(), RestoreMode.REPLACE_LIBRARY)

        val restored = preferences.current()
        assertEquals(setOf(memory.memoryId), restored.excludedMemoryIds)
        assertEquals(setOf(person.id), restored.excludedPersonIds)
        assertEquals(setOf(hiddenDay), restored.excludedDays)
        assertFalse(restored.enabled)
        assertEquals(setOf("tea"), restored.preferredTopics)
        assertEquals(setOf(hiddenDay), KeepsakeCodec.decode(db.settingsDao().get(KeepsakeStore.KEY)!!).hiddenDays)
    }

    @Test fun additiveBackupRemapsMemoryAndPersonExclusionsAndUnionsLocalPrivacyState() = runBlocking {
        val person = repo.createPerson("Mina")
        val receipt = repo.save(MemoryDraft(id = "collision-memory", title = "Imported moment", personIds = setOf(person.id)))
        val preferences = ContextPreferenceStore(context)
        preferences.update(preferences.current().copy(
            preferredTopics = setOf("local topic"),
            excludedMemoryIds = setOf(receipt.memoryId),
            excludedPersonIds = setOf(person.id),
        ))
        val backup = File(context.cacheDir, "privacy-additive.rositbackup")
        EncryptedBackup(context, db).export(backup, "another long recovery phrase".toCharArray())

        // Force both entity IDs to collide with different local records before additive import.
        db.openHelper.writableDatabase.execSQL("UPDATE memories SET title='Local moment' WHERE id=?", arrayOf(receipt.memoryId))
        db.openHelper.writableDatabase.execSQL("UPDATE people SET name='Another person' WHERE id=?", arrayOf(person.id))
        EncryptedBackup(context, db).restore(backup, "another long recovery phrase".toCharArray(), RestoreMode.ADDITIVE)

        val imported = repo.search("Imported moment").single()
        val importedPerson = imported.people.single()
        assertNotEquals(receipt.memoryId, imported.id)
        assertNotEquals(person.id, importedPerson.id)
        val restored = preferences.current()
        assertEquals(setOf(receipt.memoryId, imported.id), restored.excludedMemoryIds)
        assertEquals(setOf(person.id, importedPerson.id), restored.excludedPersonIds)
        assertEquals(setOf("local topic"), restored.preferredTopics)
    }

    @Test fun additiveRestoreLeavesBothPhotoDraftsWithIndependentStagingAndSaveIdentity() = runBlocking {
        val source = File(context.cacheDir, "backup-draft.png").apply { writeBytes(byteArrayOf(7, 4, 11)) }
        val store = PrivateMediaStore(context)
        val photo = store.stage(context.contentResolver, Uri.fromFile(source), "image/png")
        val person = repo.createPerson("Mina")
        val original = MemoryDraft(title = "Imported draft", media = listOf(photo), personIds = setOf(person.id))
        repo.saveDraft(original)
        val backup = File(context.cacheDir, "draft-additive.rositbackup")
        EncryptedBackup(context, db).export(backup, "a long recovery phrase".toCharArray())
        repo.saveDraft(original.copy(title = "Local draft"))
        db.openHelper.writableDatabase.execSQL("UPDATE people SET name='Local person' WHERE id=?", arrayOf(person.id))

        EncryptedBackup(context, db).restore(backup, "a long recovery phrase".toCharArray(), RestoreMode.ADDITIVE)

        val drafts = repo.recoveredDraftsWithMedia().map { it.draft }.associateBy { it.title }
        val local = drafts.getValue("Local draft")
        val imported = drafts.getValue("Imported draft")
        val importedStage = imported.media.single().stagingId
        assertNotEquals(local.clientSaveId, imported.clientSaveId)
        assertNotEquals(photo.stagingId, importedStage)
        assertEquals(setOf(repo.people().single { it.name == "Mina" }.id), imported.personIds)
        repo.save(local)
        assertArrayEquals(source.readBytes(), store.stagedFile(importedStage).readBytes())
        repo.save(imported)
        assertEquals(setOf("Local draft", "Imported draft"), repo.timeline().map { it.title }.toSet())
    }

    @Test fun draftsRecoverTheirStagedMediaAndAutosaveUpdatesExistingDraft() = runBlocking {
        val source = File(context.cacheDir, "draft.png").apply { writeBytes(byteArrayOf(9, 8, 7)) }
        val staged = PrivateMediaStore(context).stage(context.contentResolver, Uri.fromFile(source), "image/png")
        val bucket = repo.createBucket("Weekend")
        val person = repo.createPerson("Mina")
        val draft = MemoryDraft(id = "recoverable", title = "Before", media = listOf(staged), bucketIds = setOf(bucket.id), personIds = setOf(person.id))
        repo.saveDraft(draft)
        repo.saveDraft(draft.copy(title = "After", body = "Recovered body"))
        val recovered = repo.recoveredDraftsWithMedia().single()
        assertEquals("After", recovered.draft.title)
        assertEquals("Recovered body", recovered.draft.body)
        assertEquals(staged, recovered.draft.media.single())
        assertEquals(setOf(bucket.id), recovered.draft.bucketIds)
        assertEquals(setOf(person.id), recovered.draft.personIds)
    }

    @Test fun memoryEditSearchesStoryTranscriptPersonAndTag() = runBlocking {
        val person = repo.createPerson("Mina")
        val tag = repo.createTag("birthday")
        val receipt = repo.save(MemoryDraft(title = "A day", personIds = setOf(person.id), tagIds = setOf(tag.id)))
        repo.editMemory(MemoryDraft(id = receipt.memoryId, title = "A day", story = "Cake after class", transcript = "You made me laugh", personIds = setOf(person.id), tagIds = setOf(tag.id)))
        assertEquals("Cake after class", repo.search("cake").single().story)
        assertEquals("You made me laugh", repo.search("laugh").single().transcript)
        assertEquals(person.id, repo.search("mina").single().people.single().id)
        assertEquals(tag.id, repo.search("birthday").single().tags.single().id)
    }

    @Test fun firstSaveReceiptCanBeReconstructedFromRoom() = runBlocking {
        val preferences = RositPreferenceStore(context)
        val receipt = repo.save(MemoryDraft(title = "First"))
        assertEquals(receipt, repo.recoverFirstSaveReceipt(preferences))
        assertEquals(receipt.memoryId, preferences.current().firstSaveReceiptId)
    }
}
