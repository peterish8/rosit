@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.RositEnvelope
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositWordmark
import com.peterish8.rosit.design.withTamilFallback
import com.peterish8.rosit.features.intelligence.ContextPreferenceStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/** Persisted values of RositPreferences.onboardingStep. */
object OnboardingStep {
    const val WELCOME = "welcome"
    const val CAPTURE = "capture"
    const val FIRST_SAVE = "first_save"
    const val PERSONALIZE = "personalize"
    const val HOME = "home"
}

/** Interest choices and the editable starter bucket each one suggests. */
val interestBuckets = linkedMapOf(
    "People I love" to "Our people",
    "Everyday moments" to "Little things",
    "Places and trips" to "Places",
    "Food and recipes" to "Good food",
    "Milestones" to "Big days",
)

private val interestTopics = mapOf(
    "People I love" to listOf("family", "friend"),
    "Everyday moments" to listOf("today", "morning"),
    "Places and trips" to listOf("trip", "visit"),
    "Food and recipes" to listOf("food", "recipe"),
    "Milestones" to listOf("birthday", "first"),
)

@Composable
private fun OnboardingColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(RositSpace.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RositSpace.m, Alignment.CenterVertically),
    ) { content() }
}

/** Optional OS app lock, offered before anything private is captured. Never blocks the flow. */
@Composable
fun AppLockEntry(enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    if (enabled) {
        Text("App lock is on.")
        return
    }
    RositTextButton("Set up App lock", {
        val activity = context as FragmentActivity
        DeviceUnlock.prompt(activity, "Turn on App lock", {
            LockSession.shared.unlock()
            scope.launch { Services(context).preferences.update { it.copy(appLockEnabled = true) } }
        }, { message = "$it You can continue without App lock." })
    })
    message?.let { Text(it, textAlign = TextAlign.Center) }
}

@Composable
fun WelcomeScreen(lockEnabled: Boolean, onStart: () -> Unit, onSkip: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); open = true }
    OnboardingColumn {
        RositWordmark()
        RositEnvelope(open, Modifier.widthIn(max = 260.dp).fillMaxWidth())
        Text(
            "Some moments deserve to stay.",
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        RositPrimaryButton("Get started", onStart, Modifier.fillMaxWidth())
        RositSecondaryButton("Skip for now", onSkip, Modifier.fillMaxWidth())
        AppLockEntry(lockEnabled)
    }
}

@Composable
fun FirstCaptureScreen(lockEnabled: Boolean, hasDraft: Boolean, onBack: () -> Unit, onSkip: () -> Unit, onSaved: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf<CaptureMode?>(null) }
    // A recoverable draft goes straight back to the editor after a restart.
    val active = mode ?: if (hasDraft) CaptureMode.Note else null
    if (active == null) {
        BackHandler(onBack = onBack)
        OnboardingColumn {
            Text(
                "Let’s keep a little moment.",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            RositPrimaryButton("Write a note", { mode = CaptureMode.Note }, Modifier.fillMaxWidth(), icon = RositIcons.Notes)
            RositSecondaryButton("Add photo", { mode = CaptureMode.Photo }, Modifier.fillMaxWidth(), icon = RositIcons.Photo)
            val context = LocalContext.current
            if (hasCamera(context)) {
                RositSecondaryButton("Take photo", { mode = CaptureMode.Camera }, Modifier.fillMaxWidth(), icon = RositIcons.Camera)
            }
            RositSecondaryButton("Record audio", { mode = CaptureMode.Audio }, Modifier.fillMaxWidth(), icon = RositIcons.Microphone)
            RositTextButton("Skip for now", onSkip)
            AppLockEntry(lockEnabled)
        }
    } else {
        val editor: EditorViewModel = viewModel(key = "first-memory")
        LaunchedEffect(editor) { editor.open(resumeLatest = true) }
        EditorScreen(
            editor,
            active,
            onBack = { if (mode == null) onBack() else mode = null },
            onSaved = { onSaved() },
            firstRun = true,
            header = {
                Column {
                    RositTextButton("Skip for now", { editor.flush(); onSkip() })
                    AppLockEntry(lockEnabled)
                }
            },
        )
    }
}

@Composable
fun ReceiptScreen(memoryId: String?, onContinue: () -> Unit) {
    val context = LocalContext.current
    val loaded by produceState<Pair<Boolean, MemoryRecord?>>(false to null, memoryId) {
        value = true to memoryId?.let { Services(context).repo.memory(it) }
    }
    val memory = loaded.second
    OnboardingColumn {
        Text(
            "Your first little memory.",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (memory != null) {
            memory.assets.forEach { asset ->
                val file = rememberAssetFile(asset.id) ?: return@forEach
                if (asset.mimeType.startsWith("image/")) {
                    AsyncImage(
                        file,
                        "Your saved photo",
                        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RositShape.photo),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    AudioPlayer(file, Modifier.fillMaxWidth())
                }
            }
            memory.title?.let { Text(withTamilFallback(it), style = MaterialTheme.typography.titleMedium) }
            memory.body?.let { Text(withTamilFallback(it.take(280))) }
            Text("Saved to your scrapbook")
        } else if (loaded.first) {
            Text("Your saved memory is no longer in the library.")
        }
        RositPrimaryButton("Continue", onContinue, Modifier.fillMaxWidth())
    }
}

@Composable
fun PersonalizeScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by rememberSaveable { mutableStateOf(listOf<String>()) }
    var removed by rememberSaveable { mutableStateOf(listOf<String>()) }
    val renamed = remember { mutableStateListOf<Pair<String, String>>() }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun nameFor(interest: String) = renamed.firstOrNull { it.first == interest }?.second ?: interestBuckets.getValue(interest)

    OnboardingColumn {
        Text(
            "Make it yours",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text("What would you like to remember more often?")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
            verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
        ) {
            interestBuckets.keys.forEach { interest ->
                RositSelectionCard(interest, interest in chosen, { on ->
                    chosen = if (on) chosen + interest else chosen - interest
                    removed = removed - interest
                })
            }
        }
        chosen.forEach { interest ->
            if (interest !in removed) {
                Column(Modifier.fillMaxWidth()) {
                    RositTextField(
                        nameFor(interest),
                        { value ->
                            renamed.removeAll { it.first == interest }
                            renamed.add(interest to value)
                        },
                        "Starter bucket for ${interest.lowercase()}",
                        singleLine = true,
                    )
                    RositTextButton("Don’t create this bucket", { removed = removed + interest })
                }
            }
        }
        if (failed) Text("Your choices couldn’t be saved. Try again, or skip.", color = MaterialTheme.colorScheme.error)
        RositPrimaryButton("Save choices", {
            saving = true
            failed = false
            scope.launch {
                val services = Services(context)
                runCatching {
                    chosen.forEachIndexed { i, interest ->
                        val name = nameFor(interest).trim()
                        if (interest !in removed && name.isNotEmpty()) services.repo.createBucket(name, i % 5)
                    }
                    services.setSetting(SettingKeys.INTERESTS, chosen.joinToString("|"))
                    // Chosen interests become visible, editable suggestion topics.
                    val store = ContextPreferenceStore(context)
                    store.update(store.current().copy(preferredTopics = chosen.flatMap { interestTopics[it].orEmpty() }.toSet()))
                }.onSuccess { onDone() }.onFailure { failed = true; saving = false }
            }
        }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty(), loading = saving)
        RositTextButton("Skip", onDone)
    }
}
