package com.peterish8.rosit.features.meaning

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.MeaningEntity
import com.peterish8.rosit.data.PrivateMediaStore.Companion.toHex
import com.peterish8.rosit.data.RositData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/** Finding by meaning. The screens only know this much, so a test can stand in for it. */
interface Sense {
    /** True once a model is on this phone and chosen. */
    val ready: Boolean
    /** Goes up when another model is chosen, so everything is read again for it. */
    val changes: Int get() = 0
    /** Goes up when something new has been read, so an open search can look again. */
    val learned: Int get() = 0
    /** Reads what it has not read yet. Can be stopped and started at any time. */
    suspend fun learn(kind: String, all: List<Entry>)
    /** Closest first, only from what it has read. Null when it could not look. */
    suspend fun near(kind: String, query: String): Answer?
    class Answer(val all: List<Near>, val least: Float) { val close get() = (all.maxOfOrNull { it.gate } ?: 0f) >= least }
    companion object { @Volatile var phone: Sense? = null; fun of(context: Context): Sense = phone ?: Meaning.on(context) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class Meaning private constructor(private val context: Context) : Sense {
    private val prefs = context.getSharedPreferences("rosit_meaning", Context.MODE_PRIVATE)
    private val dao by lazy { RositData.database(context).bookDao() }
    private val root = File(context.noBackupFilesDir, "meaning")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** One thing at a time, so reading never takes the whole phone. */
    private val quiet = Dispatchers.Default.limitedParallelism(1)
    private val formula by lazy { Formula(context.assets.open("meaning.bin").use { it.readBytes() }) }

    var tier by mutableStateOf(prefs.getString("tier", null)?.let { name -> Tier.entries.firstOrNull { it.name == name } }?.takeIf(::here)); private set
    /** What is on its way, and how far, 0 to 1. */
    var coming by mutableStateOf<Tier?>(null); private set
    var part by mutableStateOf(0f); private set
    var problem by mutableStateOf<String?>(null); private set
    override var learned by mutableStateOf(0); private set
    /** Goes up when a model arrives, goes or is chosen. */
    override var changes by mutableStateOf(0); private set
    private var job: Job? = null
    override val ready get() = tier != null

    private fun folder(m: Model) = File(root, m.name)
    fun here(t: Tier) = t.models.all { m -> m.files.all { File(folder(m), it.name).length() == it.bytes } }

    /* ---------- which one suits this phone ---------- */
    fun suggestion(): Tier = suggest(memory(), context.getSystemService(ActivityManager::class.java).isLowRamDevice, Build.SUPPORTED_64_BIT_ABIS.isNotEmpty(), if (Build.VERSION.SDK_INT >= 31) Build.VERSION.MEDIA_PERFORMANCE_CLASS else 0, root.parentFile?.usableSpace ?: 0)
    fun memory(): Long = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.totalMem
    /** How long one question took on this phone, once it was tried. */
    fun took(t: Tier): Long = prefs.getLong("took_${t.name}", 0)
    /** A smaller one that would answer sooner, when this one turned out slow here. */
    fun quicker(t: Tier): Tier? = if (took(t) <= SLOW) null else Tier.entries.getOrNull(t.ordinal - 1)

    fun choose(t: Tier?) { if (t != null && !here(t)) return; tier = t; changes++; prefs.edit { putString("tier", t?.name) }; closeLater(0) }

    /** Starts only because it was asked for. A stopped download carries on from where it was. */
    fun fetch(t: Tier) {
        if (coming != null) return
        coming = t; part = 0f; problem = null
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    root.mkdirs(); val wanted = t.models.flatMap { m -> m.files.map { m to it } }; val left = wanted.filter { (m, n) -> File(folder(m), n.name).length() != n.bytes }
                    if (root.usableSpace < left.sumOf { it.second.bytes } + SPARE) throw NoRoom()
                    var done = t.bytes - left.sumOf { it.second.bytes }
                    for ((m, need) in left) { folder(m).mkdirs(); get(need, File(folder(m), need.name)) { got -> val p = (done + got).toFloat() / t.bytes; withContext(Dispatchers.Main) { part = p } }; done += need.bytes }
                    probe(t)
                }
                choose(t)
            } catch (e: CancellationException) { throw e } catch (e: NoRoom) { problem = "There is not enough free space. Free up ${size(t.bytes + SPARE)} and try again." }
            catch (e: Unusable) { val used = tier?.models.orEmpty(); withContext(Dispatchers.IO) { val bad = t.models.filter { it !in used }; lock.write { bad.forEach { nets.remove(it)?.close() } }; bad.forEach { folder(it).deleteRecursively() } }; changes++; problem = "This phone could not open it. Words still work, and a smaller one may too." }
            catch (_: Exception) { problem = "The download stopped. Try again and it carries on from here." } finally { coming = null }
        }
    }
    fun stop() { job?.cancel() }
    /** Frees the space. What was kept in the diary stays; only finding by meaning needs it again. */
    fun remove(t: Tier) = scope.launch {
        if (tier == t) choose(null)
        withContext(Dispatchers.IO) { lock.write { nets.values.forEach { it.close() }; nets.clear() }; val used = Tier.entries.filter { it != t && here(it) }.flatMap { it.models }; t.models.filter { it !in used }.forEach { m -> folder(m).deleteRecursively(); dao.forgetModel(m.name) } }
        changes++
    }
    private class NoRoom : Exception(); private class Unusable(cause: Throwable) : Exception(cause)

    private suspend fun get(need: Need, to: File, on: suspend (Long) -> Unit) {
        val half = File(to.path + ".part"); if (half.length() > need.bytes) half.discard()
        if (half.length() < need.bytes) {
            val link = URL(need.url).openConnection() as HttpURLConnection
            try {
                link.connectTimeout = 20_000; link.readTimeout = 30_000; val had = half.length(); if (had > 0) link.setRequestProperty("Range", "bytes=$had-")
                val code = link.responseCode; check(code == 200 || code == 206) { "Answered $code" }
                var got = if (code == 206) had else 0L; var told = 0L
                link.inputStream.use { input -> FileOutputStream(half, code == 206).use { out ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) { kotlin.coroutines.coroutineContext.ensureActive(); val n = input.read(buffer); if (n < 0) break; got += n; check(got <= need.bytes) { "Too long" }; out.write(buffer, 0, n); if (got - told > 400_000) { told = got; on(got) } }
                    out.fd.sync()
                } }
                check(got == need.bytes) { "Too short" }
            } finally { link.disconnect() }
        }
        val digest = MessageDigest.getInstance("SHA-256"); half.inputStream().use { input -> val buffer = ByteArray(1 shl 16); while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) } }
        if (digest.digest().toHex() != need.sha256) { half.discard(); error("Not the file it should be") }
        check(half.renameTo(to)) { "Could not be put in place" }
    }
    private fun probe(t: Tier) = try {
        fun once() = t.models.forEach { m -> net(m) { formula.ask(it, m, "the one that made me miss home", "a book about ") } }
        once(); val from = System.nanoTime(); once(); once(); prefs.edit { putLong("took_${t.name}", (System.nanoTime() - from) / 2_000_000) }
    } catch (e: Throwable) { if (e is CancellationException) throw e; throw Unusable(e) }

    /* ---------- the models themselves: opened when needed, closed a minute after ---------- */
    private val nets = HashMap<Model, Net>(); private val lock = ReentrantReadWriteLock(); private var closing: Job? = null
    private fun <T> net(m: Model, use: (Net) -> T): T {
        while (true) {
            lock.read { nets[m]?.let { return use(it) } }
            lock.write { if (m !in nets) nets[m] = Net(folder(m), m) }
        }
    }
    private fun closeLater(wait: Long = 60_000) { closing?.cancel(); closing = scope.launch { delay(wait); withContext(Dispatchers.IO) { val keep = tier?.models.orEmpty().takeIf { wait == 0L }.orEmpty(); lock.write { (nets.keys - keep.toSet()).forEach { nets.remove(it)?.close() } } } } }

    /* ---------- reading and finding ---------- */
    private val known = HashMap<String, Map<String, Map<Model, Trace>>>(); private var knownTier: Tier? = null
    private fun stamp(e: Entry) = MessageDigest.getInstance("SHA-256").digest("$RULES\n${e.title}\n${e.parts.joinToString("\n\u0000")}".toByteArray()).toHex()

    override suspend fun learn(kind: String, all: List<Entry>) {
        val t = tier ?: return
        try { withContext(quiet) {
            if (knownTier != t) { synchronized(known) { known.clear() }; knownTier = t }
            val stamps = t.models.associateWith { m -> dao.stamps(kind, m.name).associate { it.owner to it.stamp } }; val had = synchronized(known) { known[kind] }.orEmpty()
            val now = HashMap<String, Map<Model, Trace>>(); val todo = ArrayList<Entry>(); val ids = all.map { it.id }.toSet()
            for (e in all) { val s = stamp(e)
                if (t.models.all { stamps.getValue(it)[e.id] == s }) now[e.id] = had[e.id]?.takeIf { s == marks[e.id] } ?: t.models.associateWith { m -> Trace.unpack(m.dim, (dao.meaning(kind, m.name, e.id) ?: return@withContext).data) } else todo += e
                marks[e.id] = s }
            synchronized(known) { known[kind] = HashMap(now) }
            stamps.values.flatMap { it.keys }.toSet().filter { it !in ids }.forEach { dao.forget(kind, it) }
            for (e in todo) {
                val job = coroutineContext[Job]
                // One that fails is left for next time. It does not hold up the others.
                try {
                    val made = t.models.associateWith { m -> runInterruptible { net(m) { net -> formula.tell(net, m, e) { job?.ensureActive() } } } }
                    made.forEach { (m, trace) -> dao.putMeaning(MeaningEntity(kind, e.id, m.name, stamp(e), trace.pack())) }
                    now[e.id] = made; synchronized(known) { known[kind] = HashMap(now) }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Left for next time. */ }
            }
            if (todo.isNotEmpty()) { closeLater(); withContext(Dispatchers.Main) { learned++ } }
        } } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Search by words still works. */ } catch (_: LinkageError) { /* This phone can not run the engine. */ }
    }
    private val marks = java.util.concurrent.ConcurrentHashMap<String, String>()

    override suspend fun near(kind: String, query: String): Sense.Answer? {
        val t = tier ?: return null; val all = synchronized(known) { known[kind] } ?: return null
        return try { withContext(Dispatchers.Default) {
            val asked = t.models.associateWith { m -> net(m) { formula.ask(it, m, query, if (kind == "book") "a book about " else "a memory about ") } }
            ensureActive()
            Sense.Answer(all.mapNotNull { (id, of) -> if (t.models.all { it in of }) formula.score(t, id, asked, of) else null }.sortedByDescending { it.score }, formula.least(t))
        }.also { closeLater() } } catch (e: CancellationException) { throw e } catch (_: Exception) { null } catch (_: LinkageError) { null }
    }

    companion object {
        private const val SPARE = 150_000_000L
        private const val SLOW = 700L
        /** Raise it when the formula changes, so everything is read again. */
        private const val RULES = 1
        @android.annotation.SuppressLint("StaticFieldLeak") @Volatile private var one: Meaning? = null
        fun on(context: Context): Meaning = one ?: synchronized(this) { one ?: Meaning(context.applicationContext).also { one = it } }
        fun size(bytes: Long) = "${(bytes + 500_000) / 1_000_000} MB"
        /** From what the phone says about itself: its memory, how new its class is and the free space. */
        internal fun suggest(memory: Long, low: Boolean, wide: Boolean, grade: Int, free: Long): Tier = when {
            low || !wide || memory < 5_300_000_000 -> Tier.Light
            memory >= 7_300_000_000 && grade >= 33 && free > Tier.Best.bytes + 2 * SPARE -> Tier.Best
            free > Tier.Balanced.bytes + SPARE -> Tier.Balanced
            else -> Tier.Light
        }
    }
}
