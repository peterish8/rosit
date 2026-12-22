package com.peterish8.rosit.features.meaning

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer
import java.util.Locale

/** Numbers a model reads, and the place in the text each one came from. Markers the model adds have no place. */
class Tokens(val ids: IntArray, val from: IntArray, val to: IntArray) { val size get() = ids.size }
private class Row { val ids = ArrayList<Int>(); val from = ArrayList<Int>(); val to = ArrayList<Int>()
    fun add(id: Int, a: Int, b: Int) { ids += id; from += a; to += b }
    fun done() = Tokens(ids.toIntArray(), from.toIntArray(), to.toIntArray()) }

/** Cuts a text the way its model was taught to. The start and end markers are not part of [cut]. */
interface Cutter { val start: Int; val end: Int; fun cut(text: String): Tokens }

/** MiniLM: lower case, no accents, whole words first and then pieces of them. */
class WordPieces(vocabulary: File) : Cutter {
    private val known = HashMap<String, Int>(45_000).apply { vocabulary.useLines { lines -> lines.forEachIndexed { i, line -> put(line, i) } } }
    private val unknown = known.getValue("[UNK]")
    override val start = known.getValue("[CLS]"); override val end = known.getValue("[SEP]")

    private fun mark(c: Int) = c in 33..47 || c in 58..64 || c in 91..96 || c in 123..126 || when (Character.getType(c).toByte()) {
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION -> true
        else -> false }
    private fun han(c: Int) = c in 0x4E00..0x9FFF || c in 0x3400..0x4DBF || c in 0x20000..0x2CEAF || c in 0xF900..0xFAFF || c in 0x2F800..0x2FA1F

    override fun cut(text: String): Tokens {
        val out = Row(); val word = StringBuilder(); val a = ArrayList<Int>(); val b = ArrayList<Int>()
        fun flush() {
            if (word.isEmpty()) return
            val w = word.toString(); val pieces = Row(); var at = 0
            while (at < w.length && w.length <= 100) {
                var to = w.length; var id: Int? = null
                while (to > at) { id = known[(if (at > 0) "##" else "") + w.substring(at, to)]; if (id != null) break; to-- }
                if (id == null) { at = -1; break }
                pieces.add(id, a[at], b[to - 1]); at = to
            }
            if (at != w.length) out.add(unknown, a.first(), b.last()) else for (i in pieces.ids.indices) out.add(pieces.ids[i], pieces.from[i], pieces.to[i])
            word.clear(); a.clear(); b.clear()
        }
        var i = 0
        while (i < text.length) {
            val c = text.codePointAt(i); val next = i + Character.charCount(c)
            when {
                Character.isWhitespace(c) || Character.isSpaceChar(c) -> flush()
                c == 0 || c == 0xFFFD || Character.getType(c).toByte() in GONE -> Unit
                else -> for (ch in Normalizer.normalize(text.substring(i, next), Normalizer.Form.NFD).let { s -> buildList { var j = 0; while (j < s.length) { val p = s.codePointAt(j); add(p); j += Character.charCount(p) } } }) {
                    if (Character.getType(ch).toByte() == Character.NON_SPACING_MARK) continue
                    val alone = mark(ch) || han(ch); if (alone) flush()
                    for (x in String(Character.toChars(ch)).lowercase(Locale.ROOT)) { word.append(x); a += i; b += next }
                    if (alone) flush()
                }
            }
            i = next
        }
        flush(); return out.done()
    }
    private companion object { val GONE = setOf(Character.CONTROL, Character.FORMAT, Character.UNASSIGNED, Character.PRIVATE_USE, Character.SURROGATE) }
}

/** The word list inside a SentencePiece file. It stays as the bytes it came in, because a quarter of a million strings would not fit an old phone well. */
internal class PieceList(file: File) {
    private val all = file.readBytes()
    private var at = IntArray(270_000); private var len = IntArray(270_000)
    var score = FloatArray(270_000); private set
    var type = ByteArray(270_000); private set
    var size = 0; private set
    var longest = 0; private set
    private val table: IntArray

    init {
        val b = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN)
        fun number(): Int { var out = 0; var shift = 0; while (true) { val x = b.get().toInt(); if (shift < 32) out = out or ((x and 127) shl shift); if (x >= 0) return out; shift += 7 } }
        fun skip(kind: Int) { when (kind) { 0 -> number(); 1 -> b.position(b.position() + 8); 2 -> { val n = number(); b.position(b.position() + n) }; 5 -> b.position(b.position() + 4); else -> error("Unreadable word list") } }
        while (b.hasRemaining()) {
            val key = number(); if (key != 10) { skip(key and 7); continue }
            val end = number() + b.position()
            if (size == at.size) { val more = size + size / 2; at = at.copyOf(more); len = len.copyOf(more); score = score.copyOf(more); type = type.copyOf(more) }
            type[size] = 1
            while (b.position() < end) when (val k = number()) {
                10 -> { len[size] = number(); at[size] = b.position(); b.position(at[size] + len[size]); longest = maxOf(longest, len[size]) }
                21 -> score[size] = b.float
                24 -> type[size] = number().toByte()
                else -> skip(k and 7)
            }
            size++
        }
        var room = 1; while (room < size * 2) room = room shl 1
        table = IntArray(room) { -1 }
        for (i in 0 until size) { var h = hash(all, at[i], at[i] + len[i]) and (room - 1); while (table[h] >= 0) h = (h + 1) and (room - 1); table[h] = i }
    }
    private fun hash(b: ByteArray, from: Int, to: Int): Int { var h = -2128831035; for (i in from until to) h = (h xor b[i].toInt()) * 16777619; return h xor (h ushr 15) }
    fun find(b: ByteArray, from: Int, to: Int): Int {
        var h = hash(b, from, to) and (table.size - 1)
        while (true) { val i = table[h]; if (i < 0) return -1
            if (len[i] == to - from) { var same = true; for (j in 0 until len[i]) if (all[at[i] + j] != b[from + j]) { same = false; break }; if (same) return i }
            h = (h + 1) and (table.size - 1) }
    }
    fun find(text: String) = text.toByteArray().let { find(it, 0, it.size) }
}

/** The bytes a word list is searched with, and the place in the text each came from. */
private class Bytes { val out = ByteArrayOutputStream(); val from = ArrayList<Int>(); val to = ArrayList<Int>()
    fun add(s: String, a: Int, b: Int) { for (x in s.toByteArray()) { out.write(x.toInt()); from += a; to += b } } }
private fun first(b: Byte) = b.toInt() and 0xC0 != 0x80
private const val SPACE = "\u2581"

/** E5: the most likely way to split the text, over all of it at once. */
class LikelyPieces(file: File) : Cutter {
    private val list = PieceList(file); override val start = 0; override val end = 2
    private val worst = (0 until list.size).filter { list.type[it].toInt() == 1 }.minOf { list.score[it] } - 10f

    override fun cut(text: String): Tokens {
        val clean = Bytes(); var gap = true; var i = 0
        while (i < text.length) {
            var c = text.codePointAt(i); var next = i + Character.charCount(c); val from = i
            // A letter and the marks on it are one thing, so they are made regular together.
            while (next < text.length) { c = text.codePointAt(next); if (Character.getType(c).toByte() !in MARKS) break; next += Character.charCount(c) }
            for (ch in Normalizer.normalize(text.substring(from, next), Normalizer.Form.NFKC)) when {
                ch.isWhitespace() || ch == '\u200B' -> gap = true
                ch.isISOControl() -> Unit
                else -> { if (gap) { clean.add(SPACE, from, from); gap = false }; clean.pair(ch, from, next) }
            }
            i = next
        }
        val b = clean.finish(); val n = b.size; val best = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }; val back = IntArray(n + 1); val which = IntArray(n + 1); best[0] = 0.0
        for (at in 0 until n) {
            if (!first(b[at]) || best[at] == Double.NEGATIVE_INFINITY) continue
            var one = at + 1; while (one < n && !first(b[one])) one++
            var single = false; var to = one
            while (to - at <= list.longest) {
                val id = list.find(b, at, to)
                if (id >= 0 && list.type[id].toInt() == 1) { if (to == one) single = true; val s = best[at] + list.score[id]; if (s > best[to]) { best[to] = s; back[to] = at; which[to] = id } }
                if (to == n) break
                to++; while (to < n && !first(b[to])) to++
            }
            if (!single && best[at] + worst > best[one]) { best[one] = best[at] + worst; back[one] = at; which[one] = -1 }
        }
        val ends = ArrayList<Int>(); var at = n; while (at > 0) { ends += at; at = back[at] }
        val out = Row()
        for (to in ends.asReversed()) { val id = if (which[to] < 0) 3 else which[to] + 1; val from = back[to]
            if (id == 3 && out.ids.lastOrNull() == 3) out.to[out.to.lastIndex] = clean.to[to - 1] else out.add(id, clean.from[from], clean.to[to - 1]) }
        return out.done()
    }
    private var high: Char? = null
    private fun Bytes.pair(c: Char, a: Int, b: Int) { if (c.isHighSurrogate()) high = c else { add(if (c.isLowSurrogate() && high != null) "$high$c" else "$c", a, b); high = null } }
    private fun Bytes.finish() = out.toByteArray()
    private companion object { val MARKS = setOf(Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK) }
}

/** EmbeddingGemma: letters are joined, the best pair first, until nothing more fits together. */
class JoinedPieces(file: File) : Cutter {
    private val list = PieceList(file); override val start = 2; override val end = 1
    private val raw = IntArray(256) { list.find("<0x%02X>".format(it)) }
    private val fixed = (0 until list.size).filter { list.type[it].toInt() == 4 }.toSet()

    override fun cut(text: String): Tokens {
        val b = text.replace(" ", SPACE).toByteArray(); val from = ArrayList<Int>(); val to = ArrayList<Int>(); val still = ArrayList<Boolean>(); var i = 0
        while (i < b.size) {
            var end = -1; var x = i
            while (x < b.size && x - i < 48) { x++; while (x < b.size && !first(b[x])) x++; if (list.find(b, i, x) in fixed) end = x }
            val whole = end > 0; if (!whole) { end = i + 1; while (end < b.size && !first(b[end])) end++ }
            from += i; to += end; still += whole; i = end
        }
        fun join(k: Int): Float { if (k < 0 || k + 1 >= from.size || still[k] || still[k + 1]) return Float.NEGATIVE_INFINITY; val id = list.find(b, from[k], to[k + 1]); return if (id < 0 || list.type[id].toInt() !in 1..5 || list.type[id].toInt() == 3) Float.NEGATIVE_INFINITY else list.score[id] }
        val pair = ArrayList<Float>(from.size); for (k in from.indices) pair += join(k)
        while (true) {
            var top = -1; var high = Float.NEGATIVE_INFINITY
            for (k in pair.indices) if (pair[k] > high) { high = pair[k]; top = k }
            if (top < 0) break
            to[top] = to[top + 1]; from.removeAt(top + 1); to.removeAt(top + 1); still.removeAt(top + 1); pair.removeAt(top + 1)
            pair[top] = join(top); if (top > 0) pair[top - 1] = join(top - 1)
        }
        val out = Row()
        for (k in from.indices) { val id = list.find(b, from[k], to[k]); if (id >= 0) out.add(id, 0, 0) else for (x in from[k] until to[k]) out.add(raw[b[x].toInt() and 255], 0, 0) }
        return out.done()
    }
}
