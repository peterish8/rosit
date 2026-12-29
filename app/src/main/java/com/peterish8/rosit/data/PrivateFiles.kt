package com.peterish8.rosit.data

import android.util.Log
import java.io.File

/**
 * Removes a private file that is no longer wanted. If the phone refuses, the file is emptied, so nothing in it stays readable,
 * and the refusal is noted without saying which file it was.
 */
internal fun File.discard() {
    if (delete() || !exists()) return
    val emptied = isFile && runCatching { outputStream().close() }.isSuccess
    Log.w("Rosit", if (emptied) "A private file was emptied but not removed" else "A private file could not be removed")
}

/** Starts the time a file is kept for Undo again. */
internal fun File.touch() {
    if (!setLastModified(System.currentTimeMillis())) Log.w("Rosit", "The time of a private file could not be set")
}
