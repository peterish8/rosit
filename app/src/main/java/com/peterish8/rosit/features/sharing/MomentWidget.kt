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
import com.peterish8.rosit.data.discard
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
    override fun onDisabled(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(WORK); MomentWidget.empty(context) }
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
    @Synchronized fun follow(context: Context, uid: String, bucket: String) {
        if (prefs(context).getString("bucket", null) != bucket || prefs(context).getString("uid", null) != uid) clear(context)
        prefs(context).edit().putString("uid", uid).putString("bucket", bucket).apply()
    }

    /** Takes the photo away at once when its chat is left or lost. */
    @Synchronized fun drop(context: Context, bucket: String) {
        if (prefs(context).getString("bucket", null) == bucket) clear(context)
    }

    /** The last widget was taken off: its photo goes, so one the sender removes later can not come back with a new widget. */
    @Synchronized fun empty(context: Context) {
        prefs(context).edit().remove("photo").remove("caption").apply()
        picture(context).discard()
    }

    @Synchronized fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        picture(context).discard()
        draw(context)
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        if (placed(context).isEmpty()) return@withContext
        val uid = prefs(context).getString("uid", null) ?: return@withContext
        val bucket = prefs(context).getString("bucket", null) ?: return@withContext
        if (SharedAccount(context).currentUser?.uid != uid) return@withContext clear(context)
        try {
            val api = backendFor(context, uid)
            var page = (api.query("chat:moments", JSONObject().put("bucketId", bucket)) as JSONArray).rows()
            var latest = page.friends()
            // Your own photos can fill a page; look a few further back for theirs.
            var more = 3
            while (latest == null && page.size == 30 && more-- > 0) {
                page = (api.query("chat:moments", JSONObject().put("bucketId", bucket).put("before", page.last().getLong("seq"))) as JSONArray).rows()
                latest = page.friends()
            }
            val id = latest?.getString("photo").orEmpty()
            if (id != prefs(context).getString("photo", "")) {
                keep(context, uid, bucket, id, latest?.optString("text"), latest?.let { api.download(id) })
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            // Offline or signed out keeps what is there; losing access takes it away.
            if ((e as? SharedRequestException)?.reason in listOf("access", "password")) clear(context)
        }
    }

    private fun List<JSONObject>.friends() = firstOrNull { !it.getBoolean("mine") && it.has("photo") }

    /** A download can finish after sign-out or another chat was opened; then it is thrown away. */
    @Synchronized private fun keep(context: Context, uid: String, bucket: String, id: String, caption: String?, bytes: ByteArray?) {
        // Removed while the photo was on its way: nothing is written back.
        if (placed(context).isEmpty()) return
        if (prefs(context).getString("uid", null) != uid || prefs(context).getString("bucket", null) != bucket) return
        if (bytes == null) picture(context).discard() else picture(context).writeBytes(bytes)
        prefs(context).edit().putString("photo", id).putString("caption", caption).apply()
        draw(context)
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
        views.setContentDescription(R.id.moment_widget_photo,
            if (image == null) context.getString(R.string.moment_widget_empty) else context.getString(R.string.moment_widget_photo))
        views.setTextViewText(R.id.moment_widget_words, caption)
        views.setViewVisibility(R.id.moment_widget_words, if (caption.isBlank()) View.GONE else View.VISIBLE)
        views.setOnClickPendingIntent(R.id.moment_widget_root, PendingIntent.getActivity(context, 2,
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
    }
}
