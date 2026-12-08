@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.design.PetalBurst
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositFeatureTile
import com.peterish8.rosit.design.RositFlower
import com.peterish8.rosit.design.RositInfoButton
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTint
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.LocalReducedMotion
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.withTamilFallback
import com.peterish8.rosit.features.intelligence.ContextPreferenceStore
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/** Persisted values of RositPreferences.onboardingStep. */
object OnboardingStep {
    const val WELCOME = "welcome"
    const val CAPTURE = "capture"
    const val FIRST_SAVE = "first_save"
    const val FOLDER_SETUP = "folder_setup"
    const val FOLDER_RESTORE = "folder_restore"
    const val SHARED_BUCKETS = "shared_buckets"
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
private fun OnboardingColumn(topSpacer: androidx.compose.ui.unit.Dp = 0.dp, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(RositSpace.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            RositSpace.m,
            if (topSpacer > 0.dp) Alignment.Top else Alignment.CenterVertically,
        ),
    ) {
        if (topSpacer > 0.dp) androidx.compose.foundation.layout.Spacer(Modifier.height(topSpacer))
        content()
    }
}

/** Optional OS app lock, offered before anything private is captured. Never blocks the flow. */
@Composable
fun AppLockEntry(enabled: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    if (enabled) {
        Text("App lock is on.", modifier)
        return
    }
    RositTextButton("Set up App lock", {
        val activity = context as FragmentActivity
        DeviceUnlock.prompt(activity, "Turn on App lock", {
            LockSession.shared.unlock()
            scope.launch { Services(context).preferences.update { it.copy(appLockEnabled = true) } }
        }, { message = "$it You can continue without App lock." })
    }, modifier)
    message?.let { Text(it, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
}

@Composable
fun WelcomeScreen(lockEnabled: Boolean, onStart: () -> Unit, onSkip: () -> Unit, onRestore: () -> Unit = {}, atmosphereProvided: Boolean = false) {
    val reducedMotion = LocalReducedMotion.current
    val colors = RositTheme.colors
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) rotation.snapTo(0f)
        else if (rotation.value < 360f) rotation.animateTo(360f, tween(36_000, easing = LinearEasing))
    }
    Box(Modifier.fillMaxSize()) {
        if (!atmosphereProvided) OnboardingAtmosphere()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 700.dp || maxWidth < 360.dp || LocalDensity.current.fontScale >= 1.3f
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = RositSpace.gutter, vertical = if (compact) RositSpace.xs else RositSpace.m),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) RositSpace.xs else RositSpace.s),
            ) {
                Spacer(Modifier.height(if (compact) RositSpace.xs else RositSpace.m))
                Text("rosit", style = MaterialTheme.typography.headlineLarge, color = colors.accent)
                RositFlower(
                    Modifier.size(if (compact) 68.dp else 80.dp).graphicsLayer { rotationZ = rotation.value },
                    petalColor = colors.accent,
                    heartColor = colors.buttercream,
                )
                Text(
                    "A place for the little things.",
                    style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "A private scrapbook for little moments.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(if (compact) RositSpace.xs else RositSpace.m))
                RositPrimaryButton("Get started", onStart, Modifier.widthIn(max = 320.dp).fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    RositTextButton("Restore library", onRestore, Modifier.weight(1f))
                    RositTextButton("Skip for now", onSkip, Modifier.weight(1f))
                }
                AppLockEntry(lockEnabled)
            }
        }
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
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Start with what you have. Add more later.",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = RositTheme.colors.ink,
                    textAlign = TextAlign.Center,
                )
                RositInfoButton(InfoTopic.FirstMemory)
            }
            val context = LocalContext.current
            val choices = buildList {
                add(FirstCaptureChoice("Photo", "From your gallery", RositIcons.Photo, RositTint.Home, CaptureMode.Photo))
                add(FirstCaptureChoice("Note", "A few words", RositIcons.Notes, RositTint.Diary, CaptureMode.Note))
                add(FirstCaptureChoice("Voice", "Say it out loud", RositIcons.Microphone, RositTint.Keepsakes, CaptureMode.Audio))
                if (hasCamera(context)) add(FirstCaptureChoice("Camera", "Take one now", RositIcons.Camera, RositTint.Buckets, CaptureMode.Camera))
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val singleColumn = maxWidth < 340.dp || LocalDensity.current.fontScale >= 1.4f
                Column(verticalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                    choices.chunked(if (singleColumn) 1 else 2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RositSpace.s)) {
                            pair.forEach { choice ->
                                RositFeatureTile(
                                    choice.title, choice.subtitle, choice.icon, choice.tint,
                                    { mode = choice.mode }, Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1 && !singleColumn) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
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

private data class FirstCaptureChoice(
    val title: String,
    val subtitle: String,
    val icon: Int,
    val tint: RositTint,
    val mode: CaptureMode,
)

@Composable
fun ReceiptScreen(
    memoryId: String?,
    onContinue: () -> Unit,
    onProtectLibrary: () -> Unit = {},
    onSetUpSharing: () -> Unit = {},
) {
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
            Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                PetalBurst(trigger = 1)
                Text("Saved to your scrapbook", modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
            }
        } else if (loaded.first) {
            Text("Your saved memory is no longer in the library.")
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Keep a recovery copy", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            RositInfoButton(InfoTopic.Backup)
        }
        RositSecondaryButton("Choose a recovery folder", onProtectLibrary, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Shared buckets are optional", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            RositInfoButton(InfoTopic.SharedBuckets)
        }
        RositSecondaryButton("Continue with Google", onSetUpSharing, Modifier.fillMaxWidth())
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
        Text("Choose a few themes, or skip.")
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
