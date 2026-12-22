package com.peterish8.rosit.features.meaning

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MeaningTest {
    private val shelf = listOf(Entry("tea", "The Tea Shop", listOf("Two sisters keep a shop open", "It made me call home")), Entry("sea", "Sea Letters", listOf("A sailor writes to nobody", "Lonely, but a good lonely")),
        Entry("ta", "பொன்னியின் செல்வன்", listOf("சோழர் கதை", "மிகவும் பிடித்தது")))

    @Test fun wordsFindTitlesSlipsAndTamil() {
        fun first(q: String) = Words.search(shelf, q).firstOrNull()?.id
        assertEquals("tea", first("tea shop")); assertTrue(Words.search(shelf, "tea shop").first().title)
        assertEquals("A slip of the finger", "sea", first("sialor")); assertEquals("Half a word", "tea", first("sist"))
        assertEquals("ta", first("செல்வன்")); assertEquals("ta", first("பிடித்தது"))
        assertEquals(null, first("motorcycle")); assertEquals(null, first("   ")); assertEquals(null, first("?!"))
    }
    @Test fun piecesOfAText() {
        fun cut(n: Int) = Formula.windows(Entry("x", "", listOf((1..n).joinToString(" "), ""))).map { it.split(' ').size }
        assertEquals(listOf(10), cut(10)); assertEquals(listOf(10, 6), cut(11)); assertEquals(listOf(10, 10, 7), cut(17)); assertTrue("A very long one stays quick", cut(5000).size <= 121); assertEquals("A minute or two of talking is cut as it was measured", 119, cut(600).size); assertEquals(emptyList<Int>(), cut(0))
    }
    @Test fun theSuggestionFollowsThePhone() {
        val free = 20_000_000_000
        assertEquals(Tier.Light, Meaning.suggest(3_700_000_000, false, true, 0, free)); assertEquals(Tier.Balanced, Meaning.suggest(5_600_000_000, false, true, 0, free))
        assertEquals("Much memory in an older phone", Tier.Balanced, Meaning.suggest(7_600_000_000, false, true, 31, free)); assertEquals(Tier.Best, Meaning.suggest(11_000_000_000, false, true, 34, free))
        assertEquals("Hardly any room", Tier.Light, Meaning.suggest(11_000_000_000, false, true, 34, 200_000_000)); assertEquals(Tier.Light, Meaning.suggest(11_000_000_000, true, true, 34, free))
    }

    /** The phone's code beside what was measured in docs/plans/books-search. Run with -Prosit.models=<folder>; see its README. */
    @Test fun sameAsMeasured() {
        val root = System.getProperty("rosit.models")?.let(::File); assumeTrue("The models are not on this computer", root != null)
        val ref = JSONObject(File(root, "ref.json").readText()); val formula = Formula(File("src/main/assets/meaning.bin").readBytes())
        fun JSONArray.strings() = List(length()) { getString(it) }
        fun JSONArray.ints() = IntArray(length()) { getInt(it) }
        val report = StringBuilder()
        for (m in Model.entries) {
            val cutter: Cutter = File(root, "${m.name}/${m.files.last().name}").let { when (m) { Model.Mini -> WordPieces(it); Model.Many -> LikelyPieces(it); Model.Gemma -> JoinedPieces(it) } }
            val all = ref.getJSONObject("tokens").getJSONObject(m.name); var same = 0; val wrong = ArrayList<String>()
            all.keys().forEach { text -> if (cutter.cut(text).ids.contentEquals(all.getJSONArray(text).ints())) same++ else wrong += text }
            report.append("$m tokens $same of ${all.length()} ${wrong.take(4)}\n"); println(report); assertTrue("$m cuts differently: ${wrong.take(4)}", wrong.isEmpty())
        }
        val nets = Model.entries.associateWith { Net(File(root, it.name), it) }
        try {
            for (set in ref.getJSONArray("sets").let { s -> List(s.length()) { s.getJSONObject(it) } }) {
                val books = set.getJSONArray("books").let { b -> List(b.length()) { i -> b.getJSONArray(i).strings().let { Entry("$i", it[0], it.drop(1)) } } }
                val traces = books.associate { e -> e.id to Model.entries.associateWith { m -> Trace.unpack(m.dim, formula.tell(nets.getValue(m), m, e).pack()) } }
                val asks = set.getJSONArray("asks").strings(); val right = set.getJSONArray("right").ints()
                val asked = asks.map { q -> Model.entries.associateWith { m -> formula.ask(nets.getValue(m), m, q, "a book about ") } }
                for (t in Tier.entries) {
                    val want = set.getJSONObject("top").getJSONArray(t.name); var close = 0; var top3 = 0
                    asked.forEachIndexed { i, a ->
                        val order = books.map { formula.score(t, it.id, a, traces.getValue(it.id)) }.sortedByDescending { it.score }.map { it.id.toInt() }
                        if (order.take(3).toSet() == want.getJSONArray(i).ints().toSet()) close++
                        if (right[i] in order.take(3)) top3++
                    }
                    val measured = set.getJSONObject("top3").getInt(t.name)
                    report.append("${set.getString("name")} $t right in top 3: $top3 of ${asks.size}, measured $measured, same three $close\n")
                    println(report.lines().dropLast(1).last()); assertTrue("$t ${set.getString("name")} found $top3, measured $measured", top3 >= measured - 1)
                }
                val want = set.getJSONArray("words"); asks.forEachIndexed { i, q -> assertArrayEquals("words: $q", want.getJSONArray(i).ints(), Words.search(books, q).map { it.id.toInt() }.toIntArray()) }
            }
            // Longer than a model reads at once.
            val long = Entry("long", "Long", listOf("The river keeps its own time and nobody asks it to hurry. ".repeat(60), "Slow and glad"))
            for (m in listOf(Model.Mini, Model.Many)) {
                val text = "The river keeps its own time. ".repeat(60); val net = nets.getValue(m); val a = net.sense(text, false).whole; val b = net.sense(text + "A motorcycle broke down in the desert and the engine burned. ".repeat(20), false).whole
                assertTrue("The end of a long text counts too", a.indices.sumOf { (a[it] * b[it]).toDouble() } < .99)
            }
            for (m in Model.entries) assertEquals(m.dim, formula.tell(nets.getValue(m), m, long).whole.bytes().size)
        } finally { nets.values.forEach { it.close() } }
        File(root, "report.txt").writeText(report.toString())
    }
}
