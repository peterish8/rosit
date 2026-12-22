package com.peterish8.rosit.features.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import java.time.Instant

class AppUpdatesLogicTest {
    @Test
    fun newerVersionsCompareNumerically() {
        assertTrue(compareVersions("1.1.0", "1.0.0") > 0)
        assertTrue(compareVersions("1.10.0", "1.9.0") > 0)
        assertTrue(compareVersions("2.0.0", "1.12.9") > 0)
        assertEquals(0, compareVersions("1.0.0", "1.0.0"))
        assertTrue(compareVersions("1.1", "1.1.1") < 0)
    }

    @Test
    fun releaseNamesYieldVersionAndCode() {
        assertEquals("1.1.0", versionOf("rosit 1.1.0 (2)"))
        assertEquals("1.1.0", versionOf("v1.1.0"))
        assertNull(versionOf("latest build"))
        assertEquals(2L, versionCodeOf("rosit 1.1.0 (2)"))
        assertEquals(2L, versionCodeOf("rosit 1.1.0 ( 2 )"))
        assertNull(versionCodeOf("v1.1.0"))
    }

    @Test
    fun aNewerCodeOrVersionIsAnUpdate() {
        assertTrue(isNewer(upgrade(version = "1.0.0", code = 2L), installedCode = 1L, installedVersion = "1.0.0"))
        assertFalse(isNewer(upgrade(version = "1.0.0", code = 1L), installedCode = 1L, installedVersion = "1.0.0"))
        assertFalse(isNewer(upgrade(version = "1.0.0", code = 0L), installedCode = 1L, installedVersion = "1.0.0"))
        assertTrue(isNewer(upgrade(version = "1.1.0", code = null), installedCode = 1L, installedVersion = "1.0.0"))
        assertFalse(isNewer(upgrade(version = "1.0.0", code = null), installedCode = 2L, installedVersion = "1.0.0"))
    }

    @Test
    fun checksumFilesAreReadAndPartialOnesAreNot() {
        assertEquals(
            "68d6c0aa366ce74dfa88391486bd945462f791f17398584c94b251748c4b30f2",
            parseChecksum(
                "68D6C0AA366CE74DFA88391486BD945462F791F17398584C94B251748C4B30F2  rosit.apk\n",
            ),
        )
        assertNull(parseChecksum("not a checksum"))
    }

    @Test
    fun notesBecomePlainLines() {
        val body = "## Little things\n- Hold to sort a memory\n- Swipe a photo\n\n**This copy** stays yours.\n"
        assertEquals(
            listOf("Little things", "• Hold to sort a memory", "• Swipe a photo", "This copy stays yours."),
            notesLines(body),
        )
        assertEquals(emptyList<String>(), notesLines(null))
    }

    @Test
    fun sizesReadLikeAndroidDownloads() {
        assertEquals("6.0 MB", formatSize(6_291_456L))
        assertEquals("512 KB", formatSize(524_288L))
        assertEquals("900 B", formatSize(900L))
    }

    @Test
    fun releasedDatesStayShort() {
        val now = Instant.parse("2026-12-05T20:00:00Z")
        assertEquals("today", releasedAgo(Instant.parse("2026-12-05T09:00:00Z"), now))
        assertEquals("yesterday", releasedAgo(Instant.parse("2026-12-04T09:00:00Z"), now))
        assertEquals("3 days ago", releasedAgo(Instant.parse("2026-12-02T09:00:00Z"), now))
    }

    @Test
    fun fileDigestIsTheLowercaseSha256() = withTemporaryFile { folder ->
        val file = folder.newFile("rosit.apk")
        file.writeText("hello")
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", sha256(file))
    }

    private fun withTemporaryFile(block: (TemporaryFolder) -> Unit) {
        val folder = TemporaryFolder()
        folder.create()
        try {
            block(folder)
        } finally {
            folder.delete()
        }
    }

    private fun upgrade(version: String?, code: Long?) = Upgrade(
        version = version,
        versionCode = code,
        apkUrl = "https://github.com/peterish8/rosit/releases/download/v1.1.0/rosit.apk",
        checksumUrl = null,
        sizeBytes = null,
        publishedAt = null,
        notes = null,
    )
}

@RunWith(RobolectricTestRunner::class)
class AppUpdatesReleaseTest {
    @Test
    fun aReleaseIsReadWithItsApkChecksumAndCode() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "name": "rosit 1.1.0 (2)",
              "published_at": "2026-12-05T18:00:00Z",
              "body": "## Little things\n- Hold to sort a memory",
              "assets": [
                {
                  "name": "rosit.apk",
                  "size": 4200000,
                  "browser_download_url": "https://github.com/peterish8/rosit/releases/download/v1.1.0/rosit.apk"
                },
                {
                  "name": "rosit.apk.sha256",
                  "size": 77,
                  "browser_download_url": "https://github.com/peterish8/rosit/releases/download/v1.1.0/rosit.apk.sha256"
                }
              ]
            }
        """.trimIndent()
        val upgrade = parseUpgrade(json)
        assertEquals("1.1.0", upgrade?.version)
        assertEquals(2L, upgrade?.versionCode)
        assertEquals(4_200_000L, upgrade?.sizeBytes)
        assertTrue(upgrade?.apkUrl?.startsWith("https://github.com/peterish8/rosit/releases/download/v1.1.0/") == true)
        assertTrue(upgrade?.checksumUrl?.endsWith("rosit.apk.sha256") == true)
        assertTrue(upgrade?.notes?.contains("Hold to sort") == true)
        assertEquals(Instant.parse("2026-12-05T18:00:00Z"), upgrade?.publishedAt)
    }

    @Test
    fun aReleaseWithoutAnApkIsNotOffered() {
        val json = """{"tag_name":"v1.1.0","assets":[{"name":"notes.txt","browser_download_url":"https://example.com/notes.txt"}]}"""
        assertNull(parseUpgrade(json))
        assertNull(parseUpgrade("not json"))
        assertNull(parseUpgrade(null))
    }

    @Test
    fun onlyHttpsAssetsAreUsed() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "name": "rosit 1.1.0 (2)",
              "assets": [
                {"name": "rosit.apk", "size": 4200000, "browser_download_url": "http://example.com/rosit.apk"}
              ]
            }
        """.trimIndent()
        assertNull(parseUpgrade(json))
    }
}
