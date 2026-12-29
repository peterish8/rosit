package com.peterish8.rosit.features.sharing

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import com.peterish8.rosit.data.discard
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.v2.*
import dev.convex.android.ConvexError
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One shared thing as it is now. Files are named by their server ids. [whole] is false while its words are still on their way. */
internal class Copy(val title: String?, val day: Long? = null, val meta: String? = null, val photos: List<String> = emptyList(), val voices: List<String> = emptyList(),
    val body: String? = null, val story: String? = null, val transcript: String? = null, val menu: List<Item> = emptyList(), val whole: Boolean = true,
    /** The small picture it has on its card, as it is now. */
    val cover: String? = null)

/** What was touched: where it is on the screen, the picture already there, and what it is from now on. Null is: no longer shared. */
internal class Opening(val id: String, val from: Pose?, val now: Flow<Copy?>)

/** A shared memory, touched in the chat. Only whoever shared it can stop. */
internal fun memoryOpening(stage: Stage, card: String, shown: JSONObject, from: Pose?, wires: Flow<Cards?>, stop: (link: String) -> Unit): Opening {
    val id = "$GUEST:$card"
    return Opening(id, from, copies(card, shown, wires) { now ->
        if (!now.optBoolean("mine")) emptyList() else listOf(Item("Stop sharing", Icon.Close, ink = ROSE) {
            stage.menu = false
            stage.askFirst("Stop sharing this memory?", "Every copy in this chat will close. Your diary stays on this phone.", "Stop sharing", red = true) { stage.a.leave("$GUEST/$id"); stop(now.getString("link")) }
        })
    })
}

/** A photo sent in the chat. [rows] are the messages as they change: once its photo is taken away, it closes. */
internal fun photoOpening(stage: Stage, message: JSONObject, from: Pose?, rows: Flow<List<JSONObject>>, react: (JSONObject, String) -> Unit, remove: (JSONObject) -> Unit): Opening {
    val seq = message.getLong("seq")
    return Opening("$GUEST:$seq", from, rows.mapNotNull { all -> all.firstOrNull { it.getLong("seq") == seq } }.map { now ->
        if (now.optString("photo").isEmpty()) null else photoCopy(now, listOfNotNull(
            Item("React", Icon.Smile, rows = REACTIONS.map { mark -> Item(mark, chosen = now.myReaction() == mark) { stage.menu = false; react(now, mark) } }),
            if (now.getBoolean("mine")) Item("Remove photo", Icon.Trash, ink = ROSE) { stage.menu = false; remove(now) } else null))
    })
}
internal fun Stage.sureRemove(run: () -> Unit) = askFirst("Remove this photo?", "It closes for everyone in this chat.", "Remove", red = true, run = run)

/** Choosing a memory happens on the app's own search page, and nothing goes before its owner has read what would. */
internal fun Stage.chooseFor(app: Context, scope: CoroutineScope, name: String, share: (String) -> Unit) {
    choosing = { m -> scope.launch {
        val ready = shareableOf(app, m.record)
        if (a.route != CHOOSE) return@launch
        val blocked = shareBlock(m.record, ready)
        if (blocked != null) askFirst("This one can’t be shared yet", sharedErrorMessage(blocked), null, "OK")
        else askFirst("Share with $name?", "${m.title}, ${m.at.format(day("d MMMM yyyy"))}. " + goingLine(m.record, ready) + " Videos stay on this phone.\n\nEveryone in this bucket can see what goes. Photos go as they are, including any place and time saved in them. Future edits sync while Rosit is open and signed in. Moving it to the bin stops sharing when connected.", "Share and sync") {
            a.leave(CHOOSE); share(m.id)
        }
    } }
    a.go(CHOOSE)
}

/** What the server tells about the shared memories of one conversation. */
internal class Cards(val preview: (String) -> Flow<JSONObject>, val read: suspend (String) -> JSONObject)

/** First what the chat already shows, then the whole of it, then every change. Without a connection what a member sees stays; the next connection asks again. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun copies(id: String, shown: JSONObject, wires: Flow<Cards?>, menu: (JSONObject) -> List<Item>): Flow<Copy?> = wires.flatMapLatest { wire ->
    if (wire == null) emptyFlow() else flow<Copy?> {
        wire.preview(id).collect { now ->
            if (now.optBoolean("removed")) emit(null)
            else wire.read(id).let { if (it.getLong("revision") == now.getLong("revision")) emit(copyOf(now, it, menu(now))) }
        }
    }
}.onStart { emit(copyOf(shown, null, menu(shown))) }

/** What the chat shows of a memory, and the rest of it once that was asked for. */
internal fun copyOf(card: JSONObject, detail: JSONObject?, menu: List<Item>): Copy {
    fun words(name: String) = detail?.optString(name)?.takeIf(String::isNotBlank)
    val files = (detail?.getJSONArray("files") ?: JSONArray()).let { all -> List(all.length(), all::getString) }; val photos = card.getInt("photos")
    return Copy(card.optString("title"), card.getLong("day"), null, files.take(photos), files.drop(photos), words("body"), words("story"), words("transcript"), menu, detail != null, card.optString("cover").ifEmpty { null })
}

/** The server said no, which is not the same as not being reached. */
internal fun refused(e: Exception) = e is ConvexError || (e as? SharedRequestException)?.reason in setOf("access", "password", "unshared")

/**
 * Opens a shared copy on the letter page, where every memory is read. It is a guest there: it never enters the library, and its files
 * wait in the cache only for as long as this is called.
 */
@Composable
internal fun SharedCopy(opening: Opening, load: suspend (String) -> ByteArray, close: () -> Unit) {
    val stage = LocalStage.current ?: return
    val app = LocalContext.current.applicationContext; val focus = LocalFocusManager.current
    val id = opening.id; val a = stage.a; val route = "$GUEST/$id"
    var attempt by remember { mutableIntStateOf(0) }
    var inside by remember { mutableStateOf(false) }
    fun leave() { if (a.route == route) a.back() else if (!inside) close() }
    // Its photo is still on the way back to its card when the page closes.
    LaunchedEffect(stage.s) { if (stage.s == "letter") inside = true else if (inside) { delay(700); close() } }
    DisposableEffect(stage) { onDispose { a.leave(route); stage.farewell(id) } }
    LaunchedEffect(Unit) {
        val folder = File(guestFiles(app), operation())
        fun file(name: String) = File(folder, name.filter(Char::isLetterOrDigit))
        suspend fun fetch(name: String): File = file(name).also { if (!it.exists()) {
            val bytes = load(name)
            withContext(Dispatchers.IO) { File(folder, "part").run { writeBytes(bytes); check(renameTo(it)) } }
        } }
        var tint = DEFAULT_TINT; var seen: Bitmap? = null; var known = false
        fun show(copy: Copy, cover: File?) {
            val at = Instant.ofEpochMilli(copy.day ?: System.currentTimeMillis()).atZone(ZoneId.systemDefault())
            val here = { all: List<String> -> all.map(::file).filter(File::exists) }
            val photos = here(copy.photos).ifEmpty { listOfNotNull(cover) }; val voices = here(copy.voices)
            val record = MemoryRecord(id, copy.title, copy.body, at.toInstant().toEpochMilli(), 0, 0, false, null, story = copy.story, transcript = copy.transcript)
            val (letter, ps) = splitPs(letterOf(record))
            val mem = Mem(id, if (copy.whole) titleOf(copy.title, letter, at) else copy.title.orEmpty().ifBlank { "Memory" }, if (copy.whole) letter else "Opening…", at, photos,
                stage.guest?.takeIf { it.id == id }?.voice?.takeIf(voices::contains) ?: voices.firstOrNull(), emptyList(), tint,
                // What was said has its own place, so nothing here offers to write it again.
                record.copy(transcript = null), ps, guest = Guest(copy.meta, voices, copy.transcript.orEmpty().trim().takeUnless { it == letter }.orEmpty(), copy.menu))
            if (stage.guest?.id == id) stage.fill(mem)
            // Whoever went somewhere else meanwhile is not called back.
            else if (a.route != "shared") close()
            else { focus.clearFocus(); stage.welcome(mem, opening.from, seen) }
        }
        try {
            withContext(Dispatchers.IO) { folder.mkdirs() }
            snapshotFlow { attempt }.collectLatest { try {
                opening.now.collectLatest { copy ->
                    if (copy == null) { stage.origin = null; leave(); return@collectLatest }
                    val cover = copy.cover?.let { try { fetch(it) } catch (e: CancellationException) { throw e } catch (e: Exception) { if (refused(e)) throw e; null } }
                    if (cover != null && seen == null) withContext(Dispatchers.IO) { tint = tintOf(cover); seen = upright(cover) }
                    if (copy.whole) known = true else if (known) return@collectLatest
                    show(copy, cover)
                    val names = copy.photos + copy.voices; var missing = 0
                    for (name in names) if (!file(name).exists()) try { fetch(name); show(copy, cover) }
                        catch (e: CancellationException) { throw e } catch (e: Exception) { if (refused(e)) throw e; missing++ }
                    if (copy.whole) withContext(Dispatchers.IO) { val keep = (names + listOfNotNull(copy.cover)).map { file(it).name }; folder.listFiles()?.forEach { if (it.name !in keep) it.discard() } }
                    if (missing > 0) a.say("Some of it didn’t open.", "Try again") { attempt++ }
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (refused(e)) { stage.origin = null; leave() } else {
                    if (!known) stage.guest?.takeIf { it.id == id }?.let { stage.fill(it.copy(letter = "It didn’t open yet.")) }
                    a.say("This didn’t open. Check your connection.", "Try again") { attempt++ }
                }
            } }
        } finally { withContext(NonCancellable + Dispatchers.IO) { folder.deleteRecursively() } }
    }
}
