package com.peterish8.rosit.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Password-protected envelope for the library ZIP; new writes use bounded authenticated records. */
internal object BackupArchive {
    private val magic = "ROSITBK".toByteArray(Charsets.US_ASCII)
    private val random = SecureRandom()
    private const val LEGACY_VERSION = 1
    private const val VERSION = 2
    private const val CHUNK_BYTES = 1024 * 1024
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val NONCE_PREFIX_BYTES = IV_BYTES - Int.SIZE_BYTES
    private const val TAG_BYTES = 16
    private const val PBKDF2_ITERATIONS = 310_000
    // Allow ZIP metadata overhead in addition to the decompressed payload ceiling.
    private const val MAX_ARCHIVE_BYTES = (2L * 1024 + 64) * 1024 * 1024

    fun encrypt(source: File, destination: File, password: CharArray) {
        val totalBytes = source.length()
        require(totalBytes <= MAX_ARCHIVE_BYTES) { "Backup is too large" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val noncePrefix = ByteArray(NONCE_PREFIX_BYTES).also(random::nextBytes)
        val cipher = recordCipher(password, salt, noncePrefix, Cipher.ENCRYPT_MODE)
        DataOutputStream(BufferedOutputStream(destination.outputStream())).use { out ->
            out.write(magic)
            out.writeByte(VERSION)
            out.write(salt)
            out.write(noncePrefix)
            DataInputStream(source.inputStream().buffered()).use { input ->
                val chunk = ByteArray(CHUNK_BYTES)
                var remaining = totalBytes
                while (remaining > 0) {
                    val length = minOf(remaining, CHUNK_BYTES.toLong()).toInt()
                    input.readFully(chunk, 0, length)
                    out.writeInt(length)
                    out.write(cipher(length, chunk))
                    remaining -= length
                }
                check(input.read() == -1) { "Backup archive changed while it was being copied" }
                // The authenticated zero-length record commits to the end of the archive.
                out.writeInt(0)
                out.write(cipher(0, chunk))
            }
        }
    }

    fun decrypt(source: File, destination: File, password: CharArray) {
        DataInputStream(BufferedInputStream(source.inputStream())).use { input ->
            require(input.readExactly(magic.size).contentEquals(magic)) { "Not a Rosit backup" }
            val version = input.readUnsignedByte()
            val salt = input.readExactly(SALT_BYTES)
            when (version) {
                LEGACY_VERSION -> {
                    val nonce = input.readExactly(IV_BYTES)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                        init(Cipher.DECRYPT_MODE, derive(password, salt), GCMParameterSpec(TAG_BYTES * Byte.SIZE_BITS, nonce))
                    }
                    CipherInputStream(input, cipher).use { decrypted ->
                        destination.outputStream().buffered().use { decrypted.copyTo(it) }
                    }
                }
                VERSION -> {
                    val noncePrefix = input.readExactly(NONCE_PREFIX_BYTES)
                    val cipher = recordCipher(password, salt, noncePrefix, Cipher.DECRYPT_MODE)
                    destination.outputStream().buffered().use { out ->
                        var total = 0L
                        while (true) {
                            val length = input.readInt()
                            require(length in 0..CHUNK_BYTES) { "Invalid backup record size" }
                            total += length
                            require(total <= MAX_ARCHIVE_BYTES) { "Backup is too large" }
                            val plaintext = cipher(length, input.readExactly(length + TAG_BYTES))
                            if (length == 0) {
                                require(input.read() == -1) { "Unexpected data after the final backup record" }
                                break
                            }
                            out.write(plaintext)
                        }
                    }
                }
                else -> error("Unsupported backup version")
            }
        }
    }

    // A fresh password-derived key and nonce prefix identify the archive. Each consecutive record
    // has its own nonce; authenticating the length also protects the record framing.
    private fun recordCipher(
        password: CharArray,
        salt: ByteArray,
        noncePrefix: ByteArray,
        mode: Int,
    ): (Int, ByteArray) -> ByteArray {
        val key = derive(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val nonce = ByteBuffer.allocate(IV_BYTES).apply { put(noncePrefix) }
        val lengthBuffer = ByteBuffer.allocate(Int.SIZE_BYTES)
        var recordIndex = 0
        return { length, input ->
            nonce.putInt(NONCE_PREFIX_BYTES, recordIndex++)
            lengthBuffer.putInt(0, length)
            cipher.init(mode, key, GCMParameterSpec(TAG_BYTES * Byte.SIZE_BITS, nonce.array()))
            cipher.updateAAD(lengthBuffer.array())
            cipher.doFinal(input, 0, if (mode == Cipher.ENCRYPT_MODE) length else input.size)
        }
    }

    private fun DataInputStream.readExactly(length: Int) = ByteArray(length).also(::readFully)

    private fun derive(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, 256)
        return try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
