package com.peterish8.rosit.v2

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.peterish8.rosit.data.Need
import com.peterish8.rosit.data.fetch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread

/** An engine without a model: it hears one word for each tenth of a second, and can be told to go wrong. */
internal class FakeEngine(private val text: List<String>) : Engine {
    override val here = true
    var opens = true; var faults = false; var slow = 0L
    @Volatile var open = 0; @Volatile var held = 0; @Volatile var closed = 0
    private var n = 0; private var got = 0L; private var read = 0; private var over = false
    override fun open(model: String, vad: String): Long { check(File(model).isFile && File(vad).isFile); if (!opens) return 0; open++; return 7 }
    override fun close(pack: Long) { closed++ }
    override fun live(pack: Long, language: String, sparing: Boolean): Long { held++; n = 0; return 8 }
    override fun hear(live: Long, bytes: ByteArray, n: Int): String? {
        if (slow > 0) Thread.sleep(slow); if (faults) return ""
        this.n++; val all = text.take(this.n); return all.dropLast(2).joinToString(" ") + Engine.SPLIT + all.takeLast(2).joinToString(" ")
    }
    override fun endLive(live: Long) = if (faults) null else text.take(n).joinToString(" ")
    override fun freeLive(live: Long) { held-- }
    override fun reading(pack: Long, language: String): Long { held++; got = 0; read = 0; over = false; return 9 }
    override fun add(reading: Long, bytes: ByteArray, n: Int): Boolean { got += n; return true }
    override fun endReading(reading: Long): Boolean { over = true; return true }
    override fun next(reading: Long): Int = if (faults) -1 else if ((read + 4) * 3_200L <= got || over && read * 3_200L < got) { if (slow > 0) Thread.sleep(slow); read += 4; 1 } else 0
    override fun said(reading: Long) = text.take(read).joinToString(" ")
    override fun at(reading: Long) = minOf(read * 3_200L, got)
    override fun freeReading(reading: Long) { held-- }
}

/** Puts files of the right size where a language would be, so nothing is fetched. */
internal fun settle(context: android.content.Context, vararg tongues: Tongue) {
    val root = File(context.noBackupFilesDir, "ears").apply { mkdirs() }
    fun put(name: String, bytes: Long) = java.io.RandomAccessFile(File(root, name), "rw").use { it.setLength(bytes) }
    put("silero_vad.onnx", 2_204_103); tongues.forEach { put(it.pack.name, it.pack.open) }
    context.getSharedPreferences("rosit_ears", 0).edit().putBoolean("chosen", true).putString("tongue", tongues.first().name).putStringSet("mine", tongues.map { it.name }.toSet()).commit()
}
internal fun unsettle(context: android.content.Context) { OwnHearing.one = null; File(context.noBackupFilesDir, "ears").deleteRecursively(); context.getSharedPreferences("rosit_ears", 0).edit().clear().commit() }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OwnHearingTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val words = "we took the long way home and nobody minded because the sea was still there".split(' ')
    private val engine = FakeEngine(words)
    @Before fun clean() = unsettle(app)
    @After fun away() = unsettle(app)
    private fun idle(what: () -> Boolean) { val end = System.currentTimeMillis() + 10_000; while (!what()) { check(System.currentTimeMillis() < end) { "Took too long" }; Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5) } }
    private fun voice(seconds: Double, name: String = "v") = File(app.cacheDir, "$name.wav").also { f -> f.delete(); WavFile(f).use { val b = ByteArray((WavFile.BYTES_PER_SECOND * seconds).toInt()); it.write(b, b.size) } }
    /** Runs what waits for the main thread as well, which here is the thread of the test. */
    private fun <T> done(run: suspend () -> T): T { val out = CompletableDeferred<T>(); thread { runBlocking { try { out.complete(run()) } catch (e: Throwable) { out.completeExceptionally(e) } } }; idle { out.isCompleted }; return runBlocking { out.await() } }

    @Test fun thePhonesOwnIsUsedUntilRositsIsChosenAndHere() {
        val own = OwnHearing(app, engine); OwnHearing.one = own
        assertTrue(Hearing.of(app) === Hearing.phone); own.choose(true); assertTrue("Chosen but without a language", Hearing.of(app) === Hearing.phone)
        settle(app, Tongue.Tamil); val next = OwnHearing(app, engine); OwnHearing.one = next
        assertTrue(Hearing.of(app) === next); assertEquals(Tongue.Tamil, next.tongue)
        next.choose(false); assertTrue("Changed back, and nothing was deleted", Hearing.of(app) === Hearing.phone); assertTrue(next.ready)
    }
    @Test fun aRecordingIsReadToItsEndAndSaysHowFar() {
        settle(app, Tongue.English); val own = OwnHearing(app, engine); val far = ArrayList<Float>()
        val said = done { own.words(voice(1.5)) { part, _ -> far += part } }
        assertEquals(words.joinToString(" "), said); assertTrue(far.size >= 3); assertEquals(far.sorted(), far); assertEquals(1f, far.last(), .001f); assertEquals(0, engine.held)
    }
    @Test fun nothingThatGoesWrongLosesTheVoiceOrStaysOpen() {
        settle(app, Tongue.English); val own = OwnHearing(app, engine); val file = voice(1.0)
        engine.faults = true; assertNull(done { own.words(file) }); assertEquals(0, engine.held); engine.faults = false
        val clip = File(app.cacheDir, "clip.mp4").apply { writeBytes(ByteArray(9_000) { 3 }) }; assertNull("Only a recording of Rosit is read", done { own.words(clip) })
        assertEquals("It works again afterwards", words.take(12).joinToString(" "), done { own.words(file) }); assertTrue(file.length() > 30_000)
        assertEquals("", done { own.words(voice(0.0, "empty")) }?.trim())
    }
    @Test fun liveWordsComeAndTheLastOnesAreNotLost() {
        settle(app, Tongue.English); val own = OwnHearing(app, engine); var settled = ""; var forming = ""
        val live = own.live { a, b -> settled = a; forming = b }!!; repeat(6) { live.hear(ByteArray(3_200)) }
        idle { settled.isNotEmpty() && settled.split(' ').size == 4 }; assertEquals(words.take(6).joinToString(" "), "$settled $forming")
        repeat(3) { live.hear(ByteArray(3_200)) }; var all: String? = "none"; live.finish { all = it }; idle { all != "none" }; assertEquals(words.take(9).joinToString(" "), all); idle { engine.held == 0 }
        live.close(); val left = own.live { _, _ -> }!!; idle { engine.held == 1 }; left.close(); left.close(); idle { engine.held == 0 }; Thread.sleep(50); assertEquals("Closing twice frees once", 0, engine.held)
    }
    @Test fun aDamagedLanguageGoesAndThePhonesOwnStepsIn() {
        settle(app, Tongue.English); engine.opens = false; val own = OwnHearing(app, engine); OwnHearing.one = own; assertTrue(Hearing.of(app) === own)
        assertNull(done { own.words(voice(1.0)) }); idle { !own.ready }; assertTrue(Hearing.of(app) === Hearing.phone); assertFalse(File(app.noBackupFilesDir, "ears/${Tongue.English.pack.name}").exists())
    }
    @Test fun aLanguageAskedForWhileAnotherGoesIsNotSweptAway() {
        settle(app, Tongue.Tamil); val gate = CompletableDeferred<Unit>(); val half = java.util.concurrent.atomic.AtomicReference<File>()
        val own = OwnHearing(app, engine) { _, to, _ -> half.set(File(to.path + ".part").apply { writeBytes(ByteArray(9)) }); gate.await(); throw java.io.IOException("cut") }
        own.remove(Tongue.Tamil); own.fetch(Tongue.English); idle { half.get() != null }; Thread.sleep(100); idle { true }; assertTrue(half.get().exists()); assertTrue(own.mine.isEmpty()); gate.complete(Unit); idle { own.coming == null }; assertTrue("It carries on from here", half.get().exists())
    }
    @Test fun aPhoneThatIsTooSlowSaysSoAndTheRecordingIsReadInstead() {
        settle(app, Tongue.English); engine.slow = 40; val own = OwnHearing(app, engine); val live = own.live { _, _ -> }!!
        repeat(45) { live.hear(ByteArray(3_200)) }; var all: String? = "none"; live.finish { all = it }; idle { all != "none" }; assertNull(all); idle { engine.held == 0 }
    }
    @Test fun leavingInTheMiddleStopsTheWork() {
        settle(app, Tongue.English); engine.slow = 60; val own = OwnHearing(app, engine); val file = voice(30.0); var parts = 0
        val work = CoroutineScope(Dispatchers.Default).launch { own.words(file) { _, _ -> parts++ } }
        idle { parts >= 2 }; work.cancel(); idle { work.isCompleted && engine.held == 0 }; assertTrue(parts < 20)
    }

    /* ---------- the download ---------- */
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    /** Hands out [body], as a server that knows Range, and hangs up after [cut] bytes the first time. */
    private class Shop(private val body: ByteArray, private val cut: Int) : AutoCloseable {
        val socket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")); val asked = java.util.Collections.synchronizedList(ArrayList<String?>()); val url get() = "http://127.0.0.1:${socket.localPort}/pack"
        init { thread(isDaemon = true) { runCatching { while (true) socket.accept().use { s ->
            val head = s.getInputStream().bufferedReader().let { r -> generateSequence { r.readLine()?.takeIf(String::isNotEmpty) }.toList() }
            val from = head.firstOrNull { it.startsWith("Range:", true) }?.substringAfter("bytes=")?.substringBefore('-')?.toInt(); asked += from?.toString()
            val part = body.copyOfRange(from ?: 0, body.size); val out = s.getOutputStream()
            out.write("HTTP/1.1 ${if (from == null) "200 OK" else "206 Partial Content"}\r\nContent-Length: ${part.size}\r\nConnection: close\r\n\r\n".toByteArray()); out.write(part, 0, if (asked.size == 1) minOf(cut, part.size) else part.size); out.flush()
        } } } }
        override fun close() = socket.close()
    }
    @Test fun aDownloadThatStoppedCarriesOnAndAWrongFileIsNeverUsed() = runBlocking {
        val body = ByteArray(900_000) { (it * 31 % 251).toByte() }; val to = File(app.cacheDir, "pack.bin"); to.delete(); File(to.path + ".part").delete()
        Shop(body, 500_000).use { shop ->
            val need = Need("pack", shop.url, body.size.toLong(), sha(body))
            try { withTimeout(10_000) { need.fetch(to) { } }; fail("It was cut off") } catch (_: java.io.IOException) { } catch (_: IllegalStateException) { }
            assertFalse(to.exists()); val had = File(to.path + ".part").length(); assertTrue(had in 1..500_000)
            need.fetch(to) { }; assertTrue(to.readBytes().contentEquals(body)); assertEquals(listOf(null, had.toString()), shop.asked)
        }
        to.delete()
        Shop(body, body.size).use { shop ->
            try { Need("pack", shop.url, body.size.toLong(), sha(byteArrayOf(1))).fetch(to) { }; fail("Not the file") } catch (_: IllegalStateException) { }
            assertFalse(to.exists()); assertFalse("The wrong one is not kept to go on from", File(to.path + ".part").exists())
        }
    }
    @Test fun aFailedDownloadLeavesThePhonesOwnInUse() {
        val asked = kotlinx.coroutines.CompletableDeferred<Unit>(); val own = OwnHearing(app, engine) { _, _, _ -> asked.await(); throw java.io.IOException("cut") }; OwnHearing.one = own
        own.fetch(Tongue.Tamil); assertEquals(Tongue.Tamil, own.coming); asked.complete(Unit); idle { own.coming == null }
        assertEquals("The download stopped. Try again and it carries on from here.", own.problem); assertFalse(own.chosen); assertTrue(Hearing.of(app) === Hearing.phone)
    }
    @Test fun aPackThatCanNotBeUnpackedIsThrownAway() {
        val own = OwnHearing(app, engine) { need, to, on -> on(need.bytes / 2); to.writeBytes("not a pack".toByteArray()) }
        own.fetch(Tongue.English); idle { own.coming == null }; assertTrue(own.problem != null); assertFalse(own.ready); assertTrue(File(app.noBackupFilesDir, "ears").listFiles().orEmpty().none { it.name.endsWith(".tzf") || it.name.endsWith(".part") })
    }
    @Test fun aLanguageGoesWithItsLastUser() {
        settle(app, Tongue.Tamil, Tongue.Telugu); val own = OwnHearing(app, engine); val file = File(app.noBackupFilesDir, "ears/${Tongue.Tamil.pack.name}")
        own.remove(Tongue.Tamil); idle { own.mine == listOf(Tongue.Telugu) && own.tongue == Tongue.Telugu }; assertTrue("Telugu still needs it", file.exists()); assertTrue(own.chosen)
        own.remove(Tongue.Telugu); idle { !own.chosen && !file.exists() }; assertTrue(own.mine.isEmpty())
    }
}
