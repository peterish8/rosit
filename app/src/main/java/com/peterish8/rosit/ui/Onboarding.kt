@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.R
import com.peterish8.rosit.design.PetalBurst
import com.peterish8.rosit.design.RositFeatureTile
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
import com.peterish8.rosit.design.RositWordmark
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
private fun OnboardingColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(RositSpace.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RositSpace.m, Alignment.CenterVertically),
    ) { content() }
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
fun WelcomeScreen(lockEnabled: Boolean, onStart: () -> Unit, onSkip: () -> Unit, onRestore: () -> Unit = {}) {
    Box(Modifier.fillMaxSize()) {
        WelcomeMotionGraphic(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Transparent, 0.32f to Color.Transparent, 0.55f to Color(0xE61E181C), 1f to Color(0xF21E181C),
        )))
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val compact = maxHeight < 700.dp || maxWidth < 360.dp
        val sideBySide = maxWidth >= 300.dp && LocalDensity.current.fontScale <= 1.25f
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = RositSpace.gutter, vertical = RositSpace.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text(
                "A place for the little things.",
                style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
            )
            Text(
                "A private scrapbook for your little moments.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            RositPrimaryButton("Get started", onStart, Modifier.widthIn(max = 280.dp).fillMaxWidth())
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = Color(0xFFF0A9BC), onSurface = Color.White)) {
                RositTextButton("Skip for now", onSkip)
                if (sideBySide) {
                    Row(Modifier.fillMaxWidth().widthIn(max = 360.dp), horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically) {
                        RositTextButton("Restore library", onRestore, Modifier.weight(1f))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            AppLockEntry(lockEnabled)
                        }
                    }
                } else {
                    RositTextButton("Restore library", onRestore)
                    AppLockEntry(lockEnabled)
                }
            }
        }
        }
    }
}

/** Bundled, muted onboarding reel. The still poster replaces motion when reduced motion is active. */
@Composable
private fun WelcomeMotionGraphic(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dark = RositTheme.colors.isDark
    val reducedMotion = LocalReducedMotion.current
    val currentReducedMotion by rememberUpdatedState(reducedMotion)
    val prepared = remember(context, dark) { androidx.compose.runtime.mutableStateOf(false) }
    val finished = remember(context, dark) { androidx.compose.runtime.mutableStateOf(false) }
    val video = remember(context, dark) {
        object : VideoView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val width = android.view.View.MeasureSpec.getSize(widthMeasureSpec)
                val height = android.view.View.MeasureSpec.getSize(heightMeasureSpec)
                val scaledWidth = maxOf(width, height * 9 / 16)
                val scaledHeight = maxOf(height, width * 16 / 9)
                setMeasuredDimension(scaledWidth, scaledHeight)
            }
        }.apply {
            val resource = if (dark) R.raw.rosit_welcome_art_dark else R.raw.rosit_welcome_art
            setVideoURI(Uri.parse("android.resource://${context.packageName}/$resource"))
            setOnPreparedListener { mediaPlayer ->
                mediaPlayer.isLooping = false
                mediaPlayer.setVolume(0f, 0f)
                prepared.value = true
                if (!currentReducedMotion && !finished.value && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) start()
            }
            setOnCompletionListener { finished.value = true }
        }
    }
    DisposableEffect(video, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (prepared.value && !finished.value && !currentReducedMotion) video.start()
                Lifecycle.Event.ON_PAUSE -> video.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            video.stopPlayback()
        }
    }
    LaunchedEffect(reducedMotion, prepared.value, finished.value) {
        if (reducedMotion || finished.value) video.pause()
        else if (prepared.value && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) video.start()
    }

    val poster = if (dark) R.drawable.rosit_welcome_art_poster_dark else R.drawable.rosit_welcome_art_poster
    Box(
        modifier
            .background(RositTheme.colors.softSurface)
            .semantics { contentDescription = "A flower illustration" },
    ) {
        Image(painterResource(poster), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (!reducedMotion) {
            AndroidView(
                factory = { video.apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO } },
                modifier = Modifier.fillMaxSize(),
            )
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
            Text(
                "Choose how you’d like to begin. You can add details later.",
                style = MaterialTheme.typography.bodyMedium,
                color = RositTheme.colors.mutedInk,
                textAlign = TextAlign.Center,
            )
            val context = LocalContext.current
            val choices = buildList {
                add(FirstCaptureChoice("Photo", "From your gallery", RositIcons.Photo, RositTint.Home, CaptureMode.Photo))
                add(FirstCaptureChoice("Note", "Write a few words", RositIcons.Notes, RositTint.Diary, CaptureMode.Note))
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
        Text("Keep an encrypted recovery copy in a folder you choose. You’ll need its password if you reinstall the app.")
        RositSecondaryButton("Choose a recovery folder", onProtectLibrary, Modifier.fillMaxWidth())
        Text("Google is optional. Add selected notes and files to a shared bucket to sync them with invited members. Your other personal memories stay on this device.", color = RositTheme.colors.mutedInk)
        RositSecondaryButton("Set up sharing with Google", onSetUpSharing, Modifier.fillMaxWidth())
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
