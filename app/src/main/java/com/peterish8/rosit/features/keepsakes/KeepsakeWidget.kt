package com.peterish8.rosit.features.keepsakes

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.R
import com.peterish8.rosit.v2.V2Store
import com.peterish8.rosit.v2.hourNow
import com.peterish8.rosit.v2.skyPicture
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The home-screen widget: the sky at this hour and a way to talk. It never reads the library and shows nothing from it.
 * Both taps open MainActivity, behind the lock. Talk only opens the page that asks; listening starts with a tap in Rosit.
 */
class KeepsakeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { manager.updateAppWidget(it, views(context, manager.getAppWidgetOptions(it))) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = manager.updateAppWidget(id, views(context, options))

    companion object {
        /** After Rosit was open its light may be another one. Costs nothing when no widget is placed. */
        @Synchronized fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.getAppWidgetIds(ComponentName(context, KeepsakeWidgetProvider::class.java)).forEach { manager.updateAppWidget(it, views(context, manager.getAppWidgetOptions(it))) }
        }

        /** One for a phone held upright and one for a phone on its side; the launcher picks. */
        internal fun views(context: Context, options: Bundle?): RemoteViews {
            fun size(key: String, other: Int) = options?.getInt(key)?.takeIf { it > 0 } ?: other
            val wide = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300); val tall = size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 130)
            return RemoteViews(one(context, size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wide), size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, tall)), one(context, wide, tall))
        }
        private fun one(context: Context, wide: Int, tall: Int): RemoteViews {
            val unit = context.resources.displayMetrics.density; val k = min(unit, 800f / maxOf(wide, tall))
            val round = if (Build.VERSION.SDK_INT >= 31) context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / unit else 24f
            val pad = (((tall - 48) / 2).coerceIn(0, 12) * unit).roundToInt()
            return RemoteViews(context.packageName, R.layout.keepsakes_widget).apply {
                setImageViewBitmap(R.id.keepsakes_widget_sky, skyPicture(context, hourNow(V2Store.now(context)), (wide * k).roundToInt(), (tall * k).roundToInt(), round * k))
                setViewVisibility(R.id.keepsakes_widget_words, if (wide < 230) View.GONE else View.VISIBLE)
                setViewPadding(R.id.keepsakes_widget_row, pad + pad / 3, pad, pad, pad)
                setOnClickPendingIntent(R.id.keepsakes_widget_root, open(context, 0, Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                setOnClickPendingIntent(R.id.keepsakes_widget_talk, open(context, 1, talk(context)))
            }
        }
        internal fun talk(context: Context) = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("rosit://talk")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        private fun open(context: Context, code: Int, to: Intent) = PendingIntent.getActivity(context, code, to, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
