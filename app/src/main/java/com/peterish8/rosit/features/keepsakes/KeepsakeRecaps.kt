package com.peterish8.rosit.features.keepsakes

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.peterish8.rosit.data.MemoryRecord
import com.peterish8.rosit.data.RositData
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** Saves Life Lately drafts for ended months. Local only: nothing is shown, sent or notified. */
object KeepsakeRecaps {
    private const val WORK = "keepsake_recaps"

    /** Idempotent. Writes only when a qualifying month has no draft yet. */
    suspend fun prepare(
        store: KeepsakeStore,
        memories: List<MemoryRecord>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        exclusions: (KeepsakeData) -> Exclusions,
    ): KeepsakeData {
        val data = store.load()
        val qualifying = KeepsakeRules.lifeLately(KeepsakeRules.eligible(memories, exclusions(data), zone), today, zone)
        if (qualifying.all { recap -> data.recaps.any { it.month == recap.month } }) return data
        return store.update { it.copy(recaps = KeepsakeRules.withRecapDrafts(it.recaps, qualifying, KeepsakeExport.MAX_TILES)) }
    }

    /** A daily check, independent of reminder settings. Safe to call repeatedly. */
    fun schedule(context: Context) {
        // Failing to schedule must not break a screen; opening Keepsakes prepares drafts anyway.
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<KeepsakeRecapWorker>(1, TimeUnit.DAYS).build(),
            )
        }
    }
}

class KeepsakeRecapWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        val context = applicationContext
        KeepsakeRecaps.prepare(KeepsakeStore(context), RositData.repository(context).timeline()) { exclusionsFor(context, it) }
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.retry()
    }
}
