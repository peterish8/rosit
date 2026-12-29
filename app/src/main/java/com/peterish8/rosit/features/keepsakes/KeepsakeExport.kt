package com.peterish8.rosit.features.keepsakes

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import java.io.File
import com.peterish8.rosit.data.discard
import java.util.UUID

/** Only pixels are shared: original files and their metadata, location included, stay here. */
object KeepsakeExport {
    /** Writing the picture takes long enough to be felt, so it never happens while the screen is moving. */
    fun write(context: Context, bitmap: Bitmap): File {
        val directory = File(context.cacheDir, "keepsake_exports").apply { mkdirs() }
        val stale = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        directory.listFiles()?.filter { it.lastModified() < stale }?.forEach { it.discard() }
        val file = File(directory, "rosit-keepsake-${UUID.randomUUID()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Export failed" } }
        return file
    }

    /** Call only from an explicit share action. */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.keepsakes.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, "Share keepsake"))
    }
}
