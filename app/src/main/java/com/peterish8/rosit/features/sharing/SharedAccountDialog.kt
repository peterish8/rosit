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
    var chooser by remember { mutableStateOf(false) }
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

                    account.signIn(activity, expectedUid = user?.uid, chooser = chooser)
                } else {
                    account.signOut(context)
                }
                onDismiss()
            } catch (_: GetCredentialCancellationException) {
                // The user dismissed the account chooser.
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: SharedRequestException) {
                chooser = failure.reason in pickerFailures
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
        title = { Text("Google account") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(if (user == null) "Sign in with Google to use Rosit online. Your memories stay on this phone." else "Signed in as ${user?.email ?: "Google account"}.")
                if (needsSignIn) Text("Sign in again to go on.")
                else if (user != null) Text("Signing out stops what Rosit does online on this phone.")
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            RositTextButton(if (busy) "Please wait" else if (chooser) "Choose a Google account" else if (needsSignIn) "Sign in again" else if (user == null) "Continue with Google" else "Sign out", {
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
