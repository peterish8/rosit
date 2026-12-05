package com.peterish8.rosit.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.peterish8.rosit.data.MemoryDraft
import com.peterish8.rosit.data.RositData
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Runs on a device because app storage there sits behind a symlink that JVM tests don't have. */
class PhotoSaveTest {
    @Test
    fun savedPhotoResolvesToItsPrivateFile() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val services = Services(context)
        RositData.database(context).clearAllTables()
        val source = File(context.cacheDir, "regression.png")
        source.outputStream().use { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }

        val staged = services.media.stage(context.contentResolver, Uri.fromFile(source), "image/png")
        val receipt = services.repo.save(MemoryDraft(media = listOf(staged)))
        val asset = services.repo.memory(receipt.memoryId)!!.assets.single()

        assertNotNull(services.repo.assetFile(asset.id))
        source.delete()
        Unit
    }
}
