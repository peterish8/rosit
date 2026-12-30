package com.peterish8.rosit.v2

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.positionInRoot
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/** Where one photo sits. [f] is 1 when it fills the top of the screen, [d] is how long it waits. [list] scrolls it, and it fades above [top]. */
data class Pose(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float, val o: Float = 1f, val a: Float = 0f, val z: Int = 5, val f: Float = 0f,
    val d: Float = 0f, val pace: Float = 0f, val list: String? = null, val top: Float = 0f)
data class Line(val x: Float, val y: Float, val s: Float, val w: Float, val o: Float = 1f, val d: Float = 0f, val list: String? = null)

/** One photo for as long as it is on screen. It is never swapped for a copy: it travels. */
@Stable class Sprite(val key: String, m: Motion) {
    var model by mutableStateOf<Any?>(null)
    var tint by mutableIntStateOf(DEFAULT_TINT)
    var z by mutableIntStateOf(4)
    /** Large enough on screen to be worth decoding large. */
    var big by mutableStateOf(false)
    /** Seen at half the width of the screen, many at once. */
    var mid by mutableStateOf(false)
    var spoken = false
    /** What is on screen now, and what it is fading from. */
    var picture by mutableStateOf<Picture?>(null); var before: Picture? = null; var shownModel: Any? = null
    /** What could not be opened, so nobody waits for it. */
    var failed by mutableStateOf<Any?>(null)
    /** How far the photo that is fading out had drifted, and its frost. */
    var was = 0f; var softBefore: Picture? = null
    private var softOf: Picture? = null; private var softened: Picture? = null
    /** The same photo, small enough that enlarging it makes it frost. */
    fun soft(): Picture? { val now = picture ?: return null; if (softOf !== now) { softOf = now; softened = runCatching { Picture(soften(now.bitmap)) }.getOrNull() }; return softened }
    var list: String? = null; var top = 0f
    var pose: Pose? = null
    val x = m.spring("px_$key"); val y = m.spring("py_$key"); val w = m.spring("pw_$key"); val h = m.spring("ph_$key")
    val r = m.spring("pr_$key"); val a = m.spring("pa_$key"); val o = m.spring("po_$key"); val f = m.spring("pf_$key")
}
internal fun soften(b: android.graphics.Bitmap): android.graphics.Bitmap {
    val plain = if (b.config == android.graphics.Bitmap.Config.HARDWARE) b.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else b
    var w = plain.width; var h = plain.height; var now = plain
    while (minOf(w, h) > 32) { w = maxOf(1, w / 2); h = maxOf(1, h / 2); now = android.graphics.Bitmap.createScaledBitmap(now, w, h, true) }
    return now
}
@Stable class Name(val key: String, m: Motion) {
    var text by mutableStateOf("")
    var room by mutableFloatStateOf(300f)
    var list: String? = null; var line: Line? = null
    var layout by mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null)
    val x = m.spring("tx_$key"); val y = m.spring("ty_$key"); val s = m.spring("ts_$key"); val o = m.spring("to_$key")
}
/** One piece of a screen that comes and goes with it. */
@Stable class Kid(val i: Int, val letter: Boolean, var on: (Stage) -> Boolean, m: Motion, id: String) { val u = m.spring("u$id"); var shown by mutableStateOf(false) }

data class Cta(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float, val o: Float)
private data class Sheet(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float, val o: Float)
private data class Set(val wy: Float = 0f, val light: Light = Light(sun = 524f), val gold: Float = 0f, val day: Float = 0f, val sheet: Sheet, val color: Color = Color(11, 5, 9),
    val nav: Float = 0f, val act: Float = 0f, val cta: Cta, val player: Float = 340f, val plays: Float = 0f, val ring: Float = 0f, val scrim: Float = 0f)

/** What the card to share is made of, and where every piece of it goes. */
data class CardPiece(val x: Float, val y: Float, val o: Float, val s: Float = 0f, val w: Float = 0f, val n: Int = 1)
data class CardPlan(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float, val o: Float, val color: Color, val ink: Color, val soft: Color, val sky: Int,
    val photo: Pose, val title: CardPiece, val words: CardPiece, val date: CardPiece)

/** A saved story's small set of photos placed by the same stage as memories and buckets. */
internal data class StoryStageCard(val id: String, val title: String, val count: Int, val photos: List<Mem>)

val NIGHT_SHEET = Color(7, 10, 30)
val WHITE_INK = Color(0xFF2A0A22)
val NIGHT_INK = Color(0xFF0C1A4A)
val LISTS = setOf("journal", "stories", "suggested", "findsettings", "drafts", "search", "bin", "backup", "edit", "shared", "privacy", "words", "opening", "bucketnew", "bucketedit", "join", "meaning", "hearing")
/** From one row of books, or of photos being added, to the next. */
const val SHELF_ROW = 198f
const val MAKE_ROW = 106f
/** Two pages a conversation opens over itself: a shared copy, and the search page to choose a memory from. */
const val GUEST = "guest"
const val CHOOSE = "choose"
/** The memories chosen together, where a route would name one. */
const val MANY = "many"
/** How long a photo stays before the next one fades in, and how long the reel waits after a touch. */
internal const val STAY = 5.5f
internal const val REST = 15.0
private val CREATE = setOf("pick", "cam", "how", "talk", "write", "read", "file", "add", "call")
private val HOURS = arrayOf<Float?>(null, 7f, 12.4f, 18f, 21.5f)
/** The hour chosen in Settings, or none when the light follows the clock. */
internal fun hourOf(prefs: V2Prefs): Float? = HOURS.getOrNull(prefs.light) ?: if (prefs.light < 0) prefs.hour else null

/**
 * The whole app as one place. [place] says where everything belongs on the screen that is open now, and the springs carry it there.
 * Units are those of the design: 390 across, and as tall as the phone is.
 */
@Stable class Stage(val a: AppModel, val c: CreateModel, val m: Motion = Motion()) {
    /* ---------- the phone ---------- */
    var h by mutableFloatStateOf(844f); private set
    /** What the phone adds to, or takes from, the height the design was drawn at. */
    val dy get() = h - 844f
    /** Room under the stage for the phone's own buttons; sheets and photos still reach the edge. */
    var foot by mutableFloatStateOf(0f)
    /** The letter keeps its words; the photo gives way on a short phone. */
    val ly get() = if (dy > 0) dy else dy * .75f

    /* ---------- where we are ---------- */
    var s by mutableStateOf(""); private set
    var id by mutableStateOf<String?>(null); private set
    /** The memory whose letter was last open; it stays while its screen leaves. */
    var last by mutableStateOf<String?>(null); private set
    private var lockState by mutableStateOf(false)
    /** Advances synchronously on every transition, including lock/unlock before an async callback resumes. */
    var lockEpoch: Long = 0; private set
    var locked: Boolean
        get() = lockState
        set(value) {
            if (lockState != value) {
                lockState = value
                lockEpoch++
            }
        }
    var month by mutableStateOf(YearMonth.now())
    var day by mutableStateOf<LocalDate?>(null)
    var journalFocus by mutableStateOf<String?>(null)
    var nth by mutableIntStateOf(0)
    /** The day was chosen by a finger, so what is made next belongs to it. */
    var picked by mutableStateOf(false)
    /** The day whose date is being held, with the button to add to it. */
    var adding by mutableStateOf<LocalDate?>(null)
    /** The date everything fell into, and whether something was started from there, so nothing comes back out behind it. */
    private var core = 0f to 0f
    var gone = false; private set
    /** The box is open, or still closing. */
    var boxed by mutableStateOf(false); private set
    /** While a date is held the other dates go into it, the near ones first. Gives where a point is now, and how big and clear it is. */
    fun drawn(x: Float, y: Float, to: FloatArray): FloatArray {
        val a = (m["ad"] / .62f).coerceIn(0f, 1f); if (a <= 0f || s != "days") { to[0] = x; to[1] = y; to[2] = 1f; to[3] = 1f; return to }
        val dx = x - core.first; val dy = y - core.second; val far = (hypot(dx, dy) / 480f).coerceIn(0f, 1f)
        val u = (a * 1.45f - far * .45f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; val left = 1 - u
        to[0] = core.first + dx * left; to[1] = core.second + dy * left; to[2] = 1 - .6f * u; to[3] = 1 - u; return to
    }
    /** The photo on the card below the calendar, which stays where it is. */
    fun onCard(key: String) = key == today?.key()
    /** How far the box has opened out of that date. */
    fun opened() = ((m["ad"] - .42f) / .58f).coerceAtLeast(0f)
    /** Memories chosen together inside a bucket. */
    var selecting by mutableStateOf(false)
    var select by mutableStateOf<kotlin.collections.Set<String>>(emptySet())
    /** Filing: the memory stays where it is and is kept in more buckets as well. */
    var also by mutableStateOf(false)
    var pins by mutableStateOf<List<String>>(emptyList())
    var view by mutableStateOf(false); private set
    /** Stage-owned story photos share the same moving memory sprites used elsewhere. */
    internal var storyCards by mutableStateOf<List<StoryStageCard>>(emptyList())
    internal val storyCardTops = mutableStateMapOf<String, Float>()
    internal var storyFocus by mutableStateOf<Mem?>(null)
    internal var storySlidePhoto by mutableStateOf<java.io.File?>(null)
    internal var storyDetail by mutableStateOf(false)
    internal var storyPlayer by mutableStateOf(false)
    internal var storyEditing by mutableStateOf(false)
    var storyMode by mutableIntStateOf(0)
        private set
    fun storyLook(mode: Int) { storyMode = mode.coerceIn(0, 2); m.to("story_open", if (storyMode == 1) 1f else 0f, 6.2f) }
    var menu by mutableStateOf(false)
    /** What the glass is now, how tall it wants to be, and how often it has been opened. */
    var panel by mutableStateOf(MENU); private set
    private var glass by mutableFloatStateOf(224f)
    var shown by mutableIntStateOf(0); private set
    fun show(what: String, tall: Float) { if (!menu) { shown++; m.jump("mw", if (what in WIDES) 358f else 220f); m.jump("mh", tall) }; panel = what; glass = tall; menu = true }
    /* ---------- what a conversation opens ---------- */
    /** Someone's shared copy on the letter page. It is never in the library, and its files are gone when it closes. */
    var guest by mutableStateOf<Mem?>(null); private set
    /** Where it is in the conversation: its photo starts there and goes back there. */
    var origin by mutableStateOf<Pose?>(null)
    /** What a tap on a row of the search page does while a conversation is choosing a memory. */
    var choosing by mutableStateOf<(Mem) -> Unit>({})
    /** One question on the app's own sheet, over whatever is open. */
    var ask by mutableStateOf<Ask?>(null)
    /** What the glass over a conversation holds, and the button it grows from. */
    var options by mutableStateOf<Options?>(null); private set
    /** The conversation is there, under the page it opened. */
    val aside get() = s != "shared" && "shared" in a.stack
    /** Where the stage begins on a screen wider than it, in pixels. */
    var edge = 0f
    fun where(it: androidx.compose.ui.layout.LayoutCoordinates, r: Float) =
        it.positionInRoot().let { p -> Pose((p.x - edge) / density, p.y / density, it.size.width / density, it.size.height / density, r) }
    /** A shared copy comes in, with the photo already on screen travelling from its place. */
    fun welcome(next: Mem, from: Pose?, seen: android.graphics.Bitmap?) {
        guest = next; origin = from
        if (from != null && seen != null) sprite(next.key()).let { p -> p.picture = Picture(seen); p.shownModel = seen; from(p, from) }
        a.go("$GUEST/${next.id}")
    }
    /** More of it arrived, or it changed. */
    fun fill(next: Mem) { if (guest?.id == next.id) guest = next }
    fun farewell(id: String) { if (guest?.id == id) { guest = null; origin = null } }
    fun offer(at: Pose, rows: List<Item>) { options = Options(at, rows); show(MENU, tallOf(rows.size)) }
    fun askFirst(title: String, text: String, yes: String?, no: String = "Cancel", red: Boolean = false, run: () -> Unit = {}) {
        ask = Ask(title, text, yes, no, red, close = { ask = null }, run = { ask = null; run() })
    }

    /** Asking once more before a memory goes to the bin. */
    var sure by mutableStateOf(false)
    var look by mutableIntStateOf(0)
    var tab by mutableIntStateOf(0)
    var square by mutableStateOf(false)
    var keepPhoto by mutableStateOf(true); var keepTitle by mutableStateOf(true); var keepWords by mutableStateOf(true); var keepDate by mutableStateOf(true)
    var sent by mutableStateOf(false)
    var solo by mutableStateOf(false)
    /** Which photo or video in the open memory is showing. */
    var frame by mutableIntStateOf(0)
    val reelIndex get() = open?.reelItems?.let { if (it.isEmpty()) 0 else frame.coerceIn(0, it.lastIndex) } ?: 0
    /** The photo that was just taken, still where the camera was. */
    var snap by mutableStateOf<String?>(null)
    var pin by mutableIntStateOf(0)
    var dawn by mutableStateOf(false)
    /** The photo of each picked item, by the key the grid knows it by. */
    var roll by mutableStateOf<List<Shot>>(emptyList())
    var chosen by mutableStateOf<List<String>>(emptyList())
    var hold by mutableStateOf(false)
    var again by mutableStateOf<Again?>(null)

    var prefs = V2Prefs()
    var still = false
    /** Gives the hand a small tick, if the owner likes that. */
    var feel: (Touch) -> Unit = {}
    /** The hour under a finger on the sky, or none. */
    var dragging by mutableStateOf<Float?>(null)
    val energy get() = prefs.movement
    val live get() = if (still) 0f else min(1.7f, prefs.movement * 2)
    var clock: () -> Float = { LocalTime.now().toSecondOfDay() / 3600f }
    var voice = 0f; private set
    var beat = 0f; private set
    var speaking = 0f
    /** Nothing of the sky can be seen, so none of it is drawn. */
    var covered = false; private set
    /** A conversation is open: the shared page steps aside for the sky and the sea of this hour. */
    var chatting by mutableStateOf(false)
    /** The time of day chosen for the conversation on screen, or none to keep the app's own. */
    var chatSky by mutableStateOf<Int?>(null)

    val sprites = mutableStateListOf<Sprite>()
    val names = mutableStateListOf<Name>()
    private val kids = LinkedHashMap<String, Kid>()
    private val leaving = ArrayList<Kid>()
    val scrolls = mutableStateMapOf<String, ScrollState>()
    var density = 1f
    /** Where the small photo sits inside the sentence on the home screen. */
    var pill by mutableStateOf<Pose?>(null)
    var ripple: Triple<Float, Float, Double>? = null; private set

    fun scroll(name: String) = scrolls.getOrPut(name) { ScrollState(0) }
    fun offset(list: String?) = if (list == null) 0f else (scrolls[list]?.value ?: 0) / density
    fun kid(id: String, i: Int, letter: Boolean, on: (Stage) -> Boolean): Kid = kids.getOrPut(id) {
        Kid(i, letter, on, m, id)
    }
    fun ripple(x: Float, y: Float) { ripple = Triple(x, y, m.trip) }

    /* ---------- what there is to show ---------- */
    val lib get() = a.library
    fun mem(id: String?): Mem? = if (id == null) null else guest?.takeIf { it.id == id } ?: lib.memories.firstOrNull { it.id == id } ?: lib.trash.firstOrNull { it.id == id }
    var recordingIndex by mutableIntStateOf(0)
    val open: Mem? get() = mem(last)?.let { memory ->
        val selected = memory.recordings.getOrNull(recordingIndex)
        if (selected == null || selected == memory.voice) memory else memory.copy(voice = selected)
    }
    fun pinned() = pins.mapNotNull { id -> lib.memories.firstOrNull { it.id == id } }
    /** The memory someone swiped to in the sentence of Home. Without one it is the memory of today. */
    var say by mutableStateOf<String?>(null)
    /** What the sentence of Home is about. The time in it is worked out here, so it is right every day and nothing is written again. */
    fun saying(): Look? = say?.let { id -> lib.rotation.firstOrNull { it.id == id } }?.takeIf { it.id != lib.look?.memory?.id }?.let { Look(it, agoText(it.day, LocalDate.now()), false) } ?: lib.look
    /** Its photo in the sentence. A memory that also has a place below or among the pins gets a second, small one. */
    private fun sayKey(m: Mem) = if (m.id != lib.look?.memory?.id && (m.id in pins || lately().any { it.id == m.id })) "say:${m.id}" else m.key()
    private var saidAt = -1.0
    fun sayDrag(by: Float) { if (m.trip - saidAt > .3) m.jump("dx", (m["dx"] + by * if (lib.rotation.size > 1) .8f else .18f).coerceIn(-150f, 150f)) }
    fun sayEnd(speed: Float) { if (m.trip - saidAt <= .3) return; val at = m["dx"]; if (abs(at) > 40 || abs(speed) > 500 && at * speed > 0) sayNext(if (at < 0) 1 else -1) else m.to("dx", 0f, 10f, .5f) }
    /** The sentence goes the way it was pushed and the next one comes in from the other side, a little too far, and settles. 1 is on to an older memory. */
    fun sayNext(by: Int) {
        val all = lib.rotation; if (all.size < 2 && lib.look != null || all.isEmpty() || m.trip - saidAt <= .3) return
        saidAt = m.trip; m.to("dx", -130f * by, 17f)
        m.later(.13) { if (s == "home" && lib.rotation.isNotEmpty()) {
            val now = lib.rotation; val at = now.indexOfFirst { it.id == saying()?.memory?.id }
            saying()?.memory?.let { old -> sprites.firstOrNull { it.key == sayKey(old) }?.let { m.set(it.o, 0f) } }
            feel(Touch.Tick); pill = null; say = now[if (at < 0) (if (by > 0) 0 else now.size - 1) else (at + by).mod(now.size)].id
            m.jump("dx", 110f * by); m.to("dx", 0f, 9f, .5f)
        } }
    }
    /** The newest memories that are not already higher up on Home. */
    val recentTop get() = 498f
    val recentHeight get() = (h - 104f - recentTop).coerceAtLeast(68f)
    fun lately() = lib.memories.filter { it.id != lib.look?.memory?.id && it.id !in pins }.take(20)
    /** Where the sentence of Home begins: pinned memories sit above it. */
    fun sayTop() = if (pinned().isEmpty()) 126f else 164f
    fun pinAt(n: Int) = 24f + 62 * n
    fun together() = lib.memories.filter { it.id in select }
    /** The cover comes first, then the newest. */
    fun faces(b: com.peterish8.rosit.data.BucketEntity) = of(b.id).filter { it.face.isNotEmpty() }.let { all -> val first = b.coverAssetId?.let { c -> all.firstOrNull { m -> m.record.assets.any { it.id == c } } }; if (first == null) all else listOf(first) + (all - first) }

    /** All memories side by side in two columns, straight, each next one under the shorter column. */
    private var bricksOf: List<Mem>? = null; private var bricks = emptyList<FloatArray>(); private var bricksEnd = 0f
    fun wall(): List<FloatArray> {
        if (bricksOf !== lib.memories) {
            val ends = floatArrayOf(WALL, WALL)
            bricks = lib.memories.map { m -> val c = if (ends[0] <= ends[1]) 0 else 1; val tall = if (m.face.isEmpty()) 152f else BRICKS[Math.floorMod(m.id.hashCode(), BRICKS.size)]
                floatArrayOf(16f + 183 * c, ends[c], 175f, tall).also { ends[c] += tall + 8 } }
            bricksOf = lib.memories; bricksEnd = max(ends[0], ends[1])
        }
        return bricks
    }
    fun wallEnd(): Float { wall(); return bricksEnd }
    fun inMonth() = lib.memories.filter { it.id !in lib.journals && YearMonth.from(it.at) == month }
    fun onDay(d: LocalDate?) = if (d == null) emptyList() else lib.memories.filter { it.id !in lib.journals && it.day == d }.sortedBy { it.at }
    val today: Mem? get() = onDay(day).let { if (it.isEmpty()) null else it[nth % it.size] }
    fun of(bucket: String?) = lib.memories.filter { m -> m.buckets.any { it.id == bucket } }
    fun weeks() = (month.atDay(1).dayOfWeek.value - 1 + month.lengthOfMonth() + 6) / 7
    fun weekStep() = min(if (weeks() > 5) 50f else 56f, ((255f + dy) / max(1, weeks() - 1)).coerceAtLeast(44f))
    fun cell(d: LocalDate): Pair<Float, Float> { val n = d.dayOfMonth - 1 + month.atDay(1).dayOfWeek.value - 1; return 45f + 50 * (n % 7) to 213f + weekStep() * (n / 7) }
    fun tile(j: Int): FloatArray { val p = TILES[j % 4]; return floatArrayOf(p[0], p[1] + 486f * (j / 4), p[2], p[3]) }
    fun gridAt(j: Int) = 24f + (j % 3) * 116 to 146f + (j / 3) * 146
    fun hourSpot(m: Mem): Pair<Float, Float> {
        val t = m.at.hour + m.at.minute / 60f; val from = 301f * h / 844; val to = 699f * h / 844
        return 48f + (m.at.dayOfMonth - 1) / 30f * 290 to from + ((if (t < 5) t + 24 else t) - 6).coerceIn(0f, 18.6f) / 18 * (to - from)
    }

    /* ---------- moving between screens ---------- */
    private fun night(m: Mem?) = m != null && (m.at.hour >= 19 || m.at.hour < 5)

    /** Called for every route the app model is on. */
    val chooseWords get() = s == "how" || (s == "pick" && chosen.isEmpty() && c.state.videos.isEmpty() &&
        !c.state.call && "read" !in a.stack)
    /** The clip that is open over the screen, if one is. */
    var showing by mutableStateOf<Showing?>(null)

    fun route(route: String) {
        val head = when (route.substringBefore('/')) { "memory", GUEST -> "letter"; CHOOSE -> "search"; "days" -> "days"; "nightly" -> "calltime"; "pin", "screenshots" -> "privacy"; else -> route.substringBefore('/') }
        val next = if (locked) "lock" else head
        val key = route.substringAfter('/', "").ifEmpty { null }
        if (next == s && key == id) return
        // What a finger already moved stays where it is seen, and travels on from there.
        val hd = m["hd"]
        if (hd != 0f && s == "home" && next == "all") { m.shift(m.spring("shy"), hd); sprites.forEach { p -> m.shift(p.y, nudgeY(p) - hd * .5f) }; names.forEach { m.shift(it.y, hd) } }
        if (hd != 0f && s == "all" && next != "all") sprites.forEach { p -> if (p.list == "all") m.shift(p.y, hd * .5f) }
        if (next != s) { gone = adding != null; if (gone) sprites.forEach { if (it.key != today?.key()) m.set(it.o, 0f) }; adding = null; m.to("dx", 0f, 12f); if (next == "home" && s == "all") m.jump("hd", 0f) else m.to("hd", 0f, 9f, 1f, if (next == "all") .3f else 0f) }
        if (next == "file") { if (s != "file") also = false } else if (next != "bucket" || s == "bucket" && key != id) { selecting = false; select = emptySet() } else if (!selecting) select = emptySet()
        if (next !in setOf("days", "file", "letter")) picked = false
        if (s == "read" || s == "letter") tale.clear(keepSaved = true)
        if (next != s || key != id) { showing = null; recordingIndex = 0; storyLook(0) }
        if (next != s) { view = false; menu = false; sure = false; ask = null; hold = false; pulled = false; m.cancel() }
        if (next == "letter") { if (last != key || s != "share") { frame = 0; drift = 0f; touched = -REST; reelPaused = false }; last = key; read = 0f; glideTo = null; m.jump("rs", 0f) }
        // Back in the conversation it is the cover again, as on its card.
        if (next == "shared" && s == "letter") { touch(); frame = 0 }
        if (next == "share") { last = key; m.jump("gs", 1f); m.jump("gx", 0f); m.jump("gr", 0f); sent = false; tab = 0 } else solo = false
        if (next != "cam") { snap?.let { sprite(it).big = false }; snap = null }
        if (next == "days" && day == null) lib.memories.firstOrNull()?.let { month = YearMonth.from(it.at); day = it.day; nth = max(0, onDay(it.day).indexOf(it)) }
        s = next; id = key
    }
    /** The camera's photo starts exactly where the camera was looking. */
    fun snap(shot: Shot) { snap = shot.key; sprite(shot.key).let { p -> p.model = shot.model; from(p, Pose(8f, 96f, 374f, 468f + dy, 38f)) } }
    private fun from(p: Sprite, at: Pose) { p.big = true; m.set(p.x, at.x); m.set(p.y, at.y); m.set(p.w, at.w); m.set(p.h, at.h); m.set(p.r, at.r); m.set(p.a, 0f); m.set(p.o, 1f) }
    fun landed(shot: Shot) { if (snap == shot.key) snap = null; sprite(shot.key).big = false }
    /** Everything the places depend on, so the screen is placed again when any of it changes. */
    fun wants(): Int { var n = page; for (x in arrayOf<Any?>(s, id, last, locked, month, day, nth, menu, panel, glass, sure, look, tab, square, keepPhoto, keepTitle, keepWords, keepDate, sent, solo, frame, snap, pin, dawn, roll, chosen, hold, pill, offered, found, keypad, adding, selecting, select, also, pins, say, reveal, tucked, chatting, chatSky, guest, origin, storyCards, storyCardTops, storyFocus, storySlidePhoto, storyDetail, storyPlayer, storyEditing, storyMode, prefs.books, a.shelf.shown, a.shelf.books, a.shelf.making, a.shelf.face, h, c.state.call, tale.open, showing, c.state.videos.size)) n = n * 31 + x.hashCode(); n = n * 31 + System.identityHashCode(a.library); return n }
    init { a.unvisit(); m.jump("mw", 220f); m.jump("mh", 224f); m.jump("gs", 1f); m.jump("zm", 1f); for (k in listOf("sg", "gx", "gr", "zx", "zy", "vw", "sc", "mn", "ho", "hz", "flash", "seg", "tb", "sho", "nav", "bo", "po", "ring", "wdo", "dto", "glow", "after", "rs", "bk", "face", "cut", "tl")) m.jump(k, 0f) }
    /** Locking: whatever was on screen is gone at once, not faded. */
    fun wipe() {
        showing = null
        journalFocus = null
        sprites.forEach { p -> SPRITE.forEach { m.forget(it + p.key) } }; sprites.clear()
        names.forEach { n -> NAME.forEach { m.forget(it + n.key) } }; names.clear()
        kids.values.forEach { m.set(it.u, 0f); it.shown = false }; leaving.clear()
        roll = emptyList(); chosen = emptyList(); s = ""; dawn = false; pin = 0; glideTo = null; chatting = false; guest = null; origin = null; ask = null; options = null; menu = false
        storyCards = emptyList(); storyCardTops.clear(); storyFocus = null; storySlidePhoto = null; storyDetail = false; storyPlayer = false; storyEditing = false; storyMode = 0; m.jump("story_open", 0f)
        listOf("sho", "nav", "bo", "po", "ring", "wdo", "dto", "vw", "mn", "face", "cut", "tl", "chat", "aside", "cl").forEach { m.jump(it, 0f) }; caller = null; tale.clear(); say = null; pill = null
    }

    /** Only what is near the screen of a long list is held. */
    private var page by mutableIntStateOf(0)
    /* ---------- books ---------- */
    /** The round button beside the bar is out. */
    var reveal by mutableStateOf(false)
    /** The other side of the bar is out. */
    var tucked by mutableStateOf(false)
    val shelfTop = 214f
    fun shelfAt(i: Int) = (36f + 110 * (i % 3)) to (shelfTop + SHELF_ROW * (i / 3))
    fun makePose(i: Int) = Pose(36f + 82 * (i % 4), 136f + MAKE_ROW * (i / 4), 72f, 96f, 18f, d = .03f * i, list = "bookedit", top = 126f)
    /** An open book: one large photo, the others small beside it. Touch one and they change places. */
    fun bookPose(i: Int, n: Int): Pose { val k = a.shelf.face.coerceIn(0, max(0, n - 1)); if (i == k) return Pose(36f, 126f, 186f, 250f, 24f, z = 7, list = "book", top = 116f)
        val j = if (i < k) i else i - 1; return Pose(238f + 62 * (j % 2), 126f + 85 * (j / 2), 54f, 76f, 14f, z = 6, d = .04f * j, list = "book", top = 116f) }
    private fun shelved(out: LinkedHashMap<String, Pose>) {
        fun put(b: Book, f: com.peterish8.rosit.data.BookFileEntity, pose: Pose) { val key = b.key(f); if (out.putIfAbsent(key, pose) == null) sprite(key).model = b.file(f) }
        when (s) {
            "books" -> a.shelf.shown.forEachIndexed { i, b -> val (x, y) = shelfAt(i); if (near(y)) { val pose = Pose(x, y, 98f, 134f, 18f, d = min(.3f, .03f * i), list = "books", top = 206f); val f = b.photos.firstOrNull(); if (f != null) put(b, f, pose) else out["k:${b.id}"] = pose.also { sprite("k:${b.id}").model = null } } }
            "book" -> a.shelf.book(id)?.let { b -> b.photos.forEachIndexed { i, f -> put(b, f, bookPose(i, b.photos.size)) } }
            "bookedit" -> a.shelf.making?.let { b -> b.photos.forEachIndexed { i, f -> put(b, f, makePose(i)) } }
        }
    }
    fun near(y: Float) = y > (page - 1) * 700f && y < (page + 2) * 700f + h

    private fun sprite(key: String) = sprites.firstOrNull { it.key == key } ?: Sprite(key, m).also { sprites += it }
    private fun name(key: String) = names.firstOrNull { it.key == key } ?: Name(key, m).also { names += it }
    private fun Mem.key() = "m:$id"

    /** Every photo this screen shows, and where. */
    private fun poses(): LinkedHashMap<String, Pose> {
        val out = LinkedHashMap<String, Pose>()
        fun put(e: Mem, pose: Pose) { if (out.putIfAbsent(e.key(), pose) == null) sprite(e.key()).let {
            val slide = e.reelItems.getOrNull(if (e.id == last) reelIndex else 0)
            it.model = when (slide) {
                is MemorySlide.Photo -> slide.file
                is MemorySlide.Video -> slide.clip.still ?: e.face.firstOrNull()
                null -> e.face.firstOrNull()
            }
            it.tint = e.tint; it.spoken = e.voice != null
        } }
        when (s) {
            "home" -> {
                val top = pinned()
                saying()?.memory?.let { val at = (pill ?: return@let).let { p -> p.copy(y = p.y + sayTop(), r = 18f, z = 6) }; val k = sayKey(it); if (k == it.key()) put(it, at) else { out[k] = at; sprite(k).let { p -> p.model = it.face.firstOrNull(); p.tint = it.tint } } }
                top.forEachIndexed { n, e -> val at = Pose(pinAt(n), 102f, 52f, 52f, 18f, z = 6, d = .03f * n)
                    // The memory Home is talking about already has its photo in the sentence, so its pin is a second, small one.
                    if (e.key() in out) { val k = "pin:${e.id}"; out[k] = at; sprite(k).let { it.model = e.face.firstOrNull(); it.tint = e.tint } } else put(e, at) }
                lately().forEachIndexed { n, e -> put(e, Pose(24f, recentTop + 4f + 68 * n, 52f, 60f, 16f, d = .05f * n, list = "home")) }
            }
            "all" -> wall().forEachIndexed { j, p -> if (near(p[1])) put(lib.memories[j], Pose(p[0], p[1], p[2], p[3], 26f, z = 5, d = min(.24f, .025f * j), list = "all")) }
            "letter" -> open?.let { if (it.reelItems.isEmpty()) put(it, Pose(0f, -480f, 390f, 470f, 92f, 0f, f = 1f, z = 7)) else put(it, Pose(0f, 0f, 390f, 470f + ly, 92f, f = 1f, z = 7)) }
            "share" -> open?.let { put(it, card().photo) }
            "days" -> {
                today?.let { put(it, Pose(30f, 510f + dy, 146f, 186f, 20f, z = 9)) }
                inMonth().asReversed().groupBy { it.day }.forEach { (d, all) -> if (d != day) (all.firstOrNull { it.face.isNotEmpty() } ?: return@forEach).let { e -> val (x, y) = cell(d); put(e, Pose(x - 22, y - 22, 44f, 44f, 22f, d = .018f * d.dayOfMonth)) } }
            }
            "buckets" -> lib.buckets.forEachIndexed { n, b -> if (near(202f + 104 * n)) faces(b).filter { it.key() !in out }.take(2).forEachIndexed { j, e ->
                put(e, Pose(260f + 42 * j, 202f + 104 * n, 64f, 80f, 18f, a = if (j == 1) 4f else -4f, z = 5 + j, d = min(.4f, .05f * n + .03f * j), list = "buckets", top = 196f)) } }
            "bucket" -> of(id).forEachIndexed { j, e -> val p = tile(j); val q = if (e.id in select) 7f else 0f; if (near(p[1])) put(e, Pose(p[0] + q, p[1] + q, p[2] - 2 * q, p[3] - 2 * q, 28f, z = 6, d = min(.3f, .06f * j), list = "bucket")) }
            "stories" -> if (!storyDetail) {
                storyCards.forEachIndexed { n, card -> storyCardTops[card.id]?.let { y -> card.photos.take(2).forEachIndexed { j, e ->
                    val key = "story:${card.id}:${e.id}"
                    out[key] = Pose(260f + 42 * j, y, 64f, 80f, 18f, a = if (j == 1) 4f else -4f, z = 5 + j, d = min(.4f, .05f * n + .03f * j), top = y - 6f)
                    sprite(key).let { it.model = e.face.firstOrNull(); it.tint = e.tint; it.spoken = e.voice != null }
                } } }
            } else if (storyPlayer) {
                storyFocus?.takeIf { it.face.isNotEmpty() }?.let { e ->
                    put(e, Pose(0f, 0f, 390f, 470f + ly, 92f, f = 1f, z = 8))
                    storySlidePhoto?.let { sprite(e.key()).model = it }
                }
            }
            "month" -> inMonth().filter { it.face.isNotEmpty() }.forEachIndexed { i, e -> val (x, y) = hourSpot(e); put(e, Pose(x - 24, y - 24, 48f, 48f, 24f, d = min(.5f, .03f * i))) }
            "shared" -> guest?.takeIf { it.face.isNotEmpty() }?.let { e -> origin?.let { put(e, it.copy(z = 9)) } }
            in LISTS, "file" -> if (s != "file" || id != null) {
                if (s == "file") mem(id)?.takeIf { it.face.isNotEmpty() }?.let { put(it, Pose(40f, 128f, 124f, 100f, 24f, z = 9, d = .12f)) }
                if (s == "file" && id == MANY) together().filter { it.face.isNotEmpty() }.take(4).let { all -> all.forEachIndexed { n, e -> put(e, Pose(40 + n * min(112f, 186f / max(1, all.size - 1)), 128f, 124f, 100f, 24f, z = 9 - n, d = .1f + .05f * n)) } }
                val rows = when (s) { "bin" -> lib.trash; "search" -> found; else -> emptyList() }
                rows.forEachIndexed { n, e -> if (near(rowTop(s) + 76f * n)) put(e, Pose(36f, 0f + rowTop(s) + 76 * n, 52f, 60f, 16f, d = min(.3f, .03f * n), list = s, top = if (s == "search") 254f else 150f)) }
                if (s == "drafts") lib.drafts.forEachIndexed { n, d -> if (near(rowTop(s) + 76f * n)) { val k = "d:${d.draft.id}"; out[k] = Pose(36f, rowTop(s) + 76 * n, 52f, 60f, 16f, d = min(.3f, .03f * n), list = s, top = 150f); sprite(k).let { it.model = d.photo; it.spoken = d.draft.media.any { x -> x.mimeType.startsWith("audio/") } } } }
            }
        }
        if (s in CREATE) making(out)
        shelved(out)
        return out
    }
    var found by mutableStateOf<List<Mem>>(emptyList())
    fun rowTop(s: String) = if (s == "search") 268f else 146f

    private fun making(out: LinkedHashMap<String, Pose>) {
        fun put(e: Shot, pose: Pose) { out[e.key] = pose; sprite(e.key).model = e.model }
        val by = roll.associateBy { it.key }
        when (s) {
            "pick" -> roll.forEachIndexed { i, e -> val (x, y) = gridAt(i + 2); if (!near(y)) return@forEachIndexed; val q = if (e.key in chosen) 4f else 0f; put(e, Pose(x + q, y + q, 110 - 2 * q, 138 - 2 * q, 22f, d = min(.4f, .022f * i), list = "pick", top = 140f)) }
            "cam" -> {
                // Each instant drops onto the little pile in the corner, so the next one can be taken.
                chosen.mapNotNull { by[it] }.filter { it.key != snap }.takeLast(3).forEachIndexed { n, e -> put(e, Pose(24f + n * 14, 667f + dy, 54f, 54f, 17f, z = 5 + n)) }
                by[snap]?.let { put(it, Pose(8f, 96f, 374f, 468f + dy, 38f, z = 9)) }
            }
            "add" -> (chosen.firstNotNullOfOrNull { by[it] } ?: offered?.let { by[it] })?.let { e -> val on = e.key in chosen; put(e, if (on) Pose(34f, 214f, 152f, 194f, 28f, z = 6, d = .1f) else Pose(30f, 210f, 160f, 202f, 28f, z = 6, d = .1f)) }
            else -> {
                val all = chosen.mapNotNull { by[it] }; val alone = all.size == 1
                all.take(4).forEachIndexed { q, e ->
                    val side = if (alone) -.5f else if (q % 2 == 1) 1f else -1f; val n = min(q, 3)
                    when (s) {
                        "how", "talk" -> { val w = if (alone) 156f else 142f; val h = if (alone) 192f else 178f; put(e, Pose(195 + (if (alone) 0f else side * 62) - w / 2, 92f + n * 7, w, h, 28f, a = side * 5, z = 8 - n, d = .06f * n)) }
                        "write" -> put(e, Pose(175f, 586f, 40f, 50f, 20f, 0f, side * 16, 5, d = .25f + .14f * n, pace = 3.6f))
                        "read", "file" -> put(e, Pose(40 + n * min(112f, 186f / max(1, min(4, all.size) - 1)), 128f + (n % 2) * 6, 124f, 154f, 24f, a = side * 4, z = 9 - n, d = .12f + .08f * n))
                    }
                }
            }
        }
    }
    /** The latest photo of today, offered after the nightly call. */
    var offered by mutableStateOf<String?>(null)

    /** Where a photo goes when the next screen has no place for it. */
    private fun leave(p: Sprite, hero: Sprite?): Pose {
        val c = p.pose ?: return Pose(p.x.x, p.y.x, 52f, 60f, 20f, 0f, z = 4)
        val y = c.y - if (c.list != null) offset(c.list) else 0f; val gone = c.copy(y = y, o = 0f, z = 4, f = 0f, d = 0f, list = null, pace = 0f)
        if (c.o == 0f) return gone
        return when (s) {
            "letter" -> { val me = hero?.pose ?: return gone; val ny = y - (me.y - offset(me.list)); val nx = c.x - me.x; gone.copy(x = c.x + sign(nx) * 50, y = y + if (ny >= 0) 70 else -50) }
            "bucket" -> gone.copy(y = y + 60)
            "write" -> gone.copy(y = y - 24)
            // Back in its card, which lies over it by now.
            "shared" -> if (p.key == "m:$last" && last?.startsWith(GUEST) == true) gone else gone.copy(y = y + 70)
            "home" -> gone.copy(x = 24f, y = 760f + dy, w = 52f, h = 60f)
            "days" -> if (side != 0f && was == "days") gone.copy(x = c.x - side * 90) else gone.copy(x = 100f, y = 900f + dy, w = 52f, h = 60f)
            else -> gone.copy(y = y + 70)
        }
    }

    private fun lines(): LinkedHashMap<String, Line> {
        val out = LinkedHashMap<String, Line>()
        fun put(e: Mem, l: Line) { if (out.putIfAbsent(e.key(), l) == null) name(e.key()).text = e.title }
        when (s) {
            "home" -> lately().forEachIndexed { n, e -> put(e, Line(90f, recentTop + 10f + 68 * n, 18f, 276f, d = .05f * n, list = "home")) }
            "letter" -> open?.let { put(it, Line(24f, 402f + ly, 34f, 342f)) }
            "share" -> open?.let { val t = card().title; put(it, Line(t.x, t.y, t.s, t.w, t.o)) }
            "days" -> today?.let { put(it, Line(192f, 541f + dy, 18.5f, 168f)) }
            "bin", "search" -> (if (s == "bin") lib.trash else found).forEachIndexed { n, e -> if (near(rowTop(s) + 76f * n)) put(e, Line(102f, rowTop(s) + 6 + 76 * n, 18f, 250f, d = min(.3f, .03f * n), list = s)) }
        }
        return out
    }

    fun card(): CardPlan = cardPlan(if (solo) -1 else look, square, keepPhoto, keepTitle, keepWords, keepDate, Color(open?.tint ?: DEFAULT_TINT), sent, open?.photos?.isNotEmpty() == true, dy / 2)

    private fun now(y: Float, lift: Float, mid: Boolean = false) = lightAt(m["hr"], y, lift, mid)
    private fun set(): Set {
        val d = dy; val e = open
        val off = Sheet(0f, 880f + d, 390f, 420f, 36f, 1f); val plus = Cta(163f, 756f + d, 64f, 56f, 28f, 1f); val wide = Cta(24f, 744f + d, 342f, 64f, 32f, 1f)
        val nightSky = Light(dusk = 0f, night = 1f, sun = 740f); val calls = Light(dusk = 0f, night = 1f, sun = 780f)
        val base = Set(sheet = off, cta = plus.copy(o = 0f)); val big = Sheet(12f, 100f, 366f, 720f + d, 36f, 1f)
        val low = Sheet(16f, 880f + d, 358f, 214f, 32f, 0f)
        return when (s) {
            "lock" -> if (dawn) base.copy(light = now(470f, 0f), wy = -170f) else base.copy(light = now(662f - pin * 20, 0f), wy = -220f, cta = if (keypad) base.cta else wide)
            "home" -> base.copy(light = now(500f, 52f), sheet = Sheet(0f, 440f, 390f, 460f + d, 36f, 1f), nav = 1f, cta = plus, player = if (pinned().isEmpty()) 340f else 376f, plays = if (saying()?.memory?.voice != null) 1f else 0f)
            "all" -> base.copy(light = now(500f, 52f), wy = 160f, scrim = .3f, sheet = Sheet(0f, 900f + d, 390f, 460f + d, 36f, 1f), nav = 1f, cta = plus)
            "letter" -> base.copy(sheet = Sheet(0f, 404f + ly, 390f, 500f + d - ly, 36f, 1f), color = Color(e?.tint ?: DEFAULT_TINT), player = 748f + d, plays = if (e?.voice != null) 1f else 0f, wy = -70f, light = if (night(e)) Light(dusk = 0f, night = 1f, sun = 524f) else Light(sun = 524f))
            "days" -> base.copy(wy = 112f, light = nightSky, sheet = Sheet(16f, 496f + d, 358f, 214f, 32f, if (day != null && YearMonth.from(day) == month) 1f else 0f), color = Color(4, 7, 26), nav = 1f, act = 1f, cta = plus, ring = if (adding == null && day != null && YearMonth.from(day) == month) 1f else 0f)
            "buckets" -> base.copy(wy = 60f, light = nightSky, sheet = low.copy(y = 870f + d), color = Color(4, 7, 26), nav = 1f, act = 1f, cta = plus)
            "bucket" -> base.copy(wy = 200f, light = Light(dusk = .4f, sun = 560f), gold = 1f, sheet = low, nav = if (selecting) 0f else 1f, act = 1f, cta = if (selecting) plus.copy(o = 0f) else plus)
            "month" -> base.copy(wy = 240f, light = nightSky.copy(sun = 700f), day = 1f, sheet = low, color = Color(4, 7, 26), nav = 1f, act = 1f, cta = plus)
            "pick" -> base.copy(light = if (c.state.call) calls.copy(moon = 594f) else now(590f, 0f), cta = if (chooseWords) Cta(204f, 744f + d, 162f, 64f, 32f, 1f) else wide)
            "cam" -> base.copy(light = now(620f, 0f), wy = 40f, scrim = 1f, cta = Cta(157f, 656f + d, 76f, 76f, 38f, 1f))
            "call" -> base.copy(light = calls.copy(moon = 190f), cta = Cta(239f, 660f + d, 76f, 76f, 38f, 1f))
            "how", "talk" -> base.copy(light = now(516f, 0f, true), cta = if (hold || s == "how") Cta(204f, 744f + d, 162f, 64f, 32f, 1f) else Cta(100f, 744f + d, 266f, 64f, 32f, 1f))
            "calltime" -> base.copy(wy = 40f, light = calls.copy(sun = 760f, moon = 628f), cta = wide)
            "share" -> { val q = card(); base.copy(light = now(600f, 40f), wy = -140f, scrim = .42f, sheet = Sheet(q.x, q.y, q.w, q.h, q.r, q.o), color = q.color, cta = if (sent || solo) Cta(163f, 744f + d, 64f, 64f, 32f, if (sent) 1f else 0f) else wide) }
            "settings" -> base.copy(light = now(606f, 122f), wy = -260f, sheet = Sheet(0f, 424f, 390f, 460f + d, 36f, 1f))
            "later" -> base.copy(light = calls.copy(moon = 606f), cta = wide)
            "ring" -> base.copy(light = calls.copy(moon = 372f), cta = Cta(153f, 664f + d, 84f, 84f, 42f, 1f))
            "add" -> base.copy(light = calls.copy(moon = 594f), cta = wide)
            "stories" -> if (!storyDetail) base.copy(wy = 60f, light = nightSky, sheet = low.copy(y = 870f + d), color = Color(4, 7, 26), nav = if (storyEditing) 0f else 1f, act = 1f, cta = if (storyEditing) plus.copy(o = 0f) else plus)
                else if (storyPlayer) base.copy(wy = -120f, light = Light(dusk = .4f, sun = 560f), gold = 1f, sheet = Sheet(0f, 404f + ly, 390f, 500f + d - ly, 36f, 1f), color = Color(storyFocus?.tint ?: DEFAULT_TINT), cta = plus.copy(o = 0f))
                else base.copy(wy = 200f, light = Light(dusk = .4f, sun = 560f), gold = 1f, sheet = low, cta = plus.copy(o = 0f))
            "books" -> base.copy(light = nightSky, sheet = big, color = NIGHT_SHEET, cta = plus)
            "book" -> base.copy(light = nightSky, sheet = big, color = NIGHT_SHEET, cta = wide)
            "bookedit" -> base.copy(light = nightSky, sheet = big, color = NIGHT_SHEET, cta = wide)
            "update" -> base.copy(light = nightSky, sheet = big, color = NIGHT_SHEET, cta = wide)
            "file" -> base.copy(light = nightSky, sheet = big, color = NIGHT_SHEET, cta = if (also) wide else Cta(195f, 860f + d, 2f, 2f, 1f, 0f))
            "bucketnew" -> base.copy(light = nightSky, sheet = big.copy(y = 116f, h = 704f + d), color = NIGHT_SHEET, cta = wide)
            "write" -> base.copy(light = nightSky.copy(sun = 716f), cta = Cta(175f, 640f, 40f, 6f, 3f, 0f))
            "read" -> base.copy(light = nightSky, sheet = big, color = NIGHT_SHEET, cta = Cta(150f, 744f + d, 212f, 60f, 30f, 1f))
            "edit", "bucketedit" -> base.copy(light = nightSky, sheet = big.copy(y = 116f, h = 704f + d), color = NIGHT_SHEET, cta = Cta(150f, 744f + d, 212f, 60f, 30f, 1f))
            "privacy" -> base.copy(light = now(662f - pin * 30, 0f), wy = -220f)
            "shared" -> if (chatting) base.copy(light = now(470f, 40f), wy = -150f, sheet = low.copy(y = 900f + d), color = NIGHT_SHEET)
                else base.copy(light = nightSky, sheet = big.copy(y = 116f, h = 760f + d), color = NIGHT_SHEET)
            else -> base.copy(light = nightSky, sheet = big.copy(y = 116f, h = 760f + d), color = NIGHT_SHEET)
        }
    }
    /** Telling the same words another way. */
    val tale = Retell(m)
    /** The photo that takes the moon's place on a call, if one was chosen. */
    var caller by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    /** The lock asks for the Rosit PIN, not for a finger or the phone's own code. */
    var keypad by mutableStateOf(true)

    private var was = ""
    private var from: String? = null
    /** Puts everything where it belongs now. Safe to call as often as anything changes. */
    fun place(first: Boolean = false) {
        if (s.isEmpty()) return
        val calmBefore = m.calm; if (first) m.calm = true
        if (!m.knows("hr")) m.jump("hr", hour())
        val same = was == s; val q = set(); val slow = if (s == "write") 2.6f else if (dawn) 3f else 4f; val l = q.light; val set = s == "settings"
        m.to("wy", q.wy, if (dawn) 2.6f else 5.2f)
        m.to("moon", l.moon, if (s == "ring") 2.7f else if (s == "write") 2.4f else 3.6f)
        m.to("moonx", l.moonx, if (set) 9f else 3.4f); m.to("sunx", l.sunx, if (set) 9f else 3.4f)
        m.to("sun", l.sun, if (set) 9f else if (s == "write") 2.1f else if (s == "lock") 5f else 3.4f)
        m.to("dusk", l.dusk, slow); m.to("night", l.night, slow); m.to("dawn", l.dawn, slow); m.to("noon", l.noon, slow); m.to("day", q.day, slow); m.to("gold", q.gold, slow)
        m.to("glow", l.glow, slow); m.to("after", l.after, slow); m.to("scrim", q.scrim, 8f)
        m.to("lowt", if (s == "lock" || s == "privacy") 1f else if (set || s == "shared" && chatting) .62f else 0f, 4f); m.to("chat", if (s == "shared" && chatting) 1f else 0f, 6f); m.to("aside", if (aside) 1f else 0f, if (aside) 26f else 10f, 1f, if (aside) 0f else .12f); m.to("mr", if (s == "ring") 1f else 0f, 6f)
        m.to("cl", if (showing != null) 1f else 0f, if (showing != null) 9f else 24f)
        m.to("face", if (s == "ring" || s == "call") 1f else 0f, 8f); m.to("cut", if (s == "call") 1f else 0f, 8f)
        val sharing = s == "share"; val plan = if (sharing) card() else null
        m.to("csky", if (plan?.sky == 1) 1f else 0f, 8f); m.to("cnight", if (plan?.sky == 2) 1f else 0f, 8f)
        if (plan != null) {
            val fresh = m["sg"] < .05f
            for ((n, o) in listOf("wd" to plan.words, "dt" to plan.date)) {
                if (fresh) { m.jump(n + "x", o.x); m.jump(n + "y", o.y + 30); m.jump(n + "o", 0f) }
                m.to(n + "x", o.x, 7.4f); m.to(n + "y", o.y, 7.4f); m.to(n + "o", o.o, if (o.o > 0) 7f else 14f, 1f, if (fresh) .22f else 0f)
            }
        } else { m.to("wdo", 0f, 16f); m.to("dto", 0f, 16f) }
        m.to("sg", if (sharing) 1f else 0f, 7f); m.to("tb", tab.toFloat(), 9f, .85f)
        val sh = q.sheet
        m.to("shx", sh.x, 7.4f); m.to("shy", sh.y, 7.4f); m.to("shw", sh.w, 7.4f); m.to("shh", sh.h, 7.4f); m.to("shr", sh.r, 7.4f); m.to("sho", sh.o, 12f)
        m.to("sc0", q.color.red, 7f); m.to("sc1", q.color.green, 7f); m.to("sc2", q.color.blue, 7f)
        val b = q.cta
        m.to("bx", b.x, 8.6f, .86f); m.to("by", b.y, 8.6f, .86f); m.to("bw", b.w, 8.6f, .86f); m.to("bh", b.h, 8.6f, .86f); m.to("br", b.r, 8.6f, .86f); m.to("bo", b.o, if (b.o > 0) 11f else 22f, .86f)
        m.to("nav", q.nav, 9f, 1f, if (q.nav > 0 && m["nav"] < .5f) .12f else 0f); m.to("act", q.act, 9f, .9f); m.to("bk", if (q.nav <= 0) 0f else if (reveal && prefs.books) 1f else if (tucked && prefs.beside) -1f else 0f, 8f, .46f)
        m.to("pl", q.player, 8.6f); m.to("po", q.plays, 9f, 1f, if (q.plays > 0 && m["po"] < .5f) .18f else 0f)
        m.to("ring", q.ring, if (q.ring > 0) 10f else 24f)
        day?.takeIf { YearMonth.from(it) == month }?.let { val (x, y) = cell(it); m.to("rx", x, 11f, .85f); m.to("ry", y, 11f, .85f) }
        m.to("seg", if (s == "buckets") 1f else 0f, 11f, .9f)
        val low = chooseWords || s == "talk" || s == "call"; m.to("tl", if (tale.open && s == "letter") 1f else 0f, 7f)
        m.to("ho", if (low) 1f else 0f, if (low) 7f else 16f); m.to("hz", if (chooseWords || hold && low) 1f else 0f, 8f, .82f)
        adding?.let { if (s == "days") core = cell(it) }
        m.to("ad", if (s == "days" && adding != null) 1f else 0f, if (adding != null) 4.6f else 6f)
        if (s != "letter") { m.to("vw", 0f, 6.5f); m.to("sc", 0f, 6.5f) }
        m.to("story_open", if (s == "stories" && storyDetail && storyPlayer && storyMode == 1) 1f else 0f, 6.2f)
        m.to("mw", if (panel in WIDES) 358f else 220f, 11f, .86f); m.to("mh", glass, 11f, .86f)
        m.to("mn", if ((s == "letter" || s == "shared") && menu) 1f else 0f, if (menu) 9f else if (s == "letter" || s == "shared") 13f else 24f, if (menu) .82f else 1f)
        placePhotos(same); placeNames(same)
        for (k in kids.values) show(k, k.on(this), was)
        from = if (s == "letter") last else null; side = 0f
        was = s
        if (first) m.calm = calmBefore
    }

    /** Pieces also come and go inside a screen, when what they are about does. */
    fun show(k: Kid, on: Boolean, before: String = was) {
        if (s.isEmpty()) return
        if (on) k.shown = true else if (k.shown && k !in leaving) leaving += k
        m.to(k.u, if (on) 1f else 0f, if (on) 8.5f else 24f, 1f, if (on) (if (s == "letter") .32f else if (s == "file" || before == "file") .04f else .2f) + k.i * .05f else 0f)
    }

    private var flight = emptyList<Sprite>()
    private fun placePhotos(same: Boolean) {
        val want = poses(); val hero = open?.let { e -> sprites.firstOrNull { it.key == e.key() } }
        val wait = if (from != null && s != "letter" && s != "share") .34f else 0f
        // Home's photos fly to the first places in the grid and become the phone's photos on the way.
        if (s != "pick") flight = emptyList() else if (was == "home") flight = sprites.filter { it.o.x > .5f && it.pose?.let { at -> at.y < h - 94 } == true }.sortedBy { it.y.x }
        for (p in sprites.toList()) {
            val asked = want[p.key]; val slot = flight.indexOf(p)
            val q = asked ?: if (slot >= 0) gridAt(slot + 2).let { (x, y) -> Pose(x, y, 110f, 138f, 22f, o = 0f, z = 5) } else leave(p, hero)
            val d = if (same) 0f else q.d
            val big = q.f > 0 || s == "cam"; val w = if (q.pace > 0) q.pace else if (big) 6.6f else 8.2f; val z = if (big) .94f else .86f
            // A list that scrolls carries its photos; leaving it, they start from where they are seen.
            if (p.list != q.list) { m.shift(p.y, offset(q.list) - offset(p.list)); p.list = q.list }
            p.top = q.top
            if (p.o.x < .02f && q.o > 0) { m.set(p.x, q.x); m.set(p.y, q.y + if (side != 0f) 0 else 34); m.set(p.w, q.w); m.set(p.h, q.h); m.set(p.r, q.r); m.set(p.a, q.a)
                if (flight.isNotEmpty()) flight.getOrNull(roll.indexOfFirst { it.key == p.key })?.let { f -> m.set(p.x, f.x.x); m.set(p.y, f.y.x); m.set(p.w, f.w.x); m.set(p.h, f.h.x); m.set(p.r, f.r.x) }
            }
            m.to(p.x, q.x, w * .9f, z, d); m.to(p.y, q.y, w * 1.1f, z, d); m.to(p.w, q.w, w * .96f, z, d); m.to(p.h, q.h, w * .96f, z, d); m.to(p.r, q.r, w * 1.35f, z, d); m.to(p.a, q.a, w, z, d)
            m.to(p.o, q.o, if (q.o > 0) 9f else if (s == "write") 5f else 11f, 1f, if (q.o > 0) d + (if (p.o.x < .3f && p.key != from?.let { "m:$it" }) wait else 0f) else if (s == "write") .9f else 0f)
            m.to(p.f, q.f, 7f)
            p.mid = s == "all"; if (!p.mid && (q.w > 170 || q.f > 0)) p.big = true
            p.z = q.z; p.pose = q
        }
    }
    private fun placeNames(same: Boolean) {
        val want = lines(); val wait = if (from != null && s != "letter" && s != "share") .34f else 0f
        for (n in names.toList()) {
            val asked = want[n.key]; val old = n.line
            val q = asked ?: (old?.copy(x = old.x - side * 90, y = old.y - offset(old.list) + if (old.o > 0 && side == 0f) 14 else 0, o = 0f, d = 0f, list = null) ?: Line(90f, 700f, 18f, 276f, 0f))
            val d = if (same) 0f else q.d
            if (n.list != q.list) { m.shift(n.y, offset(q.list) - offset(n.list)); n.list = q.list }
            if (n.o.x < .02f && q.o > 0) { m.set(n.x, q.x); m.set(n.y, q.y + if (side != 0f) 0 else 14); m.set(n.s, q.s) }
            m.to(n.x, q.x, 7.4f, 1f, d); m.to(n.y, q.y, 7.4f, 1f, d); m.to(n.s, q.s, 7.4f, 1f, d)
            m.to(n.o, q.o, if (q.o > 0) 9f else 22f, 1f, d + if (q.o > 0 && n.key != from?.let { "m:$it" }) wait else 0f)
            if (asked != null) n.room = q.w * 34 / q.s
            n.line = q
        }
    }
    /** The photo and title of what was just kept become the memory's own, so they fly on instead of blinking. */
    fun adopt(shot: String?, memory: String) {
        val to = "m:$memory"
        sprites.firstOrNull { it.key == shot }?.let { old ->
            val p = sprite(to); m.set(p.x, old.x.x); m.set(p.y, old.y.x); m.set(p.w, old.w.x); m.set(p.h, old.h.x); m.set(p.r, old.r.x); m.set(p.a, old.a.x); m.set(p.o, old.o.x); p.model = old.model; p.pose = old.pose
            SPRITE.forEach { m.forget(it + old.key) }; sprites.remove(old)
        }
        name(to).let { n -> m.set(n.x, 36f); m.set(n.y, 304f); m.set(n.s, 33f); m.set(n.o, 1f) }
    }

    /* ---------- the light follows the clock ---------- */
    fun hour() = dragging ?: chatSky?.takeIf { s == "shared" && chatting }?.let { HOURS.getOrNull(it) ?: clock() } ?: hourOf(prefs) ?: clock()
    /** Time runs like a time-lapse: any change of hour passes through everything in between. */
    private fun flow() {
        if (!m.knows("hr") || s.isEmpty()) return
        val hr = m["hr"]; var d = (((hour() - hr) % 24) + 24) % 24; if (d > 17) d -= 24
        if (abs(d) < .0005f) return
        val clocked = (s in CLOCKED || s == "shared" && chatting) && !(s == "pick" && c.state.call) && !(s == "talk" && c.state.call)
        m.to("hr", hr + d, if (dragging != null) 7f else 1.35f)
        if (clocked) set().light.let { l -> m.to("dusk", l.dusk, 9f); m.to("dawn", l.dawn, 9f); m.to("noon", l.noon, 9f); m.to("night", l.night, 9f); m.to("glow", l.glow, 9f); m.to("after", l.after, 9f); m.to("sun", l.sun, 9f); m.to("sunx", l.sunx, 9f); m.to("moon", l.moon, 9f); m.to("moonx", l.moonx, 9f) }
    }

    fun step(dt: Float) {
        flow()
        m.step(dt)
        play(dt)
        voice += (speaking - voice) * .08f
        val b = if (s == "ring") max(0f, wave(m.t, 7.2)) * (if (m.t % 2.6 < .87) 1 else 0) else 0f
        beat += (b - beat) * .16f
        // The video sheet fades out after showing is cleared. Keep the waves
        // through every translucent frame, including a reversal mid-transition.
        covered = m["cl"] >= 1f || m["scrim"] > .995f || s == "letter" && (m["shy"] - m["sc"] * 528 < 4 || (open?.face?.isNotEmpty() == true && m["po_m:$last"] > .995f && m["pw_m:$last"] > 389f && m["shw"] > 389f)) && m["sho"] > .995f
        if (leaving.isNotEmpty()) leaving.removeAll { k -> if (k.u.goal > 0) true else if (k.u.x < .01f) { k.shown = false; true } else false }
        // What has faded out is let go, with its picture.
        if (sprites.any { it.o.goal == 0f && it.o.x < .004f }) sprites.filter { it.o.goal == 0f && it.o.x < .004f }.forEach { p -> sprites.remove(p); SPRITE.forEach { m.forget(it + p.key) } }
        if (names.any { it.o.goal == 0f && it.o.x < .004f }) names.filter { it.o.goal == 0f && it.o.x < .004f }.forEach { n -> names.remove(n); NAME.forEach { m.forget(it + n.key) } }
        ripple?.let { if (m.trip - it.third > 1.4) ripple = null }
        val list = when (s) { "stories" -> if (storyDetail) "story" else "stories"; "bucket", "buckets", "pick", "all", "books" -> s; in LISTS -> s; else -> null }
        val at = if (list == null) 0 else (offset(list) / 700).toInt(); if (page != at) page = at
        reading()
        val box = adding != null || m["ad"] > .01f; if (boxed != box) boxed = box
    }
    fun size(height: Float, below: Float = 0f) { foot = below; if (abs(height - h) > .5f) { h = height; pill = null; place(true) } }

    /* ---------- a finger on Home, and on the card of a day ---------- */
    /** Home's panel follows the finger down; the wall of memories follows it at half the pace, back to Home. */
    fun nudgeY(p: Sprite) = if (s == "home") { if ((p.pose?.y ?: 0f) > 480f) m["hd"] else 0f } else if (s == "all" && p.list == "all") m["hd"] * .5f else 0f
    private fun onMove(key: String) = m["dx"] != 0f && (s == "days" && key == today?.key() || s == "home" && saying()?.memory?.let { sayKey(it) } == key)
    fun nudgeX(key: String) = if (onMove(key)) m["dx"] else 0f
    /** The memory of a day under a finger fades as it goes, photo, name and words together. */
    fun passing(key: String) = if (onMove(key)) (1 - abs(m["dx"]) / 130f).coerceIn(0f, 1f) else 1f
    val canPull get() = showing == null && (s == "home" && lib.memories.isNotEmpty() || s == "all" && offset("all") <= 0f)
    fun pull(by: Float) { m.jump("hd", (m["hd"] + by).coerceIn(0f, 420f)) }
    /** Let go: far enough or fast enough goes there, anything else springs back. [speed] is units a second. */
    fun letGo(speed: Float) { val go = m["hd"] > 90 && speed > -200 || m["hd"] > 24 && speed > 600; if (!go) m.to("hd", 0f, 9f) else if (s == "home") a.go("all") else a.back() }

    /** Which way the memories of a day are going: 1 is on to the next, -1 back. */
    private var side = 0f
    fun slide(by: Float) { m.jump("dx", (m["dx"] + by * if (onDay(day).size > 1) .7f else .18f).coerceIn(-150f, 150f)) }
    fun slideEnd(turn: Boolean) { val at = m["dx"]; if (turn && abs(at) > 30 && onDay(day).size > 1) nextOfDay(if (at < 0) 1 else -1) else m.to("dx", 0f, 11f, .86f) }
    /** The old memory goes on the way it was pushed, and the next one comes in from the other side. */
    fun nextOfDay(by: Int) {
        val all = onDay(day); if (all.size < 2) return
        val key = today?.key(); val at = m["dx"]
        sprites.firstOrNull { it.key == key }?.let { m.shift(it.x, at) }; names.firstOrNull { it.key == key }?.let { m.shift(it.x, at) }
        feel(Touch.Tick); nth = (nth + by).mod(all.size); side = by.toFloat()
        m.jump("dx", side * 90); m.to("dx", 0f, 9f, .9f)
    }

    /* ---------- the reel: several photos drift in slowly and fade into each other until someone takes over ---------- */
    /** Seconds the photo on screen has been drifting. Stops where it is while a person is in charge. */
    var drift = 0f; private set
    var held = false
    private var touched = -REST
    var reelPaused by mutableStateOf(false)
        private set
    fun toggleReel() {
        reelPaused = !reelPaused
        if (!reelPaused) touched = m.t - REST
    }
    val reel get() = open?.let { it.reelItems.size > 1 } == true
    /** Someone moved the reel themselves: it waits, then goes on from the item they stopped at. */
    fun touch() { touched = m.t }
    fun turn(by: Int) { val n = open?.reelItems?.size ?: 0; if (n > 1) { touch(); frame = (reelIndex + by).mod(n) } }
    fun photoIndex(at: Int = reelIndex): Int = open?.reelItems?.take(at.coerceAtLeast(0))?.count { it is MemorySlide.Photo } ?: 0
    /** The next photo is ready to be seen. Slow when the reel turns it, at any pace; quick under a finger. */
    fun swapped(p: Sprite) {
        val mix = "mix_${p.key}"
        if (p.before == null || m[mix] > .5f) { p.before = p.picture; p.softBefore = p.soft(); p.was = if (p.key == "m:$last") drift else 0f }
        if (p.key == "m:$last") drift = 0f
        m.jump(mix, 0f); m.to(mix, 1f, if (m.t - touched < REST) 7f else 2.6f / m.pace)
    }
    private fun play(dt: Float) {
        if (s != "letter" || still || reelPaused || held || pulled || menu || sure || read > 4 || !reel || m.t - touched < REST) return
        if (abs(m["zm"] - 1) > .01f && m.spring("zm").goal != 1f) { val w = 2.2f / m.pace; m.to("zm", 1f, w); m.to("zx", 0f, w); m.to("zy", 0f, w) }
        val p = sprites.firstOrNull { it.key == "m:$last" } ?: return; if (p.picture == null) return
        val all = open!!.reelItems
        if (all.getOrNull(reelIndex) is MemorySlide.Video) return
        drift += dt
        // A photo that can not be read is passed over instead of stopping the reel.
        val here = (all.getOrNull(reelIndex) as? MemorySlide.Photo)?.file == p.shownModel
        if (drift > STAY && here || drift > STAY * 2) { if (!here) drift = STAY / 2; frame = (reelIndex + 1).mod(all.size) }
    }

    /* ---------- long letters: 0 is at rest, 290 is the whole page ---------- */
    var read = 0f; private set
    var pageHeight = 0f
    var long by mutableStateOf(false)
    /** Any letter with words under a photo can be pulled up to the whole page, however short it is. */
    var opens by mutableStateOf(false)
    var pulled = false
    private var glideTo: Float? = null
    /** One pull does one thing: the photo opens only when the letter was already at rest as the finger came down. */
    private var rested = true
    fun grab() { rested = read <= 1f }
    private fun reading() {
        if (s != "letter") return
        glideTo?.let { g -> read = m["rs"]; if (abs(read - g) < .5f) { read = g; glideTo = null } }
        val now = if (open?.reelItems?.isEmpty() == true) 1f else (read / 290f).coerceIn(0f, 1f)
        if (m["sc"] != now) m.jump("sc", now)
    }
    fun glide(y: Float) { m.jump("rs", read); m.to("rs", y, 6.5f); glideTo = y }
    /** A finger on the letter. Positive is down. Gives back what it did not use. */
    fun drag(by: Float) {
        glideTo = null; val bare = open?.reelItems?.isEmpty() == true
        if (by > 0) { val up = min(by, read); read -= up; if (by - up > 0 && !bare && rested && read <= 0f) { pulled = true; m.jump("vw", min(1f, m["vw"] + (by - up) / 340)) } }
        else { val back = if (pulled) min(-by, m["vw"] * 340) else 0f; if (back > 0) m.jump("vw", max(0f, m["vw"] - back / 340)); if (opens) read = min(max(read, limit()), read + -by - back) }
    }
    fun limit() = max(290f, pageHeight + 290 - (738 + dy))
    /** Let go: the photo opens, the page settles, or the words run on. [speed] is units a second, down is positive. */
    fun release(speed: Float): Float {
        if (pulled) { pulled = false; look(m["vw"] > .22f || speed > 350); return 0f }
        if (!opens || open?.reelItems?.isEmpty() == true) return if (long) speed else 0f
        val go = read - speed * .26f
        if (read < 290) { glide(if (speed < -150 || speed <= 150 && read > 145) max(290f, min(limit(), go)) else 0f); return 0f }
        if (go < 290) { glide(if (go < 100) 0f else 290f); return 0f }
        return speed
    }
    fun look(on: Boolean) {
        pulled = false
        if (on && open?.reelItems?.isEmpty() == true) { m.to("vw", 0f, 9f); return }
        view = on; menu = false; m.to("vw", if (on) 1f else 0f, 6.2f); m.to("zm", 1f, 7f); m.to("zx", 0f, 7f); m.to("zy", 0f, 7f) }

    companion object {
        private val SPRITE = listOf("px_", "py_", "pw_", "ph_", "pr_", "pa_", "po_", "pf_"); private val NAME = listOf("tx_", "ty_", "ts_", "to_")
        private val CLOCKED = setOf("lock", "home", "pick", "cam", "how", "talk", "share", "settings", "privacy")
        private const val WALL = 126f
        internal val BRICKS = floatArrayOf(224f, 178f, 206f, 258f, 190f)
        private val TILES = arrayOf(floatArrayOf(20f, 262f, 206f, 276f), floatArrayOf(236f, 262f, 134f, 184f), floatArrayOf(236f, 456f, 134f, 184f), floatArrayOf(20f, 548f, 206f, 178f))
    }
}

/** A photo that can go into a memory: from the phone's own gallery, or already in the draft. */
data class Shot(val key: String, val model: Any)

/** The memory itself becomes the card: one place decides where every piece sits, whatever is kept. Look −1 is the photo alone. */
fun cardPlan(look: Int, square: Boolean, photo: Boolean, title: Boolean, words: Boolean, date: Boolean, tint: Color, sent: Boolean = false, hasPhoto: Boolean = true, down: Float = 0f): CardPlan {
    val up = (if (sent) -760f else 0f) + down
    if (look < 0) { val none = CardPiece(80f, 400f, 0f, 21f, 200f, 3); return CardPlan(60f, 176 + up, 270f, 336f, 34f, 0f, tint, Color.White, Color.White, 0, Pose(60f, 176 + up, 270f, 336f, 34f, z = 7), none, none, none) }
    val pic = photo && hasPhoto
    val w = if (square) 300f else 252f; val h = if (square) 300f else 408f; val x = (390 - w) / 2; val y = if (square) 172f else 114f; val p = 20f
    val ts = if (square) 24.5f else 21f; val th = if (square) 32f else 28f
    val color = when (look) { 2 -> Color(58, 28, 70); 3 -> Color(247, 244, 241); 4 -> Color(16, 24, 66); else -> tint }
    val ink = if (look == 3) Color(0xFF2A1A26) else Color.White; val soft = if (look == 3) Color(0xFF6A5663) else Color.White.copy(alpha = .86f)
    val bottom = y + h - p + 2; val dateY = bottom - 18; val end = if (date) dateY - 6 else bottom
    val ph: Pose; val ty: Float; val wy: Float; val n: Int
    if (look == 0) {
        ph = Pose(x, y, w, h, 28f, f = 1f); n = if (square) 3 else 4; wy = end - n * 20; ty = (if (words) wy else end) - th - 4
    } else {
        val hh = when (look) { 3 -> if (square) 158f else 238f; 4 -> if (square) 118f else 172f; else -> if (square) 116f else 186f }
        val ww = when (look) { 2 -> if (square) 132f else 164f; 4 -> hh; else -> w - 28 }; val gap = if (look == 2 || look == 4) 16f else 12f
        ph = Pose(x + (w - ww) / 2, y + if (look == 2 || look == 4) 20 else 14, ww, hh, when (look) { 4 -> hh / 2; 3 -> 8f; 2 -> 26f; else -> 18f }, a = if (look == 2) -4f else 0f)
        ty = if (pic) ph.y + hh + gap else y + p; wy = if (title) ty + th + 6 else ty; n = max(1, min(if (pic) 9 else 14, ((end - wy) / 20).toInt()))
    }
    return CardPlan(x, y + up, w, h, 28f, 1f, color, ink, soft, if (look == 2) 1 else if (look == 4) 2 else 0, ph.copy(y = ph.y + up, o = if (pic) 1f else 0f, z = 7),
        CardPiece(x + p, ty + up, if (title) 1f else 0f, ts, w - 2 * p), CardPiece(x + p, wy + up, if (words) 1f else 0f, 14f, w - 2 * p, n), CardPiece(x + p, dateY + up, if (date) 1f else 0f, 13f, w - 2 * p))
}
val LOOKS = listOf("Full photo", "Letter", "Sunset", "Instant", "Moonlight")
