package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.peterish8.rosit.data.PinResult
import com.peterish8.rosit.data.RositPinStore
import com.peterish8.rosit.data.validRositPin
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSpace
import com.peterish8.rosit.design.RositSupportText
import com.peterish8.rosit.design.RositTextButton
import com.peterish8.rosit.design.RositTextField
import kotlinx.coroutines.launch

internal enum class RositPinMode { Verify, Create, Change }

@Composable
internal fun RositPinDialog(
    mode: RositPinMode,
    title: String,
    onDismiss: () -> Unit,
    onApproved: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RositPinForm(mode, onApproved)
            }
        },
        confirmButton = { RositTextButton("Cancel", onDismiss) },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
    )
}

@Composable
internal fun RositPinForm(mode: RositPinMode, onApproved: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { RositPinStore(context) }
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var proposed by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(RositSpace.xs)) {
        if (mode != RositPinMode.Create) {
            PinField(current, if (mode == RositPinMode.Change) "Current Rosit PIN" else "Rosit PIN", !busy) {
                current = it
                message = null
            }
        }
        if (mode != RositPinMode.Verify) {
            RositSupportText("Choose 4 to 6 digits. Use a PIN you can remember that is different from your phone PIN.")
            PinField(proposed, "New Rosit PIN", !busy) { proposed = it; message = null }
            PinField(confirmation, "Confirm Rosit PIN", !busy) { confirmation = it; message = null }
        }
        message?.let {
            RositSupportText(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        val label = if (mode == RositPinMode.Verify) "Continue" else "Save PIN"
        RositPrimaryButton(label, {
            if (mode != RositPinMode.Verify && proposed != confirmation) {
                message = "The PINs don’t match."
            } else {
                busy = true
                scope.launch {
                    val result = when (mode) {
                        RositPinMode.Verify -> store.verify(current)
                        RositPinMode.Create -> store.create(proposed)
                        RositPinMode.Change -> store.change(current, proposed)
                    }
                    current = ""
                    busy = false
                    when (result) {
                        PinResult.Approved -> {
                            proposed = ""
                            confirmation = ""
                            onApproved()
                        }
                        PinResult.Incorrect -> message = "That PIN didn’t match."
                        PinResult.Unavailable -> message = "Rosit couldn’t use the PIN on this device."
                        is PinResult.Wait -> message = "Wait ${result.seconds} seconds before trying again."
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(), loading = busy,
            enabled = (mode == RositPinMode.Create || validRositPin(current)) &&
                (mode == RositPinMode.Verify || (validRositPin(proposed) && validRositPin(confirmation))))
    }
}

@Composable
private fun PinField(value: String, label: String, enabled: Boolean, update: (String) -> Unit) {
    RositTextField(value, { text -> update(text.filter { it in '0'..'9' }.take(6)) }, label,
        Modifier.fillMaxWidth(), enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = PasswordVisualTransformation())
}
