package com.peterish8.rosit.features.meaning

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

/** One thing that can be found. [parts] are the texts under its title. */
data class Entry(val id: String, val title: String, val parts: List<String>) {
    val whole: String get() = (listOf(title) + parts).filter(String::isNotBlank).joinToString(". ")
}
/** [title] is true when the words asked for are the title, or a run of its words. */
data class Hit(val id: String, val score: Double, val title: Boolean)

/** Finding by words alone: no model, nothing to download. The rules are those measured in docs/plans/books.md. */
object Words {
    internal val WORD = Regex("[\\p{L}\\p{M}\\p{N}_]+")
    internal val STOP = ("the a an and or but to of in on at for with is was were be that this it i my me who how about by from as not no one book someone something made people being your you " +
        "do which what story when he she they so um uh like").split(' ').toSet()

    fun of(text: String): List<String> = WORD.findAll(text.lowercase(Locale.ROOT)).map { it.value }.toList()
    private fun telling(text: String) = of(text).filter { it !in STOP }
    private fun String.from(i: Int) = if (i >= length) "" else substring(i)

    private fun oneEdit(a: String, b: String): Boolean {
        if (abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < min(a.length, b.length) && a[i] == b[i]) i++
        return a.from(i + 1) == b.from(i + 1) || a.from(i) == b.from(i + 1) || a.from(i + 1) == b.from(i) ||
            (a.from(i).take(2) == b.from(i).take(2).reversed() && a.from(i + 2) == b.from(i + 2))
    }
    internal fun match(q: String, w: String): Double = when {
        q == w -> 1.0
        q.length >= 3 && w.startsWith(q) -> .8
        q.length >= 5 && w.length >= 5 && q.regionMatches(0, w, 0, 5) -> .7
        q.length >= 3 && w.length >= 4 && oneEdit(q, w) -> .6
        else -> 0.0
    }

    /** Best first. Only what has at least one of the words. */
    fun search(all: List<Entry>, query: String): List<Hit> {
        val asked = telling(query).ifEmpty { of(query) }.toSet(); val phrase = of(query).joinToString(" ")
        if (asked.isEmpty()) return emptyList()
        val titles = all.map { telling(it.title).toSet() }; val bodies = all.map { e -> telling(e.parts.joinToString(" ")).toSet() }
        val score = DoubleArray(all.size)
        for (q in asked) {
            val hit = all.indices.map { i -> (titles[i].maxOfOrNull { match(q, it) } ?: 0.0) to (bodies[i].maxOfOrNull { match(q, it) } ?: 0.0) }
            val n = hit.count { it.first > 0 || it.second > 0 }; if (n == 0) continue
            val rare = ln(1 + all.size.toDouble() / n)
            hit.forEachIndexed { i, (t, b) -> score[i] += rare * maxOf(3 * t, b) }
        }
        return all.mapIndexed { i, e ->
            val name = of(e.title).joinToString(" "); val named = " $phrase " in " $name "
            Hit(e.id, score[i] + if (named) 1000.0 * phrase.length / name.length else 0.0, named)
        }.filter { it.score > 0 }.sortedByDescending { it.score }
    }
}
