package com.peterish8.rosit.features.updates

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppUpdatesTest {
    private fun release(vararg names: String) = """{"tag_name":"v9.0.0","name":"rosit 9.0.0 (99)","assets":[${names.joinToString { """{"name":"$it","size":5,"browser_download_url":"https://x.test/$it"}""" }}]}"""
    private fun pick(json: String, vararg kinds: String) = parseUpgrade(json, kinds.toList())!!.let { it.apkUrl.substringAfterLast('/') to it.checksumUrl?.substringAfterLast('/') }

    /** Each phone takes the build made for it, and any other phone, or an older release, the one for all. */
    @Test fun eachPhoneTakesItsOwnBuild() {
        val names = listOf("rosit.apk", "rosit-arm64-v8a.apk", "rosit-armeabi-v7a.apk").flatMap { listOf(it, "$it.sha256") }.toTypedArray(); val all = release(*names)
        assertEquals("rosit-arm64-v8a.apk" to "rosit-arm64-v8a.apk.sha256", pick(all, "arm64-v8a", "armeabi-v7a", "armeabi"))
        assertEquals("rosit-armeabi-v7a.apk" to "rosit-armeabi-v7a.apk.sha256", pick(all, "armeabi-v7a", "armeabi"))
        assertEquals("rosit.apk" to "rosit.apk.sha256", pick(all, "riscv64"))
        assertEquals("rosit.apk" to "rosit.apk.sha256", pick(release("rosit.apk", "rosit.apk.sha256"), "arm64-v8a"))
        assertEquals("Without a checksum it is not taken", "rosit.apk" to "rosit.apk.sha256", pick(release("rosit.apk", "rosit.apk.sha256", "rosit-arm64-v8a.apk"), "arm64-v8a"))
    }
}
