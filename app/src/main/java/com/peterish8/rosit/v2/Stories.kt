package com.peterish8.rosit.v2

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.data.StoryRow
import com.peterish8.rosit.design.*
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Library.storyItems(): List<StoryItem> {
    val own = memories.filter { it.guest == null }
    val moments = own.filter { it.id !in journals }.map { m ->
        StoryItem("memory:${m.id}", m.title.ifBlank { "Memory" }, m.day, m.face.firstOrNull(),
            "memory/${m.id}", m.buckets.associate { it.id to it.name })
    }
    val days = own.filter { it.id in journals }.groupBy { journals.getValue(it.id).day }
    val reflections = days.map { (date, entries) ->
        val localDate = LocalDate.parse(date)
        val cover = entries.sortedBy { journals.getValue(it.id).created }.firstNotNullOfOrNull { it.face.firstOrNull() }
        StoryItem("day:$date", "Journal · ${localDate.format(day("d MMMM yyyy"))}", localDate, cover, "journal/$date",
            entries.flatMap { it.buckets }.associate { it.id to it.name })
    }
    return (moments + reflections).sortedByDescending { it.date }
}

private fun StoryRow.summary(index: Map<String, StoryItem>): StoryItem {
    val links = members()
    return StoryItem("collection:$id", title, start?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: links.mapNotNull { index[it]?.date }.minOrNull(),
        links.firstNotNullOfOrNull { index[it]?.photo }, "stories/$id")
}

@Composable internal fun StoriesPage(f: Flow) {
    val st = f.st
    val a = f.a
    val addDay = st.id?.takeIf { it.startsWith("day:") }
    var editing by remember(st.locked, st.id) { mutableStateOf<StoryRow?>(null) }
    var chapters by remember(st.locked) { mutableStateOf(false) }
    var deleting by remember(st.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun back() {
        if (busy) return
        when {
            deleting -> deleting = false
            editing != null -> editing = null
            else -> a.back()
        }
    }
    val active = !st.locked && st.s == "stories"
    BackHandler(active && (editing != null || deleting || busy)) { back() }
    Sheet(st, "stories", when {
        editing != null -> "Edit story"
        addDay != null -> "Add day to a story"
        else -> "Stories"
    }, back = { back() }) {
        if (st.locked || !a.library.loaded) return@Sheet
        val db = remember { RositData.database(f.context.applicationContext) }
        val scope = rememberCoroutineScope()
        var rows by remember { mutableStateOf<List<StoryRow>?>(null) }
        var failure by remember { mutableStateOf(false) }
        var retry by remember { mutableIntStateOf(0) }
        LaunchedEffect(active, retry) {
            if (active) try {
                failure = false
                rows = db.stories().all()
            } catch (ex: CancellationException) { throw ex }
            catch (_: Exception) { failure = true }
        }
        val stories = rows
        if (failure || stories == null) {
            if (failure) RositSecondaryButton("Couldn’t load stories. Try again", { retry++ })
            else T("Loading stories…", 18f, 24f, Modifier.padding(28.dp))
            return@Sheet
        }
        val lib = a.library
        val sources by produceState<List<StoryItem>?>(null, lib) {
            value = withContext(Dispatchers.Default) { lib.storyItems() }
        }
        val content = sources ?: return@Sheet
        val byId = remember(stories) { stories.associateBy { it.id } }
        val index = remember(content, stories) {
            val base = content.associateBy { it.ref }
            base + stories.filter { it.kind != "chapter" }.map { it.summary(base) }.associateBy { it.ref }
        }
        val selected = st.id?.let(byId::get)
        fun persist(row: StoryRow, remove: Boolean = false) {
            if (busy || !active || st.locked) return
            busy = true
            scope.launch {
                try {
                    val now = System.currentTimeMillis()
                    rows = db.withTransaction {
                        val dao = db.stories()
                        val current = dao.all()
                        check(current.firstOrNull { it.id == row.id } == byId[row.id])
                        if (remove) {
                            dao.remove(row.id)
                            val ref = "collection:${row.id}"
                            current.filter { it.kind == "chapter" && ref in it.members() }.forEach {
                                dao.put(it.withMembers(it.members() - ref).copy(updated = now))
                            }
                        } else dao.put(row.copy(title = row.title.trim(), created = byId[row.id]?.created ?: now, updated = now))
                        dao.all()
                    }
                    runCatching { com.peterish8.rosit.data.LibraryFolderBackup.schedule(f.context.applicationContext) }
                    if (!st.locked && st.s == "stories") {
                        editing = null
                        deleting = false
                        if (remove) a.back()
                        else if (addDay != null) {
                            a.swap("stories/${row.id}")
                            a.say("Day added")
                        } else a.go("stories/${row.id}")
                    }
                } catch (ex: CancellationException) { throw ex }
                catch (_: Exception) { a.say("Couldn’t save. Reopen Stories and try again.") }
                finally { busy = false }
            }
        }
        val editor = editing
        val padding = PaddingValues(start = 26.dp, end = 26.dp, bottom = (st.foot + 72f).dp)
        when {
            editor != null -> StoryEditor(editor, index, padding, busy, { if (!busy) editing = it }, { persist(editor) })
            selected != null -> key(selected.id) {
                val links = selected.members()
                val timeline = if (selected.kind == "chapter") links.sortedBy { index[it]?.date ?: LocalDate.MAX } else links
                LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    selected.summary(index).photo?.let { photo ->
                        item { AsyncImage(photo, null, Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop) }
                    }
                    item { T(selected.title, 26f, 32f) }
                    val range = listOfNotNull(selected.start, selected.end ?: "Open".takeIf { selected.kind == "chapter" }).joinToString(" – ")
                    if (range.isNotEmpty()) item { T(range, 16f, 22f, color = NIGHT_META) }
                    if (selected.description.isNotBlank()) item { T(selected.description, 18f, 26f, weight = 400) }
                    item { RositSecondaryButton("Edit and add", { editing = selected }) }
                    if (timeline.isEmpty()) item { T("Add a memory or journal to begin.", 18f, 24f, color = NIGHT_META) }
                    items(timeline) { ref ->
                        val link = index[ref]
                        if (link != null) StoryLine(link) { link.route?.let(a::go) }
                        else T("Unavailable on this phone", 16f, 24f, color = NIGHT_META)
                    }
                    item {
                        if (!deleting) RositTextButton("Delete story", { deleting = true })
                        else Column {
                            T("Delete this story and its reflections? Everything linked here stays saved.", 18f, 24f)
                            RositSecondaryButton("Delete story", { persist(selected, true) }, enabled = !busy)
                            RositTextButton("Cancel", { deleting = false }, enabled = !busy)
                        }
                    }
                }
            }
            addDay != null && addDay !in index -> T("This journal day is unavailable.", 18f, 26f, Modifier.padding(26.dp))
            st.id != null && addDay == null -> T("This story is unavailable.", 18f, 26f, Modifier.padding(26.dp))
            else -> StoryShelf(f, stories, index, content, chapters, padding, { chapters = it }, { editing = it }, addDay)
        }
    }
}

@Composable private fun StoryShelf(
    f: Flow, rows: List<StoryRow>, index: Map<String, StoryItem>, content: List<StoryItem>,
    chapters: Boolean, padding: PaddingValues, tab: (Boolean) -> Unit, edit: (StoryRow) -> Unit, addDay: String?,
) {
    val prefs = remember { f.context.getSharedPreferences("story_options", 0) }
    var settings by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(listOf("Weekly", "Monthly", "Themed").associateWith { prefs.getBoolean(it, false) }) }
    var dismissed by remember { mutableStateOf(prefs.getStringSet("dismissed", null).orEmpty().toSet()) }
    val proposals by produceState(emptyList<StoryProposal>(), content, options, chapters) {
        value = if (chapters || options.values.none { it }) emptyList() else withContext(Dispatchers.Default) {
            storyProposals(content, options.getValue("Weekly"), options.getValue("Monthly"), options.getValue("Themed"))
        }
    }
    val stored = remember(rows) { rows.associateBy { it.id } }
    val suggestions = remember(proposals, stored, dismissed, options) {
        proposals.filter { it.story.id !in stored && it.story.id !in dismissed &&
            options[when (it.story.kind) { "week" -> "Weekly"; "month" -> "Monthly"; else -> "Themed" }] == true }
    }
    val saved = rows.filter { (it.kind == "chapter") == chapters }
    val noun = if (chapters) "chapter" else "collection"
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Collections", !chapters, Modifier.weight(1.1f), side = 6.dp) { tab(false) }
                Chip("Chapters", chapters, Modifier.weight(1f), side = 6.dp) { tab(true) }
            }
        }
        if (!chapters && addDay == null) item { Entry("Suggested photos") { f.a.go("suggested") } }
        item {
            RositPrimaryButton("New $noun", {
                val start = if (chapters) addDay?.substringAfter(':') ?: LocalDate.now().toString() else null
                val story = StoryRow(UUID.randomUUID().toString(), noun, "", "", start, null, "[]", 0L, 0L)
                edit(story.withMembers(listOfNotNull(addDay)))
            }, Modifier.fillMaxWidth())
        }
        if (saved.isEmpty()) item {
            T(if (chapters) "Start a chapter with the days and memories you choose." else "Bring memories and journals together across days.", 18f, 26f, color = NIGHT_META)
        }
        items(saved, key = { it.id }) { row ->
            val members = row.members()
            val detail = when {
                addDay in members -> "Day already added"
                chapters -> row.end?.let { "Closed $it" } ?: "Open"
                else -> row.start.orEmpty()
            }
            StoryLine(row.summary(index), detail) {
                if (addDay == null || addDay in members) f.a.go("stories/${row.id}")
                else edit(row.withMembers(members + addDay))
            }
        }
        if (!chapters && addDay == null) {
            item { Entry("Collection suggestions", value = if (settings) "Hide" else null, arrow = !settings) { settings = !settings } }
            if (settings) item {
                Column {
                    T("Use only saved memories and journals on this phone.", 16f, 22f, color = NIGHT_META)
                    options.forEach { (name, on) ->
                        Entry(name, switch = on) {
                            options = options + (name to !on)
                            prefs.edit().putBoolean(name, !on).apply()
                        }
                    }
                    if (dismissed.isNotEmpty()) RositTextButton("Show dismissed suggestions", {
                        dismissed = emptySet()
                        prefs.edit().remove("dismissed").apply()
                    })
                }
            }
            if (suggestions.isNotEmpty()) item { T("Suggested", 22f, 28f) }
            items(suggestions, key = { it.story.id }) { proposal ->
                Column {
                    StoryLine(proposal.story.summary(index), proposal.reason) { edit(proposal.story) }
                    RositTextButton("Dismiss", {
                        dismissed = dismissed + proposal.story.id
                        prefs.edit().putStringSet("dismissed", dismissed).apply()
                    })
                }
            }
        }
    }
}

@Composable private fun StoryLine(item: StoryItem, detail: String = item.date?.toString().orEmpty(), tap: () -> Unit) {
    Tap(null, tap, Modifier.fillMaxWidth().heightIn(min = 64.dp), RoundedCornerShape(18.dp), Color.White.copy(alpha = .08f)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            item.photo?.let { AsyncImage(it, null, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
            Column(Modifier.weight(1f)) {
                T(item.title, 18f, 24f, lines = 2)
                if (detail.isNotBlank()) T(detail, 15f, 21f, color = NIGHT_META)
            }
        }
    }
}

@Composable private fun StoryEditor(
    story: StoryRow, index: Map<String, StoryItem>, padding: PaddingValues, busy: Boolean,
    update: (StoryRow) -> Unit, save: () -> Unit,
) {
    val chapter = story.kind == "chapter"
    val links = remember(story.refs) { story.members() }
    val problem = story.dateProblem()
    var query by remember { mutableStateOf("") }
    val candidates = remember(index, links, query, chapter) {
        val added = links.toSet()
        index.values.filter { item ->
            (chapter || !item.ref.startsWith("collection:")) && item.ref !in added &&
                (item.title.contains(query.trim(), true) || item.date?.toString()?.contains(query.trim()) == true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            T(if (chapter) "Chapter" else "Collection", 19f, 26f, Modifier.weight(1f))
            RositTextButton(if (busy) "Saving…" else "Save", save, !busy && story.title.isNotBlank() && problem == null)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { RositTextField(story.title, { update(story.copy(title = it)) }, "Title", 1, enabled = !busy) }
            item { RositTextField(story.description, { update(story.copy(description = it)) }, "Description or reflections", 3, enabled = !busy) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T("Start · YYYY-MM-DD" + if (chapter) "" else " · optional", 16f, 22f, color = NIGHT_META)
                    RositTextField(story.start.orEmpty(), { update(story.copy(start = it.ifBlank { null })) }, "Start date", 1, enabled = !busy)
                    T("End · YYYY-MM-DD · optional", 16f, 22f, color = NIGHT_META)
                    RositTextField(story.end.orEmpty(), { update(story.copy(end = it.ifBlank { null })) }, "End date", 1, enabled = !busy)
                    if (chapter) RositTextButton(if (story.end == null) "Close today" else "Reopen chapter", {
                        update(story.copy(end = if (story.end == null) LocalDate.now().toString() else null))
                    }, !busy)
                    if (problem != null) T(problem, 16f, 22f)
                }
            }
            if (links.isNotEmpty()) item { T("Included", 22f, 28f) }
            val cover = links.firstOrNull { index[it]?.photo != null }
            itemsIndexed(links, key = { _, ref -> ref }) { i, ref ->
                val link = index[ref]
                Column {
                    T(link?.title ?: "Unavailable", 18f, 24f)
                    link?.photo?.let { photo ->
                        AsyncImage(photo, null, Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                        if (ref == cover) T("Cover", 16f, 22f, color = NIGHT_META)
                        else Entry("Make cover", arrow = false) { update(story.withMembers(listOf(ref) + (links - ref))) }
                    }
                    if (i > 0 && !chapter) Entry("Move up", arrow = false) {
                        update(story.withMembers(links.toMutableList().apply { add(i - 1, removeAt(i)) }))
                    }
                    Entry("Remove", arrow = false) { update(story.withMembers(links - ref)) }
                }
            }
            item { T("Add to this " + if (chapter) "chapter" else "collection", 22f, 28f) }
            item { RositTextField(query, { query = it }, "Find by title or date", 1) }
            if (candidates.isEmpty()) item { T("No more matches.", 16f, 22f, color = NIGHT_META) }
            items(candidates, key = { it.ref }) { item ->
                val type = when (item.ref.substringBefore(':')) { "day" -> "Journal"; "collection" -> "Collection"; else -> "Memory" }
                StoryLine(item, listOfNotNull(type, item.date).joinToString(" · ")) { update(story.withMembers(links + item.ref)) }
            }
        }
    }
}
