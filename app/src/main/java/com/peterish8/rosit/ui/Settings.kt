@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.peterish8.rosit.data.EncryptedBackup
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.RestoreMode
import com.peterish8.rosit.data.RositPinStore
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.design.InfoTopic
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositInfoButton
import com.peterish8.rosit.design.RositListRow
import com.peterish8.rosit.design.RositLoadingState
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositShape
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositSupportText
import com.peterish8.rosit.design.RositSticker
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import com.peterish8.rosit.design.RositTheme
import com.peterish8.rosit.design.RositTint
import com.peterish8.rosit.design.RositWordmark
import com.peterish8.rosit.design.withTamilFallback
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One grouped card of rows: a heading and its little things. */
@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RositShape.bucketCard,
        color = RositTheme.colors.surface,
        contentColor = RositTheme.colors.ink,
        border = BorderStroke(1.dp, RositTheme.colors.divider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = RositSpace.s, vertical = RositSpace.s),
            verticalArrangement = Arrangement.spacedBy(RositSpace.xxs),
        ) {
            SectionTitle(title)
            content()
        }
    }
}

/** A settings row that stays on: sticker, words and a real switch with a 48dp target. */
@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    icon: Int,
    tint: RositTint,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = RositSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        RositSticker(icon, tint, size = 36)
        Column(Modifier.weight(1f)) {
            Text(withTamilFallback(title))
            RositSupportText(subtitle)
        }
        Switch(checked, onCheckedChange = null)
    }
}

private data class PrivacyPinRequest(val mode: RositPinMode, val title: String, val approved: () -> Unit)

@Composable
fun SettingsScreen(
    state: LibraryState,
    preferences: RositPreferences,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onTrash: () -> Unit,
    onBackup: () -> Unit,
    onImports: () -> Unit,
    onFolderBackup: () -> Unit = {},
    onGettingStarted: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lockMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable(state.name) { mutableStateOf(state.name) }
    fun update(change: (RositPreferences) -> RositPreferences) {
        scope.launch { Services(context).preferences.update(change) }
    }
    val pinStore = remember(context) { RositPinStore(context) }
    var hasPin by remember(pinStore) { mutableStateOf(pinStore.isConfigured()) }
    var pinRequest by remember { mutableStateOf<PrivacyPinRequest?>(null) }
    var chooseMethod by remember { mutableStateOf(false) }

    fun requirePhone(title: String, approved: () -> Unit) {
        lockMessage = null
        DeviceUnlock.prompt(context as FragmentActivity, title, approved) { lockMessage = it }
    }

    fun requirePin(title: String, allowSetup: Boolean, phoneVerified: Boolean = false, approved: () -> Unit) {
        lockMessage = null
        if (hasPin) {
            pinRequest = PrivacyPinRequest(RositPinMode.Verify, title, approved)
            return
        }
        if (!allowSetup) {
            lockMessage = "A Rosit PIN is required."
            return
        }
        val setup = { pinRequest = PrivacyPinRequest(RositPinMode.Create, "Set up Rosit PIN", approved) }
        if (!phoneVerified && DeviceUnlock.isAvailable(context)) requirePhone("Set up Rosit PIN", setup)
        else setup()
    }

    fun changeMethod(usePin: Boolean) {
        chooseMethod = false
        if (usePin == preferences.useRositPin) return
        val apply = {
            LockSession.shared.unlock()
            update { it.copy(useRositPin = usePin) }
        }
        val title = "Change unlock method"
        if (usePin && preferences.appLockEnabled) {
            requirePhone(title) { requirePin(title, allowSetup = true, phoneVerified = true, approved = apply) }
        } else if (usePin) {
            requirePin(title, allowSetup = true, approved = apply)
        } else if (preferences.appLockEnabled) {
            requirePin(title, allowSetup = false) { requirePhone(title, apply) }
        } else {
            requirePhone(title, apply)
        }
    }

    pinRequest?.let { request ->
        RositPinDialog(request.mode, request.title, onDismiss = { pinRequest = null }) {
            hasPin = true
            pinRequest = null
            request.approved()
        }
    }
    if (chooseMethod) {
        AlertDialog(
            onDismissRequest = { chooseMethod = false },
            title = { Text("App unlock method") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    RositSelectionCard("Phone screen lock", !preferences.useRositPin, { changeMethod(false) }, singleChoice = true)
                    RositSelectionCard("Rosit PIN", preferences.useRositPin, { changeMethod(true) }, singleChoice = true)
                }
            },
            confirmButton = { RositTextButton("Done", { chooseMethod = false }) },
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        RositHeader("Settings", RositTint.Utility, RositIcons.Settings, onBack = onBack, info = InfoTopic.Settings)

        SettingsCard("Privacy") {
            SettingsToggle(
                "App lock",
                "Unlock once until you lock your phone or restart rosit",
                RositIcons.Lock,
                RositTint.Utility,
                preferences.appLockEnabled,
            ) { on ->
                val title = if (on) "Turn on App lock" else "Turn off App lock"
                val apply = {
                    if (on) LockSession.shared.unlock()
                    update { it.copy(appLockEnabled = on) }
                }
                if (preferences.useRositPin) requirePin(title, allowSetup = false, approved = apply)
                else requirePhone(title, apply)
            }
            RositTextButton(
                if (preferences.useRositPin) "Unlock method: Rosit PIN" else "Unlock method: Phone screen lock",
                { chooseMethod = true },
            )
            SettingsToggle(
                "Allow screenshots",
                "A Rosit PIN is required to change this",
                RositIcons.Camera,
                RositTint.Utility,
                preferences.screenshotsAllowed,
            ) { allow ->
                requirePin(if (allow) "Allow screenshots" else "Block screenshots", allowSetup = true) {
                    update { it.copy(screenshotsAllowed = allow) }
                }
            }
            RositTextButton(if (hasPin) "Change Rosit PIN" else "Set up Rosit PIN", {
                if (hasPin) {
                    lockMessage = null
                    pinRequest = PrivacyPinRequest(RositPinMode.Change, "Change Rosit PIN") {}
                } else {
                    requirePin("Set up Rosit PIN", allowSetup = true) {}
                }
            })
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RositSpace.xxs),
            ) {
                RositSupportText(
                    "Private memories stay here. Google is only for shared buckets.",
                    modifier = Modifier.weight(1f),
                )
                RositInfoButton(InfoTopic.SharedBuckets)
            }
            lockMessage?.let {
                RositSupportText(
                    it,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            }
            SettingsToggle(
                "Reduce motion",
                "Calmer, still transitions",
                RositIcons.Pause,
                RositTint.Utility,
                preferences.reducedMotionOverride == true,
            ) { on -> update { it.copy(reducedMotionOverride = if (on) true else null) } }
        }

        if (hasCamera(context)) {
            SettingsCard("Accessibility") {
                SettingsToggle(
                    "Quick Camera shortcut",
                    "Open the camera from Android Quick Settings",
                    RositIcons.Camera,
                    RositTint.Utility,
                    preferences.quickCameraShortcut,
                ) { on -> update { it.copy(quickCameraShortcut = on) } }
                if (preferences.quickCameraShortcut) {
                    com.peterish8.rosit.features.craft.QuickCameraTileSetup()
                }
            }
        }

        SettingsCard("Appearance") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RositSpace.xs),
                verticalArrangement = Arrangement.spacedBy(RositSpace.xs),
            ) {
                listOf(
                    "system" to "Follow system",
                    "light" to "Cherry Letters",
                    "dark" to "Midnight Letters",
                ).forEach { (value, label) ->
                    RositSelectionCard(
                        label,
                        state.theme == value,
                        { viewModel.setSetting(SettingKeys.THEME, value) },
                        singleChoice = true,
                    )
                }
            }
        }

        SettingsCard("About you") {
            RositTextField(name, { name = it.take(40) }, "Preferred name (optional)", singleLine = true)
            if (name.trim() != state.name) {
                RositTextButton("Save name", { viewModel.setSetting(SettingKeys.NAME, name.trim()) })
            }
            if (state.interests.isNotEmpty()) RositSupportText(
                "Interests: " + state.interests.joinToString(),
            )
            if (state.interests.isNotEmpty()) {
                RositTextButton("Reset interests", { viewModel.setSetting(SettingKeys.INTERESTS, "") })
            }
        }

        LocalRositSlots.current.settingsExtras?.invoke()

        SettingsCard("Library") {
            RositListRow("Getting started", RositIcons.Flower, onGettingStarted, subtitle = "One step at a time")
            RositListRow(
                "Trash",
                RositIcons.Trash,
                onTrash,
                subtitle = if (state.trash.isEmpty()) "Nothing waiting" else "${state.trash.size} waiting",
            )
            RositListRow("Backup and restore", RositIcons.Export, onBackup, subtitle = "A locked file you keep")
            RositListRow("Recovery folder", RositIcons.Export, onFolderBackup, subtitle = com.peterish8.rosit.data.LibraryFolderBackup.status(context))
            RositListRow(
                "Shared items",
                RositIcons.Share,
                onImports,
                subtitle = if (state.pendingImports == 0) "Nothing waiting" else "${state.pendingImports} waiting",
            )
        }

        SettingsCard("App updates") { AppUpdatesContent() }

        RositWordmark(Modifier.padding(top = RositSpace.l, bottom = RositSpace.l))
    }
}

@Composable
fun TrashScreen(state: LibraryState, viewModel: LibraryViewModel, onBack: () -> Unit) {
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = RositSpace.gutter, end = RositSpace.gutter, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        item {
            RositHeader("Trash", RositTint.Utility, RositIcons.Trash, onBack = onBack, info = InfoTopic.Trash)
            if (state.trash.isEmpty()) Text("Trash is empty.")
        }
        items(state.trash, key = { it.id }) { memory: MemoryRecord ->
            Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xxs)) {
                MemoryItem(memory, {}, null)
                Row(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    RositTextButton("Restore", { viewModel.restore(memory.id) })
                    RositTextButton("Delete permanently", { deleting = memory.id })
                }
            }
        }
    }
    deleting?.let { id ->
        ConfirmDialog(
            "Delete permanently?",
            "This removes the memory from this device. It can’t be undone.",
            "Delete permanently",
            { viewModel.deleteForever(id); deleting = null },
            { deleting = null },
        )
    }
}

class BackupViewModel(application: Application) : AndroidViewModel(application) {
    private val services = Services(application)
    var working by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun export(uri: Uri, password: CharArray) = run(password, "Backup saved. Keep your recovery password safe.", "The backup couldn’t be saved. Your library is unchanged.") {
        val app = getApplication<Application>()
        val temp = File(app.cacheDir, "backup-export.rosit")
        try {
            services.backup.export(temp, password)
            withContext(Dispatchers.IO) {
                val out = app.contentResolver.openOutputStream(uri, "wt") ?: error("Destination unavailable")
                out.use { sink -> temp.inputStream().use { it.copyTo(sink) } }
            }
        } finally {
            temp.delete()
        }
    }

    fun restore(uri: Uri, password: CharArray, mode: RestoreMode) =
        run(password, "Library restored.", "Restore didn’t finish. Check the password and file. Your library is unchanged.") {
            val app = getApplication<Application>()
            val temp = File(app.cacheDir, "backup-import.rosit")
            try {
                withContext(Dispatchers.IO) {
                    val input = app.contentResolver.openInputStream(uri) ?: error("File unavailable")
                    input.use { source -> temp.outputStream().use { source.copyTo(it) } }
                }
                services.backup.restore(temp, password, mode)
            } finally {
                temp.delete()
            }
        }

    private fun run(password: CharArray, success: String, failure: String, block: suspend () -> Unit) {
        if (working) return
        working = true
        message = null
        viewModelScope.launch {
            message = try {
                block()
                success
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure
            } finally {
                password.fill('\u0000')
                working = false
            }
        }
    }
}

private const val MIN_PASSWORD = EncryptedBackup.MIN_PASSWORD_CHARS

@Composable
fun BackupScreen(onBack: () -> Unit, viewModel: BackupViewModel = viewModel()) {
    // Recovery credentials are held in memory only, never in saved instance state.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var replace by rememberSaveable { mutableStateOf(false) }
    var confirmingReplace by remember { mutableStateOf<Uri?>(null) }
    val secret = KeyboardOptions(keyboardType = KeyboardType.Password)

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null && password.isNotEmpty()) viewModel.export(uri, password.toCharArray())
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && password.isNotEmpty()) {
            if (replace) confirmingReplace = uri else viewModel.restore(uri, password.toCharArray(), RestoreMode.ADDITIVE)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        RositHeader("Backup and restore", RositTint.Utility, RositIcons.Export, onBack = onBack, info = InfoTopic.Backup)
        Text(
            "A backup is an encrypted file you keep. Its recovery password is separate from App lock, " +
                "and nobody can reset it for you.",
        )
        RositTextField(
            password,
            { password = it },
            "Recovery password",
            singleLine = true,
            supportingText = "At least $MIN_PASSWORD characters",
            keyboardOptions = secret,
            visualTransformation = PasswordVisualTransformation(),
        )
        RositTextField(
            confirm,
            { confirm = it },
            "Repeat password (for a new backup)",
            singleLine = true,
            errorText = if (confirm.isNotEmpty() && confirm != password) "Passwords don’t match" else null,
            keyboardOptions = secret,
            visualTransformation = PasswordVisualTransformation(),
        )
        RositPrimaryButton(
            "Create backup",
            { create.launch("rosit-backup.rosit") },
            Modifier.fillMaxWidth(),
            enabled = password.length >= MIN_PASSWORD && password == confirm && !viewModel.working,
        )

        SectionTitle("Restore")
        RositSelectionCard("Add to this library", !replace, { replace = false }, Modifier.fillMaxWidth(), singleChoice = true)
        RositSelectionCard("Replace this library", replace, { replace = true }, Modifier.fillMaxWidth(), singleChoice = true)
        RositSecondaryButton(
            "Choose backup file",
            { open.launch(arrayOf("*/*")) },
            Modifier.fillMaxWidth(),
            enabled = password.length >= MIN_PASSWORD && !viewModel.working,
        )
        if (viewModel.working) RositLoadingState("Working on your backup")
        viewModel.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
    confirmingReplace?.let { uri ->
        ConfirmDialog(
            "Replace this library?",
            "Everything now in rosit is replaced by the backup.",
            "Replace library",
            { viewModel.restore(uri, password.toCharArray(), RestoreMode.REPLACE_LIBRARY); confirmingReplace = null },
            { confirmingReplace = null },
        )
    }
}
