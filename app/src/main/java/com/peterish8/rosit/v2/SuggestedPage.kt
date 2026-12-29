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
    var showAlbums by remember { mutableStateOf(false) }
    var showExcluded by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<Candidate>()) }
    var albums by remember { mutableStateOf(emptyList<PhotoAlbum>()) }
    var albumProblem by remember { mutableStateOf<String?>(null) }
    var albumsLoading by remember { mutableStateOf(false) }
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
    val scope = prefs.getString("album_scope", null) ?: if (prefs.getBoolean("camera", true)) "camera" else "all"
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
    fun chooseScope(next: String) {
        if (!enabled || !visible || f.st.locked || f.st.s != "suggested" || generation != epoch || !f.canSee() || scope == next) return
        prefs.edit().putString("album_scope", next).putBoolean("camera", next == "camera").apply()
        index.edit().clear().apply()
        rows = emptyList()
        clearOnly = false
        epoch++
    }
    fun block(key: String, set: Set<String>) {
        val before = selections(key)
        val added = set - before
        save(key, before + set)
        f.a.say("Hidden from suggestions", "Undo") { save(key, selections(key) - added) }
    }
    fun excludePhotos(photos: List<Candidate>) {
        if (!enabled || !visible || f.st.locked || f.st.s != "suggested" || generation != epoch || !f.canSee()) return
        val before = selections("excluded_individual")
        val ids = photos.map { it.identity }.toSet()
        val added = ids - before
        val stored = photos.map(Candidate::exclusionSnapshot).toSet()
        val recordsBefore = prefs.getStringSet("excluded_items", emptySet()).orEmpty().toSet()
        prefs.edit()
            .putStringSet("excluded_individual", before + ids)
            .putStringSet("excluded_items", recordsBefore + stored)
            .apply()
        epoch++
        f.a.say("Hidden from suggestions", "Undo") {
            val remainingIds = selections("excluded_individual") - added
            val remainingSnapshots = prefs.getStringSet("excluded_items", emptySet()).orEmpty() - stored
            prefs.edit()
                .putStringSet("excluded_individual", remainingIds)
                .putStringSet("excluded_items", remainingSnapshots)
                .apply()
            epoch++
        }
    }
    fun restorePhoto(photo: Candidate) {
        if (!enabled || !visible || f.st.locked || f.st.s != "suggested" || generation != epoch || !f.canSee()) return
        val records = prefs.getStringSet("excluded_items", emptySet()).orEmpty()
        val snapshots = records.mapNotNull(::excludedCandidate)
        val matched = matchingExcludedCandidates(snapshots, rows, busy)[photo.identity] ?: return
        val remaining = records - matched.exclusionSnapshot()
        val remainingIds = selections("excluded_individual") - setOf(matched.identity, "i${matched.id}")
        prefs.edit()
            .putStringSet("excluded_items", remaining)
            .putStringSet("excluded_individual", remainingIds)
            .apply()
        epoch++
    }
    fun current() = visible && !f.st.locked && f.st.s == "suggested" && generation == epoch &&
        prefs.getBoolean("on", false) && f.canSee()
    LaunchedEffect(generation, visible, access, enabled, showAlbums, clearOnly) {
        albumProblem = null
        if (!enabled || !access || !showAlbums || clearOnly) { albums = emptyList(); albumsLoading = false; return@LaunchedEffect }
        albumsLoading = true
        try {
            val found = photoAlbums(context, ::current)
            if (current()) albums = found
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { if (current()) albumProblem = "Couldn’t list albums. Check photo access and try again." }
        finally { if (current()) albumsLoading = false }
    }
    LaunchedEffect(generation, visible, access) {
        busy = false
        problem = null
        if (!enabled || !access || clearOnly) {
            rows = emptyList()
            if (visible && !access) index.edit().clear().apply()
            return@LaunchedEffect
        }
        busy = true
        try {
            val cache = withContext(Dispatchers.IO) { index.all }
            var previous: Map<String, *> = cache
            scanSuggestions(context, scope, cache, ::current) { batch ->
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
    val legacyExcluded = selections("excluded")
    val individualExcluded = selections("excluded_individual")
    val snapshots = remember(epoch, rows) { prefs.getStringSet("excluded_items", emptySet()).orEmpty() }
    val fingerprintBlocks = if (busy) emptySet() else individualFingerprintBlocks(snapshots, rows)
    val excluded = legacyExcluded + individualExcluded + fingerprintBlocks
    val excludedPhotos = remember(epoch, access, enabled, busy, individualExcluded, legacyExcluded, rows) {
        if (!enabled || !access) emptyList() else {
            val saved = snapshots.mapNotNull(::excludedCandidate)
            val matches = matchingExcludedCandidates(saved, rows, busy)
            rows.filter { current ->
                val matched = matches[current.identity]
                val hasSnapshot = matched != null && (matched.identity in individualExcluded || "i${matched.id}" in individualExcluded)
                hasSnapshot && current.identity !in legacyExcluded && "i${current.id}" !in legacyExcluded && "f${current.fingerprint}" !in legacyExcluded
            }.distinctBy { it.identity }.sortedByDescending { it.time }
        }
    }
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
                val scopeName = when {
                    scope == "all" -> "All albums"
                    scope == "camera" -> "Camera albums"
                    else -> albums.firstOrNull { scope == "bucket:${it.id}" }?.name ?: "Selected album"
                }
                Entry("Photo album", value = scopeName, arrow = true) { showAlbums = !showAlbums }
                if (showAlbums) {
                    Entry("Camera albums", value = if (scope == "camera") "Selected" else null) { chooseScope("camera") }
                    Entry("All albums", value = if (scope == "all") "Selected" else null) { chooseScope("all") }
                    if (albums.isEmpty() && enabled && access) T(albumProblem ?: if (albumsLoading) "Loading albums…" else "No recent albums found.", 15f, 21f, color = SOFT)
                    albums.forEach { album ->
                        Entry(album.name, value = if (scope == "bucket:${album.id}") "Selected" else null) {
                            chooseScope("bucket:${album.id}")
                        }
                    }
                }
                T("Albums with recent photos appear here, limited to what Android lets Rosit see. Camera albums are selected by default.", 15f, 21f, color = SOFT)
                T("Rosit tries to skip screenshots, downloads and documents. Check the photos before keeping them.", 16f, 23f, color = SOFT)
                Entry("Collections and chapters") { f.a.go("stories") }
                if (dismissed.isNotEmpty()) Entry("Show dismissed ideas again", dismissed.size.toString()) { save("dismissed", emptySet()) }
                if (excluded.isNotEmpty()) {
                    Entry("Review excluded photos", if (showExcluded) "Hide" else excludedPhotos.size.takeIf { it > 0 }?.toString() ?: "Review") { showExcluded = !showExcluded }
                    if (showExcluded) {
                        if (!enabled) T("Turn on memory suggestions to review individual exclusions.", 16f, 23f, color = SOFT)
                        else if (!access) T("Allow photo access to review individual exclusions.", 16f, 23f, color = SOFT)
                        else if (excludedPhotos.isEmpty()) T("These exclusions came from an earlier version or are no longer visible. You can still allow them all again.", 16f, 23f, color = SOFT)
                        else excludedPhotos.forEach { ExcludedPhotoLine(it, ::restorePhoto) }
                        Entry("Allow all excluded photos again") {
                            save("excluded", emptySet())
                            save("excluded_individual", emptySet())
                            prefs.edit().remove("excluded_items").apply()
                        }
                    }
                }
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
        if (enabled && access && !clearOnly && !busy && problem == null && rows.isNotEmpty()) {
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
                        f.reviewSuggestion(idea.day, idea.journal, selected.map { it.uri }, idea.title)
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
                            excludePhotos(selected)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
            if (ideas.size > limit) item { Entry("Show more") { limit += 5 } }
        }
    }
}

@Composable
private fun ExcludedPhotoLine(photo: Candidate, restore: (Candidate) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(photo.uri, "Excluded photo", Modifier.size(52.dp, 60.dp), contentScale = ContentScale.Crop)
        T(photo.day.format(DateTimeFormatter.ofPattern("d MMMM")), 16f, 22f, Modifier.weight(1f), color = SOFT)
        Chip("Restore", true, side = 14.dp, onClick = { restore(photo) })
    }
}
