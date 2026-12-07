package com.peterish8.rosit.features.sharing

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.ui.LockSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.findActivity()
    else -> null
}

@Composable
fun SharedAccountDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val account = remember { SharedAccount(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(account.currentUser) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val needsSignIn = remember(user) {
        user?.let { existing ->
            try {
                account.idToken(existing.uid)
                false
            } catch (_: SharedRequestException) {
                true
            }
        } ?: false
    }
    fun changeSession(signIn: Boolean) {
        scope.launch {
            busy = true
            error = null
            try {
                if (signIn) {
                    val activity = checkNotNull(context.findActivity()) { "Activity unavailable" }
                    LockSession.shared.expectExternal()
                    account.signIn(activity, expectedUid = user?.uid)
                } else {
                    account.signOut(context)
                }
                onDismiss()
            } catch (_: GetCredentialCancellationException) {
                // The user dismissed the account chooser.
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: SharedRequestException) {
                error = sharedErrorMessage(failure.reason)
            } catch (_: Exception) {
                error = "Could not complete that. Please try again."
            } finally {
                user = account.currentUser
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Shared account") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(if (user == null) "Sign in with Google for shared buckets. Your personal memories stay on this device." else "Signed in as ${user?.email ?: "Google account"}.")
                if (needsSignIn) Text("Sign in again to refresh your shared buckets and resume uploads.")
                else if (user != null) Text("Signing out pauses access to shared buckets on this device.")
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            RositTextButton(if (busy) "Please wait" else if (needsSignIn) "Sign in again" else if (user == null) "Continue with Google" else "Sign out", {
                changeSession(signIn = user == null || needsSignIn)
            }, enabled = !busy)
        },
        dismissButton = {
            if (needsSignIn) {
                RositTextButton("Sign out", { changeSession(signIn = false) }, enabled = !busy)
            } else RositTextButton("Close", onDismiss, enabled = !busy)
        },
    )
}
