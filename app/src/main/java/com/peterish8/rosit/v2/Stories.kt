package com.peterish8.rosit.v2

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

private fun Library.storyItems(): List<StoryItem> {
    val own = memories.filter { it.guest == null }
    val moments = own.filter { it.id !in journals }.map { m ->
        StoryItem("memory:${m.id}", m.title.ifBlank { "Memory" }, m.day, m.face.firstOrNull()?.takeIf { it.isFile },
            "memory/${m.id}", m.buckets.associate { it.id to it.name }, m.videos.isNotEmpty(), m.photos.filter { it.isFile })
    }
    val days = own.filter { it.id in journals }.groupBy { journals.getValue(it.id).day }
    val reflections = days.map { (date, entries) ->
        val localDate = LocalDate.parse(date)
        val cover = entries.sortedBy { journals.getValue(it.id).created }.firstNotNullOfOrNull { entry -> entry.face.firstOrNull { it.isFile } }
        StoryItem("day:$date", "Journal · ${localDate.format(day("d MMMM yyyy"))}", localDate, cover, "journal/$date",
            entries.flatMap { it.buckets }.associate { it.id to it.name }, entries.any { it.videos.isNotEmpty() },
            entries.sortedBy { journals.getValue(it.id).created }.flatMap { it.photos }.filter { it.isFile })
    }
    return (moments + reflections).sortedByDescending { it.date }
}

private fun StoryRow.summary(index: Map<String, StoryItem>): StoryItem {
    val links = members()
    return StoryItem("collection:$id", title, start?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: links.mapNotNull { index[it]?.date }.minOrNull(),
        links.firstNotNullOfOrNull { index[it]?.photo }, "stories/$id", photos = links.flatMap { index[it]?.photos.orEmpty() })
}

private fun Library.storyMemories(ref: String, byStory: Map<String, StoryRow>, visited: Set<String> = emptySet()): List<Mem> = when {
    ref.startsWith("memory:") -> memories.filter { it.id == ref.removePrefix("memory:") }
    ref.startsWith("day:") -> memories.filter { journals[it.id]?.day == ref.removePrefix("day:") }
        .sortedBy { journals[it.id]?.created }
    ref.startsWith("collection:") && ref in visited -> emptyList()
    ref.startsWith("collection:") -> byStory[ref.removePrefix("collection:")]?.members().orEmpty()
        .flatMap { storyMemories(it, byStory, visited + ref) }
    else -> emptyList()
}

@Composable internal fun StoriesPage(f: Flow) {
    val st = f.st
    val a = f.a
    val addDay = st.id?.takeIf { it.startsWith("day:") }
    var editing by remember(st.locked, st.id) { mutableStateOf<StoryRow?>(null) }
    var chapters by remember(st.locked) { mutableStateOf(false) }
    var deleting by remember(st.id) { mutableStateOf(false) }
    var storyPlayer by remember(st.id, st.locked) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun back() {
        if (busy) return
        when {
            storyPlayer -> { storyPlayer = false; st.storyLook(0) }
            deleting -> deleting = false
            editing != null -> editing = null
            else -> a.back()
        }
    }
    val active = !st.locked && st.s == "stories"
    BackHandler(active && (editing != null || deleting || busy || storyPlayer || st.storyMode != 0)) {
        if (st.storyMode != 0) st.storyLook(0) else back()
    }
    SideEffect { st.storyPlayer = storyPlayer && active }
    Sheet(st, "stories", when {
        storyPlayer -> "Story"
        editing != null -> "Edit story"
        addDay != null -> "Add day to a story"
        else -> "Stories"
    }, top = if (storyPlayer) 0f else 138f, back = { back() }) {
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
        val shelfCards = remember(stories, chapters, index, lib.memories, lib.journals) {
            stories.filter { (it.kind == "chapter") == chapters }.map { row ->
                val photos = row.members().flatMap { lib.storyMemories(it, byId) }
                    .filter { it.face.isNotEmpty() }.distinctBy { it.id }
                    .take(2)
                StoryStageCard(row.id, row.title, row.members().size, photos)
            }
        }
        val selected = st.id?.let(byId::get)
        SideEffect {
            st.storyCards = shelfCards
            st.storyCardTops.keys.retainAll(shelfCards.map { it.id }.toSet())
            st.storyDetail = selected != null && editing == null
            if (!st.storyDetail) { st.storyEntries = emptyList(); st.storyFocus = null; st.storyLook(0) }
        }
        var readerIndex by remember(st.id) { mutableIntStateOf(0) }
        var playing by remember(st.id) { mutableStateOf(false) }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { playing = false }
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
        // Keep the final tile and actions above the Stage's floating navigation pill.
        val padding = PaddingValues(start = 26.dp, end = 26.dp, bottom = (st.foot + 132f).dp)
        when {
            editor != null -> StoryEditor(editor, index, padding, busy, { if (!busy) editing = it }, { persist(editor) })
            selected != null -> key(selected.id) {
                val links = selected.members()
                val timeline = if (selected.kind == "chapter") links.sortedBy { index[it]?.date ?: LocalDate.MAX } else links
                val entries = timeline.map { ref -> index[ref] ?: StoryItem("missing:$ref", "Unavailable on this phone", null) }
                val slides = timeline.flatMap { ref -> lib.storySlides(ref, byId, index) }
                val slideIndex = readerIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
                val slide = slides.getOrNull(slideIndex)
                val current = slide?.item?.copy(photo = slide.photo, photos = listOfNotNull(slide.photo))
                val focus = current?.let { item -> lib.storyMemories(item.ref, byId).let { memories -> memories.firstOrNull { item.photo != null && item.photo in it.face } ?: memories.firstOrNull { it.face.isNotEmpty() } ?: memories.firstOrNull() } }
                val words = current?.let { item -> when {
                    item.ref.startsWith("memory:") -> lib.memories.firstOrNull { "memory:${it.id}" == item.ref }?.letter.orEmpty()
                    item.ref.startsWith("day:") -> lib.memories.filter { lib.journals[it.id]?.day == item.ref.removePrefix("day:") }
                        .sortedBy { lib.journals[it.id]?.created }.joinToString("\n\n") { it.letter }
                    else -> ""
                } }.orEmpty()
                SideEffect {
                    st.storyEntries = entries.flatMap { lib.storyMemories(it.ref, byId) }.distinctBy { it.id }
                    st.storyPlayer = storyPlayer && active
                    // A video's poster is a shelf cover, not a story photo. Only let the Stage
                    // draw a frame when this exact slide owns a still photo.
                    st.storyFocus = focus.takeIf { storyPlayer && active && current?.photo != null }
                    st.storySlidePhoto = slide?.photo
                }
                LaunchedEffect(active, selected.id, st.locked, st.storyMode, storyPlayer) {
                    if (!active || st.locked) { playing = false; st.storyLook(0) }
                    else if (!storyPlayer || st.storyMode != 0) playing = false
                }
                if (LocalCalm.current && playing) playing = false
                LaunchedEffect(selected.id, entries.size, readerIndex) {
                    if (readerIndex >= slides.size) readerIndex = (slides.size - 1).coerceAtLeast(0)
                }
                val focusSprite = focus?.let { item -> st.sprites.firstOrNull { it.key == "m:${item.id}" } }
                val photoReady = current?.photo == null || !current.photo.isFile || (focusSprite?.picture != null && focusSprite.shownModel == current.photo)
                LaunchedEffect(playing, readerIndex, slides.size, photoReady, current?.hasVideo, current?.photo, active, st.locked, st.storyMode) {
                    // A still frame is not video playback. Stop at video entries and let the owner open
                    // the memory's real player or manually continue to the next story item.
                    if (current?.hasVideo == true) playing = false
                    else if (playing && storyPlayer && active && !st.locked && st.storyMode == 0 && photoReady && slides.isNotEmpty()) {
                        delay(5_500)
                        if (readerIndex >= slides.lastIndex) playing = false else readerIndex++
                    }
                }
                if (storyPlayer && current == null) Column(Modifier.fillMaxSize().padding(26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    T(selected.title, 26f, 32f)
                    T("This story has no saved entries yet.", 18f, 26f, color = NIGHT_META)
                    RositSecondaryButton("Back to collection", { playing = false; storyPlayer = false; st.storyLook(0) })
                } else if (storyPlayer && st.storyMode == 2 && current != null) StoryFullLetter(
                    current, words, readerIndex, slides.size, { st.storyLook(0) },
                    { playing = false; readerIndex = (readerIndex - 1).coerceAtLeast(0) },
                    { playing = false; if (readerIndex < slides.lastIndex) readerIndex++ },
                ) else if (storyPlayer && current != null) StoryMemoryFrame(st, current, words, readerIndex, slides.size, playing,
                    onPrevious = { playing = false; readerIndex = (readerIndex - 1).coerceAtLeast(0) },
                    onNext = { playing = false; if (readerIndex < slides.lastIndex) readerIndex++ },
                    onPlay = {
                        if (readerIndex >= slides.lastIndex) readerIndex = 0
                        playing = !playing
                    }, onInteraction = { playing = false }, onOpen = { playing = false; current.route?.let(a::go) },
                    onExit = { playing = false; storyPlayer = false; st.storyLook(0) })
                else LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { T(selected.title, 26f, 32f) }
                    val range = listOfNotNull(selected.start, selected.end ?: "Open".takeIf { selected.kind == "chapter" }).joinToString(" – ")
                    if (range.isNotEmpty()) item { T(range, 16f, 22f, color = NIGHT_META) }
                    if (selected.description.isNotBlank()) item { T(selected.description, 18f, 26f, weight = 400) }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            RositPrimaryButton("Play story", { readerIndex = 0; playing = true; storyPlayer = true }, Modifier.weight(1f))
                            RositSecondaryButton("Edit and add", { editing = selected }, Modifier.weight(1f))
                        }
                    }
                    if (timeline.isEmpty()) item { T("Add a memory or journal to begin.", 18f, 24f, color = NIGHT_META) }
                    if (entries.isNotEmpty()) item { T("In this collection", 22f, 28f) }
                    item {
                        StoryPhotoGrid(slides.mapNotNull { slide -> slide.photo?.let { photo -> slide.item.copy(photo = photo, photos = listOf(photo)) } },
                            { it.route?.let(a::go) })
                    }
                    items(timeline) { ref ->
                        val link = index[ref]
                        if (link != null) StoryLine(link, listOfNotNull(link.date?.format(day("d MMM yyyy")), "Open memory").joinToString(" · ")) { link.route?.let(a::go) }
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

@Composable private fun StoryFullLetter(
    item: StoryItem, words: String, position: Int, count: Int,
    close: () -> Unit, previous: () -> Unit, next: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color(4, 7, 26)).storyLetterGesture(item.ref to position, onUp = null, onDown = close).verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().pointerInput(item.ref) {
            var distance = 0f
            detectDragGestures(onDrag = { change, amount -> change.consume(); distance += amount.y },
                onDragEnd = { if (distance > 56f) close(); distance = 0f }, onDragCancel = { distance = 0f })
        }, verticalAlignment = Alignment.CenterVertically) {
            RositSecondaryButton("Back to story", close, Modifier.weight(1f))
            T("${position + 1} of $count", 14f, 20f, Modifier.padding(start = 12.dp), color = NIGHT_META, lines = 1)
        }
        T(item.title, 27f, 35f)
        item.date?.let { T(it.format(day("d MMMM yyyy")), 16f, 22f, color = NIGHT_META) }
        if (words.isBlank()) T("No words saved with this memory.", 18f, 27f, weight = 400, color = NIGHT_META)
        else T(words, 20f, 30f, weight = 400)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RositSecondaryButton("Previous", previous, Modifier.weight(1f), enabled = position > 0)
            RositSecondaryButton("Next", next, Modifier.weight(1f), enabled = position < count - 1)
        }
    }
}

@Composable private fun StoryPhotoGrid(items: List<StoryItem>, open: (StoryItem) -> Unit) {
    if (items.isEmpty()) {
        T("There are no pictures in these entries.", 17f, 24f, color = NIGHT_META)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { column, item ->
                    val height = if ((row + column) % 2 == 0) 218.dp else 166.dp
                    Tap(item.title, { open(item) }, Modifier.weight(1f).height(height), RoundedCornerShape(24.dp), Color.Transparent) {
                        AsyncImage(item.photo, item.title, Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f).height(166.dp))
            }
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
    val st = f.st
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.toSet() }
            .collect { visible -> st.storyCardTops.keys.retainAll(visible) }
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Collections", !chapters, Modifier.weight(1.1f), side = 6.dp) { tab(false) }
                Chip("Chapters", chapters, Modifier.weight(1f), side = 6.dp) { tab(true) }
            }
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
            StoryShelfLine(st, row, row.summary(index), members.size, detail,
                st.storyCards.firstOrNull { it.id == row.id }?.photos?.size ?: 0) {
                if (addDay == null || addDay in members) f.a.go("stories/${row.id}")
                else edit(row.withMembers(members + addDay))
            }
        }
        item {
            RositPrimaryButton("New $noun", {
                val start = if (chapters) addDay?.substringAfter(':') ?: LocalDate.now().toString() else null
                val story = StoryRow(UUID.randomUUID().toString(), noun, "", "", start, null, "[]", 0L, 0L)
                edit(story.withMembers(listOfNotNull(addDay)))
            }, Modifier.fillMaxWidth())
        }
        if (!chapters && addDay == null) item { Entry("Suggested photos") { f.a.go("suggested") } }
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

@Composable private fun StoryShelfLine(stage: Stage, row: StoryRow, item: StoryItem, count: Int, detail: String, photoCount: Int, tap: () -> Unit) {
    Tap("${item.title}, $count ${if (count == 1) "item" else "items"}", tap,
        Modifier.fillMaxWidth().height(96.dp).onGloballyPositioned {
            val y = it.positionInRoot().y / stage.density
            if (y + 96 < 0 || y > stage.h) stage.storyCardTops.remove(row.id) else stage.storyCardTops[row.id] = y
        },
        RoundedCornerShape(18.dp), align = Alignment.CenterStart) {
        Column(Modifier.width(220.dp).padding(start = 2.dp)) {
            T(item.title, 24f, 31f, lines = 1, most = 1.1f)
            val photoNote = if (item.photo != null && photoCount == 0) "Photo also in another story" else ""
            T(listOf("$count ${if (count == 1) "item" else "items"}", detail, photoNote).filter(String::isNotBlank).joinToString(" · "), 15f, 21f, color = NIGHT_META, lines = 2, most = 1.2f)
        }
    }
}

@Composable private fun StoryLine(item: StoryItem, detail: String = item.date?.toString().orEmpty(), tap: () -> Unit) {
    Tap(item.title, tap, Modifier.fillMaxWidth().heightIn(min = 96.dp), RoundedCornerShape(18.dp), Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (item.photo != null) AsyncImage(item.photo, item.title, Modifier.size(width = 72.dp, height = 82.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            else Box(Modifier.size(width = 72.dp, height = 82.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .08f)))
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
