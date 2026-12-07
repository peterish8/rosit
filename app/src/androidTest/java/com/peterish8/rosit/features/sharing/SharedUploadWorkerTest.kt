package com.peterish8.rosit.features.sharing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedUploadWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun refusesToUploadWhenOriginalAccountIsSignedOut() = runBlocking {
        FirebaseAuth.getInstance().signOut()
        val worker = TestListenableWorkerBuilder<SharedUploadWorker>(context)
            .setInputData(workDataOf("bucketId" to "bucket", "mimeType" to "image/jpeg", "uid" to "original-account", "operationId" to "a".repeat(32)))
            .build()
        assertEquals(ListenableWorker.Result.failure(workDataOf("reason" to "account_changed")), worker.doWork())
    }

    @Test fun rejectsInvalidOperationBeforeAccessingFileOrNetwork() = runBlocking {
        val worker = TestListenableWorkerBuilder<SharedUploadWorker>(context)
            .setInputData(workDataOf("bucketId" to "bucket", "mimeType" to "image/jpeg", "uid" to "user", "operationId" to "../private"))
            .build()
        assertEquals(ListenableWorker.Result.failure(), worker.doWork())
    }

    @Test fun cleanupRemovesOnlyTheCompletedOperationsPrivateFiles() = runBlocking {
        val operation = UUID.randomUUID().toString().replace("-", "")
        val dir = File(context.filesDir, SharedUploadQueue.DIRECTORY).apply { mkdirs() }
        val data = File(dir, operation).apply { writeText("synthetic file") }
        val metadata = File(dir, "$operation.json").apply { writeText("{}") }
        val unrelated = File(dir, "unrelated-test-file").apply { writeText("keep") }
        try {
            val worker = TestListenableWorkerBuilder<SharedUploadCleanupWorker>(context)
                .setInputData(workDataOf("operationId" to operation)).build()
            assertEquals(ListenableWorker.Result.success(), worker.doWork())
            assertFalse(data.exists())
            assertFalse(metadata.exists())
            assertTrue(unrelated.exists())
            assertEquals(ListenableWorker.Result.success(), worker.doWork())
        } finally { data.delete(); metadata.delete(); unrelated.delete() }
    }
}
