package com.peterish8.rosit.features.sharing

import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.FileProvider
import java.io.File
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import com.peterish8.rosit.v2.EASE
import com.peterish8.rosit.v2.Glyph as Drawn
import com.peterish8.rosit.v2.LocalCalm
import com.peterish8.rosit.v2.LocalLive
import com.peterish8.rosit.v2.Tap
import com.peterish8.rosit.v2.NIGHT_INK
import com.peterish8.rosit.v2.held
import com.peterish8.rosit.v2.ms
import dev.convex.android.ConvexError
import dev.convex.android.MobileConvexClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.data.*
import com.peterish8.rosit.design.*
import com.peterish8.rosit.v2.Icon as Glyph
import dev.convex.android.AuthProvider
import dev.convex.android.ConvexClientWithAuth
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

/** Tells the stage which time of day this conversation wants behind it. */
internal val LocalChatSky = staticCompositionLocalOf<(Int?) -> Unit> { {} }
/** In the order of the lights in Settings: the clock, then the four named ones. */
internal val SKIES = listOf("Now", "Morning", "Noon", "Evening", "Night")

private class ChatAuth(context: Context, private val uid: String) : AuthProvider<String> {
    private val account = SharedAccount(context)
    override suspend fun login(context: Context, onIdToken: (String?) -> Unit) = loginFromCache(onIdToken)
    override suspend fun loginFromCache(onIdToken: (String?) -> Unit) = runCatching { account.idToken(uid) }
    override fun extractIdToken(authResult: String) = authResult
    override suspend fun logout(context: Context): Result<Void?> = Result.success(null)
}

internal class SessionMedia : LruCache<String, ByteArray>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ByteArray) = value.size
    suspend fun load(service: SharedService, key: String): ByteArray =
        get(key) ?: service.download(key).also { currentCoroutineContext().ensureActive(); put(key, it) }
}

internal fun JSONArray.rows() = List(length()) { getJSONObject(it) }
internal fun List<JSONObject>.mergeChat(other: List<JSONObject>) =
    (other + this).distinctBy { it.getLong("seq") }.sortedByDescending { it.getLong("seq") }

/** The same rows, with what [fresh] knows better. Nothing is added: a lone old row would hide the ones between from "Earlier messages". */
internal fun List<JSONObject>.renewed(fresh: List<JSONObject>) =
    map { old -> fresh.firstOrNull { it.getLong("seq") == old.getLong("seq") } ?: old }

/** A fresh newest page, followed by the earlier photos already loaded. */
private fun List<JSONObject>.keepingEarlier(shown: List<JSONObject>) =
    this + shown.filter { old -> old.getLong("seq") < (lastOrNull()?.getLong("seq") ?: 0L) }

@Composable
internal fun LiveChat(uid: String, bucket: String, name: String, back: () -> Unit, shut: () -> Unit,
    draftState: androidx.compose.runtime.MutableState<String>,
    notice: String? = null, clearNotice: () -> Unit = {}, actions: List<Pair<String, () -> Unit>> = emptyList(), invite: (() -> Unit)? = null) {
    val app = LocalContext.current.applicationContext
    val sync = remember(uid) { ChatSync(app, uid) }
    val api = remember(uid) { backendFor(app, uid) }
    val service = remember(api) { SharedService(api) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val cacheKey = "chat:$bucket"
    val media = remember { SessionMedia() }
    var client by remember { mutableStateOf<ConvexClientWithAuth<String>?>(null) }
    var started by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<JSONObject>()) }
    var tried by remember { mutableStateOf(false) }
    var draft by draftState
    var picking by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var moments by remember { mutableStateOf<List<JSONObject>?>(null) }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    var taken by rememberSaveable { mutableStateOf<String?>(null) }
    var operationId by rememberSaveable { mutableStateOf("") }
    var sendIssue by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uid, bucket) { MomentWidget.follow(app, uid, bucket); MomentWidget.refresh(app) }
    val skies = remember { app.getSharedPreferences("chat_sky", Context.MODE_PRIVATE) }
    var sky by remember(bucket) { mutableStateOf(skies.getInt(bucket, -1).takeIf { it in SKIES.indices }) }
    val showSky = LocalChatSky.current
    DisposableEffect(sky) { showSky(sky); onDispose { showSky(null) } }
    var selected by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val calm = LocalCalm.current
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = shot ?: return@rememberLauncherForActivityResult
        shot = null
        if (ok && File(path).length() > 0) { taken = path; operationId = operation(); sendIssue = null } else File(path).delete()
    }
    fun open() {
        val file = File(app.cacheDir, "camera/${operation()}.jpg").apply { parentFile?.run { mkdirs(); listFiles()?.forEach { it.delete() } } }
        shot = file.path
        runCatching { camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.keepsakes.files", file)) }
            .onFailure { problem = "No camera app could be opened." }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        if (yes) open() else problem = "The camera is off for Rosit."
    }
    fun snap() = if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open()
        else permission.launch(Manifest.permission.CAMERA)
    val outbox by remember { sync.dao.watch(uid, "out:$bucket:") }.collectAsState(initial = emptyList())
    val links by remember { sync.dao.watch(uid, "link:$bucket:") }.collectAsState(initial = emptyList())
    val errors by ChatUpdates.errors.collectAsState()
    val sendingMemory = links.any { JSONObject(it.payload).let { p -> p.optBoolean("post") || p.optBoolean("stop") || p.optBoolean("empty") || p.has("op") } }
    fun drop() { if (!loading) { taken?.let { File(it).delete() }; taken = null } }
    BackHandler { if (taken != null) drop() else if (picking) picking = false else if (selected != null) selected = null else if (history) history = false else back() }
    LifecycleStartEffect(Unit) {
        started = true
        onStopOrDispose { started = false; ready = false; media.evictAll() }
    }
    suspend fun page(before: Long, after: Long = 0): List<JSONObject> =
        (api.query("chat:messages", JSONObject().put("bucketId", bucket).put("before", before).put("after", after)) as JSONArray).rows()

    LaunchedEffect(started, retry) {
        if (!started) return@LaunchedEffect
        problem = null
        var socket: MobileConvexClient? = null
        try {
            val live = ConvexClientWithAuth(BuildConfig.SHARED_CONVEX_URL, ChatAuth(app, uid), this) { url, id, watch ->
                MobileConvexClient(url, id, watch).also { socket = it }
            }
            live.loginFromCache().getOrThrow()
            client = live
            live.subscribe<JsonArray>("chat:messages", mapOf("bucketId" to bucket)).collect { result ->
                val head = JSONArray(result.getOrThrow().toString()).rows()
                // Cached rows are usable only after a fresh membership check.
                val cached = if (rows.isEmpty()) sync.dao.get(uid, cacheKey)?.let { JSONArray(it.payload).rows() }.orEmpty() else rows
                val last = cached.firstOrNull()?.getLong("seq") ?: 0L
                val first = head.lastOrNull()?.getLong("seq") ?: 1L
                val missing = if (first > last + 1) page(first, last) else emptyList()
                val batch = head + missing
                val contiguous = (batch.lastOrNull()?.getLong("seq") ?: 1L) <= last + 1
                rows = if (contiguous && head.isNotEmpty()) cached.mergeChat(batch) else batch
                ready = true
                val data = JSONArray(rows.take(30)).toString()
                if (sync.dao.get(uid, cacheKey)?.payload != data)
                    sync.dao.put(SharedCacheEntity(uid, cacheKey, data, System.currentTimeMillis()))
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            // What was already shown to a member stays readable through a bad connection, never past a refusal.
            val said = (e as? ConvexError)?.data.orEmpty() + e.message.orEmpty()
            if ("Access denied" in said || "Password required" in said || (e as? SharedRequestException)?.reason in listOf("access", "password")) {
                rows = emptyList()
                draft = ""
                sync.dao.remove(uid, cacheKey)
                moments = null
                MomentWidget.clear(app)
            }
            if ("Password required" in said || (e as? SharedRequestException)?.reason == "password") shut()
            selected = null
            problem = if (e is SharedRequestException) sharedErrorMessage(e.reason)
                else "Chat couldn’t connect. Check your access or sign in again."
        } finally {
            ready = false
            client = null
            tried = true
            media.evictAll()
            // Each client holds its own socket; leaving it to the collector would keep it open.
            socket?.close()
        }
    }
    fun run(action: suspend () -> Unit) {
        if (loading) return
        loading = true
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { problem = sharedErrorMessage((e as? SharedRequestException)?.reason ?: "service") }
            finally { loading = false }
        }
    }
    suspend fun older(before: Long? = null): List<JSONObject> = (api.query("chat:moments",
        JSONObject().put("bucketId", bucket).apply { if (before != null) put("before", before) }) as JSONArray).rows()
    // The history follows the chat: a photo or reaction that arrives while it is open shows there too.
    LaunchedEffect(history, rows) {
        if (!history || !ready) return@LaunchedEffect
        try {
            moments = older().keepingEarlier(moments.orEmpty())
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { problem = sharedErrorMessage((e as? SharedRequestException)?.reason ?: "service") }
    }
    fun change(path: String, message: JSONObject, emoji: String? = null) = run {
        api.mutation(path, JSONObject().put("bucketId", bucket).put("seq", message.getLong("seq")).apply { if (emoji != null) put("emoji", emoji) })
        // The live window holds the newest thirty; anything older is fetched again here.
        val fresh = page(message.getLong("seq") + 1, message.getLong("seq") - 1)
        rows = rows.renewed(fresh)
        moments = moments?.renewed(fresh)
    }
    val moment: @Composable (JSONObject) -> Unit = { message ->
        Moment(message, service, media, { change("chat:react", message, it) }, { change("chat:removePhoto", message) })
    }
    val live = client
    val pane = if (taken != null) TAKEN else if (picking) PICK else selected ?: if (history) HISTORY else THREAD
    ChatPanes(pane) { shown ->
        when (shown) {
            // The photo stays in its place while its page leaves.
            TAKEN -> held(taken != null, taken)?.let { path ->
                NewMoment(File(path), loading, sendIssue, { drop() }) { bytes, caption ->
                    // ponytail: not queued like messages; the page stays with Retry until the server has it.
                    if (!loading) { loading = true; sendIssue = null; scope.launch {
                        try {
                            val photo = api.uploadChat(bucket, "image/jpeg", bytes, operationId + "photo" + bytes.contentHashCode().toUInt())
                            api.mutation("chat:sendPhoto", JSONObject().put("bucketId", bucket).put("operationId", operationId).put("photo", photo).put("caption", caption))
                            File(path).delete(); taken = null
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { sendIssue = sharedErrorMessage((e as? SharedRequestException)?.reason ?: "service") }
                        finally { loading = false }
                    } }
                }
            }
            HISTORY -> Moments(moments, { history = false }, {
                moments?.lastOrNull()?.let { last -> run { val more = older(last.getLong("seq")); moments = (moments.orEmpty() + more).distinctBy { it.getLong("seq") } } }
            }, moment)
            PICK -> MemoryPicker(name, { picking = false }) { id -> run { sync.share(bucket, id); picking = false } }
            THREAD -> ChatThread(
                name = name, rows = rows,
                waiting = outbox.asReversed().map { JSONObject(it.payload) }.map { it.getString("operationId") to it.getString("text") }
                    .filter { (op, _) -> rows.none { it.optString("op") == op } },
                ready = ready, connecting = !ready && problem == null && !(tried && errors[uid to bucket] != null),
                issue = notice ?: problem ?: errors[uid to bucket], syncing = sendingMemory, busy = loading, draft = draft, list = list,
                back = back, retry = { problem = null; clearNotice(); ChatUpdates.changed(); if (!ready) retry++ }, signIn = { run {
                    val activity = checkNotNull(context.findActivity()) { "Activity unavailable" }
                    if (SharedAccount(app).renew(activity)) { problem = null; clearNotice(); retry++ }
                } },
                actions = actions, invite = invite,
                change = { draft = it }, pick = { picking = true },
                send = { val words = draft; if (words.isNotBlank()) run { sync.send(bucket, words); draft = draft.removePrefix(words); scope.launch { list.toLatest(calm) } } },
                earlier = { run { rows = rows.mergeChat(page(rows.last().getLong("seq"))) } },
                snap = { snap() }, history = { history = true }, moment = moment,
                sky = sky, setSky = { sky = it; skies.edit().putInt(bucket, it).apply() },
            ) { card ->
                if (live == null) Text("A shared memory. It opens when connected.", Modifier.padding(16.dp, 10.dp))
                else LiveMemory(live, bucket, card, service, media, false, { selected = card }) {}
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                RositHeader(name, RositTint.Buckets, Glyph.Chat, { selected = null }) {}
                Surface(Modifier.fillMaxWidth().weight(1f, false).padding(bottom = 12.dp), RoundedCornerShape(28.dp), FROST, Color.White) {
                    Box(Modifier.padding(18.dp)) {
                        if (live == null) Text("Connecting…")
                        else LiveMemory(live, bucket, shown, service, media, true, { selected = null }) { link ->
                            run { sync.unshare(bucket, link); selected = null }
                        }
                    }
                }
            }
        }
    }
}

private const val THREAD = "thread"
private const val PICK = "pick"
private const val TAKEN = "taken"
private const val HISTORY = "moments"
/** Night glass: words stay readable over the sun, the water and the moon. */
internal val FROST = Color(0xE0070A1E)
/** Thinner than [FROST], for bubbles and the message bar: the water still moves behind it. */
private val GLASS = Color(0xA6070A1E)
private val RIM = Color.White.copy(alpha = .16f)

/** One step deeper comes up from below; going back, it leaves the way it came. At the pace of the app, and at once with reduced motion. */
@Composable
internal fun ChatPanes(pane: String, content: @Composable (String) -> Unit) {
    val move = ms(360); val fade = ms(220)
    AnimatedContent(pane, Modifier.fillMaxSize(), label = "chat", transitionSpec = {
        val deeper = targetState != THREAD
        (fadeIn(tween(fade)) + slideInVertically(tween(move, easing = EASE)) { if (deeper) it / 6 else -it / 12 })
            .togetherWith(fadeOut(tween(fade)) + slideOutVertically(tween(move, easing = EASE)) { if (deeper) -it / 12 else it / 6 })
    }) { CompositionLocalProvider(LocalLive provides (it == pane)) { content(it) } }
}

/** Down to the newest words, in one movement or at once. */
private suspend fun LazyListState.toLatest(calm: Boolean) = if (calm) scrollToItem(0) else animateScrollToItem(0)

/** Something between the lines of a conversation makes its own room as it comes, and gives it back as it goes. */
@Composable
internal fun Appear(on: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(on,
    enter = fadeIn(tween(ms(260))) + expandVertically(tween(ms(260), easing = EASE)),
    exit = fadeOut(tween(ms(120))) + shrinkVertically(tween(ms(200), easing = EASE))) { content() }

/** A new message comes up from the side of whoever said it. One that was already there simply stands. */
@Composable
private fun Modifier.arrives(new: Boolean, mine: Boolean): Modifier {
    val calm = LocalCalm.current; val time = ms(280)
    val u = remember { Animatable(if (new && !calm) 0f else 1f) }
    LaunchedEffect(u) { if (u.value < 1f) u.animateTo(1f, tween(time, easing = EASE)) }
    return graphicsLayer {
        val left = 1 - u.value
        alpha = u.value; translationY = left * 18.dp.toPx(); translationX = left * (if (mine) 14 else -14).dp.toPx()
    }
}

/** The conversation itself, drawn from what it is given. */
@Composable
internal fun ChatThread(name: String, rows: List<JSONObject>, waiting: List<Pair<String, String>>, ready: Boolean, connecting: Boolean,
    issue: String?, syncing: Boolean, busy: Boolean, draft: String, list: LazyListState, back: () -> Unit, retry: () -> Unit,
    signIn: () -> Unit, change: (String) -> Unit, pick: () -> Unit, send: () -> Unit, earlier: () -> Unit,
    snap: () -> Unit = {}, history: () -> Unit = {}, moment: @Composable (JSONObject) -> Unit = {},
    sky: Int? = null, setSky: (Int) -> Unit = {},
    actions: List<Pair<String, () -> Unit>> = emptyList(), invite: (() -> Unit)? = null,
    card: @Composable (String) -> Unit) {
    val appear = tween<Float>(ms(260)); val leave = tween<Float>(ms(160)); val place = tween<IntOffset>(ms(360), easing = EASE)
    val calm = LocalCalm.current
    val scope = rememberCoroutineScope()
    val newest = rows.firstOrNull()?.getLong("seq") ?: 0L
    // Rows already there when the conversation opened are history, and arrive without ceremony.
    var floor by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(ready) { if (ready && floor == null) floor = newest }
    val played = remember { HashSet<Any>() }
    // A message that waited here already made its entrance; its sent form only changes its words.
    val queued = remember { HashSet<String>() }.apply { waiting.forEach { add(it.first) } }
    val atLatest by remember(list) { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 80 } }
    // Coming back to a place further up, what was there before is not news.
    var seen by remember { mutableLongStateOf(newest) }
    LaunchedEffect(atLatest, newest) { if (atLatest) seen = newest }
    val unread = if (atLatest) 0 else rows.count { it.getLong("seq") > seen && !it.getBoolean("mine") }
    // Only someone already reading the newest words follows; anyone further back keeps their place. Asked for before
    // the new row is laid out, because the list would otherwise hold on to the old one and leave the new one below the edge.
    val top = Triple(syncing, waiting.firstOrNull()?.first, newest)
    val shownTop = remember { arrayOf(top) }
    SideEffect { if (shownTop[0] != top) { shownTop[0] = top; if (atLatest) list.requestScrollToItem(0) } }
    val lastMine = if (waiting.isEmpty()) rows.indexOfFirst { it.getBoolean("mine") } else -1
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        RositHeader(name, RositTint.Buckets, Glyph.Chat, back) {
            RositIconButton(Glyph.Photo, "Moments", history)
            ChatMenu(sky, setSky, actions)
        }
        val note = issue ?: if (connecting) "Connecting…" else null
        Appear(note != null) {
            val said = held(note != null, note).orEmpty(); val stuck = held(note != null, issue != null)
            ChatNote {
                Text(said)
                if (stuck) Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                    RositTextButton("Retry", retry)
                    RositTextButton("Sign in again", signIn)
                }
            }
        }
        Appear(invite != null && rows.all { it.getBoolean("mine") }) { ChatNote {
            Text("Only you are here so far.")
            RositTextButton("Invite someone", { invite?.invoke() })
        } }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().fadingTop(), state = list, reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom), contentPadding = PaddingValues(vertical = 12.dp)) {
                if (syncing) item("syncing") { ChatNote { Text("Memory update waiting to sync") } }
                itemsIndexed(waiting, key = { _, it -> it.first }) { i, (op, text) ->
                    val starts = i == waiting.lastIndex && rows.firstOrNull()?.getBoolean("mine") != true
                    val new = floor != null && op !in played
                    LaunchedEffect(op) { played += op }
                    Box(Modifier.animateItem(appear, place, leave).padding(top = if (starts) 8.dp else 0.dp).arrives(new, true)) {
                        ChatBubble(true, i == 0, head = starts) { Text(text); Text(if (ready && issue == null) "Sending…" else "Waiting to send", style = MaterialTheme.typography.labelSmall) }
                    }
                }
                if (ready && rows.isEmpty() && waiting.isEmpty()) item("empty") { ChatNote { Text("Send a few words or tap + to share a memory.") } }
                // What was waiting keeps its key when it is sent, so it stays where it is and only its words change.
                itemsIndexed(rows, key = { _, it -> it.optString("op").takeIf { op -> op in queued } ?: it.getLong("seq") }) { i, message ->
                    val mine = message.getBoolean("mine")
                    val seq = message.getLong("seq")
                    // Newest first: the one above is the next row, the one below the row before.
                    val starts = rows.getOrNull(i + 1)?.getBoolean("mine") != mine
                    val ends = (if (i == 0 && waiting.isNotEmpty()) true else rows.getOrNull(i - 1)?.getBoolean("mine")) != mine
                    val picture = message.optBoolean("moment") || !message.has("text")
                    val since = floor
                    val new = since != null && seq > since && seq !in played && message.optString("op") !in queued
                    LaunchedEffect(seq) { played += seq }
                    Box(Modifier.animateItem(appear, place, leave).padding(top = if (starts) 8.dp else 0.dp).arrives(new, mine)) {
                        ChatBubble(mine, ends, picture, head = starts) {
                            if (message.optBoolean("moment")) moment(message)
                            else if (message.has("text")) Text(message.getString("text")) else card(message.getString("card"))
                            if (i == lastMine) Text("Sent", if (picture) Modifier.padding(horizontal = 16.dp, vertical = 6.dp) else Modifier,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (ready && (rows.lastOrNull()?.getLong("seq") ?: 1L) > 1) item("earlier") {
                    ChatNote { RositTextButton(if (busy) "Loading…" else "Earlier messages", earlier, enabled = !busy) }
                }
            }
            androidx.compose.animation.AnimatedVisibility(!atLatest, Modifier.align(Alignment.BottomEnd).padding(bottom = 8.dp),
                enter = fadeIn(tween(ms(200))) + slideInVertically(tween(ms(260), easing = EASE)) { it / 2 },
                exit = fadeOut(tween(ms(140)))) {
                val n = held(!atLatest, unread)
                Tap(if (n == 0) "Go to the latest message" else "$n new. Go to the latest message", { scope.launch { list.toLatest(calm) } },
                    Modifier.heightIn(min = 48.dp).border(1.dp, RIM, RoundedCornerShape(24.dp)), RoundedCornerShape(24.dp), FROST) {
                    Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Text(if (n == 0) "Latest" else "$n new", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Drawn(Glyph.Down, 18f)
                    }
                }
            }
        }
        ChatComposer(draft, ready, busy, change, pick, send, snap)
    }
}

/** Messages leave softly under the title instead of being cut off by it. */
private fun Modifier.fadingTop() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = 28.dp.toPx()), blendMode = BlendMode.DstIn)
}

@Composable
private fun ChatNote(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(20.dp), color = FROST, contentColor = Color.White) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally, content = content)
        }
    }
}

@Composable
private fun ChatMenu(sky: Int?, setSky: (Int) -> Unit, actions: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        RositIconButton(Glyph.More, "Chat options", { open = true })
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(20.dp), containerColor = FROST) {
            actions.forEach { (label, act) -> DropdownMenuItem({ Text(label, color = Color.White) }, { open = false; act() }) }
            Text("Sky", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), Color.White.copy(alpha = .7f), style = MaterialTheme.typography.labelMedium)
            SKIES.forEachIndexed { i, name ->
                DropdownMenuItem({ Text(name, color = Color.White) }, { open = false; setSky(i) },
                    Modifier.semantics { selected = (sky ?: 0) == i },
                    trailingIcon = { if ((sky ?: 0) == i) Icon(Glyph.Check, null, tint = Color.White) })
            }
        }
    }
}

@Composable
internal fun ChatComposer(draft: String, ready: Boolean, loading: Boolean, change: (String) -> Unit,
    pick: () -> Unit, send: () -> Unit, snap: () -> Unit = {}) {
    // With large text the words get a line of their own, above the buttons.
    val tall = LocalDensity.current.fontScale > 1.3f
    val typing = draft.isNotBlank()
    var cut by remember { mutableStateOf(false) }
    val field: @Composable (Modifier) -> Unit = { modifier ->
        Surface(modifier, RoundedCornerShape(26.dp), GLASS, Color.White, border = BorderStroke(1.dp, RIM)) {
            // Always enabled: a field that is switched off, even for a moment, loses the keyboard.
            TextField(draft, {
                if (it.length <= MOST_WORDS) { cut = false; change(it) }
                // A long paste keeps its beginning and says so. One letter too many is simply not taken.
                else if (it.length - draft.length > 1) { cut = true; change(it.take(MOST_WORDS).let { kept -> if (kept.last().isHighSurrogate()) kept.dropLast(1) else kept }) }
            }, Modifier.fillMaxWidth(), placeholder = { Text("Message") }, maxLines = 5,
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    cursorColor = Color.White, focusedPlaceholderColor = Color.White.copy(alpha = .6f), unfocusedPlaceholderColor = Color.White.copy(alpha = .6f)))
        }
    }
    val attach: @Composable () -> Unit = {
        var menu by remember { mutableStateOf(false) }
        // Sending closes the menu for good, so it does not open by itself on the next message.
        LaunchedEffect(typing) { if (!typing) menu = false }
        Box {
            // While words are being written the camera moves in here, beside sharing a memory.
            RositIconButton(Glyph.Plus, if (typing) "Add to message" else "Share a memory", { if (typing) menu = true else pick() }, ready && !loading)
            DropdownMenu(menu && typing, { menu = false }, shape = RoundedCornerShape(20.dp), containerColor = FROST) {
                DropdownMenuItem({ Text("Share a memory", color = Color.White) }, { menu = false; pick() })
                DropdownMenuItem({ Text("Take a photo", color = Color.White) }, { menu = false; snap() })
            }
        }
    }
    val move = ms(180)
    val last: @Composable () -> Unit = {
        // One place, two jobs: the camera until there is something to send.
        AnimatedContent(typing, Modifier.size(48.dp), label = "send", transitionSpec = {
            (fadeIn(tween(move)) + scaleIn(tween(move, easing = EASE), .7f)) togetherWith (fadeOut(tween(move / 2)) + scaleOut(tween(move), .7f))
        }) { words ->
            CompositionLocalProvider(LocalLive provides (words == typing && LocalLive.current)) { if (words) Tap("Send", send, Modifier.size(48.dp), CircleShape, Color.White, enabled = !loading) { Drawn(Glyph.Send, 22f, NIGHT_INK) }
            else RositIconButton(Glyph.Camera, "Take a photo", snap, ready && !loading) }
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (draft.isNotEmpty() && (cut || draft.length >= MOST_WORDS - 50)) Surface(Modifier.align(Alignment.End), RoundedCornerShape(14.dp), FROST, Color.White) {
            Text(if (cut) "Cut to $MOST_WORDS characters" else "${draft.length} of $MOST_WORDS",
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.labelMedium)
        }
        if (tall) {
            field(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { attach(); last() }
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.padding(bottom = 4.dp)) { attach() }
            field(Modifier.weight(1f))
            Box(Modifier.padding(bottom = 4.dp)) { last() }
        }
    }
}

private const val MOST_WORDS = 500

/** [head] and [tail] mark the ends of a run from one person; [flush] lets a photo reach the edges. */
@Composable
internal fun ChatBubble(mine: Boolean, tail: Boolean = true, flush: Boolean = false, wide: Boolean = false, head: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    // Corners close up inside a run, and the last one turns in toward whoever spoke.
    val top = if (head) 22.dp else 10.dp
    val bottom = if (tail) 6.dp else 10.dp
    Box(Modifier.fillMaxWidth(), contentAlignment = if (wide) Alignment.Center else if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface((if (wide) Modifier.fillMaxWidth() else Modifier.widthIn(max = 290.dp)).semantics { stateDescription = if (mine) "From you" else "From them" },
            shape = RoundedCornerShape(if (mine) 22.dp else top, if (mine) top else 22.dp, if (mine) bottom else 22.dp, if (mine) 22.dp else bottom),
            color = if (mine) Color.White.copy(alpha = .9f) else GLASS, contentColor = if (mine) NIGHT_INK else Color.White,
            border = if (mine) null else BorderStroke(1.dp, RIM)) {
            Column(if (flush) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(if (flush) 0.dp else 4.dp), content = content)
        }
    }
}

@Composable
private fun MemoryPicker(name: String, close: () -> Unit, share: (String) -> Unit) {
    val app = LocalContext.current.applicationContext
    var library by remember { mutableStateOf<List<MemoryRecord>?>(null) }
    var chosen by remember { mutableStateOf<MemoryRecord?>(null) }
    var failed by remember { mutableStateOf(false) }
    BackHandler { if (chosen != null) chosen = null else close() }
    LaunchedEffect(Unit) {
        try { library = RositData.repository(app).timeline() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        RositHeader("Choose a memory", RositTint.Buckets, Glyph.Photo, close) {}
        if (failed) ChatNote { Text("Couldn’t open your diary. Go back and try again.") }
        else if (library == null) ChatNote { Text("Opening your diary…") }
        else if (library!!.isEmpty()) ChatNote { Text("Keep a memory first.") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(library.orEmpty(), key = { it.id }) { m ->
                Surface({ chosen = m }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(20.dp), color = FROST, contentColor = Color.White) {
                    Text(m.label(), Modifier.padding(horizontal = 18.dp, vertical = 16.dp))
                }
            }
        }
    }
    chosen?.let { m ->
        // What would go is read from the files themselves before anything is offered.
        val going by produceState<Shareable?>(null, m.id) { value = shareableOf(app, m) }
        going?.let { ready ->
            val blocked = shareBlock(m, ready)
            if (blocked != null) AlertDialog(onDismissRequest = { chosen = null }, title = { Text("This one can’t be shared yet") },
                text = { Text(sharedErrorMessage(blocked)) }, confirmButton = { RositTextButton("OK", { chosen = null }) })
            else AlertDialog(onDismissRequest = { chosen = null }, title = { Text("Share with $name?") },
                text = { Text(m.label() + "\n\n" + goingLine(m, ready) + " Videos stay on this phone.\n\nEveryone in this bucket can see what goes. Photos go as they are, including any place and time saved in them. Future edits sync while Rosit is open and signed in. Moving it to the bin stops sharing when connected.", Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = { RositTextButton("Share and sync", { chosen = null; share(m.id) }) },
                dismissButton = { RositTextButton("Cancel", { chosen = null }) })
        }
    }
}

/** "2 photos, 1 recording and your words will go." */
internal fun goingLine(memory: MemoryRecord, share: Shareable): String {
    val parts = listOfNotNull(
        share.photos.size.takeIf { it > 0 }?.let { "$it " + if (it == 1) "photo" else "photos" },
        share.voices.size.takeIf { it > 0 }?.let { "$it " + if (it == 1) "recording" else "recordings" },
        "your words".takeIf { memory.hasWords() },
    )
    val list = if (parts.size < 2) parts.joinToString() else parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    return "$list will go.".replaceFirstChar(Char::uppercase)
}

private fun MemoryRecord.label() = title.orEmpty().ifBlank { body.orEmpty().take(40).ifBlank { "Memory" } } +
    " · " + DateFormat.getDateInstance().format(Date(eventDate))

/** A shared memory as a keepsake: its cover, with the name written over the foot of it. */
@Composable
internal fun CardLabel(title: String, day: Long, photos: Int, voices: Int, cover: ImageBitmap? = null, open: (() -> Unit)? = null) {
    val words: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(title.ifBlank { "Memory" }, style = MaterialTheme.typography.titleLarge)
            val parts = listOfNotNull(
                DateFormat.getDateInstance().format(Date(day)),
                if (photos > 0) "$photos " + if (photos == 1) "photo" else "photos" else null,
                if (voices > 0) "$voices " + if (voices == 1) "recording" else "recordings" else null,
            )
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
    }
    val tap = if (open == null) Modifier else Modifier.clickable(onClickLabel = "Open memory", onClick = open)
    if (cover == null && photos == 0) words(tap.fillMaxWidth())
    // The cover's room is held while it is on its way, so the conversation does not jump when it lands.
    else Box(tap.fillMaxWidth().height(220.dp)) {
        if (cover == null) words(Modifier.align(Alignment.BottomStart))
        else {
            Image(cover, "Cover photo", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(.45f to Color.Transparent, 1f to Color(0xE6070A1E))))
            CompositionLocalProvider(LocalContentColor provides Color.White) { words(Modifier.align(Alignment.BottomStart)) }
        }
    }
}

@Composable
private fun LiveMemory(live: ConvexClientWithAuth<String>, bucket: String, id: String, service: SharedService,
    media: SessionMedia, expanded: Boolean, tap: () -> Unit, stop: (String) -> Unit) {
    var card by remember { mutableStateOf<JSONObject?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(live, id, attempt) {
        failed = false
        try {
            live.subscribe<JsonObject>("chat:preview", mapOf("bucketId" to bucket, "cardId" to id)).collect {
                card = JSONObject(it.getOrThrow().toString())
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { card = null; failed = true; media.evictAll() }
    }
    if (expanded) RositTextButton("Back to chat", tap)
    val current = card
    if (failed) { Text("This memory didn’t open.", Modifier.padding(16.dp, 10.dp)); TextButton({ attempt++ }, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) { Text("Try again") }; return }
    if (current == null) { Text("Opening memory…", Modifier.padding(16.dp, 10.dp)); return }
    if (current.optBoolean("removed")) {
        LaunchedEffect(Unit) { media.evictAll() }
        Text("This memory is no longer shared.", Modifier.padding(16.dp, 10.dp))
        return
    }
    val photos = current.getInt("photos")
    val voices = current.getInt("voices")
    Column(if (expanded) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()) else Modifier,
        verticalArrangement = Arrangement.spacedBy(if (expanded) 8.dp else 0.dp)) {
        val cover = current.optString("cover")
        val image = if (cover.isEmpty()) null else key(cover) { rememberPhoto(service, media, cover).first }
        CardLabel(current.optString("title"), current.getLong("day"), photos, voices, image, tap.takeIf { !expanded })
        if (expanded) {
            if (current.optBoolean("mine")) RositTextButton("Stop sharing", { confirm = true })
            if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Stop sharing this memory?") },
                text = { Text("Every copy in this chat will close. Your diary stays on this phone.") },
                confirmButton = { RositTextButton("Stop sharing", { confirm = false; stop(current.getString("link")) }) },
                dismissButton = { RositTextButton("Cancel", { confirm = false }) })
            key(current.getLong("revision"), attempt) {
                var detail by remember { mutableStateOf<JSONObject?>(null) }
                var viewing by remember { mutableStateOf<SharedContribution?>(null) }
                LaunchedEffect(Unit) {
                    try {
                        val snapshot = live.subscribe<JsonObject>("chat:read", mapOf("bucketId" to bucket, "cardId" to id)).first().getOrThrow()
                        val value = JSONObject(snapshot.toString())
                        if (value.getLong("revision") == current.getLong("revision")) detail = value
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { failed = true }
                }
                if (detail == null) Text("Opening…")
                detail?.let { d ->
                    val files = d.getJSONArray("files")
                    repeat(files.length()) { i ->
                        val file = files.getString(i)
                        val photo = i < photos
                        RositSecondaryButton(if (photo) "Photo ${i + 1}" else "Recording ${i - photos + 1}",
                            { viewing = SharedContribution(file, if (photo) "photo" else "voice", "", null, file) }, Modifier.fillMaxWidth())
                    }
                    for ((field, label) in listOf("body" to "Note", "story" to "Letter", "transcript" to "Transcript")) {
                        val value = d.optString(field)
                        if (value.isNotBlank()) {
                            Text(label, style = MaterialTheme.typography.titleMedium)
                            Text(value)
                        }
                    }
                }
                viewing?.let { SharedMediaDialog(service, it, media) { viewing = null } }
            }
        }
    }
}
