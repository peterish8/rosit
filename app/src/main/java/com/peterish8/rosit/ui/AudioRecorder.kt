package com.peterish8.rosit.ui

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** Local AAC/M4A recording into the app cache; the caller stages the file into private storage. */
class AudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var output: File? = null

    val isRecording: Boolean get() = recorder != null
    val level: Int get() = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

    fun start() {
        check(recorder == null)
        val file = File.createTempFile("voice-", ".m4a", context.cacheDir)
        @Suppress("DEPRECATION")
        val next = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioSamplingRate(44_100)
            next.setAudioEncodingBitRate(96_000)
            next.setOutputFile(file.absolutePath)
            next.prepare()
            next.start()
        } catch (e: Exception) {
            next.release()
            file.delete()
            throw e
        }
        recorder = next
        output = file
    }

    /** Returns the finished file, or null when nothing usable was captured. */
    fun stop(): File? {
        val active = recorder ?: return null
        recorder = null
        val file = output
        output = null
        return try {
            active.stop()
            file
        } catch (_: RuntimeException) {
            file?.delete()
            null
        } finally {
            active.release()
        }
    }
}
