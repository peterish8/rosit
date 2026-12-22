package com.peterish8.rosit.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.data.LibraryFolderBackup
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton
import com.peterish8.rosit.design.RositTextButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LibraryFolderScreen(restore: Boolean, onDone: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var folder by remember { mutableStateOf<android.net.Uri?>(null) }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            busy = true
            error = null
            scope.launch {
                try {
                    val hasCopy = withContext(Dispatchers.IO) {
                        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        LibraryFolderBackup.containsRecoveryCopy(context, uri)
                    }
                    folder = uri
                    info = if (hasCopy) "An encrypted rosit recovery copy is in this folder." else "No rosit recovery copy was found in this folder."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = "Android couldn’t open that folder. Choose another folder."
                } finally {
                    busy = false
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(if (restore) "Restore your library" else "Keep a recovery copy", style = MaterialTheme.typography.headlineMedium)
        Text(if (restore) {
            "Choose the folder you used before, then enter its recovery password. The encrypted copy includes your memories, drafts, and attached photos or recordings. Restoring replaces this device’s current library."
        } else {
            "Rosit will keep an encrypted copy of your library and update it after changes. Choose a folder on this device. After reinstalling, Android asks you to choose it again; enter the recovery password to restore your memories and media."
        })
        folder?.let { Text("Folder selected") }
        info?.let { Text(it) }
        RositSecondaryButton(if (restore) "Choose recovery folder" else "Choose device folder", { picker.launch(null) }, Modifier.fillMaxWidth(), enabled = !busy)
        OutlinedTextField(password, { password = it; error = null }, label = { Text("Recovery password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
        if (!restore) OutlinedTextField(confirmation, { confirmation = it; error = null }, label = { Text("Confirm recovery password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        RositPrimaryButton(if (restore) "Restore library" else "Create encrypted copy", {
            val selected = folder ?: run { error = "Choose a folder first."; return@RositPrimaryButton }
            if (password.length < 10) { error = "Use a recovery password with at least 10 characters."; return@RositPrimaryButton }
            if (!restore && password != confirmation) { error = "The recovery passwords don't match."; return@RositPrimaryButton }
            if (restore) {
                confirmRestore = true
            } else {
            busy = true; error = null
            scope.launch {
                try {
                    val secret = password.toCharArray()
                    if (restore) LibraryFolderBackup.restore(context, selected, secret)
                    else LibraryFolderBackup.configure(context, selected, secret)
                    password = ""; confirmation = ""; onDone()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    val cause = generateSequence(e as Throwable?) { it.cause }.firstOrNull { it is javax.crypto.AEADBadTagException }
                    error = when {
                        cause != null -> "That password didn’t unlock the recovery copy. Check it and try again."
                        e.message?.contains("No rosit recovery copy") == true -> e.message
                        else -> e.message?.takeIf { it.length < 180 } ?: "Couldn’t access the recovery folder. Check its permission and available space."
                    }
                    busy = false
                }
            }
            }
        }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy)
        RositTextButton("Not now", onBack, enabled = !busy)
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Replace this library?") },
            text = { Text("Restoring replaces the memories, drafts and attachments currently on this device with the recovery copy. This cannot be undone.") },
            confirmButton = { RositTextButton("Replace and restore", {
                confirmRestore = false
                val selected = folder
                if (selected != null) {
                    busy = true; error = null
                    scope.launch {
                        try {
                            LibraryFolderBackup.restore(context, selected, password.toCharArray())
                            password = ""; onDone()
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            val cause = generateSequence(e as Throwable?) { it.cause }.firstOrNull { it is javax.crypto.AEADBadTagException }
                            error = when {
                                cause != null -> "That password didn't unlock the recovery copy. Check it and try again."
                                e.message?.contains("No rosit recovery copy") == true -> e.message
                                else -> e.message?.takeIf { it.length < 180 } ?: "Couldn't access the recovery folder. Check its permission and available space."
                            }
                            busy = false
                        }
                    }
                }
            }) },
            dismissButton = { RositTextButton("Cancel", { confirmRestore = false }) },
        )
    }

}
