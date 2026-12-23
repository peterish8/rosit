package com.peterish8.rosit.features.keepsakes

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.R

/** Optional home-screen widget. It never reads the library, and it only opens MainActivity, behind the lock. */
class KeepsakeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("rosit://keepsakes"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        ids.forEach { id -> manager.updateAppWidget(id, RemoteViews(context.packageName, R.layout.keepsakes_widget).apply { setOnClickPendingIntent(R.id.keepsakes_widget_root, open) }) }
    }
}
