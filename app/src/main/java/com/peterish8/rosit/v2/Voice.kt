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
class WavFile(val file: File) : java.io.Closeable {
    private val out = RandomAccessFile(file.apply { parentFile?.mkdirs() }, "rw")
    init { if (out.length() < HEADER) { out.setLength(0); out.write(header(0)) } else seal(); out.seek(out.length()) }
    val seconds: Float get() = (out.length() - HEADER).toFloat() / BYTES_PER_SECOND
    fun write(bytes: ByteArray, count: Int) = out.write(bytes, 0, count)
    fun seal() { val end = out.length(); out.seek(0); out.write(header((end - HEADER).toInt())); out.seek(end); out.fd.sync() }
    override fun close() { runCatching { seal() }; out.close() }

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
 * The voice files this process is writing, or is still putting into a draft.
 * A file that is not here has no writer: the process that made it has ended. Its age says nothing about that.
 */
internal object LiveVoices {
    private val held = HashMap<String, Int>()
    @Synchronized fun hold(file: File) { held.merge(file.path, 1, Int::plus) }
    @Synchronized fun release(file: File) { held.computeIfPresent(file.path) { _, n -> (n - 1).takeIf { it > 0 } } }
    @Synchronized operator fun contains(file: File) = file.path in held
}

/**
 * Rosit records the voice itself and hands a copy of the same sound to whoever writes the words: its own
 * ears when the owner chose them, else the phone's speech recogniser, from Android 13. The recording is
 * therefore kept even when no words come out.
 */
class VoiceCapture(
    private val context: Context,
    private val file: File,
    private val onWords: (settled: String, forming: String) -> Unit,
    private val onLevel: (level: Float, seconds: Float) -> Unit,
    private val onStopped: (String) -> Unit,
    /** False when only the recording is wanted. */
    private val words: Boolean = true,
) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var queue = ArrayBlockingQueue<ByteArray>(300)
    @Volatile private var running = false
    @Volatile var paused = false; private set
    private var recorder: Thread? = null
    @Volatile private var recognizer: SpeechRecognizer? = null
    private var pipe: ParcelFileDescriptor? = null
    private var pipeOut: ParcelFileDescriptor? = null
    private var settled = ""
    /** Rosit's own ears, when they are the ones that listen. */
    @Volatile private var own: LiveWords? = null; private var ours = false
    /** The phone stopped listening before the voice did, so the words are missing or only part of it. */
    @Volatile var cut = false; private set

    @SuppressLint("MissingPermission")
    fun start() {
        check(!running)
        val smallest = AudioRecord.getMinBufferSize(WavFile.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, WavFile.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(smallest, 0) + 6_400)
        if (mic.state != AudioRecord.STATE_INITIALIZED) { mic.release(); error("microphone") }
        LiveVoices.hold(file)
        val wav = try { WavFile(file) } catch (e: Exception) { LiveVoices.release(file); mic.release(); throw e }
        running = true
        own = if (!words) null else Hearing.of(context).live { now, next -> settled = now; forming = next; onWords(now, next) }
        ours = own != null
        if (own == null && words && Build.VERSION.SDK_INT >= 33) runCatching {
            if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) listen()
        }.onFailure { cut = true; stopListening() }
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
                    own?.hear(chunk.copyOf(n))
                    if (recognizer != null && !queue.offer(chunk.copyOf(n))) cut = true
                    val level = level(chunk, n); val at = wav.seconds
                    main.post { if (running) onLevel(level, at) }
                }
            } catch (e: Exception) { problem = plainProblem(e) } finally {
                runCatching { mic.stop() }; mic.release(); runCatching { wav.close() }; LiveVoices.release(file)
            }
            if (problem != null && ours) cut = true
            problem?.let { text -> main.post { running = false; stopListening(); onStopped(text) } }
        }
    }

    fun pause(value: Boolean) { paused = value; if (value) main.post { onLevel(0f, -1f) } }

    /** Closes the recording, then gives the recogniser a moment for its last words. */
    fun stop(done: (words: String) -> Unit) {
        if (!running) { done(listOf(settled, forming).filter(String::isNotBlank).joinToString(" ")); return }
        running = false
        recorder?.join(1_500)
        own?.let { ears ->
            // The end of it may not have reached them. Then the whole recording is read instead.
            own = null; if (recorder?.isAlive == true) cut = true
            ears.finish { all -> if (all != null) { settled = all; forming = "" } else cut = true; done(listOf(settled, forming).filter(String::isNotBlank).joinToString(" ")) }
            return
        }
        val wait = if (recognizer != null) 1_200L else 0L
        main.postDelayed({ stopListening(); done(settled + forming.let { if (it.isBlank()) "" else " $it" }) }, wait)
    }

    fun abandon() { running = false; stopListening() }

    private var forming = ""

    @RequiresApi(33)
    private fun listen() {
        val session = ArrayBlockingQueue<ByteArray>(300)
        queue = session
        val ends = ParcelFileDescriptor.createPipe()
        pipe = ends[0]; pipeOut = ends[1]
        val service = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = service
        fun restart() {
            if (recognizer !== service) return
            if (running) cut = true
            stopListening()
            if (running) main.postDelayed({
                if (running && recognizer == null) runCatching { listen() }.onFailure { cut = true; stopListening() }
            }, 200L)
        }
        service.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) {
                if (recognizer !== service) return
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) restart()
                else { if (running) cut = true; stopListening() }
            }
            override fun onResults(results: Bundle?) { if (recognizer === service) { settle(results); restart() } }
            override fun onSegmentResults(results: Bundle) { if (recognizer === service) settle(results) }
            override fun onEndOfSegmentedSession() { restart() }
            override fun onPartialResults(results: Bundle?) { if (recognizer !== service) return; forming = first(results); onWords(settled, forming) }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        fun begin(language: String) { if (recognizer === service) runCatching { service.startListening(speechIntent(language).apply {
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, WavFile.RATE)
            putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
        }) }.onFailure { cut = true; stopListening() } }
        // The pack may be for another kind of English than the phone's own setting. Asking for one that is not there ends in silence.
        val mine = Locale.getDefault()
        service.checkRecognitionSupport(speechIntent(mine.toLanguageTag()), context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (recognizer !== service) return
                val language = support.installedOnDeviceLanguages.let { all -> all.firstOrNull { it.equals(mine.toLanguageTag(), true) } ?: all.firstOrNull { Locale.forLanguageTag(it).language == mine.language } }
                if (language != null) begin(language) else { cut = true; stopListening() }
            }
            override fun onError(error: Int) = begin(mine.toLanguageTag())
        })
        // A slow recogniser blocks only this thread, never the recording.
        thread(name = "rosit-words") {
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(ends[1]).use { sink ->
                    while (recognizer === service && (running || session.isNotEmpty())) session.poll(200, TimeUnit.MILLISECONDS)?.let(sink::write)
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
        own?.close(); own = null
        val old = recognizer
        recognizer = null
        runCatching { old?.destroy() }
        runCatching { pipe?.close() }
        runCatching { pipeOut?.close() }
        queue.clear()
    }

    private fun level(bytes: ByteArray, n: Int): Float {
        var sum = 0.0
        var i = 0
        while (i + 1 < n) { val v = (bytes[i].toInt() and 0xff) or (bytes[i + 1].toInt() shl 8); sum += v.toDouble() * v; i += 2 }
        return (sqrt(sum / (n / 2)) / 6_000).toFloat().coerceIn(0f, 1f)
    }
}

internal fun speechIntent(language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
