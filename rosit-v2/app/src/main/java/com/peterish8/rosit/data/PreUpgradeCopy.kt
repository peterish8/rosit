package com.peterish8.rosit.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Before v2 opens an older library for the first time it puts an untouched copy of the database aside,
 * inside the app's own private storage. Photos are not copied because v2 never rewrites them.
 */
object PreUpgradeCopy {
    fun folder(context: Context) = File(context.filesDir, "before-v2")

    fun make(context: Context) {
        val live = context.getDatabasePath(RositData.DATABASE_NAME)
        val done = File(folder(context), "complete")
        if (!live.isFile || done.exists() || version(live) !in 1..7) return
        val target = folder(context).apply { deleteRecursively(); mkdirs() }
        // The write-ahead log holds the newest saves, so all of the files travel together.
        listOf("", "-wal", "-shm").forEach { suffix ->
            val from = File(live.path + suffix)
            if (from.isFile) copy(from, File(target, live.name + suffix))
        }
        check(version(File(target, live.name)) in 1..7) { "The safety copy could not be read back" }
        done.writeText("1")
    }

    private fun copy(from: File, to: File) {
        FileInputStream(from).use { input -> FileOutputStream(to).use { out -> input.copyTo(out); out.fd.sync() } }
        check(to.length() == from.length()) { "The safety copy is incomplete" }
    }

    private fun version(file: File): Int =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version }
}
