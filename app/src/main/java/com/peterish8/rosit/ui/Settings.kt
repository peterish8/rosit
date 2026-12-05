@file:OptIn(ExperimentalLayoutApi::class)

package com.peterish8.rosit.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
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
import com.peterish8.rosit.data.RositPreferences
import com.peterish8.rosit.design.RositLoadingState
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositSelectionCard
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    state: LibraryState,
    preferences: RositPreferences,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onTrash: () -> Unit,
    onBackup: () -> Unit,
    onImports: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lockMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable(state.name) { mutableStateOf(state.name) }
    fun update(change: (RositPreferences) -> RositPreferences) {
        scope.launch { Services(context).preferences.update(change) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RositSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(RositSpace.s),
    ) {
        ScreenHeader("Settings", onBack)
        SectionTitle("Privacy")
        RositSelectionCard("App lock", preferences.appLockEnabled, { on ->
            // Both directions require the device owner.
            lockMessage = null
            DeviceUnlock.prompt(context as FragmentActivity, if (on) "Turn on App lock" else "Turn off App lock", {
                LockSession.shared.unlock()
                update { it.copy(appLockEnabled = on) }
            }, { lockMessage = it })
        }, Modifier.fillMaxWidth())
        Text("App lock uses your device screen lock. Your library stays in private app storage on this device.")
        lockMessage?.let { Text(it) }

        SectionTitle("Appearance")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs), verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
            listOf("system" to "Follow system", "light" to "Cherry Letters", "dark" to "Midnight Letters").forEach { (value, label) ->
                RositSelectionCard(label, state.theme == value, { viewModel.setSetting(SettingKeys.THEME, value) }, singleChoice = true)
            }
        }
        RositSelectionCard(
            "Reduce motion",
            preferences.reducedMotionOverride == true,
            { on -> update { it.copy(reducedMotionOverride = if (on) true else null) } },
            Modifier.fillMaxWidth(),
        )

        SectionTitle("About you")
        RositTextField(name, { name = it.take(40) }, "Preferred name (optional)", singleLine = true)
        if (name.trim() != state.name) RositTextButton("Save name", { viewModel.setSetting(SettingKeys.NAME, name.trim()) })
        Text(if (state.interests.isEmpty()) "No interests saved." else "Interests: " + state.interests.joinToString())
        if (state.interests.isNotEmpty()) RositTextButton("Reset interests", { viewModel.setSetting(SettingKeys.INTERESTS, "") })
        LocalRositSlots.current.settingsExtras?.invoke()

        SectionTitle("Library")
        RositSecondaryButton("Trash (${state.trash.size})", onTrash, Modifier.fillMaxWidth())
        RositSecondaryButton("Backup and restore", onBackup, Modifier.fillMaxWidth())
        RositSecondaryButton("Shared items inbox", onImports, Modifier.fillMaxWidth())
        Text("rosit")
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
            ScreenHeader("Trash", onBack)
            if (state.trash.isEmpty()) Text("Trash is empty.")
        }
        items(state.trash, key = { it.id }) { memory: MemoryRecord ->
            Column {
                MemoryItem(memory, {}, null)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
                    RositSecondaryButton("Restore", { viewModel.restore(memory.id) })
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
            { viewModel.deleteForever(id) },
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
        ScreenHeader("Backup and restore", onBack)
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
            { LockSession.shared.expectExternal(); create.launch("rosit-backup.rosit") },
            Modifier.fillMaxWidth(),
            enabled = password.length >= MIN_PASSWORD && password == confirm && !viewModel.working,
        )

        SectionTitle("Restore")
        RositSelectionCard("Add to this library", !replace, { replace = false }, Modifier.fillMaxWidth(), singleChoice = true)
        RositSelectionCard("Replace this library", replace, { replace = true }, Modifier.fillMaxWidth(), singleChoice = true)
        RositSecondaryButton(
            "Choose backup file",
            { LockSession.shared.expectExternal(); open.launch(arrayOf("*/*")) },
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
            { viewModel.restore(uri, password.toCharArray(), RestoreMode.REPLACE_LIBRARY) },
            { confirmingReplace = null },
        )
    }
}
