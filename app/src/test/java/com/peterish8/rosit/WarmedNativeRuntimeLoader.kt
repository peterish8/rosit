package com.peterish8.rosit

import android.graphics.Bitmap
import org.robolectric.nativeruntime.DefaultNativeRuntimeLoader
import org.robolectric.util.inject.Supersedes
import java.nio.IntBuffer

/**
 * Android's native code looks up java.nio classes on the first call that needs them, and two threads
 * doing that at once abort the test process ("JniConstants: Class not found"). This makes that first
 * call on one thread, as soon as the runtime is loaded.
 */
@Supersedes(DefaultNativeRuntimeLoader::class)
class WarmedNativeRuntimeLoader : DefaultNativeRuntimeLoader() {
    private var warmed = false

    @Synchronized override fun ensureLoaded() {
        super.ensureLoaded()
        if (warmed) return
        warmed = true
        println("warmed native runtime")
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { copyPixelsToBuffer(IntBuffer.allocate(1)); recycle() }
    }
}
