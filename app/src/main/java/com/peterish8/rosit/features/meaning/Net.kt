package com.peterish8.rosit.features.meaning

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.LongBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A file to fetch, pinned to one exact version and checked against its fingerprint before it is used. */
class Need(val name: String, val url: String, val bytes: Long, val sha256: String)

private const val HUB = "https://huggingface.co"
private const val MINI = "$HUB/sentence-transformers/all-MiniLM-L6-v2/resolve/1110a243fdf4706b3f48f1d95db1a4f5529b4d41"
private const val E5 = "$HUB/intfloat/multilingual-e5-small/resolve/614241f622f53c4eeff9890bdc4f31cfecc418b3"
private const val GEMMA = "$HUB/onnx-community/embeddinggemma-300m-ONNX/resolve/5090578d9565bb06545b4552f76e6bc2c93e4a66"

/** The three models, and how each wants to be spoken to. */
enum class Model(val dim: Int, val ask: String, val tell: String, val files: List<Need>) {
    Mini(384, "", "", listOf(
        Need("model.onnx", "$MINI/onnx/model_qint8_arm64.onnx", 23_026_053, "4278337fd0ff3c68bfb6291042cad8ab363e1d9fbc43dcb499fe91c871902474"),
        Need("vocab.txt", "$MINI/vocab.txt", 231_508, "07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3"))),
    Many(384, "query: ", "passage: ", listOf(
        Need("model.onnx", "$E5/onnx/model_qint8_avx512_vnni.onnx", 118_346_824, "dd476dd0c2514e9b9be83aeb3853fac0763e0bdf4a71645407587d77c48a2d88"),
        Need("words.model", "$E5/sentencepiece.bpe.model", 5_069_051, "cfc8146abe2a0488e9e2a0c56de7952f7c11ab059eca145a0a727afce0db2865"))),
    Gemma(768, "task: search result | query: ", "title: none | text: ", listOf(
        Need("model_q4.onnx", "$GEMMA/onnx/model_q4.onnx", 519_322, "ad1dfee81a70f7944b9b9d1cc6e48075b832881cf33fab2f2b248be78f3f0043"),
        Need("model_q4.onnx_data", "$GEMMA/onnx/model_q4.onnx_data", 196_725_760, "599962c3143b040de2dd05e5975be3e9091dd067cacc6a8f7186e3203bab9e02"),
        Need("words.model", "$GEMMA/tokenizer.model", 4_689_074, "1299c11d7cf632ef3b4e11937501358ada021bbdf7c47638d13c0ee982f2e79c")));
    val bytes get() = files.sumOf { it.bytes }
}

/** What the owner chooses between. */
enum class Tier(val title: String, val line: String, val models: List<Model>) {
    Light("Light", "Small and quick. Best in English.", listOf(Model.Mini)),
    Balanced("Balanced", "Finds a little more, and knows more languages.", listOf(Model.Mini, Model.Many)),
    Best("Best", "Understands the most, Tamil and other languages too. Needs a newer phone.", listOf(Model.Gemma));
    val bytes get() = models.sumOf { it.bytes }
}

/** What a model made of one text: the whole of it, and each telling word where the model shows those. */
class Sensed(val whole: FloatArray, val words: List<FloatArray>)

/** One model, opened. It never sends anything anywhere: it is arithmetic on this phone. */
class Net(folder: File, private val model: Model) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession = OrtSession.SessionOptions().use { o ->
        o.setIntraOpNumThreads(min(4, max(1, Runtime.getRuntime().availableProcessors() / 2))); o.setMemoryPatternOptimization(false)
        env.createSession(File(folder, model.files[0].name).path, o)
    }
    private val cutter: Cutter = File(folder, model.files.last().name).let { when (model) { Model.Mini -> WordPieces(it); Model.Many -> LikelyPieces(it); Model.Gemma -> JoinedPieces(it) } }
    private val typed = "token_type_ids" in session.inputNames

    fun sense(text: String, asks: Boolean, wantWords: Boolean = false): Sensed {
        val before = if (asks) model.ask else model.tell; val full = before + text; val cut = cutter.cut(full)
        if (model == Model.Gemma) return Sensed(unit(run(cut.ids.copyOf(min(cut.size, 510))) { _, r -> val b = (r.get("sentence_embedding").get() as OnnxTensor).floatBuffer; FloatArray(model.dim) { b.get(it) } }), emptyList())
        // The model reads 256 pieces at a time. A longer text is read in turns and counted as one.
        val each = LONGEST - 2; val sum = FloatArray(model.dim); val rows = if (wantWords) arrayOfNulls<FloatArray>(cut.size) else null; var at = 0
        do {
            val end = min(cut.size, at + each); val from = at
            run(cut.ids.copyOfRange(from, end)) { n, r ->
                val b = (r.get(0) as OnnxTensor).floatBuffer
                for (i in 0 until n) for (d in 0 until model.dim) sum[d] += b.get(i * model.dim + d)
                if (rows != null) for (i in from until end) rows[i] = FloatArray(model.dim) { b.get((i - from + 1) * model.dim + it) }
            }
            at = end
        } while (at < cut.size)
        val words = if (rows == null) emptyList() else Words.WORD.findAll(text).filter { it.value.lowercase(java.util.Locale.ROOT) !in Words.STOP }.mapNotNull { w ->
            val a = w.range.first + before.length; val z = w.range.last + 1 + before.length; var n = 0; val v = FloatArray(model.dim)
            for (i in 0 until cut.size) if (cut.to[i] > a && cut.from[i] < z && cut.to[i] > cut.from[i]) { n++; val r = rows[i]!!; for (d in v.indices) v[d] += r[d] }
            if (n == 0) null else unit(v)
        }.toList()
        return Sensed(unit(sum), words)
    }
    private fun <T> run(body: IntArray, read: (Int, OrtSession.Result) -> T): T {
        val n = body.size + 2; val shape = longArrayOf(1, n.toLong()); val ids = LongArray(n) { if (it == 0) cutter.start.toLong() else if (it == n - 1) cutter.end.toLong() else body[it - 1].toLong() }
        val given = LinkedHashMap<String, OnnxTensor>()
        try {
            given["input_ids"] = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape)
            given["attention_mask"] = OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(n) { 1 }), shape)
            if (typed) given["token_type_ids"] = OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(n)), shape)
            session.run(given).use { return read(n, it) }
        } finally { given.values.forEach { it.close() } }
    }
    override fun close() = session.close()
    private companion object { const val LONGEST = 256 }
}

internal fun unit(v: FloatArray): FloatArray { var s = 0f; for (x in v) s += x * x; val n = sqrt(s) + 1e-9f; for (i in v.indices) v[i] /= n; return v }
private fun FloatArray.less(mean: FloatArray) = unit(FloatArray(size) { this[it] - mean[it] })

/** Many directions, one byte for each number. Measured: it changes no result. */
class Many(val dim: Int, private val data: ByteArray) {
    val n = data.size / dim
    private val size = FloatArray(n) { i -> var s = 0f; for (d in 0 until dim) { val x = data[i * dim + d]; s += x * x }; sqrt(s) + 1e-9f }
    fun dot(i: Int, v: FloatArray): Float { var s = 0f; val o = i * dim; for (d in 0 until dim) s += v[d] * data[o + d]; return s / size[i] }
    fun best(v: FloatArray): Float { var b = -1f; for (i in 0 until n) b = max(b, dot(i, v)); return b }
    fun bytes() = data
    companion object { fun of(dim: Int, all: List<FloatArray>) = Many(dim, ByteArray(dim * all.size) { val v = all[it / dim]; var top = 1e-9f; for (x in v) top = max(top, kotlin.math.abs(x)); (v[it % dim] / top * 127).toInt().toByte() }) }
}

/** What is kept of one memory or book for one model. */
class Trace(val whole: Many, val words: Many, val pieces: Many) {
    fun pack(): ByteArray = ByteBuffer.allocate(8 + whole.bytes().size + words.bytes().size + pieces.bytes().size).putInt(words.n).putInt(pieces.n).put(whole.bytes()).put(words.bytes()).put(pieces.bytes()).array()
    companion object {
        fun unpack(dim: Int, raw: ByteArray): Trace {
            val b = ByteBuffer.wrap(raw); val w = b.int; val p = b.int
            fun take(n: Int) = Many(dim, ByteArray(n * dim).also { b.get(it) })
            return Trace(take(1), take(w), take(p))
        }
    }
}
class Asked(val whole: FloatArray, val words: List<FloatArray>)
/** [gate] is how close it is on its own, which says whether anything is close at all. */
data class Near(val id: String, val score: Float, val gate: Float)

/** The measured formula of docs/plans/books.md. [fixed] is app/src/main/assets/meaning.bin: the averages it takes away, and 105 themes of life. */
class Formula(fixed: ByteArray) {
    private val all = ByteBuffer.wrap(fixed).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    private fun take(n: Int) = FloatArray(n).also { all.get(it) }
    private val miniText = take(384); private val miniWord = take(384); private val themes = List(105) { take(384) }; private val manyText = take(384); private val manyWord = take(384); private val gemmaText = take(768)
    private fun text(m: Model) = when (m) { Model.Mini -> miniText; Model.Many -> manyText; Model.Gemma -> gemmaText }
    private fun word(m: Model) = if (m == Model.Mini) miniWord else manyWord

    fun tell(net: Net, m: Model, e: Entry, stop: () -> Unit = {}): Trace {
        val whole = net.sense(e.whole, false, m != Model.Gemma); val mean = text(m)
        val words = if (m == Model.Gemma) emptyList() else whole.words.ifEmpty { listOf(whole.whole) }.map { it.less(word(m)) }
        val pieces = if (m == Model.Mini) emptyList() else windows(e).map { stop(); net.sense(it, false).whole.less(mean) }
        return Trace(Many.of(m.dim, listOf(whole.whole.less(mean))), Many.of(m.dim, words), Many.of(m.dim, pieces))
    }
    fun ask(net: Net, m: Model, query: String, about: String): Asked {
        val a = net.sense(query, true, m != Model.Gemma); val b = net.sense(about + query, true); val x = a.whole.less(text(m)); val y = b.whole.less(text(m))
        return Asked(unit(FloatArray(m.dim) { x[it] + y[it] }), if (m == Model.Gemma) emptyList() else a.words.ifEmpty { listOf(a.whole) }.map { it.less(word(m)) })
    }
    private fun words(a: Asked, t: Trace): Float { var s = 0f; for (w in a.words) s += t.words.best(w); return s / max(1, a.words.size) }
    private fun themed(a: Asked, t: Trace): Float {
        val mine = FloatArray(105) { max(0f, t.whole.dot(0, themes[it])) }; val q = FloatArray(105) { i -> var s = 0f; for (d in 0 until 384) s += a.whole[d] * themes[i][d]; s }
        val mean = q.average().toFloat(); val dev = sqrt(q.sumOf { ((it - mean) * (it - mean)).toDouble() } / 105).toFloat()
        val his = FloatArray(105) { max(0f, (q[it] - mean) / dev - 1) }; unit(mine); unit(his); var s = 0f; for (i in 0 until 105) s += mine[i] * his[i]; return s
    }
    fun score(tier: Tier, id: String, asked: Map<Model, Asked>, of: Map<Model, Trace>): Near {
        fun <T> on(m: Model, f: (Asked, Trace) -> T) = f(asked.getValue(m), of.getValue(m))
        if (tier == Tier.Best) return on(Model.Gemma) { a, t -> val s = t.whole.dot(0, a.whole) + if (t.pieces.n > 0) t.pieces.best(a.whole) else t.whole.dot(0, a.whole); Near(id, s, s) }
        return on(Model.Mini) { a, t -> val whole = t.whole.dot(0, a.whole); val w = words(a, t)
            Near(id, if (tier == Tier.Light) whole + 1.5f * w else whole + w + .4f * themed(a, t) + on(Model.Many) { b, u -> words(b, u) + if (u.pieces.n > 0) u.pieces.best(b.whole) else u.whole.dot(0, b.whole) }, whole) }
    }
    /** Below this nothing is really close. */
    fun least(tier: Tier) = if (tier == Tier.Best) .38f else .19f

    companion object {
        /** Ten words at a time, a new piece every five. A very long text gets longer pieces, not more of them. */
        fun windows(e: Entry): List<String> = e.parts.filter(String::isNotBlank).flatMap { part ->
            val w = part.trim().split(Regex("\\s+")); val step = max(5, w.size / 120)
            if (w.size <= step * 2) listOf(w.joinToString(" ")) else (0 until w.size - step step step).map { w.subList(it, min(w.size, it + step * 2)).joinToString(" ") }
        }
    }
}
