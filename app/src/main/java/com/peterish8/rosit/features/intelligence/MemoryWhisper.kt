package com.peterish8.rosit.features.intelligence

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.peterish8.rosit.design.RositPrimaryButton
import com.peterish8.rosit.design.RositSecondaryButton

/** Speech-to-text only: the app never claims the transcript is saved until the parent commits it. */
@Composable
fun MemoryWhisper(initialText: String = "", languageTag: String = "en-US", onSaveTranscript: (String) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val recognizerAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    val onDeviceAvailable = remember { Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }
    var permitted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    var listening by remember { mutableStateOf(false) }
    var text by remember(initialText) { mutableStateOf(initialText) }
    var message by remember { mutableStateOf<String?>(null) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permitted = it; if (!it) message = "Microphone access was declined. You can type your story instead." }
    DisposableEffect(Unit) { onDispose { recognizer?.cancel(); recognizer?.destroy(); recognizer = null } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (!recognizerAvailable) "Speech recognition isn’t available here. Type your story below." else if (onDeviceAvailable) "On-device speech recognition is available. Your words remain editable." else "Speech recognition may use your device’s installed service. You can type your story instead.")
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Your story") }, minLines = 3)
        message?.let { Text(it) }
        if (recognizerAvailable && !listening) RositSecondaryButton(if (permitted) "Speak a story" else "Allow microphone", {
            if (!permitted) permission.launch(Manifest.permission.RECORD_AUDIO) else {
                runCatching {
                    val service = if (Build.VERSION.SDK_INT >= 31 && onDeviceAvailable) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
                    recognizer?.destroy(); recognizer = service
                    service.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: android.os.Bundle?) { listening = true; message = "Listening" }
                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() { listening = false }
                        override fun onError(error: Int) { listening = false; message = if (text.isBlank()) "Speech wasn’t recognized. Type your story or try again." else "Recognition stopped. Your text is still here." }
                        override fun onResults(results: android.os.Bundle?) { listening = false; val result = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(); if (!result.isNullOrBlank()) { text = listOf(text.trimEnd(), result).filter(String::isNotEmpty).joinToString(" "); message = "Transcript ready to edit" } else message = "No speech was recognized. You can type your story." }
                        override fun onPartialResults(partialResults: android.os.Bundle?) { partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { text = it } }
                        override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
                    })
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    }
                    service.startListening(intent)
                }.onFailure { listening = false; message = "Speech recognition couldn’t start. Type your story instead." }
            }
        }, Modifier.fillMaxWidth())
        if (listening) RositPrimaryButton("Stop listening", { recognizer?.stopListening(); listening = false }, Modifier.fillMaxWidth())
        RositPrimaryButton("Save story", { onSaveTranscript(text.trim()) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
        RositSecondaryButton("Cancel", onCancel, Modifier.fillMaxWidth())
    }
}
