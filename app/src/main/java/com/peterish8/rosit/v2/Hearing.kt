package com.peterish8.rosit.v2

import android.os.Build
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

/** Turns a finished recording into words without it leaving the phone. */
interface Hearing {
    enum class State { Checking, Missing, CanDownload, Downloading, Ready }
    suspend fun state(): State
    /** Emits 0..1, or a negative number while the size is unknown. Fails with an exception when the pack does not arrive. */
    fun download(): Flow<Float>
    /** Null when it could not listen, empty when it listened and heard no words. */
    suspend fun words(voice: File): String?

    companion object { @Volatile var phone: Hearing = PhoneHearing }
}

/** Google's speech pack, from Android 12. It is downloaded once, only when asked for. */
object PhoneHearing : Hearing {
    private val PACKS = listOf("en-US", "hi-IN", "de-DE", "es-ES", "fr-FR", "it-IT", "ja-JP", "ko-KR", "pl-PL", "pt-BR", "ru-RU", "tr-TR", "vi-VN")

    /** The pack for this phone's language. There is one English, so Indian and British phones use it too. */
    internal fun pack(mine: Locale): Locale? = PACKS.map(Locale::forLanguageTag).firstOrNull { it.language == mine.language }

    private suspend fun <T> use(what: suspend (SpeechRecognizer) -> T): T? {
        val language = pack(Locale.getDefault()) ?: return null
        if (Build.VERSION.SDK_INT < 31) return null
        val client = SpeechRecognition.getClient(speechRecognizerOptions { locale = language; preferredMode = SpeechRecognizerOptions.Mode.MODE_BASIC })
        return try { what(client) } finally { runCatching { client.close() } }
    }

    override suspend fun state(): Hearing.State = try {
        when (use { it.checkStatus() }) {
            FeatureStatus.AVAILABLE -> Hearing.State.Ready
            FeatureStatus.DOWNLOADING -> Hearing.State.Downloading
            FeatureStatus.DOWNLOADABLE -> Hearing.State.CanDownload
            else -> Hearing.State.Missing
        }
    } catch (e: CancellationException) { throw e } catch (_: Throwable) { Hearing.State.Missing }

    override fun download(): Flow<Float> = flow {
        var total = 0L
        use { client ->
            client.download().collect { step ->
                when (step) {
                    is DownloadStatus.DownloadStarted -> { total = step.bytesToDownload; emit(if (total > 0) 0f else -1f) }
                    is DownloadStatus.DownloadProgress -> emit(if (total > 0) (step.totalBytesDownloaded.toFloat() / total).coerceIn(0f, 1f) else -1f)
                    is DownloadStatus.DownloadFailed -> throw step.e
                    else -> emit(1f)
                }
            }
        }
    }

    override suspend fun words(voice: File): String? = try {
        if (state() != Hearing.State.Ready) null else withTimeoutOrNull(30_000 + voice.length() / WavFile.BYTES_PER_SECOND * 1_000) {
            use { client ->
                val said = StringBuilder(); var failed = false
                AudioSource.fromFile(voice).use { sound ->
                    client.startRecognition(speechRecognizerRequest { audioSource = sound }).collect { part ->
                        when (part) {
                            is SpeechRecognizerResponse.FinalTextResponse -> said.append(' ').append(part.text.trim())
                            is SpeechRecognizerResponse.ErrorResponse -> failed = true
                            else -> Unit
                        }
                    }
                }
                said.trim().toString().takeIf { it.isNotEmpty() || !failed }
            }
        }
    } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
}
