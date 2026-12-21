@file:OptIn(ExperimentalMaterial3Api::class)

package com.peterish8.rosit.ui

import android.app.Application
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.design.LocalReducedMotion
import com.peterish8.rosit.design.RositActionRow
import com.peterish8.rosit.data.LibraryFolderBackup
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.design.RositDestination
import com.peterish8.rosit.design.RositErrorState
import com.peterish8.rosit.design.RositFeatureTile
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositNavigationBar
import com.peterish8.rosit.design.RositSheet
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositTint
import com.peterish8.rosit.design.popIn
import com.peterish8.rosit.design.rememberSystemReducedMotion
import com.peterish8.rosit.design.rositPaper
import com.peterish8.rosit.features.intelligence.ContextPreferenceStore
import com.peterish8.rosit.features.intelligence.ContextualHomePrompt
import com.peterish8.rosit.features.intelligence.WhatRositKnows
import com.peterish8.rosit.features.keepsakes.KEEPSAKES_ROUTE
import com.peterish8.rosit.features.keepsakes.KeepsakesScreen
import com.peterish8.rosit.features.keepsakes.KeepsakesSettings
import com.peterish8.rosit.features.keepsakes.KeepsakeStore
import com.peterish8.rosit.ui.guide.JourneyCard
import com.peterish8.rosit.ui.guide.JourneyController
import com.peterish8.rosit.ui.guide.JourneyFacts
import com.peterish8.rosit.ui.guide.JourneyStep
import com.peterish8.rosit.ui.guide.rememberJourneyController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Preferences, onboarding progress and a pending external route. */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val services = Services(application)

    /** Null until loaded, so nothing private is composed before the lock choice is known. */
    val preferences = services.preferences.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, null as RositPreferences?)

    private val readyState = MutableStateFlow(false)
    val ready = readyState.asStateFlow()
    private val routeState = MutableStateFlow<String?>(null)
    val pendingRoute = routeState.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching {
                val step = services.preferences.current().onboardingStep
                // Interrupted between the durable save and the receipt: show the existing receipt.
                if (step == OnboardingStep.WELCOME || step == OnboardingStep.CAPTURE) {
                    services.repo.recoverFirstSaveReceipt(services.preferences)
                }
                if (services.setting(SettingKeys.WELCOME_AT) == null) {
                    services.setSetting(SettingKeys.WELCOME_AT, System.currentTimeMillis().toString())
                }
            }
            readyState.value = true
        }
    }

    fun setStep(step: String) {
        viewModelScope.launch { services.preferences.update { it.copy(onboardingStep = step) } }
    }

    /** Wall-clock time from first Welcome to first durable save, kept locally for measurement. */
    fun recordFirstSave() {
        viewModelScope.launch {
            val start = services.setting(SettingKeys.WELCOME_AT)?.toLongOrNull() ?: return@launch
            if (services.setting(SettingKeys.FIRST_SAVE_MS) == null) {
                services.setSetting(SettingKeys.FIRST_SAVE_MS, (System.currentTimeMillis() - start).toString())
            }
        }
    }

    fun offerRoute(route: String?) {
        if (route != null) routeState.value = route
    }

    fun consumeRoute() {
        routeState.value = null
    }
}

/** Theme from the user's choice plus the lock gate. Every private entry point renders through this. */
@Composable
fun RositGate(
    app: AppViewModel = viewModel(),
    library: LibraryViewModel = viewModel(),
    content: @Composable () -> Unit,
) {
    val preferences by app.preferences.collectAsStateWithLifecycle()
    val state by library.state.collectAsStateWithLifecycle()
    val dark = when (state.theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val reduced = preferences?.reducedMotionOverride == true || rememberSystemReducedMotion()
    RositTheme(darkTheme = dark, reducedMotion = reduced) {
        Surface(Modifier.fillMaxSize(), color = RositTheme.colors.canvas, contentColor = RositTheme.colors.ink) {
            Box(Modifier.fillMaxSize().rositPaper(RositTheme.colors)) {
                LockGate(preferences, content)
            }
        }
    }
}

@Composable
fun RositRoot(app: AppViewModel = viewModel(), slots: RositSlots = remember { RositSlots() }) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(context) { LibraryFolderBackup.schedule(context) }
    DisposableEffect(context) {
        val database = RositData.database(context)
        val observer = object : androidx.room.InvalidationTracker.Observer(
            "settings", "buckets", "people", "tags", "memories", "assets", "memory_assets", "memory_buckets",
            "memory_people", "memory_tags", "drafts", "draft_assets", "save_receipts", "import_batches", "import_items",
        ) {
            override fun onInvalidated(tables: Set<String>) { LibraryFolderBackup.schedule(context) }
        }
        database.invalidationTracker.addObserver(observer)
        onDispose { database.invalidationTracker.removeObserver(observer) }
    }
    CompositionLocalProvider(LocalRositSlots provides slots) {
        RositGate(app) {
            val loaded by app.preferences.collectAsStateWithLifecycle()
            val ready by app.ready.collectAsStateWithLifecycle()
            val preferences = loaded
            if (preferences == null || !ready) return@RositGate
            val journey = rememberJourneyController()
            val lock = preferences.appLockEnabled
            val reduced = LocalReducedMotion.current
            Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = preferences.onboardingStep != OnboardingStep.HOME,
                enter = EnterTransition.None,
                exit = if (reduced) androidx.compose.animation.ExitTransition.None else slideOutVertically(tween(550)) { -it },
            ) { OnboardingAtmosphere() }
            when (preferences.onboardingStep) {
                OnboardingStep.WELCOME -> WelcomeScreen(
                    lock,
                    onStart = { app.setStep(OnboardingStep.CAPTURE) },
                    onSkip = { journey.start(); app.setStep(OnboardingStep.HOME) },
                    onRestore = { app.setStep(OnboardingStep.FOLDER_RESTORE) },
                    atmosphereProvided = true,
                )
                OnboardingStep.CAPTURE -> {
                    val library: LibraryViewModel = viewModel()
                    val state by library.state.collectAsStateWithLifecycle()
                    if (!state.loading) {
                        val hasDraft = rememberSaveable { state.drafts.any { !it.draft.id.startsWith(EDIT_DRAFT_PREFIX) } }
                        FirstCaptureScreen(
                            lock,
                            hasDraft,
                            onBack = { app.setStep(OnboardingStep.WELCOME) },
                            onSkip = { journey.start(); app.setStep(OnboardingStep.HOME) },
                            // saveFirstMemory already persisted the receipt and step.
                            onSaved = { app.recordFirstSave() },
                        )
                    }
                }
                OnboardingStep.FIRST_SAVE -> ReceiptScreen(
                    preferences.firstSaveReceiptId,
                    onContinue = { app.setStep(OnboardingStep.PERSONALIZE) },
                    onProtectLibrary = { app.setStep(OnboardingStep.FOLDER_SETUP) },
                    onSetUpSharing = { app.setStep(OnboardingStep.SHARED_BUCKETS) },
                )
                OnboardingStep.SHARED_BUCKETS -> com.peterish8.rosit.features.sharing.SharedBucketsScreen(
                    onBack = { app.setStep(OnboardingStep.FIRST_SAVE) },
                )
                OnboardingStep.FOLDER_SETUP -> LibraryFolderScreen(
                    restore = false,
                    onDone = { app.setStep(OnboardingStep.PERSONALIZE) },
                    onBack = { app.setStep(OnboardingStep.FIRST_SAVE) },
                )
                OnboardingStep.FOLDER_RESTORE -> LibraryFolderScreen(
                    restore = true,
                    onDone = { journey.start(); app.setStep(OnboardingStep.HOME) },
                    onBack = { app.setStep(OnboardingStep.WELCOME) },
                )
                OnboardingStep.PERSONALIZE -> PersonalizeScreen { journey.start(); app.setStep(OnboardingStep.HOME) }
                else -> MainShell(app, preferences, journey)
            }
            }
        }
    }
}

private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun editorRoute(
    mode: CaptureMode? = null,
    memory: String = "",
    draft: String = "",
    bucket: String = "",
    details: Boolean = false,
) = "editor?mode=${mode?.name?.lowercase().orEmpty()}&memory=$memory&draft=$draft&bucket=$bucket&details=${if (details) "1" else ""}"

@Composable
private fun MainShell(app: AppViewModel, preferences: RositPreferences, journey: JourneyController) {
    val library: LibraryViewModel = viewModel()
    val state by library.state.collectAsStateWithLifecycle()
    val navigation = rememberNavController()
    val entry by navigation.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val currentMemoryId = if (route == "memory/{id}") entry?.arguments?.getString("id") else null
    // The route alone is the pattern, so read the real bucket id from its arguments.
    val currentBucketId = if (route == "bucket/{id}") entry?.arguments?.getString("id") else null
    // Hold-to-sort lives here so a selection survives a sheet and replaces the bottom bar.
    val selection = rememberSelectionState()
    var bucketSheetIds by remember { mutableStateOf<Set<String>?>(null) }
    var trashIds by remember { mutableStateOf<Set<String>?>(null) }
    var bucketMenu by rememberSaveable { mutableStateOf<String?>(null) }
    var bucketEditing by rememberSaveable { mutableStateOf<String?>(null) }
    var bucketDeleting by rememberSaveable { mutableStateOf<String?>(null) }
    var postcardFor by rememberSaveable { mutableStateOf<String?>(null) }
    val tab = RositDestination.entries.firstOrNull { it.route == route }
    val quickCamera = entry?.arguments?.getString("mode") == "camera"
    val pending by app.pendingRoute.collectAsStateWithLifecycle()
    var capture by rememberSaveable { mutableStateOf(false) }
    var captureBucket by rememberSaveable { mutableStateOf("") }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val slots = LocalRositSlots.current
    val reduced = LocalReducedMotion.current
    val context = LocalContext.current
    val contextStore = remember { ContextPreferenceStore(context) }
    val hasPostcard by produceState<Boolean?>(null, route, state.memories) {
        value = try {
            KeepsakeStore(context).load().postcards.any { draft ->
                draft.message.isNotBlank() || state.memories.any { memory ->
                    memory.id == draft.memoryId && memory.assets.any { it.mimeType.startsWith("image/") }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { null }
    }
    var storyFor by rememberSaveable { mutableStateOf<String?>(null) }
    var photoTuckFor by rememberSaveable { mutableStateOf<String?>(null) }
    var photoTuckBucket by rememberSaveable { mutableStateOf<String?>(null) }
    var photoTuckPresented by rememberSaveable { mutableStateOf(false) }

    // Feature modules plug in here; anything a caller already provided wins.
    val featureSlots = RositSlots(
        homePrompt = slots.homePrompt ?: { memories ->
            ContextualHomePrompt(memories, contextStore) { id ->
                navigation.navigate(editorRoute(memory = id, details = true))
            }
        },
        memoryExtras = { memory ->
            slots.memoryExtras?.invoke(memory)
        },
        photoViewer = slots.photoViewer,
        captureActions = slots.captureActions,
        settingsExtras = {
            slots.settingsExtras?.invoke()
            WhatRositKnows(state.memories, contextStore)
            KeepsakesSettings { navigation.openTab(KEEPSAKES_ROUTE) }
        },
    )

    fun openDraft(id: String) {
        val edited = if (id.startsWith(EDIT_DRAFT_PREFIX)) id.removePrefix(EDIT_DRAFT_PREFIX) else ""
        navigation.navigate(editorRoute(CaptureMode.Note, memory = edited, draft = id))
    }

    fun openCapture(bucket: String = "") {
        captureBucket = bucket
        capture = true
    }

    LaunchedEffect(pending, entry != null) {
        val target = pending ?: return@LaunchedEffect
        if (entry == null) return@LaunchedEffect
        app.consumeRoute()
        if (target == com.peterish8.rosit.features.craft.QUICK_CAMERA_ROUTE) {
            if (preferences.quickCameraShortcut && hasCamera(context) &&
                entry?.arguments?.getString("mode") != "camera"
            ) {
                capture = false
                navigation.navigate(editorRoute(CaptureMode.Camera))
            }
            return@LaunchedEffect
        }
        if (RositDestination.entries.any { it.route == target }) navigation.openTab(target) else navigation.navigate(target)
    }
    LaunchedEffect(currentMemoryId, photoTuckFor, photoTuckPresented) {
        if (photoTuckPresented && photoTuckFor != null && currentMemoryId != photoTuckFor) {
            photoTuckFor = null
            photoTuckBucket = null
            photoTuckPresented = false
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); library.dismissMessage() }
    }

    CompositionLocalProvider(LocalRositSlots provides featureSlots, LocalSelection provides selection) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = if (quickCamera) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            val picked = state.memories.filter { it.id in selection.ids }
            val allFavorite = picked.isNotEmpty() && picked.all { it.favorite }
            when {
                selection.active && (tab != null || currentBucketId != null) -> SelectionBar(
                    allFavorite = allFavorite,
                    onPutInBucket = { bucketSheetIds = selection.ids },
                    onFavorite = {
                        library.setFavorites(selection.ids, !allFavorite)
                        selection.clear()
                    },
                    onRemove = currentBucketId?.let { id ->
                        { library.removeAllFromBucket(selection.ids, id); selection.clear() }
                    },
                    onTrash = { trashIds = selection.ids },
                )
                tab != null -> RositNavigationBar(tab, { navigation.openTab(it.route) }, { openCapture() })
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (state.loadFailed) {
                RositErrorState("Your library couldn’t be opened.", "Nothing has been removed.", library::reload, Modifier.fillMaxWidth())
                return@Box
            }
            val back: () -> Unit = { navigation.popBackStack() }
            val memory: (String) -> Unit = { navigation.navigate("memory/$it") }
            val bucket: (String) -> Unit = { navigation.navigate("bucket/$it") }
            NavHost(
                navigation,
                startDestination = RositDestination.Home.route,
                enterTransition = { if (reduced) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn() },
                exitTransition = { if (reduced) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut() },
            ) {
                composable("home") {
                    HomeScreen(
                        state, { openCapture() }, memory, bucket, library::setFavorite,
                        onSearch = { navigation.navigate("search") },
                        onSettings = { navigation.navigate("settings") },
                        onImports = { navigation.navigate("imports") },
                        onBucketMenu = { bucketMenu = it },
                        onDismissHint = { library.setSetting(SettingKeys.HOLD_HINT, "1") },
                        guide = if (!state.loading && hasPostcard != null) ({
                            JourneyCard(journey, JourneyFacts.from(state, hasPostcard == true), onStep = { step ->
                                val firstBucket = state.buckets.firstOrNull()
                                val filed = state.memories.firstOrNull { m -> m.buckets.any { id -> state.buckets.any { it.id == id } } }
                                val hint = when (step) {
                                    JourneyStep.CreateBucket -> { navigation.openTab("buckets"); "Tap New bucket and give it a name." }
                                    JourneyStep.AddMemory -> if (firstBucket != null) { navigation.navigate("bucket/${firstBucket.id}"); "Tap Add memory to keep a note here." } else { navigation.openTab("buckets"); "Create a bucket first." }
                                    JourneyStep.AddMedia -> if (filed != null) { navigation.navigate(editorRoute(memory = filed.id)); "Choose Add photo or Record audio, then save." } else { navigation.openTab("buckets"); "Add a memory to a bucket first." }
                                    JourneyStep.MakePostcard -> if (filed != null) { navigation.navigate("memory/${filed.id}"); postcardFor = filed.id; navigation.navigate(KEEPSAKES_ROUTE); "Write your postcard and preview it." } else { navigation.openTab("buckets"); "Add a memory to a bucket first." }
                                    JourneyStep.SharePostcard -> { navigation.openTab(KEEPSAKES_ROUTE); "Open Postcards, choose one, then preview and share." }
                                }
                                scope.launch { snackbar.showSnackbar(hint) }
                            })
                        }) else null,
                    )
                }
                composable(KEEPSAKES_ROUTE) {
                    KeepsakesScreen(
                        memory,
                        postcardMemoryId = postcardFor,
                        onShareRequested = journey::recordShareOptionsRequested,
                        onShareFailed = journey::rollbackShareOptionsRequest,
                        onPostcardReturn = {
                        postcardFor = null
                        navigation.popBackStack()
                    })
                }
                composable("buckets") { BucketsScreen(state, library, bucket) { navigation.navigate("shared-buckets") } }
                composable("shared-buckets") { com.peterish8.rosit.features.sharing.SharedBucketsScreen(back) }
                composable("diary") {
                    TimelineScreen(
                        state, memory, library::setFavorite,
                        onCapture = { openCapture() },
                        onWrite = { navigation.navigate(editorRoute(CaptureMode.Note)) },
                        onDraft = ::openDraft,
                    )
                }
                composable("bucket/{id}") {
                    val id = it.arguments?.getString("id").orEmpty()
                    BucketDetailScreen(state, library, id, back, memory) { openCapture(id) }
                }
                composable("memory/{id}") {
                    val id = it.arguments?.getString("id").orEmpty()
                    MemoryDetailScreen(
                        state, library, id, back,
                        onEdit = { target -> navigation.navigate(editorRoute(memory = target)) },
                        onPostcard = { id ->
                            postcardFor = id
                            navigation.navigate(KEEPSAKES_ROUTE)
                        },
                        askStory = storyFor == id,
                        onStoryDone = { storyFor = null },
                        showPhotoTuck = photoTuckFor == id,
                        photoTuckBucketId = photoTuckBucket,
                        onPhotoTuckPresented = { photoTuckPresented = true },
                        onPhotoTuckDone = { photoTuckFor = null; photoTuckBucket = null; photoTuckPresented = false },
                        onOpenPhotoTuckBucket = { target ->
                            photoTuckFor = null; photoTuckBucket = null; photoTuckPresented = false
                            navigation.navigate("bucket/$target")
                        },
                    )
                }
                composable(
                    "editor?mode={mode}&memory={memory}&draft={draft}&bucket={bucket}&details={details}",
                    arguments = listOf("mode", "memory", "draft", "bucket", "details").map { name ->
                        navArgument(name) { type = NavType.StringType; defaultValue = "" }
                    },
                ) {
                    val args = it.arguments
                    val editor: EditorViewModel = viewModel()
                    val mode = CaptureMode.entries.firstOrNull { m -> m.name.equals(args?.getString("mode"), true) }
                    LaunchedEffect(editor) {
                        editor.open(args?.getString("memory"), args?.getString("draft"), args?.getString("bucket"))
                    }
                    if (mode == CaptureMode.Camera) {
                        com.peterish8.rosit.features.craft.QuickCameraScreen(editor, back) { receipt ->
                            navigation.popBackStack()
                            navigation.navigate("memory/${receipt.memoryId}")
                        }
                    } else EditorScreen(
                        editor,
                        mode,
                        back,
                        onSaved = { receipt ->
                            val wasEdit = editor.isEdit
                            val savedPhoto = !wasEdit && editor.state.media.any { m -> m.mimeType.startsWith("image/") }
                            if (savedPhoto) {
                                photoTuckFor = receipt.memoryId
                                photoTuckPresented = false
                                photoTuckBucket = args?.getString("bucket")?.takeIf(String::isNotBlank)
                                    ?: editor.state.bucketIds.singleOrNull()
                            }
                            // Ask about a new photo only after it is durably saved, and only if suggestions are on.
                            if (savedPhoto && contextStore.current().enabled) {
                                storyFor = receipt.memoryId
                            }
                            navigation.popBackStack()
                            if (!wasEdit) navigation.navigate("memory/${receipt.memoryId}")
                        },
                        showDetails = args?.getString("details") == "1",
                    )
                }
                composable("search") { SearchScreen(state, library, back, memory) }
                composable("settings") {
                    SettingsScreen(
                        state, preferences, library, back,
                        onTrash = { navigation.navigate("trash") },
                        onBackup = { navigation.navigate("backup") },
                        onImports = { navigation.navigate("imports") },
                        onFolderBackup = { navigation.navigate("library-folder-backup") },
                        onGettingStarted = { journey.start(); navigation.openTab("home") },
                    )
                }
                composable("trash") { TrashScreen(state, library, back) }
                composable("backup") { BackupScreen(back) }
                composable("library-folder-backup") { LibraryFolderScreen(restore = false, onDone = back, onBack = back) }
                composable("imports") { ImportScreen(viewModel(), "Close", back) }
            }
        }
    }

    }

    bucketSheetIds?.let { ids ->
        PutInBucketSheet(
            state, library, ids,
            onDismiss = { bucketSheetIds = null },
            onFiled = {
                bucketSheetIds = null
                selection.clear()
            },
        )
    }
    trashIds?.let { ids ->
        ConfirmDialog(
            if (ids.size == 1) "Move this memory to trash?" else "Move ${ids.size} memories to trash?",
            "You can restore it from Trash.",
            "Move to trash",
            { library.moveAllToTrash(ids); selection.clear(); trashIds = null },
            { trashIds = null },
        )
    }
    val menuBucket = state.buckets.firstOrNull { it.id == bucketMenu }
    if (menuBucket != null) {
        BucketMenuSheet(
            menuBucket, library,
            onEdit = { bucketEditing = menuBucket.id },
            onDelete = { bucketDeleting = menuBucket.id },
            onDismiss = { bucketMenu = null },
        )
    }
    val editingBucket = state.buckets.firstOrNull { it.id == bucketEditing }
    if (editingBucket != null) {
        BucketDialog(editingBucket, { bucketEditing = null }) { name, color, pinned ->
            library.updateBucket(editingBucket, name = name, color = color, pinned = pinned)
        }
    }
    val deletingBucket = state.buckets.firstOrNull { it.id == bucketDeleting }
    if (deletingBucket != null) {
        ConfirmDialog(
            "Delete this bucket?",
            "Its memories stay in your library.",
            "Delete bucket",
            { library.deleteBucket(deletingBucket.id); bucketDeleting = null },
            { bucketDeleting = null },
        )
    }

    if (capture) {
        fun start(mode: CaptureMode) {
            capture = false
            navigation.navigate(editorRoute(mode, bucket = captureBucket))
        }
        CaptureSheet(
            appLockEnabled = preferences.appLockEnabled,
            hasCamera = hasCamera(context),
            extra = slots.captureActions,
            onStart = ::start,
            onExtra = { capture = false; it.onSelect() },
            onDismiss = { capture = false },
        )
    }
}

/** 2x2 colourful tiles; one column when large text would crush two. */
@Composable
private fun CaptureSheet(
    appLockEnabled: Boolean,
    hasCamera: Boolean,
    extra: List<CaptureAction>,
    onStart: (CaptureMode) -> Unit,
    onExtra: (CaptureAction) -> Unit,
    onDismiss: () -> Unit,
) {
    class Tile(val title: String, val line: String, val icon: Int, val tint: RositTint, val onClick: () -> Unit)
    val tiles = buildList {
        add(Tile("Photo", "From your gallery", RositIcons.Photo, RositTint.Home) { onStart(CaptureMode.Photo) })
        add(Tile("Note", "Write a few words", RositIcons.Notes, RositTint.Diary) { onStart(CaptureMode.Note) })
        add(Tile("Voice", "Say it out loud", RositIcons.Microphone, RositTint.Keepsakes) { onStart(CaptureMode.Audio) })
        if (hasCamera) add(Tile("Camera", "Take one now", RositIcons.Camera, RositTint.Buckets) { onStart(CaptureMode.Camera) })
        extra.forEach { add(Tile(it.label, "", it.icon, RositTint.Utility) { onExtra(it) }) }
    }
    val columns = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2
    RositSheet("Keep a little moment", onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        tiles.chunked(columns).forEachIndexed { row, pair ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
            ) {
                pair.forEachIndexed { i, tile ->
                    RositFeatureTile(
                        tile.title, tile.line, tile.icon, tile.tint, tile.onClick,
                        Modifier.weight(1f).fillMaxHeight().popIn(row * columns + i),
                    )
                }
                repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (!appLockEnabled) AppLockEntry(false)
    }
}
