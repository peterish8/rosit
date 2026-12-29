package com.peterish8.rosit.v2

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import com.peterish8.rosit.data.Need
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.fetch
import com.peterish8.rosit.data.fingerprint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import kotlin.coroutines.coroutineContext

/** What the engine can do. Handles are numbers, 0 is "it did not work", and all of it is called from one thread. A test can stand in for it. */
internal interface Engine {
    /** False where this phone has no code for it. */
    val here: Boolean
    fun open(model: String, vad: String): Long
    fun close(pack: Long)
    fun live(pack: Long, language: String, sparing: Boolean): Long
    /** Settled words, [SPLIT], forming words. Null when nothing changed, empty when it can not go on. */
    fun hear(live: Long, bytes: ByteArray, n: Int): String?
    /** The voice has ended: all of its words, or null. */
    fun endLive(live: Long): String?
    fun freeLive(live: Long)
    fun reading(pack: Long, language: String): Long
    fun add(reading: Long, bytes: ByteArray, n: Int): Boolean
    fun endReading(reading: Long): Boolean
    /** 1 when a piece was read, 0 when it needs more sound or is done, -1 when it can not go on. */
    fun next(reading: Long): Int
    fun said(reading: Long): String?
    /** How many bytes of the sound have been read. */
    fun at(reading: Long): Long
    fun freeReading(reading: Long)
    companion object { const val SPLIT = '\u001f' }
}

/** tinyasr, through the bridge in native/ears. The names are what the bridge looks for: renaming one here breaks it there. */
internal object Ears : Engine {
    /** The 32-bit engine is written for NEON. Nearly every phone has it; one that does not keeps the phone's own way. */
    private fun able() = android.os.Process.is64Bit() || runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("").let { "neon" in it || "asimd" in it }
    override val here = able() && runCatching { System.loadLibrary("rosit_ears") }.isSuccess
    external override fun open(model: String, vad: String): Long
    external override fun close(pack: Long)
    external override fun live(pack: Long, language: String, sparing: Boolean): Long
    external override fun hear(live: Long, bytes: ByteArray, n: Int): String?
    external override fun endLive(live: Long): String?
    external override fun freeLive(live: Long)
    external override fun reading(pack: Long, language: String): Long
    external override fun add(reading: Long, bytes: ByteArray, n: Int): Boolean
    external override fun endReading(reading: Long): Boolean
    external override fun next(reading: Long): Int
    external override fun said(reading: Long): String?
    external override fun at(reading: Long): Long
    external override fun freeReading(reading: Long)
}

/** Fixed to one commit of github.com/dkaraush/tinyasr, the same one the engine is built from. */
private const val PACKS = "https://raw.githubusercontent.com/dkaraush/tinyasr/c2e03f26442ab2e4b9e14c3919a85eede2f86d84/models"

/** A file that comes packed, and what it must be once it is open. */
internal class Packed(name: String, bytes: Long, sha256: String, val open: Long, val openSha256: String) {
    val need = Need("$name.gz", "$PACKS/$name.gz", bytes, sha256)
    val name = name
}
/** Tells a voice from silence, for every language. */
private val SILENCE = Packed("silero_vad.onnx", 1_936_861, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13", 2_204_103, "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31")
private val LATIN = Packed("en-es-it-pt.tzf", 32_201_841, "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20", 36_923_569, "93d31b5893148bc52012611ad0075fd84d1b51eee5b32bac8fca39fa1c8afdf3")
private val SOUTH = Packed("ta-te-kn-ml.tzf", 38_749_394, "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853", 43_324_246, "f00f25e36f8c93b2fa5dc013551082da6084efc23154eab9f60aaf35500659e4")
private val NORTH = Packed("hi-mr-ur.tzf", 31_845_599, "5f537351717b1770462a9d5b5c073e02a8f861b7610afcf517f7b7127cff3840", 42_916_681, "8b936c34c4aa1857425c016e5e304db87419129d3509835fd539ade5ddd4a133")
private val EAST = Packed("gu-bn-pa-si-or-as.tzf", 38_290_793, "5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d", 42_788_832, "51e11a0bd0b8f4d5ca1f5fd30211fb9f5f06e9de6a19a7a14af079e7c96bbab1")
private val FRANK = Packed("fr-de.tzf", 32_274_593, "bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226", 37_013_290, "18d414e8063fc51930fde88790432d1072043f8a23962c494371471d3cdbb4dc")

/** A language Rosit can hear by itself. Some come together in one pack. "hi" and "mr" leave English words in English letters; "hi-Deva" and "mr-Deva" would not. */
internal enum class Tongue(val code: String, val title: String, val own: String, val pack: Packed) {
    English("en", "English", "English", LATIN), Tamil("ta", "Tamil", "தமிழ்", SOUTH), Hindi("hi", "Hindi", "हिन्दी", NORTH),
    Telugu("te", "Telugu", "తెలుగు", SOUTH), Kannada("kn", "Kannada", "ಕನ್ನಡ", SOUTH), Malayalam("ml", "Malayalam", "മലയാളം", SOUTH),
    Marathi("mr", "Marathi", "मराठी", NORTH), Urdu("ur", "Urdu", "اردو", NORTH), Bengali("bn", "Bengali", "বাংলা", EAST),
    Gujarati("gu", "Gujarati", "ગુજરાતી", EAST), Punjabi("pa", "Punjabi", "ਪੰਜਾਬੀ", EAST), Spanish("es", "Spanish", "Español", LATIN),
    Portuguese("pt", "Portuguese", "Português", LATIN), Italian("it", "Italian", "Italiano", LATIN), French("fr", "French", "Français", FRANK), German("de", "German", "Deutsch", FRANK);
    companion object { fun of(language: String) = entries.firstOrNull { it.code == language } }
}

/**
 * Rosit's own ears: tinyasr on this phone, with a language pack that is fetched once, only when asked for.
 * Everything about it is in this file, HearingPage.kt and native/ears, so either way of hearing can be taken out without the other.
 */
class OwnHearing internal constructor(private val context: Context, private val engine: Engine = Ears, private val bring: suspend (Need, File, suspend (Long) -> Unit) -> Unit = { need, to, on -> need.fetch(to, on) }) : Hearing {
    private val prefs = context.getSharedPreferences("rosit_ears", Context.MODE_PRIVATE)
    private val root = File(context.noBackupFilesDir, "ears")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** The engine's own thread. It settles on the fast cores and nothing else runs there. */
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "rosit-ears").apply { isDaemon = true } }
    private val alone = thread.asCoroutineDispatcher()

    /** The owner chose this one over the phone's. */
    var chosen by mutableStateOf(prefs.getBoolean("chosen", false)); private set
    internal var tongue by mutableStateOf(prefs.getString("tongue", null)?.let { name -> Tongue.entries.firstOrNull { it.name == name } } ?: Tongue.of(Locale.getDefault().language) ?: Tongue.English); private set
    /** The languages that were asked for by name. Others in the same pack are here too, but are not put in the way. */
    internal var mine by mutableStateOf(prefs.getStringSet("mine", null).orEmpty().mapNotNull { name -> Tongue.entries.firstOrNull { it.name == name } }.sorted()); private set
    /** What is on its way, and how far, 0 to 1. At 1 it is being unpacked and tried out. */
    internal var coming by mutableStateOf<Tongue?>(null); private set
    var part by mutableStateOf(0f); private set
    var problem by mutableStateOf<String?>(null); private set
    /** Goes up when a pack arrives or goes. */
    internal var changes by mutableStateOf(0); private set
    private var job: Job? = null; private var going: Job? = null

    private fun file(p: Packed) = File(root, p.name)
    private fun whole(p: Packed) = file(p).length() == p.open
    internal fun here(t: Tongue) = whole(t.pack) && whole(SILENCE)
    val able: Boolean by lazy { engine.here && !context.getSystemService(ActivityManager::class.java).isLowRamDevice }
    /** It can hear right now, in the language it was told. */
    val ready: Boolean get() { changes; return able && here(tongue) }
    /** What still has to come down for it. */
    internal fun size(t: Tongue) = listOf(t.pack, SILENCE).filterNot(::whole).sumOf { it.need.bytes }

    fun choose(on: Boolean) { if (on && !able) return; chosen = on; prefs.edit { putBoolean("chosen", on) } }
    internal fun speak(t: Tongue) {
        tongue = t; problem = null
        if (here(t) && t !in mine) mine = (mine + t).sorted()
        keep()
    }
    private fun keep() = prefs.edit { putString("tongue", tongue.name); putStringSet("mine", mine.map { it.name }.toSet()) }

    /* ---------- getting a language ---------- */
    /** Starts only because it was asked for, and carries on while other screens are open. A stopped one goes on from where it was. */
    internal fun fetch(t: Tongue) {
        if (coming != null || !able) return
        coming = t; part = 0f; problem = null
        job = scope.launch {
            try {
                going?.join()
                withContext(Dispatchers.IO) {
                    root.mkdirs(); val left = listOf(SILENCE, t.pack).filterNot(::whole); val all = left.sumOf { it.need.bytes }.coerceAtLeast(1)
                    val room = left.sumOf { it.open + toCome(it) } + SPARE
                    if (root.usableSpace < room) throw NoRoom(room)
                    var done = 0L
                    for (p in left) {
                        val shut = File(root, p.need.name)
                        if (shut.length() != p.need.bytes) bring(p.need, shut) { got -> val now = (done + got).toFloat() / all; withContext(Dispatchers.Main) { part = now } }
                        done += p.need.bytes; withContext(Dispatchers.Main) { part = done.toFloat() / all }
                        unpack(p, shut)
                    }
                }
                if (!opens(t)) { withContext(Dispatchers.IO) { file(t.pack).discard() }; throw Unusable() }
                changes++; tongue = t; if (t !in mine) mine = (mine + t).sorted(); keep(); choose(true)
            } catch (e: CancellationException) { throw e }
            catch (e: NoRoom) { problem = "There is not enough free space. Free up ${mb(e.bytes)} and try again." }
            catch (_: Unusable) { changes++; problem = "This phone could not open it. The phone’s own way still works." }
            catch (_: Exception) { problem = "The download stopped. Try again and it carries on from here." } finally { coming = null }
        }
    }
    /** What of it is not on the phone yet. A download that stopped already has its place. */
    private fun toCome(p: Packed) = File(root, p.need.name).let { if (it.length() == p.need.bytes) 0L else (p.need.bytes - File(it.path + ".part").length()).coerceAtLeast(0) }
    fun stop() { job?.cancel() }
    private class NoRoom(val bytes: Long) : Exception(); private class Unusable : Exception()
    private suspend fun unpack(p: Packed, shut: File) {
        val half = File(root, "${p.name}.part")
        try {
            GZIPInputStream(shut.inputStream().buffered()).use { from -> half.outputStream().use { out ->
                val buffer = ByteArray(1 shl 16); var n = 0L
                while (true) { coroutineContext.ensureActive(); val got = from.read(buffer); if (got < 0) break; n += got; check(n <= p.open) { "Too long" }; out.write(buffer, 0, got) }
                out.fd.sync()
            } }
            check(half.inputStream().use { it.fingerprint() } == p.openSha256 && half.renameTo(file(p))) { "Not the file it should be" }
            shut.discard()
        } finally { if (half.exists()) half.discard() }
    }
    private suspend fun opens(t: Tongue) = withContext(alone) {
        try { shut(); val r = engine.reading(pack(t), t.code); if (r != 0L) engine.freeReading(r); r != 0L } catch (_: Throwable) { false }
    }.also { rest() }

    /** Takes a language away. Its pack goes with the last language that uses it. Nothing that was written is touched. */
    internal fun remove(t: Tongue) { if (coming != null) return; val before = going; going = scope.launch {
        before?.join(); mine = mine - t
        if (mine.none { it.pack == t.pack }) {
            withContext(alone) { shut(); file(t.pack).takeIf(File::exists)?.discard() }
            if (mine.isEmpty()) withContext(Dispatchers.IO) { root.listFiles().orEmpty().forEach { it.discard() } }
        }
        if (tongue == t) mine.firstOrNull()?.let { tongue = it } ?: choose(false)
        keep(); changes++
    } }

    /* ---------- the pack itself: opened when needed, closed a minute after. Only on the engine's thread. ---------- */
    private var opened = 0L; private var which: Packed? = null; private var users = 0; private var closing: Job? = null
    private fun pack(t: Tongue): Long {
        if (which != t.pack) shut()
        if (opened == 0L) { opened = engine.open(file(t.pack).path, file(SILENCE).path); which = t.pack.takeIf { opened != 0L }; if (opened == 0L) doubt(t.pack) }
        return opened
    }
    /** It would not open. A damaged file goes, so the phone's own way steps in and the language can be fetched again. */
    private fun doubt(p: Packed) {
        val bad = listOf(p, SILENCE).filter { q -> file(q).let { it.isFile && it.inputStream().use { s -> s.fingerprint() } != q.openSha256 } }
        if (bad.isNotEmpty()) { bad.forEach { file(it).discard() }; scope.launch { changes++ } }
    }
    /** What is still being heard or read holds on to the pack by itself. */
    private fun shut() { if (opened != 0L) engine.close(opened); opened = 0L; which = null }
    private fun rest() { closing?.cancel(); closing = scope.launch { delay(60_000); withContext(alone) { if (users == 0) shut() } } }
    /** Opened a little early, when somebody is about to talk, so the first words do not wait for it. */
    fun warm() { if (chosen && ready) { val t = tongue; scope.launch { withContext(alone) { runCatching { pack(t) } }; rest() } } }

    /* ---------- hearing ---------- */
    override suspend fun state(): Hearing.State = when {
        !able -> Hearing.State.Missing
        here(tongue) -> Hearing.State.Ready
        coming != null -> Hearing.State.Downloading
        else -> Hearing.State.CanDownload
    }
    override fun download(): Flow<Float> = flow {
        val t = tongue; if (coming == null) fetch(t)
        snapshotFlow { coming to part }.takeWhile { it.first != null }.collect { emit(it.second) }
        check(here(t)) { problem ?: "Stopped" }
    }
    override suspend fun words(voice: File): String? = words(voice) { _, _ -> }

    /** Reads a whole recording, piece by piece. That takes far less work than hearing it live. */
    override suspend fun words(voice: File, on: suspend (part: Float, said: String) -> Unit): String? {
        val t = tongue; if (!ready) return null
        return try { withContext(alone) {
            val total = (voice.length() - WavFile.HEADER).coerceAtLeast(1); val from = pack(t); if (from == 0L) return@withContext null
            val r = engine.reading(from, t.code); if (r == 0L) return@withContext null
            users++
            try { voice.inputStream().use { sound ->
                if (!sound.voice()) return@withContext null
                val buffer = ByteArray(WavFile.BYTES_PER_SECOND * 10); var more = true
                while (more) {
                    val n = sound.fill(buffer); more = n == buffer.size
                    if (n > 0 && !engine.add(r, buffer, n) || !more && !engine.endReading(r)) return@withContext null
                    while (true) {
                        coroutineContext.ensureActive()
                        val step = engine.next(r); if (step < 0) return@withContext null; if (step == 0) break
                        val said = engine.said(r) ?: return@withContext null; val part = (engine.at(r).toFloat() / total).coerceIn(0f, 1f)
                        withContext(Dispatchers.Main) { on(part, said) }
                    }
                }
                engine.said(r)?.trim()
            } } finally { users--; engine.freeReading(r) }
        } } catch (e: CancellationException) { throw e } catch (_: Exception) { null } catch (_: LinkageError) { null } catch (_: OutOfMemoryError) { null } finally { rest() }
    }

    override fun live(onWords: (settled: String, forming: String) -> Unit): LiveWords? = if (ready) Live(tongue, onWords) else null

    /** Hears while somebody talks. When the phone can not keep up it stops, and the whole recording is read afterwards. */
    private inner class Live(t: Tongue, private val onWords: (String, String) -> Unit) : LiveWords {
        private val main = Handler(Looper.getMainLooper()); private val behind = AtomicInteger()
        @Volatile private var over = false
        private var handle = 0L
        init { run { users++; handle = engine.live(pack(t), t.code, prefs.getBoolean("sparing", false)); if (handle == 0L) over = true } }
        private fun run(what: () -> Unit) = thread.execute { try { what() } catch (_: Throwable) { over = true } }
        override fun hear(bytes: ByteArray) {
            if (over) return
            if (behind.addAndGet(bytes.size) > MOST_BEHIND) { over = true; prefs.edit { putBoolean("sparing", true) }; return }
            run {
                behind.addAndGet(-bytes.size); if (over) return@run
                val now = engine.hear(handle, bytes, bytes.size) ?: return@run
                if (Engine.SPLIT !in now) { over = true; return@run }
                main.post { if (!over) onWords(now.substringBefore(Engine.SPLIT), now.substringAfter(Engine.SPLIT)) }
            }
        }
        private var left = false
        override fun finish(done: (String?) -> Unit) {
            if (left) return; left = true
            // Reading the recording from the start is quicker than catching up with what is left of a long one.
            if (behind.get() > WavFile.BYTES_PER_SECOND * 3) over = true
            thread.execute {
                val all = if (over || handle == 0L) null else try { engine.endLive(handle) } catch (_: Throwable) { null }
                free(); main.post { done(all) }
            }
            rest()
        }
        override fun close() { if (left) return; left = true; over = true; thread.execute { free() }; rest() }
        private fun free() { runCatching { if (handle != 0L) engine.freeLive(handle) }; handle = 0L; users-- }
    }

    companion object {
        private const val SPARE = 50_000_000L
        /** Twenty seconds of voice that it has not got to yet. */
        private const val MOST_BEHIND = WavFile.BYTES_PER_SECOND * 20
        @android.annotation.SuppressLint("StaticFieldLeak") @Volatile internal var one: OwnHearing? = null
        fun on(context: Context): OwnHearing = one ?: synchronized(this) { one ?: OwnHearing(context.applicationContext).also { one = it } }
        fun mb(bytes: Long) = "${(bytes + 500_000) / 1_000_000} MB"
    }
}

/** The kind of sound Rosit records. Anything else would only give nonsense. The stream is left where the sound begins. */
private fun InputStream.voice(): Boolean {
    val head = ByteArray(WavFile.HEADER); if (fill(head) != head.size) return false
    val b = java.nio.ByteBuffer.wrap(head).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    return String(head, 0, 4) == "RIFF" && String(head, 36, 4) == "data" && b.getShort(20) == 1.toShort() && b.getShort(22) == 1.toShort() && b.getInt(24) == WavFile.RATE && b.getShort(34) == 16.toShort()
}
/** As much as fits, or as much as there is. */
private fun InputStream.fill(into: ByteArray): Int { var n = 0; while (n < into.size) { val got = read(into, n, into.size - n); if (got < 0) break; n += got }; return n }
