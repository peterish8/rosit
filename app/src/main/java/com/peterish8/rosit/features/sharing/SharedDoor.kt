package com.peterish8.rosit.features.sharing

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.design.RositHeader
import com.peterish8.rosit.design.RositIcons
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * The way into shared buckets: a Google account, then the secret password, every time.
 * The server checks the password. It is never kept on the phone, and being inside is forgotten on leaving.
 */
@Composable
fun SharedDoor(onChat: (Boolean) -> Unit = {}, onBack: () -> Unit) {
    var inside by remember { mutableStateOf(false) }
    if (inside) { SharedBucketsScreen(onBack, onShut = { inside = false }, onChat = onChat); return }

    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val account = remember { SharedAccount(context.applicationContext) }
    val configured = BuildConfig.SHARED_CONVEX_URL.isNotBlank() && BuildConfig.SHARED_WORKER_URL.isNotBlank()
    // A session that has run out has to be renewed before the server can check anything.
    fun current(): String? = account.currentUser?.uid?.takeIf { uid -> runCatching { account.idToken(uid) }.isSuccess }
    var uid by remember { mutableStateOf(current()) }
    var password by remember { mutableStateOf("") }
    var chooser by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun run(work: suspend () -> Unit) {
        if (busy) return
        busy = true; problem = null
        scope.launch {
            try { work() } catch (e: CancellationException) { throw e }
            catch (e: SharedRequestException) { chooser = e.reason in pickerFailures; problem = sharedErrorMessage(e.reason); uid = current() }
            catch (_: Exception) { problem = "That did not work. Please try again." }
            finally { busy = false }
        }
    }
    fun open() {
        val mine = uid ?: return; val given = password
        if (given.isEmpty()) return
        run {
            val answer = SharedService(SharedBackend(BuildConfig.SHARED_CONVEX_URL, BuildConfig.SHARED_WORKER_URL) { account.idToken(mine) }).open(given)
            password = ""
            when (answer) {
                DoorAnswer.Open -> { ChatUpdates.changed(); inside = true }
                DoorAnswer.Wrong -> problem = "That is not it."
                DoorAnswer.Unset -> problem = "This is not ready yet."
                is DoorAnswer.Wait -> problem = "Too many tries. Wait ${if (answer.seconds >= 60) "${(answer.seconds + 59) / 60} min" else "${answer.seconds} s"}."
            }
        }
    }

    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        RositHeader("Private", RositTint.Buckets, RositIcons.Buckets, onBack = onBack) {}
        problem?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (!configured) Text("This is not available in this copy of Rosit.")
        else if (uid == null) RositPrimaryButton(if (chooser) "Choose a Google account" else "Continue with Google", { run {
            val activity = checkNotNull(context.findActivity()) { "Activity unavailable" }
            account.signIn(activity, expectedUid = account.currentUser?.uid, chooser = chooser)
            uid = current() ?: throw SharedRequestException("google_session")
        } }, Modifier.fillMaxWidth(), loading = busy)
        else {
            OutlinedTextField(password, { if (it.length <= 200) password = it }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { open() }))
            RositPrimaryButton("Open", { open() }, Modifier.fillMaxWidth(), enabled = password.isNotEmpty(), loading = busy)
            RositTextButton("Use another account", { run { account.signOut(context); password = ""; uid = null } }, enabled = !busy)
        }
    }
}
