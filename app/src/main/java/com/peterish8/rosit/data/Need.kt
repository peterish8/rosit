package com.peterish8.rosit.data

import com.peterish8.rosit.data.PrivateMediaStore.Companion.toHex
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A file to fetch, pinned to one exact version and checked against its fingerprint before it is used. */
class Need(val name: String, val url: String, val bytes: Long, val sha256: String)

/** Fetches it to [to]. One that stopped carries on from where it was, and nothing is put in place before it is whole and the right file. */
internal suspend fun Need.fetch(to: File, on: suspend (Long) -> Unit) {
    val half = File(to.path + ".part"); if (half.length() > bytes) half.discard()
    if (half.length() < bytes) {
        val link = URL(url).openConnection() as HttpURLConnection
        try {
            link.connectTimeout = 20_000; link.readTimeout = 30_000; val had = half.length(); if (had > 0) link.setRequestProperty("Range", "bytes=$had-")
            // As it is: an answer packed on the way would not have the size it should.
            link.setRequestProperty("Accept-Encoding", "identity")
            val code = link.responseCode; check(code == 200 || code == 206) { "Answered $code" }
            var got = if (code == 206) had else 0L; var told = 0L
            link.inputStream.use { input -> FileOutputStream(half, code == 206).use { out ->
                val buffer = ByteArray(1 shl 16)
                while (true) { kotlin.coroutines.coroutineContext.ensureActive(); val n = input.read(buffer); if (n < 0) break; got += n; check(got <= bytes) { "Too long" }; out.write(buffer, 0, n); if (got - told > 400_000) { told = got; on(got) } }
                out.fd.sync()
            } }
            check(got == bytes) { "Too short" }; on(got)
        } finally { link.disconnect() }
    }
    if (half.inputStream().use { it.fingerprint() } != sha256) { half.discard(); error("Not the file it should be") }
    check(half.renameTo(to)) { "Could not be put in place" }
}

internal fun InputStream.fingerprint(): String {
    val digest = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(1 shl 16)
    while (true) { val n = read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
    return digest.digest().toHex()
}
