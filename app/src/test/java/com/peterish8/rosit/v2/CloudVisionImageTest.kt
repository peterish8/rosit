package com.peterish8.rosit.v2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CloudVisionImageTest {
    @Test fun cloudPhotoIsResizedAndReencodedWithoutTouchingTheSource() {
        val source = File.createTempFile("rosit-vision", ".jpg")
        try {
            val original = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888)
            ByteArrayOutputStream().use { out ->
                assertTrue(original.compress(Bitmap.CompressFormat.JPEG, 92, out))
                source.writeBytes(out.toByteArray())
            }
            original.recycle()

            val payload = visionJpeg(source)
            assertNotNull(payload)
            val jpeg = checkNotNull(payload)
            assertTrue(jpeg.size <= 2_000_000)
            assertTrue(jpeg[0] == 0xff.toByte() && jpeg[1] == 0xd8.toByte())
            assertTrue(jpeg[jpeg.lastIndex - 1] == 0xff.toByte() && jpeg.last() == 0xd9.toByte())
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, size)
            assertTrue(maxOf(size.outWidth, size.outHeight) <= 768)
            assertTrue(source.length() > jpeg.size)
        } finally { source.delete() }
    }
}
