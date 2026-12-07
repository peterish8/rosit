@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.features.keepsakes

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.PersonEntity
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositErrorState
import com.peterish8.rosit.design.RositEmptyState
import com.peterish8.rosit.design.RositActionRow
import com.peterish8.rosit.design.RositFeatureTile
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositLoadingState
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTint
import com.peterish8.rosit.ui.ConfirmDialog
import com.peterish8.rosit.ui.LockSession
import com.peterish8.rosit.ui.MemoryItem
import com.peterish8.rosit.ui.ScreenHeader
import com.peterish8.rosit.ui.SectionTitle
import com.peterish8.rosit.ui.display
import com.peterish8.rosit.ui.displayTitle
import java.io.File
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dayFormat = DateTimeFormatter.ofPattern("d MMMM")

/** What every page reads. Rebuilt after each change so exclusions apply immediately. */
private class Snapshot(
    val memories: List<MemoryRecord>,
    val people: List<PersonEntity>,
    val data: KeepsakeData,
    val exclusions: Exclusions,
) {
    val zone: ZoneId = ZoneId.systemDefault()
    val today: LocalDate = LocalDate.now(zone)
    val eligible = KeepsakeRules.eligible(memories, exclusions, zone)
    val names = people.associate { it.id to it.name }
}

/** [postcardId] and [recapMonth] name the saved draft that a template change belongs to. */
private data class ExportRequest(
    val template: KeepsakeTemplate,
    val title: String,
    val message: String,
    val memories: List<MemoryRecord>,
    val postcardId: String? = null,
    val recapMonth: YearMonth? = null,
)

/** The request limited to what is allowed right now, or null when it may no longer be exported. */
private fun ExportRequest.filtered(snapshot: Snapshot): ExportRequest? {
    val allowed = memories.mapNotNull { wanted -> snapshot.eligible.firstOrNull { it.id == wanted.id } }
    if (memories.isNotEmpty() && allowed.isEmpty()) return null
    if (recapMonth != null && KeepsakeRules.lifeLately(snapshot.eligible, snapshot.today, snapshot.zone).none { it.month == recapMonth }) return null
    return copy(memories = allowed)
}

private class Host(
    val context: Context,
    val snapshot: Snapshot,
    val openMemory: (String) -> Unit,
    val go: (String) -> Unit,
    val export: (ExportRequest) -> Unit,
    val save: ((KeepsakeData) -> KeepsakeData) -> Unit,
    val refresh: () -> Unit,
)

private suspend fun snapshot(context: Context): Snapshot {
    val repo = RositData.repository(context)
    val memories = repo.timeline()
    val store = KeepsakeStore(context)
    val data = KeepsakeRecaps.prepare(store, memories) { exclusionsFor(context, it) }
    return Snapshot(memories, repo.people(), data, exclusionsFor(context, data))
}

private fun MemoryRecord.caption(): String = listOfNotNull(body, story, title).firstOrNull { it.isNotBlank() }.orEmpty()

private suspend fun render(context: Context, request: ExportRequest): Bitmap = withContext(Dispatchers.IO) {
    val repo = RositData.repository(context)
    val tiles = request.memories.take(KeepsakeExport.MAX_TILES).map { memory ->
        val photo: File? = memory.assets.firstOrNull { it.mimeType.startsWith("image/") }?.let { repo.assetFile(it.id) }
        KeepsakeTile(photo, memory.caption())
    }
    KeepsakeExport.render(context, request.template, KeepsakePage(request.title, request.message, tiles))
}

private fun pickDate(context: Context, initial: LocalDate, onPick: (LocalDate) -> Unit) {
    DatePickerDialog(context, { _, year, month, day -> onPick(LocalDate.of(year, month + 1, day)) },
        initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
}

/**
 * Public entry point, a bottom-bar destination. Compose it only inside the app's lock gate (a NavHost
 * destination behind RositGate). It owns its internal navigation; system Back on the hub leaves it.
 */
@Composable
fun KeepsakesScreen(
    onOpenMemory: (String) -> Unit,
    modifier: Modifier = Modifier,
    postcardMemoryId: String? = null,
    onPostcardReturn: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf("hub") }
    var version by remember { mutableStateOf(0) }
    var loaded by remember { mutableStateOf<Result<Snapshot>?>(null) }
    var export by remember { mutableStateOf<ExportRequest?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var handoffStarted by rememberSaveable(postcardMemoryId) { mutableStateOf(false) }
    val pages = rememberSaveableStateHolder()
    val scrollStates = remember { mutableStateMapOf<String, ScrollState>() }

    LaunchedEffect(Unit) { KeepsakeRecaps.schedule(context) }
    LaunchedEffect(version) { loaded = runCatching { snapshot(context) }.onFailure { if (it is CancellationException) throw it } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    LaunchedEffect(postcardMemoryId, loaded) {
        val target = postcardMemoryId ?: return@LaunchedEffect
        val current = loaded?.getOrNull() ?: return@LaunchedEffect
        if (handoffStarted) return@LaunchedEffect
        val memory = current.eligible.firstOrNull { it.id == target }
        if (memory == null) {
            error = "This memory is no longer available for a postcard."
            handoffStarted = true
            return@LaunchedEffect
        }
        try {
            val photo = memory.assets.firstOrNull { it.mimeType.startsWith("image/") }
            val hasPhoto = photo != null && RositData.repository(context).assetFile(photo.id) != null
            val draft = PostcardDraft(UUID.randomUUID().toString(), KeepsakeTemplate.Letter,
                if (hasPhoto) "" else memory.caption(), if (hasPhoto) memory.id else null, System.currentTimeMillis())
            KeepsakeStore(context).update { it.copy(postcards = it.postcards + draft) }
            handoffStarted = true
            page = "postcards:${draft.id}"
            if (photo != null && !hasPhoto) error = "The photo file is unavailable. You can write a message or choose another photo."
            version++
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "The postcard draft could not be created. Go back and try again."; handoffStarted = true }
    }


    fun back() {
        error = null
        when {
            export != null -> export = null
            postcardMemoryId != null && (page == "hub" || page.startsWith("postcards:")) -> onPostcardReturn()
            page == "hub" -> Unit
            page.contains(':') -> page = page.substringBefore(':')
            else -> page = "hub"
        }
    }
    BackHandler(export != null || page != "hub" || postcardMemoryId != null) { back() }

    val scrollKey = if (export != null) "$page:preview" else page
    val pageScroll = scrollStates.getOrPut(scrollKey) { ScrollState(0) }
    Column(
        modifier.fillMaxSize().verticalScroll(pageScroll).padding(horizontal = RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        val result = loaded
        val snapshot = result?.getOrNull()
        if (snapshot == null) {
            KeepsakesHeader()
            if (result == null) RositLoadingState("Opening your keepsakes")
            else RositErrorState("Keepsakes couldn’t be opened.", "Nothing has been removed.", { version++ }, Modifier.fillMaxWidth())
            return@Column
        }
        val host = Host(
            context, snapshot, onOpenMemory,
            go = { error = null; page = it },
            export = { export = it },
            save = { change ->
                scope.launch {
                    try {
                        KeepsakeStore(context).update(change)
                        error = null
                        version++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = "That couldn’t be saved. Try again."
                    }
                }
            },
            refresh = { version++ },
        )
        error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        val request = export
        if (request != null) {
            ExportPreview(request, snapshot, { next ->
                export = next
                host.save { data ->
                    data.copy(
                        postcards = data.postcards.map { if (it.id == next.postcardId) it.copy(template = next.template) else it },
                        recaps = data.recaps.map { if (it.month == next.recapMonth) it.copy(template = next.template) else it },
                    )
                }
            }, host.refresh, ::back)
            return@Column
        }
        val argument = page.substringAfter(':', "")
        // Keeps half-typed forms and selections while a preview is open.
        pages.SaveableStateProvider(page) {
            when (page.substringBefore(':')) {
                "day" -> OnThisDayPage(host, ::back)
                "surprise" -> SurprisePage(host, ::back)
                "stories" -> StoriesPage(host, argument, ::back)
                "quotes" -> QuotesPage(host, ::back)
                "lately" -> LifeLatelyPage(host, argument, ::back)
                "capsules" -> CapsulesPage(host, ::back)
                "postcards" -> PostcardsPage(host, argument, ::back)
                "hidden" -> HiddenPage(host, ::back)
                "reminders" -> {
                    ScreenHeader("Reminders", ::back)
                    ReminderSettings()
                }
                else -> Hub(host)
            }
        }
    }
}

/** Settings contract: provide as RositSlots.settingsExtras so Keepsakes and reminders are reachable. */
@Composable
fun KeepsakesSettings(onOpenKeepsakes: () -> Unit) {
    SectionTitle("Keepsakes and reminders")
    RositSecondaryButton("Open Keepsakes", onOpenKeepsakes, Modifier.fillMaxWidth())
    ReminderSettings()
}


/** Memory detail contract: provide as part of RositSlots.memoryExtras. */
@Composable
fun KeepsakeResurfacingControl(memory: MemoryRecord) {
    val context = LocalContext.current
    var hidden by remember(memory.id) { mutableStateOf(memory.id in exclusionsFor(context, KeepsakeData()).memoryIds) }
    RositSelectionCard("Don’t remind me of this", hidden, { hidden = it; setMemoryHidden(context, memory.id, it) }, Modifier.fillMaxWidth())
}

@Composable
fun ReminderSettings() {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(KeepsakeReminders.mode(context)) }
    var permitted by remember { mutableStateOf(KeepsakeReminders.permitted(context)) }
    var wanted by rememberSaveable { mutableStateOf<ReminderMode?>(null) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permitted = KeepsakeReminders.permitted(context)
        val next = wanted
        wanted = null
        if (granted && permitted && next != null) mode = KeepsakeReminders.choose(context, next) else blocked = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permitted = KeepsakeReminders.permitted(context) }

    Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        ReminderMode.entries.forEach { option ->
            RositSelectionCard("${option.label}. ${option.detail}", mode == option, {
                blocked = false
                when {
                    option == ReminderMode.Quiet || KeepsakeReminders.permitted(context) -> mode = KeepsakeReminders.choose(context, option)
                    Build.VERSION.SDK_INT >= 33 -> {
                        wanted = option
                        LockSession.shared.expectExternal()
                        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    else -> blocked = true
                }
            }, Modifier.fillMaxWidth(), singleChoice = true)
        }
        Text("Reminders never show names, photos or words from your memories.")
        if (blocked || (mode != ReminderMode.Quiet && !permitted)) {
            Text("Notifications are off for rosit, so no reminders will arrive.", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            RositTextButton("Open notification settings", {
                LockSession.shared.expectExternal()
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            })
        }
    }
}

@Composable
private fun KeepsakesHeader() {
    RositHeader("Keepsakes", RositTint.Keepsakes, RositIcons.Keepsakes, info = InfoTopic.Keepsakes)
}

@Composable
private fun ColumnScope.Hub(host: Host) {
    val s = host.snapshot
    KeepsakesHeader()
    if (s.memories.isEmpty()) Text("Save a few little moments and they’ll be here to revisit.")
    KeepsakeRules.birthdaySuggestions(s.data.birthdays, s.eligible, s.names, s.exclusions, s.today).forEach { suggestion ->
        Text("${suggestion.name}’s birthday is on ${suggestion.date.format(dayFormat)}.")
        RositTextButton("Make a birthday postcard", {
            val photo = suggestion.memories.firstOrNull { m -> m.assets.any { it.mimeType.startsWith("image/") } }
            val draft = PostcardDraft(UUID.randomUUID().toString(), KeepsakeTemplate.Polaroid, "", (photo ?: suggestion.memories.first()).id, System.currentTimeMillis())
            host.save { it.copy(postcards = it.postcards + draft) }
            host.go("postcards:${draft.id}")
        })
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RositSpace.m)) {
            RositFeatureTile(
                "Surprise me",
                if (s.eligible.isEmpty()) "No memories are ready to revisit yet" else "A little memory, picked just for now",
                RositIcons.Surprise,
                RositTint.Keepsakes,
                { host.go("surprise") },
                Modifier.fillMaxWidth(),
            )
            KeepsakeGroup("Make", listOf(
                Feature("Postcards", "postcards", "Turn a moment into a card", RositIcons.Postcard),
                Feature("Time capsules", "capsules", "Leave a note for later", RositIcons.Capsule),
                Feature("Life Lately", "lately", "A page from this month", RositIcons.LifeLately),
            ), host)
            KeepsakeGroup("Revisit", listOf(
                Feature("On This Day", "day", "Look back at this date", RositIcons.OnThisDay),
                Feature("Friendship stories", "stories", "Moments with your people", RositIcons.Friends),
                Feature("Things They Said", "quotes", "Keep a line they said", RositIcons.Quote),
            ), host)
            Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                RositActionRow("Hidden from resurfacing", RositIcons.Hide, { host.go("hidden") }, tint = RositTint.Utility)
                RositActionRow("Reminders", RositIcons.Reminder, { host.go("reminders") }, tint = RositTint.Utility)
            }
        }
    }
}

private data class Feature(val title: String, val route: String, val description: String, val icon: Int)

@Composable
private fun KeepsakeGroup(title: String, features: List<Feature>, host: Host) {
    Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
        features.forEach { feature ->
            RositActionRow(feature.title, feature.icon, { host.go(feature.route) },
                subtitle = feature.description, tint = RositTint.Utility)
        }
    }
}

@Composable
private fun MemoryWithKeepsake(host: Host, memory: MemoryRecord) {
    MemoryItem(memory, { host.openMemory(memory.id) }, null, Modifier.fillMaxWidth())
    RositTextButton("Make a keepsake", {
        host.export(ExportRequest(KeepsakeTemplate.Polaroid, memory.displayTitle, "", listOf(memory)))
    })
}

@Composable
private fun ColumnScope.OnThisDayPage(host: Host, back: () -> Unit) {
    val s = host.snapshot
    ScreenHeader("On This Day", back)
    val memories = KeepsakeRules.onThisDay(s.eligible, s.today, s.data.hiddenDays, s.zone)
    if (memories.isEmpty()) Text("Nothing from this day in an earlier year yet.")
    memories.forEach {
        Text(KeepsakeRules.dateOf(it, s.zone).display())
        MemoryWithKeepsake(host, it)
    }
}

@Composable
private fun ColumnScope.SurprisePage(host: Host, back: () -> Unit) {
    var id by rememberSaveable { mutableStateOf<String?>(null) }
    val eligible = host.snapshot.eligible
    fun next() { id = KeepsakeRules.surprise(eligible, id) { (0 until it).random() }?.id }
    ScreenHeader("Surprise me", back)
    val memory = eligible.firstOrNull { it.id == id }
    if (eligible.isEmpty()) {
        Text("There’s nothing to surprise you with yet.")
        return
    }
    LaunchedEffect(memory == null) { if (memory == null) next() }
    if (memory != null) {
        MemoryWithKeepsake(host, memory)
        RositPrimaryButton("Another one", ::next, Modifier.fillMaxWidth(), enabled = eligible.size > 1)
        RositTextButton("Don’t remind me of this", {
            setMemoryHidden(host.context, memory.id, true)
            id = null
            host.refresh()
        })
    }
}

@Composable
private fun ColumnScope.StoriesPage(host: Host, personId: String, back: () -> Unit) {
    val s = host.snapshot
    val stories = KeepsakeRules.stories(s.eligible, s.data.quotes, s.names, s.exclusions)
    val story = stories.firstOrNull { it.personId == personId }
    if (story == null) {
        ScreenHeader("Friendship stories", back)
        if (stories.isEmpty()) Text("Tag a person on a memory, or save something they said, to start a story.")
        stories.forEach {
            RositSecondaryButton("${it.name} · ${it.memories.size} memories", { host.go("stories:${it.personId}") }, Modifier.fillMaxWidth())
        }
        return
    }
    ScreenHeader(story.name, back)
    val birthday = s.data.birthdays[story.personId]
    RositSecondaryButton(birthday?.let { "Birthday: ${it.format(dayFormat)}" } ?: "Add birthday", {
        val initial = birthday?.atYear(s.today.year) ?: s.today
        pickDate(host.context, initial) { date ->
            host.save { it.copy(birthdays = it.birthdays + (story.personId to MonthDay.from(date))) }
        }
    }, Modifier.fillMaxWidth())
    if (birthday != null) RositTextButton("Remove birthday", { host.save { it.copy(birthdays = it.birthdays - story.personId) } })
    if (story.memories.isNotEmpty()) {
        RositPrimaryButton("Make a scrapbook page", {
            host.export(ExportRequest(KeepsakeTemplate.Scrapbook, "With ${story.name}", "", story.memories.takeLast(KeepsakeExport.MAX_TILES)))
        }, Modifier.fillMaxWidth())
    }
    story.quotes.forEach { Text("“${it.text}”") }
    story.memories.forEach {
        Text(KeepsakeRules.dateOf(it, s.zone).display())
        MemoryWithKeepsake(host, it)
    }
    RositTextButton("Hide ${story.name} from resurfacing", {
        setPersonHidden(host.context, story.personId, true)
        host.go("stories")
        host.refresh()
    })
}

@Composable
private fun PersonChoices(people: List<PersonEntity>, selected: String?, onSelect: (String?) -> Unit) {
    if (people.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        people.forEach { person ->
            RositSelectionCard(person.name, selected == person.id, { onSelect(if (selected == person.id) null else person.id) })
        }
    }
}

@Composable
private fun ColumnScope.QuotesPage(host: Host, back: () -> Unit) {
    val s = host.snapshot
    var text by rememberSaveable { mutableStateOf("") }
    var joke by rememberSaveable { mutableStateOf(false) }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Quote?>(null) }
    val scope = rememberCoroutineScope()
    ScreenHeader("Things They Said", back)
    RositTextField(text, { text = it.take(500) }, "A quote or inside joke", minLines = 2)
    RositSelectionCard("It’s an inside joke", joke, { joke = it }, Modifier.fillMaxWidth())
    PersonChoices(s.people.filter { it.id !in s.exclusions.personIds }, person) { person = it }
    RositTextField(name, { name = it.take(60) }, "Add a person (optional)", singleLine = true)
    if (name.isNotBlank()) {
        RositTextButton("Add person", {
            scope.launch {
                person = RositData.repository(host.context).createPerson(name).id
                name = ""
                host.refresh()
            }
        })
    }
    RositPrimaryButton("Save", {
        val quote = Quote(UUID.randomUUID().toString(), text.trim(), joke, person, System.currentTimeMillis())
        host.save { it.copy(quotes = it.quotes + quote) }
        text = ""
        joke = false
        person = null
    }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
    val quotes = KeepsakeRules.visibleQuotes(s.data.quotes, s.exclusions)
    if (quotes.isEmpty()) Text("Nothing saved here yet.")
    quotes.forEach { quote ->
        Text("“${quote.text}”")
        Text(listOfNotNull(quote.personId?.let { s.names[it] }, if (quote.insideJoke) "Inside joke" else "Quote").joinToString(" · "))
        RositTextButton("Delete", { deleting = quote })
    }
    deleting?.let { quote ->
        ConfirmDialog("Delete this?", "It will be removed permanently.", "Delete",
            { host.save { it.copy(quotes = it.quotes.filter { q -> q.id != quote.id }) } }, { deleting = null })
    }
}

@Composable
private fun ColumnScope.LifeLatelyPage(host: Host, month: String, back: () -> Unit) {
    val s = host.snapshot
    val recaps = KeepsakeRules.lifeLately(s.eligible, s.today, s.zone)
    val recap = recaps.firstOrNull { it.month.toString() == month }
    if (recap == null) {
        ScreenHeader("Life Lately", back)
        if (recaps.isEmpty()) {
            Text("A recap appears after a month ends with at least ${KeepsakeRules.RECAP_MIN_MEMORIES} memories from ${KeepsakeRules.RECAP_MIN_DAYS} different days.")
        }
        recaps.forEach {
            RositSecondaryButton("${it.month.format(monthFormat)} · ${it.memories.size} memories", { host.go("lately:${it.month}") }, Modifier.fillMaxWidth())
        }
        return
    }
    ScreenHeader(recap.month.format(monthFormat), back)
    val draft = s.data.recaps.firstOrNull { it.month == recap.month } ?: return
    val visible = recap.memories.map { it.id }.toSet()
    Text("Choose up to ${KeepsakeExport.MAX_TILES} for the page.")
    recap.memories.forEach { memory ->
        RositSelectionCard(memory.displayTitle, memory.id in draft.selectedIds, { on ->
            host.save { data ->
                data.copy(recaps = data.recaps.map {
                    if (it.month != recap.month) it
                    else it.copy(selectedIds = KeepsakeRules.toggleRecap(it.selectedIds, memory.id, on, visible, KeepsakeExport.MAX_TILES))
                })
            }
        }, Modifier.fillMaxWidth())
    }
    val selected = recap.memories.filter { it.id in draft.selectedIds }.take(KeepsakeExport.MAX_TILES)
    RositPrimaryButton("Preview", {
        host.export(ExportRequest(draft.template, "Life Lately · ${recap.month.format(monthFormat)}", "", selected, recapMonth = recap.month))
    }, Modifier.fillMaxWidth(), enabled = selected.isNotEmpty())
}

@Composable
private fun ColumnScope.ExportPreview(
    request: ExportRequest,
    snapshot: Snapshot,
    change: (ExportRequest) -> Unit,
    refresh: () -> Unit,
    back: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember(request) { mutableStateOf(false) }
    // Re-filter so something hidden or deleted since the request was made is not shown.
    val allowed = request.filtered(snapshot)
    val bitmap by produceState<Bitmap?>(null, allowed) {
        value = null
        if (allowed != null) {
            value = runCatching { render(context, allowed) }
                .onFailure { if (it is CancellationException) throw it; failed = true }
                .getOrNull()
        }
    }
    ScreenHeader("Preview", back)
    if (allowed == null) {
        Text("This is hidden or no longer available, so it can’t be shared.")
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        KeepsakeTemplate.entries.forEach { template ->
            RositSelectionCard(template.label, request.template == template, { change(request.copy(template = template)) }, singleChoice = true)
        }
    }
    val image = bitmap
    when {
        failed -> Text("The preview couldn’t be made. Go back and try again.")
        image == null -> RositLoadingState("Preparing preview")
        else -> {
            Image(image.asImageBitmap(), "Keepsake preview: ${request.title}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            Text("This is exactly what will be shared. Photos may be cropped.")
            RositPrimaryButton("Share", {
                scope.launch {
                    // Check again at the moment of sharing; if anything changed, redraw instead.
                    runCatching {
                        if (request.filtered(snapshot(context)) == allowed) KeepsakeExport.share(context, image) else refresh()
                    }.onFailure { if (it is CancellationException) throw it; failed = true }
                }
            }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ColumnScope.CapsulesPage(host: Host, back: () -> Unit) {
    val s = host.snapshot
    var title by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var openOn by rememberSaveable { mutableStateOf(s.today.plusYears(1).toString()) }
    var memory by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<TimeCapsule?>(null) }
    var shown by rememberSaveable { mutableStateOf(6) }
    val date = LocalDate.parse(openOn)
    ScreenHeader("Time capsules", back)
    RositTextField(title, { title = it.take(80) }, "Title", singleLine = true)
    RositTextField(message, { message = it.take(2000) }, "A note for later", minLines = 3)
    RositSecondaryButton("Opens ${date.display()}", { pickDate(host.context, date) { openOn = it.toString() } }, Modifier.fillMaxWidth())
    if (s.eligible.isNotEmpty()) {
        Text("Tuck in a recent memory (optional)")
        s.eligible.filterIndexed { index, item -> index < shown || item.id == memory }.forEach { item ->
            RositSelectionCard(item.displayTitle, memory == item.id, { memory = if (memory == item.id) null else item.id }, Modifier.fillMaxWidth())
        }
        if (s.eligible.size > shown) RositTextButton("Show more memories", { shown += 24 })
    }
    val valid = title.isNotBlank() && (message.isNotBlank() || memory != null) && date.isAfter(s.today)
    RositPrimaryButton("Seal capsule", {
        val capsule = TimeCapsule(UUID.randomUUID().toString(), title.trim(), message.trim(), date, memory, System.currentTimeMillis())
        host.save { it.copy(capsules = it.capsules + capsule) }
        title = ""
        message = ""
        memory = null
    }, Modifier.fillMaxWidth(), enabled = valid)
    if (s.data.capsules.isEmpty()) Text("No capsules yet.")
    s.data.capsules.sortedBy { it.openOn }.forEach { capsule ->
        SectionTitle(capsule.title)
        if (!capsule.isOpen(s.today)) {
            Text("Sealed until ${capsule.openOn.display()}")
        } else {
            if (capsule.message.isNotBlank()) Text(capsule.message)
            capsule.memoryId?.let { id ->
                val linked = s.eligible.firstOrNull { it.id == id }
                if (linked != null) MemoryWithKeepsake(host, linked) else Text("The tucked-in memory is hidden or no longer available.")
            }
        }
        RositTextButton("Delete capsule", { deleting = capsule })
    }
    deleting?.let { capsule ->
        ConfirmDialog("Delete this capsule?", "Its note will be removed permanently. Memories stay in your library.", "Delete",
            { host.save { it.copy(capsules = it.capsules.filter { c -> c.id != capsule.id }) } }, { deleting = null })
    }
}

@Composable
private fun ColumnScope.PostcardsPage(host: Host, draftId: String, back: () -> Unit) {
    val s = host.snapshot
    val draft = s.data.postcards.firstOrNull { it.id == draftId }
    if (draft != null) {
        PostcardEditor(host, draft, back)
        return
    }
    ScreenHeader("Postcards", back)
    val createPostcard = {
        val next = PostcardDraft(UUID.randomUUID().toString(), KeepsakeTemplate.Letter, "", null, System.currentTimeMillis())
        host.save { it.copy(postcards = it.postcards + next) }
        host.go("postcards:${next.id}")
    }
    if (s.data.postcards.isEmpty()) {
        RositEmptyState("Make a little postcard", "Choose a memory and make it yours.", "New postcard", createPostcard, Modifier.fillMaxWidth())
    } else {
        RositPrimaryButton("New postcard", createPostcard, Modifier.fillMaxWidth())
    }
    s.data.postcards.sortedByDescending { it.updatedAt }.forEach {
        RositSecondaryButton(it.message.lineSequence().first().take(40).ifBlank { "Untitled postcard" }, { host.go("postcards:${it.id}") }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ColumnScope.PostcardEditor(host: Host, saved: PostcardDraft, back: () -> Unit) {
    val s = host.snapshot
    val context = host.context.applicationContext
    var message by rememberSaveable(saved.id) { mutableStateOf(saved.message) }
    var shown by rememberSaveable(saved.id) { mutableStateOf(8) }
    var memoryId by rememberSaveable(saved.id) { mutableStateOf(saved.memoryId) }
    var deleted by remember(saved.id) { mutableStateOf(false) }
    // The template is not local state: the preview can change it too, so it is always read from storage.
    val current = saved.copy(message = message, memoryId = memoryId)

    // A deleted draft must not be written back, so this only replaces an existing one.
    fun replace(draft: PostcardDraft): (KeepsakeData) -> KeepsakeData = { data ->
        data.copy(postcards = data.postcards.map {
            if (it.id == draft.id) it.copy(message = draft.message, memoryId = draft.memoryId, updatedAt = System.currentTimeMillis()) else it
        })
    }
    LaunchedEffect(current) {
        if (current != saved) {
            delay(500)
            host.save(replace(current))
        }
    }
    // Only unsaved edits are flushed, so an editor showing a stale copy never writes it back.
    val latest = remember(saved.id) { arrayOf(current, saved) }
    latest[0] = current
    latest[1] = saved
    fun flush() {
        val (draft, stored) = latest
        if (deleted || draft == stored) return
        // Outlives the composition so the last keystrokes survive leaving the screen.
        @OptIn(DelicateCoroutinesApi::class)
        GlobalScope.launch(Dispatchers.Main.immediate) {
            runCatching { KeepsakeStore(context).update(replace(draft)) }.onSuccess { host.refresh() }
        }
    }
    DisposableEffect(saved.id) { onDispose { flush() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { flush() }

    ScreenHeader("Postcard", back)
    RositTextField(message, { message = it.take(600) }, "Message", minLines = 3)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        KeepsakeTemplate.entries.forEach { option ->
            RositSelectionCard(option.label, saved.template == option, {
                host.save { data -> data.copy(postcards = data.postcards.map { if (it.id == saved.id) it.copy(template = option) else it }) }
            }, singleChoice = true)
        }
    }
    val photos = s.eligible.filter { memory -> memory.assets.any { it.mimeType.startsWith("image/") } }
    val chosen = photos.firstOrNull { it.id == memoryId }
    if (memoryId != null && chosen == null) Text("The chosen photo is hidden or no longer available.")
    if (photos.isEmpty()) {
        Text("Save a photo memory to put a picture on your postcard.")
    } else {
        Text("Photo")
        photos.filterIndexed { index, item -> index < shown || item.id == memoryId }.forEach { memory ->
            RositSelectionCard("${memory.displayTitle} · ${KeepsakeRules.dateOf(memory, s.zone).display()}", memoryId == memory.id,
                { memoryId = if (memoryId == memory.id) null else memory.id }, Modifier.fillMaxWidth())
        }
    }
    if (photos.size > shown) RositTextButton("Show more photos", { shown += 24 })
    RositPrimaryButton("Preview", {
        host.export(ExportRequest(saved.template, "A little postcard", message, listOfNotNull(chosen), postcardId = saved.id))
    }, Modifier.fillMaxWidth(), enabled = message.isNotBlank() || chosen != null)
    var confirming by remember { mutableStateOf(false) }
    RositTextButton("Delete draft", { confirming = true })
    if (confirming) {
        ConfirmDialog("Delete this draft?", "Your memories stay in the library.", "Delete", {
            deleted = true
            host.save { it.copy(postcards = it.postcards.filter { p -> p.id != saved.id }) }
            host.go("postcards")
        }, { confirming = false })
    }
}

@Composable
private fun ColumnScope.HiddenPage(host: Host, back: () -> Unit) {
    val s = host.snapshot
    ScreenHeader("Hidden from resurfacing", back)
    Text("Hidden things stay in your library. They won’t appear in recaps, surprises, stories or reminders.")
    SectionTitle("Dates")
    s.data.hiddenDays.sorted().forEach { day ->
        RositSecondaryButton("Show ${day.format(dayFormat)} again", { host.save { it.copy(hiddenDays = it.hiddenDays - day) } }, Modifier.fillMaxWidth())
    }
    RositPrimaryButton("Hide a date", {
        pickDate(host.context, s.today) { date -> host.save { it.copy(hiddenDays = it.hiddenDays + MonthDay.from(date)) } }
    }, Modifier.fillMaxWidth())
    if (s.people.isNotEmpty()) SectionTitle("People")
    s.people.forEach { person ->
        RositSelectionCard("Hide ${person.name}", person.id in s.exclusions.personIds,
            { setPersonHidden(host.context, person.id, it); host.refresh() }, Modifier.fillMaxWidth())
    }
    val hidden = s.memories.filter { it.id in s.exclusions.memoryIds }
    if (hidden.isNotEmpty()) SectionTitle("Memories")
    hidden.forEach { memory ->
        RositSecondaryButton("Show “${memory.displayTitle}” again",
            { setMemoryHidden(host.context, memory.id, false); host.refresh() }, Modifier.fillMaxWidth())
    }
}
