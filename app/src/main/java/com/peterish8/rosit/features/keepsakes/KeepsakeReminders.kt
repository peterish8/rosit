package com.peterish8.rosit.features.keepsakes

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.R
import com.peterish8.rosit.data.RositData
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** The route core must add to RositRoutes so reminders and the widget land on Keepsakes. */
const val KEEPSAKES_ROUTE = "keepsakes"

/** Opens MainActivity only, so the private destination always waits behind App lock. */
private fun openKeepsakes(context: Context): PendingIntent = PendingIntent.getActivity(
    context,
    0,
    Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .setData(Uri.parse("rosit://$KEEPSAKES_ROUTE"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/**
 * Reminder choice is device-local (not part of a backup), so a restored library never starts
 * notifying on a new device. The default is [ReminderMode.Quiet].
 */
object KeepsakeReminders {
    private const val PREFS = "rosit_keepsake_reminders"
    private const val MODE = "mode"
    private const val WORK = "keepsake_reminder"
    private const val CHANNEL = "keepsake_reminders"
    private const val NOTIFICATION_ID = 5001

    fun mode(context: Context): ReminderMode {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(MODE, null)
        return ReminderMode.entries.firstOrNull { it.name == saved } ?: ReminderMode.Quiet
    }

    /** The live OS answer: runtime permission on API 33+, and notifications not switched off. */
    fun permitted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = NotificationManagerCompat.from(context)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /**
     * Call only from an explicit user choice. Anything but Quiet is refused without permission.
     * Returns the mode now in effect.
     */
    fun choose(context: Context, requested: ReminderMode): ReminderMode {
        val mode = if (requested != ReminderMode.Quiet && !permitted(context)) ReminderMode.Quiet else requested
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(MODE, mode.name).apply()
        val work = WorkManager.getInstance(context)
        val days = mode.periodDays
        if (days == null) {
            work.cancelUniqueWork(WORK)
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } else {
            work.enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                // Initial delay: turning reminders on must not notify immediately.
                PeriodicWorkRequestBuilder<KeepsakeReminderWorker>(days, TimeUnit.DAYS)
                    .setInitialDelay(days, TimeUnit.DAYS)
                    .build(),
            )
        }
        return mode
    }

    /** Generic by design: no names, excerpts, photos or dates. */
    internal fun post(context: Context) {
        if (!permitted(context)) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Memory reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ph_heart)
            .setContentTitle("A little moment")
            .setContentText("Open rosit when you like.")
            .setContentIntent(openKeepsakes(context))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission was revoked between the check and the post.
        }
    }
}

class KeepsakeReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val mode = KeepsakeReminders.mode(context)
        val permitted = KeepsakeReminders.permitted(context)
        var anniversary = false
        if (mode == ReminderMode.Anniversaries && permitted) {
            anniversary = runCatching {
                val data = KeepsakeStore(context).load()
                val zone = ZoneId.systemDefault()
                val eligible = KeepsakeRules.eligible(RositData.repository(context).timeline(), exclusionsFor(context, data), zone)
                KeepsakeRules.onThisDay(eligible, LocalDate.now(zone), data.hiddenDays, zone).isNotEmpty()
            }.getOrElse { return Result.retry() }
        }
        if (mode.shouldNotify(permitted, anniversary)) KeepsakeReminders.post(context)
        return Result.success()
    }
}

/** Optional home-screen widget. It never reads the library, so it cannot leak private content. */
class KeepsakeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.keepsakes_widget)
            views.setOnClickPendingIntent(R.id.keepsakes_widget_root, openKeepsakes(context))
            manager.updateAppWidget(id, views)
        }
    }
}
