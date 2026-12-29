package com.peterish8.rosit.v2

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.R
import com.peterish8.rosit.data.JobEntity
import com.peterish8.rosit.data.RositData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Writes letters outside any screen. The words are already in the draft before a job starts, so the
 * worst that can happen is a plainer letter. If Android ends the app halfway, WorkManager finishes it.
 */
object LetterJobs {
    const val WORKING = "working"
    const val READY = "ready"
    const val FAILED = "failed"
    /** After this long the screen says so and lets go. */
    const val SLOW_AFTER_MS = 8_000L
    private const val CHANNEL = "letters"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = ConcurrentHashMap<String, Job>()

    /** Call only once the draft is saved. */
    suspend fun start(context: Context, draftId: String, voice: Int, online: Boolean = false) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        RositData.database(app).v2Dao().putJob(JobEntity(draftId, WORKING, 0, now, now, voice))
        runCatching {
            WorkManager.getInstance(app).enqueueUniqueWork("letter-$draftId", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<LetterWorker>().setInitialDelay(2, TimeUnit.MINUTES).setInputData(workDataOf("draft" to draftId)).build())
        }
        running.remove(draftId)?.cancel()
        running[draftId] = scope.launch {
            finish(app, draftId, online)
            runCatching { WorkManager.getInstance(app).cancelUniqueWork("letter-$draftId") }
            running.remove(draftId)
        }
    }

    suspend fun forget(context: Context, draftId: String) {
        running.remove(draftId)?.cancel()
        runCatching { WorkManager.getInstance(context.applicationContext).cancelUniqueWork("letter-$draftId") }
        RositData.database(context).v2Dao().deleteJob(draftId)
    }

    internal fun isRunning(draftId: String) = running[draftId]?.isActive == true

    internal suspend fun finish(app: Context, draftId: String, online: Boolean = false): Boolean {
        val dao = RositData.database(app).v2Dao()
        val job = dao.job(draftId)?.takeIf { it.state == WORKING } ?: return true
        return try {
            val repo = RositData.repository(app)
            val draft = repo.recoveredDraftsWithMedia().firstOrNull { it.draft.id == draftId }?.draft
            if (draft == null) { dao.deleteJob(draftId); return true }
            val letter = LetterWriters.write(draft.transcript.orEmpty(), job.voice, if (online) CloudLetter(app, draftId) else null)
            // Only an empty letter is filled, so words typed in the meantime always win.
            dao.fillDraft(draftId, letter.title, letter.body, draft.bucketIds.sorted().joinToString(","), System.currentTimeMillis())
            dao.putJob(job.copy(state = READY, updatedAt = System.currentTimeMillis()))
            tell(app, draftId)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dao.putJob(job.copy(state = FAILED, attempts = job.attempts + 1, updatedAt = System.currentTimeMillis(), message = plainProblem(e)))
            false
        }
    }

    /** Only when Rosit is not on screen, and never with any of the words. */
    private fun tell(app: Context, draftId: String) {
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Letters", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(app, draftId.hashCode(), Intent(app, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("rosit://draft/$draftId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try {
            NotificationManagerCompat.from(app).notify(draftId.hashCode(), NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ph_heart)
                .setContentTitle("Your letter is ready").setContentText("Open Rosit to read it and keep it.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build())
        } catch (_: SecurityException) { /* Notifications were switched off just now. The letter waits in the app. */ }
    }
}

class LetterWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("draft") ?: return Result.failure()
        if (LetterJobs.isRunning(id)) return Result.retry()
        return if (LetterJobs.finish(applicationContext, id)) Result.success() else Result.failure()
    }
}

/** One plain sentence for the person holding the phone. Details never reach the screen. */
fun plainProblem(e: Throwable): String {
    val chain = generateSequence(e) { it.cause }.take(6).joinToString(" ") { "${it.javaClass.simpleName} ${it.message}" }
    return when {
        "ENOSPC" in chain || "No space" in chain || "SQLITE_FULL" in chain || "SQLiteFullException" in chain -> "Your phone is full. Free some space, then try again. Everything so far is still here."
        "exceeds the allowed size" in chain -> "That file is over 100 MB, so it was left out."
        "Unsupported video" in chain -> "That is not a video Rosit can open."
        "Unplayable video" in chain -> "This phone can’t play that video, so it was left out."
        "Unsupported media" in chain -> "That is not a photo Rosit can open."
        "no longer available" in chain || "FileNotFound" in chain || "SecurityException" in chain -> "That photo could not be read. Pick it again."
        "is empty" in chain -> "That photo is empty, so it was left out."
        "missing or corrupt" in chain || "is corrupt" in chain -> "One of the photos is damaged. Take it out, then keep the rest."
        else -> "That did not work. Nothing was lost, so try again."
    }
}
