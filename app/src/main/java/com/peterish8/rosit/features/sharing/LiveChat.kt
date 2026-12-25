package com.peterish8.rosit.features.sharing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.FileProvider
import java.io.File
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import com.peterish8.rosit.v2.EASE
import com.peterish8.rosit.v2.NIGHT_INK
import com.peterish8.rosit.v2.ms
import dev.convex.android.ConvexError
import dev.convex.android.MobileConvexClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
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

/** A fresh newest page, followed by the earlier photos already loaded. */
private fun List<JSONObject>.keepingEarlier(shown: List<JSONObject>) =
    this + shown.filter { old -> old.getLong("seq") < (lastOrNull()?.getLong("seq") ?: 0L) }

@Composable
internal fun LiveChat(uid: String, bucket: String, name: String, back: () -> Unit, shut: () -> Unit) {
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
    var draft by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var moments by remember { mutableStateOf(emptyList<JSONObject>()) }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    var taken by rememberSaveable { mutableStateOf<String?>(null) }
    var operationId by rememberSaveable { mutableStateOf("") }
    var sendIssue by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uid, bucket) { MomentWidget.follow(app, uid, bucket) }
    var selected by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val context = LocalContext.current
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
    val sendingMemory = links.any { JSONObject(it.payload).let { p -> p.optBoolean("post") || p.optBoolean("stop") || p.has("op") } }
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
                val follow = list.firstVisibleItemIndex == 0
                rows = if (contiguous && head.isNotEmpty()) cached.mergeChat(batch) else batch
                ready = true
                if (follow && rows.isNotEmpty()) list.scrollToItem(0)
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
                sync.dao.remove(uid, cacheKey)
                moments = emptyList()
                MomentWidget.clear(app)
            }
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
            moments = older().keepingEarlier(moments)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { problem = sharedErrorMessage((e as? SharedRequestException)?.reason ?: "service") }
    }
    fun change(path: String, message: JSONObject, emoji: String? = null) = run {
        api.mutation(path, JSONObject().put("bucketId", bucket).put("seq", message.getLong("seq")).apply { if (emoji != null) put("emoji", emoji) })
        // The live window holds the newest thirty; anything older is fetched again here.
        rows = rows.mergeChat(page(message.getLong("seq") + 1, message.getLong("seq") - 1))
        if (history) moments = older().keepingEarlier(moments)
    }
    val moment: @Composable (JSONObject) -> Unit = { message ->
        Moment(message, service, media, { change("chat:react", message, it) }, { change("chat:removePhoto", message) })
    }
    val live = client
    val pane = if (taken != null) TAKEN else if (picking) PICK else selected ?: if (history) HISTORY else THREAD
    ChatPanes(pane) { shown ->
        when (shown) {
            TAKEN -> taken?.let { path ->
                NewMoment(File(path), loading, sendIssue, { drop() }) { bytes, caption ->
                    // ponytail: not queued like messages; the page stays with Retry until the server has it.
                    if (!loading) { loading = true; sendIssue = null; scope.launch {
                        try {
                            val photo = api.uploadChat(bucket, "image/jpeg", bytes, operationId + "photo")
                            api.mutation("chat:sendPhoto", JSONObject().put("bucketId", bucket).put("operationId", operationId).put("photo", photo).put("caption", caption))
                            File(path).delete(); taken = null
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { sendIssue = sharedErrorMessage((e as? SharedRequestException)?.reason ?: "service") }
                        finally { loading = false }
                    } }
                }
            }
            HISTORY -> Moments(moments, { history = false }, {
                moments.lastOrNull()?.let { last -> run { val more = older(last.getLong("seq")); moments = (moments + more).distinctBy { it.getLong("seq") } } }
            }, moment)
            PICK -> MemoryPicker(name, { picking = false }) { id -> run { sync.share(bucket, id); picking = false } }
            THREAD -> ChatThread(
                name = name, rows = rows,
                waiting = outbox.asReversed().map { JSONObject(it.payload) }.map { it.getString("operationId") to it.getString("text") }
                    .filter { (op, _) -> rows.none { it.optString("op") == op } },
                ready = ready, connecting = !ready && problem == null && !(tried && errors[uid to bucket] != null),
                issue = problem ?: errors[uid to bucket], syncing = sendingMemory, busy = loading, draft = draft, list = list,
                back = back, retry = { problem = null; ChatUpdates.changed(); if (!ready) retry++ }, signIn = shut,
                change = { draft = it }, pick = { picking = true },
                send = { run { sync.send(bucket, draft); draft = ""; list.scrollToItem(0) } },
                earlier = { run { rows = rows.mergeChat(page(rows.last().getLong("seq"))) } },
                snap = { snap() }, history = { history = true }, moment = moment,
            ) { card ->
                if (live == null) Text("A shared memory. It opens when connected.")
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

/** One step deeper comes up from below; going back, it leaves the way it came. At the pace of the app, and at once with reduced motion. */
@Composable
internal fun ChatPanes(pane: String, content: @Composable (String) -> Unit) {
    val move = ms(360); val fade = ms(220)
    AnimatedContent(pane, Modifier.fillMaxSize(), label = "chat", transitionSpec = {
        val deeper = targetState != THREAD
        (fadeIn(tween(fade)) + slideInVertically(tween(move, easing = EASE)) { if (deeper) it / 6 else -it / 12 })
            .togetherWith(fadeOut(tween(fade)) + slideOutVertically(tween(move, easing = EASE)) { if (deeper) -it / 12 else it / 6 })
    }) { content(it) }
}

/** The conversation itself, drawn from what it is given. */
@Composable
internal fun ChatThread(name: String, rows: List<JSONObject>, waiting: List<Pair<String, String>>, ready: Boolean, connecting: Boolean,
    issue: String?, syncing: Boolean, busy: Boolean, draft: String, list: LazyListState, back: () -> Unit, retry: () -> Unit,
    signIn: () -> Unit, change: (String) -> Unit, pick: () -> Unit, send: () -> Unit, earlier: () -> Unit,
    snap: () -> Unit = {}, history: () -> Unit = {}, moment: @Composable (JSONObject) -> Unit = {},
    card: @Composable (String) -> Unit) {
    val appear = tween<Float>(ms(260)); val leave = tween<Float>(ms(160)); val place = tween<IntOffset>(ms(360), easing = EASE)
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        RositHeader(name, RositTint.Buckets, Glyph.Chat, back) { RositIconButton(Glyph.Photo, "Moments", history) }
        if (issue != null) ChatNote {
            Text(issue)
            Row {
                RositTextButton("Retry", retry)
                RositTextButton("Sign in again", signIn)
            }
        } else if (connecting) ChatNote { Text("Connecting…") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (syncing) item("syncing") { ChatNote { Text("Memory update waiting to sync") } }
            items(waiting, key = { it.first }) { (_, text) ->
                Box(Modifier.animateItem(appear, place, leave)) {
                    ChatBubble(true) { Text(text); Text("Waiting to send", style = MaterialTheme.typography.labelSmall) }
                }
            }
            if (ready && rows.isEmpty() && waiting.isEmpty()) item("empty") { ChatNote { Text("Send a few words or tap + to share a memory.") } }
            items(rows, key = { it.getLong("seq") }) { message ->
                Box(Modifier.animateItem(appear, place, leave)) {
                    ChatBubble(message.getBoolean("mine")) {
                        if (message.optBoolean("moment")) moment(message)
                        else if (message.has("text")) Text(message.getString("text")) else card(message.getString("card"))
                    }
                }
            }
            if (ready && (rows.lastOrNull()?.getLong("seq") ?: 1L) > 1) item("earlier") {
                ChatNote { RositTextButton("Earlier messages", earlier, enabled = !busy) }
            }
        }
        ChatComposer(draft, ready, busy, change, pick, send, snap)
    }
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
internal fun ChatComposer(draft: String, ready: Boolean, loading: Boolean, change: (String) -> Unit,
    pick: () -> Unit, send: () -> Unit, snap: () -> Unit = {}) {
    Surface(Modifier.fillMaxWidth().padding(vertical = 8.dp), RoundedCornerShape(32.dp), FROST, Color.White) {
        // With large text the words get a line of their own, above the buttons.
        val tall = LocalDensity.current.fontScale > 1.3f
        val field: @Composable (Modifier) -> Unit = { modifier ->
            OutlinedTextField(draft, { if (it.length <= 500) change(it) }, modifier,
                placeholder = { Text("Message") }, maxLines = 4, enabled = !loading, shape = RoundedCornerShape(22.dp))
        }
        Column(Modifier.padding(6.dp)) {
            if (tall) field(Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                RositIconButton(Glyph.Plus, "Share a memory", pick, ready && !loading)
                RositIconButton(Glyph.Camera, "Take a photo", snap, ready && !loading)
                if (tall) Spacer(Modifier.weight(1f)) else field(Modifier.weight(1f).padding(end = 6.dp))
                RositPrimaryButton("Send", send, enabled = draft.isNotBlank() && !loading)
            }
        }
    }
}

@Composable
internal fun ChatBubble(mine: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(Modifier.widthIn(max = 280.dp).semantics { stateDescription = if (mine) "From you" else "From them" },
            shape = RoundedCornerShape(20.dp, 20.dp, if (mine) 4.dp else 20.dp, if (mine) 20.dp else 4.dp),
            color = if (mine) Color.White else FROST, contentColor = if (mine) NIGHT_INK else Color.White) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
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
        val blocked = shareBlock(m)
        if (blocked != null) AlertDialog(onDismissRequest = { chosen = null }, title = { Text("This one can’t be shared yet") },
            text = { Text(sharedErrorMessage(blocked)) }, confirmButton = { RositTextButton("OK", { chosen = null }) })
        else AlertDialog(onDismissRequest = { chosen = null }, title = { Text("Share with $name?") },
            text = { Text(m.label() + "\n\nEveryone in this bucket can see the photos, recordings, text, letter and transcript. Future edits sync while Rosit is open and signed in. Moving it to the bin stops sharing when connected.", Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { RositTextButton("Share and sync", { chosen = null; share(m.id) }) },
            dismissButton = { RositTextButton("Cancel", { chosen = null }) })
    }
}

private fun MemoryRecord.label() = title.orEmpty().ifBlank { body.orEmpty().take(40).ifBlank { "Memory" } } +
    " · " + DateFormat.getDateInstance().format(Date(eventDate))

@Composable
internal fun CardLabel(title: String, day: Long, photos: Int, voices: Int) {
    Text(title.ifBlank { "Memory" }, style = MaterialTheme.typography.titleMedium)
    Text(DateFormat.getDateInstance().format(Date(day)))
    val parts = listOfNotNull(
        if (photos > 0) "$photos " + if (photos == 1) "photo" else "photos" else null,
        if (voices > 0) "$voices " + if (voices == 1) "recording" else "recordings" else null,
    )
    if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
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
    if (failed) { Text("This memory didn’t open."); TextButton({ attempt++ }, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) { Text("Try again") }; return }
    if (current == null) { Text("Opening memory…"); return }
    if (current.optBoolean("removed")) {
        LaunchedEffect(Unit) { media.evictAll() }
        Text("This memory is no longer shared.")
        return
    }
    val photos = current.getInt("photos")
    val voices = current.getInt("voices")
    Column(if (expanded) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()) else Modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val cover = current.optString("cover")
        if (cover.isNotEmpty()) key(cover) {
            var image by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
            LaunchedEffect(cover) {
                try {
                    val bytes = media.load(service, cover)
                    image = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* The full photo remains available on tap. */ }
            }
            image?.let { Image(it, "Cover photo", Modifier.fillMaxWidth().height(154.dp), contentScale = ContentScale.Crop) }
        }
        CardLabel(current.optString("title"), current.getLong("day"), photos, voices)
        if (!expanded) {
            TextButton(onClick = tap, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) { Text("Open memory") }
        } else {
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
