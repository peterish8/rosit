package com.peterish8.rosit.features.sharing

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.View
import android.widget.RemoteViews
import androidx.work.*
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.R
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The newest photo a friend sent, on the home screen. Placing this widget is what shows it outside Rosit's lock.
 * ponytail: asks every 15 minutes while the Google sign-in lasts; instant delivery needs push messaging.
 */
class MomentWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        MomentWidget.draw(context)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MomentWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    override fun onDisabled(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
    private companion object { const val WORK = "moment-widget" }
}

class MomentWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { MomentWidget.refresh(applicationContext); return Result.success() }
}

internal object MomentWidget {
    private fun prefs(context: Context) = context.getSharedPreferences("moment_widget", Context.MODE_PRIVATE)
    private fun picture(context: Context) = File(context.filesDir, "moment_widget.jpg")
    private fun placed(context: Context) = AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, MomentWidgetProvider::class.java)) ?: IntArray(0)

    /** The widget follows the chat opened last. */
    fun follow(context: Context, uid: String, bucket: String) {
        if (prefs(context).getString("bucket", null) != bucket || prefs(context).getString("uid", null) != uid) clear(context)
        prefs(context).edit().putString("uid", uid).putString("bucket", bucket).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        picture(context).delete()
        draw(context)
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        if (placed(context).isEmpty()) return@withContext
        val uid = prefs(context).getString("uid", null) ?: return@withContext
        val bucket = prefs(context).getString("bucket", null) ?: return@withContext
        if (SharedAccount(context).currentUser?.uid != uid) return@withContext clear(context)
        try {
            val api = backendFor(context, uid)
            val latest = (api.query("chat:moments", JSONObject().put("bucketId", bucket)) as JSONArray).rows()
                .firstOrNull { !it.getBoolean("mine") && it.has("photo") }
            val id = latest?.getString("photo").orEmpty()
            if (id != prefs(context).getString("photo", "")) {
                if (latest == null) picture(context).delete() else picture(context).writeBytes(api.download(id))
                prefs(context).edit().putString("photo", id).putString("caption", latest?.optString("text")).apply()
                draw(context)
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            // Offline or signed out keeps what is there; losing access takes it away.
            if ((e as? SharedRequestException)?.reason in listOf("access", "password")) clear(context)
        }
    }

    fun draw(context: Context) {
        val ids = placed(context)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.moment_widget)
        val options = BitmapFactory.Options().apply { inSampleSize = 1 }
        options.inJustDecodeBounds = true
        BitmapFactory.decodeFile(picture(context).path, options)
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 600) options.inSampleSize *= 2
        options.inJustDecodeBounds = false
        val image = BitmapFactory.decodeFile(picture(context).path, options)
        if (image == null) views.setImageViewResource(R.id.moment_widget_photo, R.drawable.widget_sky)
        else views.setImageViewBitmap(R.id.moment_widget_photo, image)
        val caption = if (image == null) context.getString(R.string.moment_widget_empty) else prefs(context).getString("caption", "").orEmpty()
        views.setTextViewText(R.id.moment_widget_words, caption)
        views.setViewVisibility(R.id.moment_widget_words, if (caption.isBlank()) View.GONE else View.VISIBLE)
        views.setOnClickPendingIntent(R.id.moment_widget_root, PendingIntent.getActivity(context, 2,
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
    }
}
