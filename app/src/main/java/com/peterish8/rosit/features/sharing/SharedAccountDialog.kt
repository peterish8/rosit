package com.peterish8.rosit.features.sharing

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.v2.Question
import com.peterish8.rosit.v2.T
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
    val sign = { changeSession(signIn = user == null || needsSignIn) }
    Question("Google account", if (user == null) "Sign in with Google to use Rosit online. Your memories stay on this phone." else "Signed in as ${user?.email ?: "Google account"}." +
            if (needsSignIn) " Sign in again to go on." else " Signing out stops what Rosit does online on this phone.",
        if (busy) "Please wait" else if (chooser) "Choose a Google account" else if (needsSignIn) "Sign in again" else if (user == null) "Continue with Google" else "Sign out",
        "Close", ready = !busy, close = { if (!busy) onDismiss() }, run = sign) {
        if (needsSignIn) Box(Modifier.padding(top = 14.dp)) { RositTextButton("Sign out", { changeSession(signIn = false) }, enabled = !busy) }
        error?.let { T(it, 17f, 25f, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, most = 1.4f) }
    }
}
