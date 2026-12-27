package com.peterish8.rosit.v2

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import java.time.format.DateTimeFormatter

@Composable
internal fun SuggestedPage(f: Flow) {
    val st = f.st
    val date = st.id?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
    val title = date?.format(day("'Photos for' d MMMM")) ?: "Suggested"
    Sheet(st, "suggested", title, back = { f.a.back() }) {
        if (st.s == "suggested" && !st.locked && !f.quick) SuggestionList(f, date)
    }
}

private fun photoPermissions() = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

@Composable
private fun SuggestionList(f: Flow, date: java.time.LocalDate?) {
    val context = f.context.applicationContext
    val prefs = remember { context.getSharedPreferences("rosit_photo_options", 0) }
    val index = remember { context.getSharedPreferences("rosit_photo_features", 0) }
    var epoch by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<Candidate>()) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var limit by remember { mutableIntStateOf(5) }
    var clearOnly by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        visible = true
        epoch++
        onPauseOrDispose { visible = false; rows = emptyList(); epoch++ }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { epoch++ }
    val generation = epoch
    val enabled = prefs.getBoolean("on", false)
    val camera = prefs.getBoolean("camera", true)
    val access = visible && f.canSee()
    fun mark(key: String, value: Boolean) {
        epoch++
        prefs.edit().putBoolean(key, value).apply()
        if (key == "camera" || key == "on") { index.edit().clear().apply(); rows = emptyList() }
        clearOnly = false
    }
    fun selections(key: String) = prefs.getStringSet(key, emptySet()).orEmpty().toSet()
    fun save(key: String, set: Set<String>) {
        prefs.edit().putStringSet(key, set).apply()
        epoch++
    }
    fun block(key: String, set: Set<String>) {
        val before = selections(key)
        val added = set - before
        save(key, before + set)
        f.a.say("Hidden from suggestions", "Undo") { save(key, selections(key) - added) }
    }
    LaunchedEffect(generation, visible, access) {
        busy = false
        problem = null
        if (!enabled || !access || clearOnly) {
            rows = emptyList()
            if (visible && !access) index.edit().clear().apply()
            return@LaunchedEffect
        }
        fun current() = visible && !f.st.locked && f.st.s == "suggested" && generation == epoch &&
            prefs.getBoolean("on", false) && f.canSee()
        busy = true
        try {
            val cache = withContext(Dispatchers.IO) { index.all }
            var previous: Map<String, *> = cache
            scanSuggestions(context, camera, cache, ::current) { batch ->
                val removed = previous.keys - batch.cache.keys
                val changed = batch.cache.filter { (key, value) -> previous[key] != value }
                withContext(Dispatchers.Main.immediate) {
                    ensureActive()
                    if (!current()) throw CancellationException()
                    val update = index.edit()
                    for (key in removed) update.remove(key)
                    for ((key,value) in changed) update.putString(key,value)
                    update.apply()
                    rows = batch.photos
                }
                previous = batch.cache
            }
        } catch (e: CancellationException) { throw e }
          catch (_: Exception) { problem = "Couldn’t read photos. Check access and try again." }
        finally { if (generation == epoch) { busy = false; if (!current()) rows = emptyList() } }
    }
    val excluded = selections("excluded")
    val dismissed = selections("dismissed")
    val journal = prefs.getBoolean("journal", true)
    val events = prefs.getBoolean("events", true)
    val ideas by produceState(emptyList<Proposal>(), rows, excluded, dismissed, journal, events, date) {
        val copy = rows
        value = withContext(Dispatchers.Default) {
            proposals(if (date == null) copy else copy.filter { it.day == date }, excluded, dismissed, journal, events)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 26.dp, end = 26.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Entry("Memory suggestions", switch = enabled, ink = NIGHT_INK) {
                mark("on", !enabled)
                if (!enabled && !f.canSee()) request.launch(photoPermissions())
            }
            if (!enabled) T("Let Rosit look at the last 30 days of photos on this phone while this page is open. Nothing is uploaded. You can still pick photos yourself.", 17f, 25f, color = SOFT)
            else if (!access) Entry("Allow photo access") { request.launch(photoPermissions()) }
            else if (Build.VERSION.SDK_INT >= 34 && !allowed(context, Manifest.permission.READ_MEDIA_IMAGES))
                Entry("Change selected photos") { request.launch(photoPermissions()) }
            Entry(if (options) "Hide options" else "Photo options", arrow = false) { options = !options }
            if (options) {
                Entry("Journal photos", switch = journal, ink = NIGHT_INK) { mark("journal", !journal) }
                Entry("Individual memories", switch = events, ink = NIGHT_INK) { mark("events", !events) }
                Entry("Camera album only", switch = camera, ink = NIGHT_INK) { mark("camera", !camera) }
                T("Rosit tries to skip screenshots, downloads and documents. Check the photos before keeping them.", 16f, 23f, color = SOFT)
                Entry("Collections and chapters") { f.a.go("stories") }
                if (dismissed.isNotEmpty()) Entry("Show dismissed ideas again", dismissed.size.toString()) { save("dismissed", emptySet()) }
                if (excluded.isNotEmpty()) Entry("Allow excluded photos again") { save("excluded", emptySet()) }
                Entry("Clear photo analysis") {
                    epoch++; clearOnly = true; rows = emptyList(); index.edit().clear().apply()
                    f.a.say("Photo analysis cleared")
                }
            }
            if (enabled && access) {
                if (busy) T("Looking through photos…", 16f, 24f, color = SOFT)
                else {
                    problem?.let { T(it, 16f, 24f) }
                    if (ideas.isEmpty() && problem == null) T("No suggestions yet. You can always pick a photo yourself.", 17f, 24f, color = SOFT)
                    Entry("Refresh", arrow = false) { clearOnly = false; epoch++ }
                }
            }
        }
        if (enabled && access && !clearOnly && rows.isNotEmpty()) {
            items(ideas.filter { date == null || it.day == date }.take(limit), key = { it.key }) { idea ->
                var expanded by remember { mutableStateOf(false) }
                var skip by remember(idea) { mutableStateOf(emptySet<Long>()) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(idea.title, 23f, 30f)
                    val date = idea.day.format(DateTimeFormatter.ofPattern("d MMMM"))
                    T(if (idea.journal) "$date · Journal photos" else "$date · Taken close together", 16f, 22f, color = SOFT)
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        idea.photos.forEachIndexed { i, p ->
                            Tap("Photo ${i+1}", { skip = if (p.id in skip) skip - p.id else skip + p.id },
                                Modifier.size(95.dp), RoundedCornerShape(18.dp), chosen = p.id !in skip) {
                                AsyncImage(p.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (p.id in skip) .32f else 1f)
                            }
                        }
                    }
                    val selected = idea.photos.filterNot { it.id in skip }
                    fun review() {
                        if (f.a.route.substringBefore('/') != "suggested" || !f.canSee() || f.st.locked || generation != epoch || selected.isEmpty()) return
                        if (idea.journal) f.newJournal(idea.day) else f.plus(idea.day)
                        f.picked(selected.map { it.uri })
                        if (!idea.journal) f.c.edit(title = idea.title)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selected.isNotEmpty()) Chip("Review photos", true, ink = NIGHT_INK) { review() }
                        Chip("Later", false) { f.a.back() }
                        Tap("More options", { expanded = !expanded }, Modifier.size(48.dp)) { Glyph(Icon.More) }
                    }
                    if (expanded) {
                        T("Tap a photo to leave it out. Review to talk, write or save a draft.", 16f, 23f, color = SOFT)
                        Entry("Not for me") { block("dismissed", setOf("${idea.kind}:${idea.day}:${idea.fingerprints.joinToString(",")}")) }
                        if (selected.isNotEmpty()) Entry("Exclude selected photos") {
                            block("excluded", selected.flatMap { listOf(it.identity, "f${it.fingerprint}") }.toSet())
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
            if (ideas.size > limit) item { Entry("Show more") { limit += 5 } }
        }
    }
}
