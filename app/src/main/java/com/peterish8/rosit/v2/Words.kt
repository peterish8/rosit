package com.peterish8.rosit.v2

import com.peterish8.rosit.data.BucketEntity
import com.peterish8.rosit.data.MemoryRecord

/** What "call me later" meant. [at] is minutes from midnight and may run past 1440. */
data class Again(val at: Int = 0, val tomorrow: Boolean = false, val guess: Boolean = false)

private val NUMBERS = mapOf(
    "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
    "ten" to 10, "eleven" to 11, "twelve" to 12, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty five" to 45,
    "forty" to 40, "fifty" to 50,
)
private val ASKED = Regex("""\b(call|ring|phone) (me|back|again|later|after|in|at|tomorrow)\b|\b(not now|not tonight|i m busy|im busy|i am busy)\b""")

/** Reads a request to ring later out of plain speech. Null means it was simply part of the story. */
fun understand(text: String, now: Int): Again? {
    var t = " " + text.lowercase().replace(Regex("[^a-z0-9: ]"), " ").replace(Regex("\\s+"), " ").trim() + " "
    if (!ASKED.containsMatchIn(t)) return null
    if (Regex("""\btomorrow\b|\bnot tonight\b""").containsMatchIn(t)) return Again(tomorrow = true)
    NUMBERS.entries.sortedByDescending { it.key.length }.forEach { (word, n) -> t = t.replace(Regex("\\b$word\\b"), "$n") }
    t = t.replace(Regex("""\b(20|30|40|50) ([1-9])\b(?= ?min)""")) { "${it.groupValues[1].toInt() + it.groupValues[2].toInt()}" }
    fun find(pattern: String) = Regex(pattern).find(t)?.groupValues
    if (find("""\b(1|an?) and (a )?half hours?\b|\ban? hour and (a )?half\b""") != null) return Again(now + 90)
    find("""\b(\d{1,2}) and (?:a )?half hours?\b""")?.let { return Again(now + it[1].toInt() * 60 + 30) }
    if (find("""\bhalf (an? )?hour\b""") != null) return Again(now + 30)
    if (find("""\bquarter (of )?(an? )?hour\b""") != null) return Again(now + 15)
    find("""\b(\d{1,2}) ?(?:hours?|hrs?)(?: and)?(?: (\d{1,2}) ?(?:minutes?|mins?))?\b""")
        ?.let { return Again(now + it[1].toInt() * 60 + (it[2].toIntOrNull() ?: 0)) }
    find("""\b(\d{1,3}) ?(?:minutes?|mins?)\b""")?.let { return Again(now + it[1].toInt()) }
    if (find("""\ban hour\b""") != null) return Again(now + 60)
    find("""\b(?:at|by|around|after) (\d{1,2})(?:[: ](\d{2}))?\b""")?.let {
        val hour = it[1].toInt(); val minute = it[2].toIntOrNull() ?: 0
        if (hour in 1..12 && minute < 60) {
            var at = hour % 12 * 60 + minute
            while (at <= now) at += 720
            return Again(at)
        }
    }
    return Again(now + 30, guess = true)
}

fun clock(minutes: Int, half: Boolean = true): String {
    val hour = Math.floorMod(minutes / 60, 24)
    return "${if (hour % 12 == 0) 12 else hour % 12}:${"%02d".format(minutes % 60)}" + if (half) if (hour < 12) " am" else " pm" else ""
}

fun spanText(from: Int, until: Int): String {
    fun morning(m: Int) = m / 60 % 24 < 12
    return clock(from, morning(from) != morning(until)) + " to " + clock(until)
}

fun lengthText(minutes: Int): String {
    val h = minutes / 60; val m = minutes % 60
    val hours = when (h) { 0 -> ""; 1 -> "hour"; else -> "$h hours" }
    return hours + (if (h > 0 && m > 0) " and " else "") + if (m > 0) "$m minutes" else ""
}

/** Moves one edge of the nightly window; the other follows so it stays between 15 minutes and 12 hours. */
fun shiftWindow(from: Int, until: Int, start: Boolean, by: Int): Pair<Int, Int> {
    var a = from; var b = until
    if (start) { a += by; b = b.coerceIn(a + 15, a + 720) } else { b += by; a = a.coerceIn(b - 720, b - 15) }
    if (a < 0) { a += 1440; b += 1440 }
    if (a >= 1440) { a -= 1440; b -= 1440 }
    return a to b
}

data class Letter(val title: String, val body: String)

private val FILLER = Regex("""(?i)(?<![\p{L}'])(?:um+|uh+|erm|hmm+|you know|i mean)(?![\p{L}'])[,.]?\s*""")

/**
 * The letter when no writer can help. It uses only the words that were said: hesitations go, sentences
 * start with a capital, and nothing is invented.
 */
fun plainLetter(said: String, voice: Int): Letter {
    if (voice == EXACT) return Letter(ownTitle(said), said.trim())
    var text = said.replace(FILLER, "").replace(Regex("\\s+"), " ").trim()
    text = text.replace(Regex("""(?i)^(okay|ok|so|like|well)\b[, ]*((so|like|well)\b[, ]*)?"""), "").trim().ifEmpty { said.trim() }
    text = Regex("""(^|[.!?]\s+)(\p{Ll})""").replace(text) { it.groupValues[1] + it.groupValues[2].uppercase() }
        .replace(Regex("""\bi\b(?=['’ ]|$)"""), "I")
    if (text.isNotEmpty() && text.last() !in ".!?…") text += "."
    val title = ownTitle(text)
    if (voice == 0 && text.isNotEmpty() && !text.startsWith("Dear Diary", true)) {
        val first = text.substringBefore(' ')
        val keep = first == "I" || first.startsWith("I'") || first.startsWith("I’") || first.drop(1).any(Char::isUpperCase) || first !in COMMON
        text = "Dear Diary, " + if (keep) text else text.replaceFirstChar(Char::lowercase)
    }
    // A text to a friend has no full stop at the end; facts come one at a time.
    if (voice == 1) text = text.trimEnd('.').let { t -> val first = t.substringBefore(' '); if (first in COMMON) t.replaceFirstChar(Char::lowercase) else t }
    if (voice == 2) text = text.split(Regex("""(?i),?\s+(?:and then|and so|so then|but then|then)\s+|,\s+(?:and|so|but)\s+""")).joinToString(". ") { it.trim().trimEnd('.', ',').replaceFirstChar(Char::uppercase) } + if (text.isEmpty() || text.last() in "!?…") "" else "."
    return Letter(title, text)
}

/** Words that are only capital because they opened the sentence; a name such as Meera is left alone. */
private val COMMON = setOf("We", "The", "A", "An", "It", "Today", "Tonight", "This", "That", "There", "They", "She", "He", "You", "My", "Our", "When", "After", "Then", "Just", "And", "But", "In", "On", "At", "Went", "Had", "Got")

fun plainTitle(text: String): String {
    val clean = text.replace(Regex("""(?i)^dear diary,?\s*"""), "").trim()
    if (clean.isEmpty()) return ""
    val words = clean.split(Regex("""(?<=[,.!?…])\s+""")).first().trimEnd(',', '.', '…').split(' ')
    var take = words.take(6)
    while (take.size > 2 && words.size > take.size && take.last().lowercase() in WEAK) take = take.dropLast(1)
    return take.joinToString(" ").trimEnd(',', '.').replaceFirstChar(Char::uppercase)
}
private val WEAK = setOf("a", "an", "the", "and", "or", "but", "to", "of", "in", "on", "at", "for", "with", "so", "we", "i", "my", "our", "like", "just", "then", "because", "was", "were", "is", "that")

/** What was added later sits at the end of the letter's own text, behind a mark nobody types, so older versions and backups still show it as "P.S." */
private const val PS_MARK = "P.S.\u2063"
fun splitPs(text: String): Pair<String, String> { val at = text.lastIndexOf(PS_MARK); return if (at < 0) text to "" else text.take(at).trimEnd() to text.drop(at + PS_MARK.length).trim() }
fun withPs(letter: String, ps: String) = listOf(letter.trim(), if (ps.isBlank()) "" else "$PS_MARK ${ps.trim()}").filter(String::isNotEmpty).joinToString("\n\n")

/** Words that make a phrase a sentence rather than a name for it. */
private val TELLING = setOf("i", "we", "he", "she", "they", "it", "you", "me", "us", "him", "them", "was", "were", "is", "are", "am", "be", "been", "had", "have", "has", "did", "do", "does", "said", "says", "went", "got", "took", "came", "did", "not", "nobody", "there", "that", "this", "which", "who", "when", "then", "because", "if", "would", "could", "will", "can", "complained", "today", "really", "very", "just", "also", "it's", "didn't", "don't", "wasn't", "as", "up", "out", "back", "again", "all")
private val ENGLISH = setOf("the", "and", "was", "we", "i", "my", "of", "it", "with", "then", "for", "from", "to", "our", "her", "his", "this", "that", "during", "every", "after", "before", "were", "had")
private val OPENS = setOf("the", "our", "my", "her", "his", "one", "two", "three", "four", "a", "an")
private fun bare(word: String) = word.lowercase().trim { !it.isLetterOrDigit() }

/** True when the title only says again how the letter starts. */
fun echoes(title: String, body: String): Boolean {
    fun words(text: String) = text.replace(Regex("""(?i)^\s*dear diary[,.!]?\s*"""), "").split(Regex("\\s+")).map(::bare).filter(String::isNotEmpty)
    val head = words(title); val start = words(body)
    return head.size > 1 && start.size >= head.size && start.take(head.size) == head
}

/**
 * A name for the memory made of its own words: the most telling short phrase in it, not its first words.
 * Nothing is invented. Words this cannot judge, such as another script, keep [plainTitle].
 */
fun ownTitle(text: String): String {
    val clean = text.replace(Regex("""(?i)^dear diary,?\s*"""), "").trim()
    val all = clean.split(Regex("\\s+")).map(::bare)
    if (all.size < 5 || all.filter { it in ENGLISH }.toSet().size < 2) return plainTitle(clean)
    var best: List<String>? = null; var top = 1.9f
    clean.split(Regex("""[,.!?…;:]+\s*|\s+(?=(?:and|but|so|because|then|while|until|when)\s)""")).forEachIndexed { part, clause ->
        val words = clause.trim().split(Regex("\\s+")).filter { bare(it).isNotEmpty() }
        for (from in words.indices) for (size in 2..5) {
            if (from + size > words.size || part == 0 && from == 0) continue
            val take = words.subList(from, from + size); val low = take.map(::bare)
            if (low.any { it in TELLING } || low.last() in WEAK || low.last() in OPENS || low.first() in WEAK && low.first() !in OPENS) continue
            val telling = low.count { it !in WEAK && it !in OPENS }
            val score = telling * .8f + (if (low.first() in OPENS) .9f else 0f) + (if (size in 3..4) .5f else 0f) + take.drop(1).count { it.first().isUpperCase() } * .6f
            if (telling > 0 && score > top) { top = score; best = take }
        }
    }
    return best?.joinToString(" ")?.replaceFirstChar(Char::uppercase) ?: plainTitle(clean)
}

private val STOP = WEAK + setOf("days", "day", "dear", "diary", "today", "about", "there", "they", "this", "have", "had", "went", "been", "very", "from", "when", "what", "were", "them", "then", "some", "really")
private fun terms(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{M}]+")).filter { it.length > 2 && it !in STOP }.map { it.removeSuffix("s") }.toSet()

/** Which of the owner's buckets this belongs in, from their own earlier choices. Null when unsure. */
fun guessBucket(words: String, labels: List<String>, buckets: List<BucketEntity>, kept: List<MemoryRecord>): BucketEntity? {
    val mine = terms(words + " " + labels.joinToString(" "))
    if (mine.isEmpty()) return null
    return buckets.map { bucket ->
        val name = terms(bucket.name)
        val before = kept.filter { bucket.id in it.buckets }.sortedByDescending { it.eventDate }.take(20)
        val shared = before.count { m -> terms(listOfNotNull(m.title, m.story, m.body).joinToString(" ")).intersect(mine).size >= 2 }
        bucket to name.intersect(mine).size * 3 + shared.coerceAtMost(4)
    }.filter { it.second >= 2 }.maxByOrNull { it.second }?.first
}

private val PLACES = listOf(
    "Food" to setOf("Food", "Cuisine", "Cup", "Coffee", "Tableware", "Fast food", "Cake", "Lunch", "Supper", "Pho", "Pizza"),
    "Sea days" to setOf("Beach", "Sand", "Ocean", "Sea", "Surfing", "Lighthouse"),
    "On the way" to setOf("Vehicle", "Car", "Bus", "Bicycle", "Road", "Train", "Motorcycle", "Airliner", "Auto rickshaw"),
    "Celebrations" to setOf("Birthday", "Event", "Party", "Wedding", "Fireworks", "Balloon", "Christmas", "Diwali"),
    "Outside" to setOf("Mountain", "Forest", "Park", "Garden", "Flower", "Tree", "Lake", "River", "Waterfall", "Sky"),
    "Animals" to setOf("Dog", "Cat", "Bird", "Pet", "Horse", "Cattle", "Butterfly"),
)

/** A name to offer when nothing fits. It is only an offer: nothing is created until the memory is kept. */
fun newBucketName(labels: List<String>): String? = PLACES.firstOrNull { (_, seen) -> labels.any { it in seen } }?.first

private const val ciTimingProbe = 1
