package com.peterish8.rosit.data

import java.io.RandomAccessFile
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupArchiveTest {
    @get:Rule val folder = TemporaryFolder()
    private val password = "a long recovery phrase".toCharArray()

    @Test fun versionTwoRoundTripsAcrossRecordBoundaries() {
        val bytes = ByteArray(2 * 1024 * 1024 + 31) { (it * 7).toByte() }
        val zip = folder.newFile().apply { writeBytes(bytes) }
        val backup = folder.newFile()
        val restored = folder.newFile()

        BackupArchive.encrypt(zip, backup, password)
        assertEquals(2, backup.inputStream().use { it.skip(7); it.read() })
        BackupArchive.decrypt(backup, restored, password)

        assertArrayEquals(bytes, restored.readBytes())
    }

    @Test fun truncatedVersionTwoBackupFailsWithoutTheFinalRecord() {
        val zip = folder.newFile().apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val backup = folder.newFile()
        BackupArchive.encrypt(zip, backup, password)
        RandomAccessFile(backup, "rw").use { it.setLength(it.length() - 20) }

        assertTrue(runCatching { BackupArchive.decrypt(backup, folder.newFile(), password) }.isFailure)
    }

    @Test fun readsVersionOneEnvelopeFromAnEarlierRelease() {
        val bytes = byteArrayOf(5, 1, 3, 8)
        val salt = ByteArray(16) { it.toByte() }
        val nonce = ByteArray(12) { (it * 3).toByte() }
        val spec = PBEKeySpec(password, salt, 310_000, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        spec.clearPassword()
        val legacy = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.encoded, "AES"), GCMParameterSpec(128, nonce))
        }
        val backup = folder.newFile().apply {
            writeBytes("ROSITBK".toByteArray(Charsets.US_ASCII) + byteArrayOf(1) + salt + nonce + legacy.doFinal(bytes))
        }
        val restored = folder.newFile()

        BackupArchive.decrypt(backup, restored, password)

        assertArrayEquals(bytes, restored.readBytes())
    }
}
