package com.peterish8.rosit.v2

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.features.sharing.SharedAccount
import com.peterish8.rosit.features.sharing.findActivity
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalTime
import java.time.YearMonth

internal fun allowed(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** What the buttons do. The stage shows where we are; this decides where to go next, and makes sure nothing made on the way is lost. */
@Stable class Flow(val st: Stage, val context: Context, private val scope: CoroutineScope, val quick: Boolean = false, val leave: () -> Unit = {}) {
    val a = st.a; val c = st.c; private val m = st.m
    /** Set by the screen: each asks Android for what it needs, then carries on. */
    var askMic: () -> Unit = {}; var askCamera: () -> Unit = {}; var askPhotos: () -> Unit = {}; var openGallery: () -> Unit = {}
    /** When the spoken words started to fall, and when what was understood starts to rise. */
    var fell by mutableStateOf(-1.0); private set
    var tags by mutableStateOf(-1.0); private set
    /** A voice was kept but no words could be made of it on this phone. */
    var mute by mutableStateOf(false)
    var listening by mutableStateOf(false); private set
    /** How far the speech pack is while it is on its way; a negative number when nobody can tell. */
    var fetching by mutableStateOf<Float?>(null); private set
    /** A recording that is being turned into words: how far, or a negative number when nobody can tell, and what there is so far. */
    class Reading(val part: Float, val said: String, val seconds: Float)
    var reading by mutableStateOf<Reading?>(null); private set
    /** It takes long enough to say so. What is ready at once does not flash a message first. */
    var lasting by mutableStateOf(false); private set
    private var patience: Job? = null
    /** Only the newest one speaks for the screen: one that was left behind says nothing any more. */
    private var turn = 0; private var hearing: Job? = null
    private fun reads(now: Reading?) {
        if (now == null) { patience?.cancel(); patience = null; lasting = false }
        else if (patience == null) patience = scope.launch { delay(500); lasting = true }
        reading = now
    }
    var sees by mutableStateOf(false); private set
    /** The camera's own button. */
    var shoot: () -> Unit = {}; var lensReady = false
    /** The letter is later than what was understood; say so, quietly. */
    var late by mutableStateOf(false); private set
    /** The words are here and Rosit asks how to write them, once for every memory. */
    var asking by mutableStateOf(false); private set
    private var answer: (() -> Unit)? = null
    var openMore: (String) -> Unit = {}
    /** Asks the system picker for clips: for a kept memory, or for the one being made. */
    var openVideos: (String?) -> Unit = {}
    var exportLetter: (String) -> Unit = {}
    private val handed = HashSet<String>()
    private var waiting: Job? = null
    private var looking: Job? = null
    private var recordingStartGeneration = 0
    private var recoveryGeneration = 0

    /* ---------- going round ---------- */
    fun back() {
        when {
            st.showing != null -> st.showing = null
            st.ask != null -> st.ask?.close?.invoke()
            st.view -> st.look(false)
            st.sure -> st.sure = false
            st.menu -> st.menu = false
            st.s == "letter" && st.tale.open -> st.tale.close()
            st.adding != null -> st.adding = null
            st.selecting && st.s == "bucket" -> { st.selecting = false; st.select = emptySet() }
            st.s == "letter" && st.read > 1f && st.open?.face?.isNotEmpty() == true -> st.glide(0f)
            st.s == "ring" -> { NightCall.hush(context); a.back() }
            st.s == "how" && a.stack.getOrNull(a.stack.lastIndex - 1)?.substringBefore('/') == "suggested" -> close()
            st.s == "cam" && !quick || st.s == "how" -> a.back()
            st.s == "cam" && c.state.photos.isNotEmpty() -> a.swap("read")
            st.s == "pick" && "read" in a.stack.dropLast(1) -> a.back()
            st.s in MAKING -> close()
            st.s == "share" && (st.sent || st.solo) -> Unit
            else -> a.back()
        }
    }
    /** Whatever was made so far stays in Drafts. */
    fun close() {
        if (c.state.saving || c.state.finishing || c.state.kept) return
        waiting?.cancel(); val working = st.s == "write" && answer == null
        val journal = c.state.draft.journal?.day
        val fromSuggestions = a.stack.takeWhile { it !in MAKING }.lastOrNull()
            ?.takeIf { it.substringBefore('/') == "suggested" }
        c.saveDraft { saved ->
            clear()
            if (quick) leave()
            else {
                if (journal != null) returnToJournal(journal)
                else if (fromSuggestions != null) while (a.route != fromSuggestions && a.back()) Unit
                else a.reset()
                if (working) a.say("Your letter will be waiting in Drafts")
                else if (saved && journal == null) a.say("Saved in Drafts", "Open") { a.go("drafts") }
                else if (saved) a.say("Thought saved as a draft")
            }
        }
    }

    private fun returnToJournal(date: String) {
        val journal = "journal/$date"
        if (journal in a.stack) {
            while (a.route != journal && a.back()) Unit
        } else a.reset(journal)
    }
    fun addRecording(memory: Mem) {
        if (memory.guest != null || st.s != "letter") return
        st.menu = false
        clear()
        val route = a.route
        val lockAtStart = st.lockEpoch
        val request = ++recordingStartGeneration
        c.beginRecordingFor(memory.id) {
            if (request != recordingStartGeneration || lockAtStart != st.lockEpoch || st.locked ||
                a.route != route || st.s != "letter" || st.open?.id != memory.id) return@beginRecordingFor
            a.go("how")
            talk()
        }
    }
    private fun clear() { st.chosen = emptyList(); st.roll = emptyList(); st.hold = false; handed.clear(); mute = false; listening = false; fell = -1.0; tags = -1.0; st.offered = null; asking = false; answer = null }

    /** Starts a memory. On the calendar it belongs to the day that was chosen there. */
    fun newJournal(day: java.time.LocalDate) {
        if (day > java.time.LocalDate.now()) return
        plus(on = day, journalDay = day)
    }
    fun reviewSuggestion(day: java.time.LocalDate, journal: Boolean, photos: List<Uri>, title: String) {
        if (journal && day > java.time.LocalDate.now()) return
        c.begin(on = day, journalDay = day.takeIf { journal })
        clear()
        picked(photos)
        hand()
        if (!journal) c.edit(title = title)
        a.go("how")
    }
    fun plus(on: java.time.LocalDate? = if (st.s == "days" && st.picked) st.day else null, journalDay: java.time.LocalDate? = null) {
        if (st.adding == null) st.ripple(195f, 784f + st.dy)
        c.begin(on = on, journalDay = journalDay); clear()
        if (a.route.startsWith("bucket/")) {
            val id = a.route.substringAfter('/')
            a.library.buckets.find { it.id == id }?.let { c.choose(it, null) }
        }
        a.go("pick"); recent()
    }
    /** From the home-screen widget: the page that asks "Talk or write?". It never listens by itself. */
    fun speak() { c.begin(); clear(); a.reset("how") }
    /** Holds a memory at the top of Home, or lets it go. */
    fun pin(m: Mem) {
        // One in the bin is not at the top of Home, so it does not take a place there.
        val before = st.pins; val live = before.filter { id -> st.lib.memories.any { it.id == id } }; val on = m.id !in live
        if (on && live.size >= MOST_PINS) { a.say("The top of Home holds $MOST_PINS. Let one go first."); return }
        fun set(next: List<String>) { st.pins = next; V2Store.update(context) { it.copy(pins = next) } }
        set(if (on) live + m.id else live - m.id)
        if (on) st.m.later(.35) { st.feel(Touch.Land) }
        a.say(if (on) "Pinned to the top of Home" else "Not pinned any more", "Undo") { set(before) }
    }
    private var ringingDay: java.time.LocalDate? = null
    fun ring(day: java.time.LocalDate = java.time.LocalDate.now()) { ringingDay = day; a.reset("ring") }
    fun answer() {
        if (a.route != "ring" || st.locked) return
        val day = ringingDay ?: NightCall.journalDay(context)
        ringingDay = null
        NightCall.answered(context); c.begin(true, journalDay = day); clear(); talk()
    }
    fun later(again: Again) { NightCall.later(context, again); st.again = again; c.saveDraft { }; clear(); a.reset("later") }

    /* ---------- choosing photos ---------- */
    fun canSee() = when {
        Build.VERSION.SDK_INT >= 34 -> allowed(context, Manifest.permission.READ_MEDIA_IMAGES) || allowed(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> allowed(context, Manifest.permission.READ_MEDIA_IMAGES)
        else -> allowed(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    /** The newest photos on the phone, only if the owner let Rosit see them. They are looked at, not copied, until one is picked. */
    fun recent() {
        sees = !quick && canSee(); if (!sees) return
        looking?.cancel(); looking = scope.launch {
            val found = runCatching { withContext(Dispatchers.IO) { newest() } }.getOrDefault(emptyList())
            if (st.s !in setOf("pick", "add", "write", "home") && a.route !in setOf("pick", "add")) return@launch
            val have = st.roll.map { it.key }.toSet(); st.roll = st.roll + found.filter { it.first.key !in have }.map { it.first }
            val midnight = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            st.offered = found.firstOrNull { it.second >= midnight }?.first?.key
        }
    }
    private fun newest(): List<Pair<Shot, Long>> {
        val out = ArrayList<Pair<Shot, Long>>(); val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val query = android.os.Bundle().apply { putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, 40); putStringArray(android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.MediaColumns.DATE_ADDED)); putInt(android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION, android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING) }
        context.contentResolver.query(all, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED), query, null)?.use { while (it.moveToNext() && out.size < 40) { val uri = ContentUris.withAppendedId(all, it.getLong(0)); out += Shot(uri.toString(), uri) to it.getLong(1) * 1000 } }
        return out
    }
    fun choose(key: String) {
        if (key !in st.chosen && st.chosen.size >= MOST_PHOTOS) { a.say("One memory holds $MOST_PHOTOS photos"); return }
        st.feel(Touch.Tick); st.chosen = if (key in st.chosen) st.chosen - key else st.chosen + key
    }
    /** What came back from the phone's picker: photos join the choice, clips go straight into the draft. */
    fun chosen(uris: List<Uri>) {
        val (clips, photos) = uris.partition { context.contentResolver.getType(it)?.startsWith("video/") == true }
        if (clips.isNotEmpty()) c.addVideos(clips)
        picked(photos)
    }
    fun picked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val room = MOST_PHOTOS - st.chosen.size; val fresh = uris.map { Shot(it.toString(), it) }.filter { n -> st.roll.none { it.key == n.key } }
        st.roll = fresh + st.roll; st.chosen = st.chosen + uris.map(Uri::toString).filter { it !in st.chosen }.take(maxOf(0, room))
        if (room > 0) st.feel(Touch.Land)
        if (uris.size > room) a.say("One memory holds $MOST_PHOTOS photos")
    }
    /** Hands the chosen photos to the draft, in the order they were picked, and takes out what was let go. */
    private fun hand() {
        for ((key, item) in c.origin.toMap()) if (key !in st.chosen) { c.origin.remove(key); handed -= key; if (c.origin.values.none { it.stagingId == item.stagingId }) c.drop(item) }
        val fresh = st.chosen.filter { it !in handed && it !in c.origin }; handed += fresh
        val by = st.roll.associateBy { it.key }
        val uris = fresh.mapNotNull { k -> (by[k]?.model as? Uri)?.let { it to k } }
        if (uris.isNotEmpty()) c.add(uris.map { it.first }, uris.map { it.second })
    }
    /** A photo that could not be opened is let go, so the screen never promises what the memory will not hold. */
    fun settle() {
        if (c.state.adding > 0 || handed.isEmpty()) return
        val lost = handed.filter { it !in c.origin }; if (lost.isNotEmpty()) { handed -= lost.toSet(); st.chosen = st.chosen - lost.toSet() }
        st.roll = st.roll.map { s -> val item = c.origin[s.key]; if (item != null && s.model is File && s.model != c.file(item)) s.copy(model = c.file(item)) else s }
    }
    fun pickDone() {
        if (st.chosen.isEmpty() && c.state.videos.isEmpty() && c.state.adding == 0 && !c.state.call && "read" !in a.stack) return
        hand()
        when { "read" in a.stack.dropLast(1) -> a.back(); c.state.call -> letter(2.9, .35); else -> a.go("how") }
    }
    fun camera() { if (allowed(context, Manifest.permission.CAMERA)) a.go("cam") else askCamera() }
    fun shot(file: File) {
        val one = Shot(file.name, file); st.snap(one); st.roll = listOf(one) + st.roll; st.chosen = st.chosen + one.key; handed += one.key; c.add(file, one.key)
        if (!st.still) m.jump("flash", .85f); m.to("flash", 0f, 7f)
        m.later(.32) { st.landed(one); st.feel(Touch.Land) }
    }
    /** As many instants as wanted, then on to where the camera was opened for. */
    fun shotsDone() = when {
        "read" in a.stack -> { while (a.route != "read" && a.back()) Unit }
        quick -> a.swap("read")
        c.state.call -> a.reset("add")
        // Talk or write? Nobody has to speak to keep a day.
        else -> a.go("how")
    }

    /* ---------- talking ---------- */
    fun talk() { if (allowed(context, Manifest.permission.RECORD_AUDIO)) record() else askMic() }
    fun record() {
        waiting?.cancel(); mute = false; fell = -1.0; tags = -1.0; st.hold = false; hand(); c.talk()
        val to = if (c.state.call) "call" else "talk"; if (a.route == "pick" || a.route == "cam") a.go(to) else a.swap(to)
    }
    /** No microphone, or simply not in the mood: the same page, to be written by hand. */
    fun type() { waiting?.cancel(); hand(); mute = false; typing = a.route == "how" || a.route == "pick"; if (c.state.recording) c.doneTalking { a.swap("read") } else if (a.route == "pick") a.go("read") else a.swap("read") }
    /** Chosen to write: the page opens with the keyboard ready. */
    var typing = false
    fun pause() { st.hold = !st.hold; c.hold(st.hold) }

    /** The recording is whole, so all of it is listened to, and the screen says how far that is. Null when it did not work. */
    private suspend fun writeDown(voice: File, with: Hearing = Hearing.of(context)): String? {
        val long = (voice.length() - WavFile.HEADER).coerceAtLeast(0) / WavFile.BYTES_PER_SECOND.toFloat()
        val now = ++turn; reads(Reading(-1f, "", long))
        try { return with.words(voice) { part, said -> if (turn == now) reads(Reading(part, said, long)) } } finally { if (turn == now) reads(null) }
    }
    /** Rosit's own ears are the ones that listen. Their last words come a moment after the voice ends. */
    private fun own() = Hearing.of(context) is OwnHearing

    fun done() {
        if (c.state.finishing) return
        if (fetching == null) hearing?.cancel(); val now = ++turn
        // Words whose end is still being worked out stay where they are until it is there.
        val call = c.state.call; val own = own(); fell = if (own) -1.0 else m.trip; tags = -1.0; if (own) reads(Reading(-1f, "", c.seconds)); st.hold = false; a.swap("write")
        c.doneTalking { heard ->
            if (turn == now) reads(null)
            val voice = c.state.voice; val id = c.state.draft.id
            val target = c.state.draft.recordingTargetId
            if (target != null && voice == null) {
                clear()
                while (a.route != "memory/$target" && a.back()) Unit
                a.say("No recording was added")
                return@doneTalking
            }
            if (target != null && voice != null) {
                waiting = scope.launch {
                    if (!heard || c.cut) {
                        writeDown(c.file(voice))?.takeIf { it.isNotBlank() }?.let {
                            c.acceptTranscript(id, voice.stagingId, it, whole = true)
                        }
                    }
                    if (a.route != "write" || c.state.draft.id != id) return@launch
                    c.attachRecording(target) { saved ->
                        clear()
                        a.reload()
                        if (a.route == "write") {
                            while (a.route != "memory/$target" && a.back()) Unit
                            if (saved) {
                                a.say(if (c.state.said.isNotBlank()) "Recording added" else "Recording added without words")
                            } else a.say("Couldn’t add the recording", "Drafts") { a.go("drafts") }
                        }
                    }
                }
                return@doneTalking
            }
            if (voice == null || heard && !c.cut) { if (own && heard) fell = m.trip; after(call, heard); return@doneTalking }
            // Signed-in owners get the fast one-tap cloud option immediately; the recording is not sent until they choose it.
            // Who chose Rosit's own ears has said which one comes first.
            if (!own && !BuildConfig.DEBUG && voice.byteCount <= LONGEST_ONLINE && SharedAccount(context).signedIn) {
                after(call, false)
                return@doneTalking
            }
            // The live words did not come, or stopped halfway. The recording is whole, so the phone listens to that instead.
            waiting?.cancel(); waiting = scope.launch {
                val all = writeDown(c.file(voice)); if (!all.isNullOrBlank()) c.acceptTranscript(id, voice.stagingId, all, whole = true)
                else if (all == null && c.state.said.isNotBlank() && a.route == "write") a.say("Only part of it could be written down. Your voice is safe.")
                if (c.state.draft.id == id && a.route == "write") { if (fell < 0 && c.state.said.isNotBlank()) { settled(); fell = m.trip }; after(call, c.state.said.isNotBlank()) }
            }
        }
    }
    /** A moment to see the finished words before they go. */
    private suspend fun settled() { if (!st.still) delay((450 / m.pace).toLong()) }
    private fun after(call: Boolean, heard: Boolean) {
        val again = if (call && heard) understand(c.state.said, LocalTime.now().toSecondOfDay() / 60) else null
        when {
            again != null -> later(again)
            !heard -> { mute = c.state.voice != null; waiting?.cancel(); waiting = scope.launch { delay((900 / m.pace).toLong()); if (a.route == "write") a.swap(if (call) "add" else "read") } }
            else -> ask { compose(); if (call) { recent(); waiting?.cancel(); waiting = scope.launch { delay((2100 / m.pace).toLong()); if (a.route == "write") a.swap("add") } } else letter(2.9, .35) }
        }
    }
    /** A diary, a text or just the facts: asked each time, because each memory is different. */
    private fun ask(then: () -> Unit) { val elsewhere = a.route != "write"; if (elsewhere) a.swap("write"); waiting?.cancel(); late = false; tags = -1.0; answer = then
        // From another page no words are falling, and turning the page drops what was left for later. So the question is there when the page is.
        if (elsewhere) { asking = true; return }
        // The spoken words finish falling first, so nothing crosses the question.
        m.later(max(0.0, if (fell < 0) 0.0 else fell + 1.7 - m.trip)) { if (answer === then) asking = true }
    }
    fun answer(style: Int) {
        val go = answer ?: return; asking = false; answer = null
        V2Store.update(context) { it.copy(voice = style) }; told = style
        val account = SharedAccount(context); val activity = context.findActivity()
        if (activity != null && V2Store.now(context).online && account.currentUser != null && !account.signedIn) scope.launch { account.renew(activity); go() } else go()
    }
    /** How the letter now being made was asked for. */
    private var told = MINE
    /** For a restyle, when writing online is switched on. It says why when it cannot. */
    private fun restyler(): LetterWriter? = if (!V2Store.now(context).online) null else LetterWriter { said, voice ->
        if (said.length > 3000) throw CloudProblem("long")
        val activity = context.findActivity() ?: throw CloudProblem("signin")
        if (!SharedAccount(context).renew(activity)) throw CloudProblem("signin")
        CloudLetter(context, java.util.UUID.randomUUID().toString()).write(said, voice)
    }
    private fun untold(reason: String) = a.say(when (reason) {
        "signin" -> "Sign in with Google again to restyle. Your words are unchanged."
        "wait" -> "Too many at once. Wait a minute, then try again."
        "long" -> "This is too long to restyle online. Your words are unchanged."
        "offline" -> "You are offline. Your words are unchanged."
        "off" -> "Only tidied. Turn on online writing in Settings for a full rewrite."
        else -> "It could not be rewritten. Try again."
    })
    /** The letter on the page, before it is kept. */
    fun retold() {
        val s = c.state; val story = s.draft.story ?: return
        val typed = s.said.isBlank()
        val source = if (typed) s.draft.sourceText ?: story else s.said
        if (typed && s.draft.sourceText == null) return
        st.tale.begin("${s.draft.id} ${source.hashCode()}", source, story, if (typed) MINE else told.also { told = MINE }, typed)
    }
    /** Tells it another way: on the page being made it is typed in, on a kept memory it is only shown until it is kept. */
    fun tell(style: Int) {
        if (st.s == "read") {
            val draft = c.state.draft
            c.preserveTypedSource(draft.story.orEmpty())
            retold()
            if (c.state.said.isBlank()) st.tale.open = true
            val source = c.state.said.ifBlank { c.state.draft.sourceText.orEmpty() }
            st.tale.tell(style, source, draft.story.orEmpty(), scope, restyler(), ::untold) {
                if (c.state.draft.id == draft.id && !c.state.saving && !c.state.kept) c.edit(letter = it)
            }
        } else st.open?.let { memory ->
            tellAgain()
            st.tale.tell(style, memory.writtenLetter, st.tale.preview ?: memory.letter, scope,
                if (style in 0..2) restyler() else null, ::untold) { st.tale.preview = it }
        }
    }
    fun tellAgain() {
        st.open?.let { memory ->
            val written = memory.writtenLetter
            val original = memory.record.sourceText.orEmpty().ifBlank { memory.record.transcript.orEmpty() }
                .ifBlank { written }
            st.tale.begin(SavedRewrite(memory.id, written, original), original, memory.letter,
                preserveOriginal = true)
        }
    }
    fun keepTold() { val e = st.open ?: return; val text = st.tale.preview ?: return; a.retell(e, text) { st.tale.open = false } }
    /** There are words, but nobody was asked yet how to write them. */
    private fun unasked() = c.state.said.isNotBlank() && c.state.draft.story == null && c.state.draft.title == null && !c.writes
    private fun compose() { c.write(V2Store.now(context).voice, V2Store.now(context).online && c.state.said.length <= 3000 && SharedAccount(context).signedIn) }

    /** Waits for the letter while what was understood drifts past, then opens it. */
    private fun letter(least: Double, rise: Double?) {
        if (rise != null) tags = m.trip + rise
        if (a.route != "write") a.swap("write")
        late = false
        waiting?.cancel(); waiting = scope.launch {
            delay(if (st.still) 400 else (least * 1000 / m.pace).toLong()); late = true
            snapshotFlow { c.state.draft.story != null || c.state.problem != null || c.state.said.isBlank() }.first { it }
            snapshotFlow { c.state.adding }.first { it == 0 }
            late = false; if (a.route == "write") a.swap("read")
        }
    }
    fun addDone() { hand(); if (mute) a.swap("read") else letter(2.9, .35) }
    fun found() { val k = st.offered ?: return; st.chosen = if (k in st.chosen) st.chosen - k else st.chosen + k }

    fun open(id: String) = scope.launch {
        val route = a.route
        val epoch = st.lockEpoch
        val request = ++recoveryGeneration
        val current = { request == recoveryGeneration && a.route == route && st.lockEpoch == epoch && !st.locked }
        if (!c.open(id, current)) { if (current()) a.say("That draft could not be opened"); return@launch }
        if (!current()) return@launch
        clear(); val photos = c.state.photos
        st.roll = photos.map { Shot("g:${it.stagingId}", c.file(it)) }; photos.forEach { c.origin["g:${it.stagingId}"] = it }; st.chosen = st.roll.map { it.key }
        val working = a.library.drafts.any { it.draft.id == id && it.job?.state == LetterJobs.WORKING }
        val recoveryTarget = c.state.draft.recordingTargetId
        if (recoveryTarget != null) {
            showRecordingRecovery(id, returnToDrafts = a.route in MAKING)
            return@launch
        }
        mute = c.state.voice != null && c.state.said.isBlank() && c.state.draft.story.isNullOrBlank()
        val ask = !working && unasked()
        a.go(if (working || ask) "write" else "read"); if (working) letter(1.2, .2) else if (ask) ask { compose(); letter(1.6, .2) }
    }
    private fun showRecordingRecovery(id: String, returnToDrafts: Boolean) {
        val route = a.route
        val epoch = st.lockEpoch
        val request = ++recoveryGeneration
        val current = { request == recoveryGeneration && a.route == route && st.lockEpoch == epoch && !st.locked }
        val targetId = c.state.draft.recordingTargetId ?: return
        val target = a.library.memories.firstOrNull { it.id == targetId }
        val trashed = a.library.trash.firstOrNull { it.id == targetId }
        fun leaveDrafts() {
            if (!current()) return
            st.ask = null
            if (returnToDrafts) a.reset("drafts")
        }
        if (target != null && c.state.voice != null) {
            st.ask = Ask("Add this recording?", "It belongs with ${target.title}. You can add it there or keep it as a new memory.", "Add it", "Keep separately",
                close = ::leaveDrafts,
                run = {
                    if (!current()) return@Ask
                    st.ask = null
                    c.attachRecording(targetId) { saved ->
                        if (!current()) return@attachRecording
                        a.reload()
                        if (saved) { a.reset("memory/$targetId"); a.say("Recording added") }
                        else a.say("Couldn’t add the recording. It is still in Drafts.", "Open Drafts") { a.go("drafts") }
                    }
                },
                noRun = {
                    if (!current()) return@Ask
                    st.ask = null
                    keepRecoveredAsNew(id, current)
                })
        } else if (c.state.voice == null && c.voiceWaiting()) {
            st.ask = Ask("Recording still in Drafts", "It could not be opened just now. Free some space on this phone, then try again. Nothing is lost.", "Try again", "Leave it in Drafts",
                close = ::leaveDrafts,
                run = { if (current()) { st.ask = null; open(id) } },
                noRun = ::leaveDrafts)
        } else {
            val reason = if (trashed != null) "That memory is in the Bin." else if (target == null) "That memory is no longer here." else "There is no saved audio to add."
            st.ask = Ask("Recording still in Drafts", "$reason Your words and recording are still here.", "Keep as a new memory", "Leave it in Drafts",
                close = ::leaveDrafts,
                run = {
                    if (!current()) return@Ask
                    st.ask = null
                    keepRecoveredAsNew(id, current)
                },
                noRun = ::leaveDrafts)
        }
    }

    private fun keepRecoveredAsNew(id: String, current: () -> Boolean) {
        scope.launch {
            if (!current()) return@launch
            if (c.keepRecordingAsNew()) { if (current()) open(id) }
            else if (current()) a.say("The recording is still in Drafts. Nothing was changed.")
        }
    }
    /** After the lock, or after Android ended the app: the photos of what was being made are on the table again. */
    fun rejoin() {
        if (a.route !in MAKING || st.roll.isNotEmpty() && a.route != "write") return
        if (c.state.empty && c.state.said.isBlank() && !c.state.recording) { if (a.route != "pick" && a.route != "cam") a.reset(); if (a.route == "pick") recent(); return }
        c.state.draft.recordingTargetId?.let { target ->
            // Added while Rosit was locked: there is nothing left to ask.
            if (c.state.kept) { a.reset("memory/$target"); return }
            // Still being recorded, or already on its way into the memory: that goes on by itself.
            if (c.state.recording || c.state.finishing || c.state.saving || waiting?.isActive == true) { st.hold = c.state.held; return }
        }
        val route = a.route; val photos = c.state.photos; clear(); c.origin.clear()
        st.roll = photos.map { Shot("g:${it.stagingId}", c.file(it)) }; photos.forEach { c.origin["g:${it.stagingId}"] = it }; st.chosen = st.roll.map { it.key }
        st.hold = c.state.held; mute = c.state.voice != null && c.state.said.isBlank() && c.state.draft.story.isNullOrBlank()
        if (c.state.draft.recordingTargetId != null) {
            showRecordingRecovery(c.state.draft.id, returnToDrafts = true)
            return
        }
        when {
            c.state.recording -> Unit
            route == "write" -> if (unasked()) ask { compose(); letter(1.6, .2) } else letter(1.2, .2)
            route == "talk" || route == "call" || route == "add" -> a.swap("read")
            route == "pick" || route == "cam" -> recent()
        }
    }

    /** Photos sent to Rosit from another app. */
    fun receiveText(text: String) {
        c.begin(); clear()
        c.edit(letter = text)
        a.reset("read")
    }
    fun receive(photos: List<Uri>) { c.begin(); clear(); picked(photos); hand(); a.reset("pick") }

    /** Fetches the speech pack if it is not here yet, then listens to the kept recording. Nothing leaves the phone. */
    fun hear(with: Hearing = Hearing.of(context)) {
        val item = c.state.voice ?: return; val id = c.state.draft.id; if (listening) return
        listening = true
        hearing = scope.launch {
            try {
                if (with.state() != Hearing.State.Ready) { fetching = -1f
                    with.download().collect { fetching = it }
                    // Android may still be asking, or fetching, when the download says it is done.
                    kotlinx.coroutines.withTimeoutOrNull(600_000) { var idle = 0; while (idle < 20) { val now = with.state(); if (now == Hearing.State.Ready) break; if (now != Hearing.State.Downloading) idle++; kotlinx.coroutines.delay(1_000) } } }
                fetching = null
                when (val words = writeDown(c.file(item), with)) {
                    null -> a.say("It could not be written out. Your voice is safe.")
                    "" -> a.say("No words were heard in it. You can write them here.")
                    else -> if (a.route == "read" && c.acceptTranscript(id, item.stagingId, words)) { mute = false; ask { compose(); letter(1.6, .2) } }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { a.say("The speech pack did not arrive. Your voice is safe. Try again.") } finally { listening = false; fetching = null }
        }
    }

    /** One recording, once, because it was asked for. */
    fun transcribe() {
        val item = c.state.voice ?: return; val id = c.state.draft.id; if (listening) return
        listening = true
        scope.launch {
            try {
                context.findActivity()?.let { SharedAccount(context).renew(it) }
                when (val heard = transcribeRecording(context.applicationContext, c.file(item))) {
                    is Heard.Words -> if (a.route == "read" && c.acceptTranscript(id, item.stagingId, heard.text)) { mute = false; ask { compose(); letter(1.6, .2) } }
                    Heard.Silence -> a.say("No words were heard in it. You can write them here.")
                    Heard.Failed -> a.say("It could not be written out. Your voice is safe.")
                }
            } catch (e: CancellationException) { throw e } finally { listening = false }
        }
    }

    fun keep() {
        if (c.state.adding > 0) { a.say("Still adding to this memory"); return }
        if (c.state.empty && c.state.said.isBlank()) { a.say("Add a photo or a few words first"); return }
        val first = st.chosen.firstOrNull()
        c.keep { id -> scope.launch {
            if (quick) { android.widget.Toast.makeText(context, "Kept in Rosit", android.widget.Toast.LENGTH_SHORT).show(); leave(); return@launch }
            a.set { it.copy(onboardingStep = "done") }; a.reload()
            withTimeoutOrNull(4000) { snapshotFlow { a.library.memories.any { it.id == id } }.first { it } }
            val kept = a.library.memories.firstOrNull { it.id == id } ?: run {
                clear(); a.reset(); a.say("Memory kept. Refresh to see it.", "Refresh") { a.reload() }
                return@launch
            }
            st.month = YearMonth.from(kept.at); st.day = kept.day; st.nth = maxOf(0, st.onDay(kept.day).indexOf(kept)); st.picked = false
            c.state.draft.journal?.let { row ->
                val date = java.time.LocalDate.parse(row.day)
                st.day = date
                st.month = YearMonth.from(date)
                st.journalFocus = id
                clear()
                returnToJournal(row.day)
                a.say("Added to your journal", "Open") { a.go("memory/$id") }
                return@launch
            }
            val origin = a.stack.takeWhile { it !in MAKING }.lastOrNull()
            st.adopt(first, id)
            when {
                origin == "days" || c.state.dated || c.state.call -> a.reset("days")
                origin?.startsWith("bucket/") == true && kept.buckets.any { it.id == origin.substringAfter('/') } ->
                    a.reset("buckets", origin)
                origin == "all" -> a.reset("all")
                else -> a.reset()
            }
            st.route(a.route); clear()
            if (a.route != "days") {
                st.feel(Touch.Kept)
                a.say("Memory kept", "Open") { a.go("memory/$id") }
                return@launch
            }
            m.later(.75) { val (x, y) = st.cell(kept.day); st.ripple(x, y); st.feel(Touch.Kept) }
        } }
    }

    companion object { val MAKING = setOf("pick", "cam", "how", "talk", "call", "write", "read", "add") }
}
