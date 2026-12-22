package com.peterish8.rosit.v2

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** The plain WAV that holds a voice. The header is refreshed every second, so a crash costs a second at most. */
class WavFile(val file: File) {
    private val out = RandomAccessFile(file.apply { parentFile?.mkdirs() }, "rw")
    init { if (out.length() < HEADER) { out.setLength(0); out.write(header(0)) } else seal(); out.seek(out.length()) }
    val seconds: Float get() = (out.length() - HEADER).toFloat() / BYTES_PER_SECOND
    fun write(bytes: ByteArray, count: Int) = out.write(bytes, 0, count)
    fun seal() { val end = out.length(); out.seek(0); out.write(header((end - HEADER).toInt())); out.seek(end); out.fd.sync() }
    fun close() { runCatching { seal() }; out.close() }

    companion object {
        const val RATE = 16_000
        const val BYTES_PER_SECOND = RATE * 2
        const val HEADER = 44
        private fun header(data: Int) = java.nio.ByteBuffer.allocate(HEADER).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + data); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(RATE); putInt(BYTES_PER_SECOND); putShort(2); putShort(16); put("data".toByteArray()); putInt(data)
        }.array()
    }
}

/**
 * Rosit records the voice itself and, from Android 13, hands a copy of the same sound to the phone's
 * own speech recogniser. The recording is therefore kept even when no words come out.
 */
class VoiceCapture(
    private val context: Context,
    private val file: File,
    private val onWords: (settled: String, forming: String) -> Unit,
    private val onLevel: (level: Float, seconds: Float) -> Unit,
    private val onStopped: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val queue = ArrayBlockingQueue<ByteArray>(300)
    @Volatile private var running = false
    @Volatile var paused = false; private set
    private var recorder: Thread? = null
    private var recognizer: SpeechRecognizer? = null
    private var pipe: ParcelFileDescriptor? = null
    private var pipeOut: ParcelFileDescriptor? = null
    private var settled = ""

    @SuppressLint("MissingPermission")
    fun start() {
        check(!running)
        val smallest = AudioRecord.getMinBufferSize(WavFile.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, WavFile.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(smallest, 0) + 6_400)
        if (mic.state != AudioRecord.STATE_INITIALIZED) { mic.release(); error("microphone") }
        val wav = try { WavFile(file) } catch (e: Exception) { mic.release(); throw e }
        running = true
        if (Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) listen()
        recorder = thread(name = "rosit-voice") {
            val chunk = ByteArray(3_200)
            var problem: String? = null
            var sealed = 0f
            try {
                mic.startRecording()
                while (running) {
                    if (paused) { if (mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) mic.stop(); Thread.sleep(40); continue }
                    if (mic.recordingState != AudioRecord.RECORDSTATE_RECORDING) mic.startRecording()
                    val n = mic.read(chunk, 0, chunk.size)
                    if (n <= 0) { problem = "The microphone stopped. What you said so far is kept."; break }
                    wav.write(chunk, n)
                    if (wav.seconds - sealed > 1f) { wav.seal(); sealed = wav.seconds }
                    if (recognizer != null) queue.offer(chunk.copyOf(n))
                    val level = level(chunk, n); val at = wav.seconds
                    main.post { if (running) onLevel(level, at) }
                }
            } catch (e: Exception) { problem = plainProblem(e) } finally {
                runCatching { mic.stop() }; mic.release(); runCatching { wav.close() }
            }
            problem?.let { text -> main.post { running = false; stopListening(); onStopped(text) } }
        }
    }

    fun pause(value: Boolean) { paused = value; if (value) main.post { onLevel(0f, -1f) } }

    /** Closes the recording, then gives the recogniser a moment for its last words. */
    fun stop(done: (words: String) -> Unit) {
        if (!running) { done(settled); return }
        running = false
        recorder?.join(1_500)
        val wait = if (recognizer != null) 1_200L else 0L
        main.postDelayed({ stopListening(); done(settled + forming.let { if (it.isBlank()) "" else " $it" }) }, wait)
    }

    fun abandon() { running = false; stopListening() }

    private var forming = ""

    @RequiresApi(33)
    private fun listen() {
        val ends = ParcelFileDescriptor.createPipe()
        pipe = ends[0]; pipeOut = ends[1]
        val service = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = service
        service.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) { stopListening() }
            override fun onResults(results: Bundle?) { settle(results) }
            override fun onSegmentResults(results: Bundle) { settle(results) }
            override fun onEndOfSegmentedSession() = Unit
            override fun onPartialResults(results: Bundle?) { forming = first(results); onWords(settled, forming) }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        service.startListening(speechIntent().apply {
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, WavFile.RATE)
            putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
        })
        // A slow recogniser blocks only this thread, never the recording.
        thread(name = "rosit-words") {
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(ends[1]).use { sink ->
                    while (running || queue.isNotEmpty()) queue.poll(200, TimeUnit.MILLISECONDS)?.let(sink::write)
                }
            }
        }
    }

    private fun first(results: Bundle?) = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
    private fun settle(results: Bundle?) {
        val words = first(results)
        if (words.isNotEmpty()) settled = (settled + " " + words).trim()
        forming = ""
        onWords(settled, "")
    }
    private fun stopListening() {
        recognizer?.let { runCatching { it.destroy() } }
        recognizer = null
        runCatching { pipe?.close() }
        queue.clear()
    }

    private fun level(bytes: ByteArray, n: Int): Float {
        var sum = 0.0
        var i = 0
        while (i + 1 < n) { val v = (bytes[i].toInt() and 0xff) or (bytes[i + 1].toInt() shl 8); sum += v.toDouble() * v; i += 2 }
        return (sqrt(sum / (n / 2)) / 6_000).toFloat().coerceIn(0f, 1f)
    }
}

internal fun speechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())

/** The speech pack Android needs before it can turn a voice into words without the internet. */
object SpeechPack {
    enum class State { Checking, Missing, CanDownload, Downloading, Ready }

    fun check(context: Context, answer: (State) -> Unit) {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) { answer(State.Missing); return }
        val service = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() ?: run { answer(State.Missing); return }
        val language = Locale.getDefault()
        fun List<String>.has() = any { Locale.forLanguageTag(it).language == language.language }
        runCatching {
            service.checkRecognitionSupport(speechIntent(), context.mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    service.destroy()
                    answer(when {
                        support.installedOnDeviceLanguages.has() -> State.Ready
                        support.pendingOnDeviceLanguages.has() -> State.Downloading
                        support.supportedOnDeviceLanguages.has() -> State.CanDownload
                        else -> State.Missing
                    })
                }
                override fun onError(error: Int) { service.destroy(); answer(State.Missing) }
            })
        }.onFailure { service.destroy(); answer(State.Missing) }
    }

    fun download(context: Context, progress: (Int) -> Unit, done: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) { done(false); return }
        val service = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() ?: run { done(false); return }
        if (Build.VERSION.SDK_INT >= 34) {
            service.triggerModelDownload(speechIntent(), context.mainExecutor, object : ModelDownloadListener {
                override fun onProgress(completedPercent: Int) = progress(completedPercent)
                override fun onSuccess() { service.destroy(); done(true) }
                override fun onScheduled() = progress(-1)
                override fun onError(error: Int) { service.destroy(); done(false) }
            })
        } else { service.triggerModelDownload(speechIntent()); progress(-1) }
    }
}
