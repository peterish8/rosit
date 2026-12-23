package com.peterish8.rosit.features.keepsakes

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import com.peterish8.rosit.R
import com.peterish8.rosit.data.RositData
import com.peterish8.rosit.v2.V2Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class KeepsakeWidgetTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val out = File(System.getProperty("rosit.shots") ?: "build/shots").apply { mkdirs() }
    private fun shown(wide: Int, tall: Int, name: String? = null): View {
        val views = KeepsakeWidgetProvider.views(app, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wide); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, tall) })
        val v = views.apply(app, FrameLayout(app)); val w = wide * 2; val h = tall * 2
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
        if (name != null) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).let { b -> v.draw(Canvas(b)); File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return v
    }
    @Test fun theSkyOfEveryHour() {
        val before = V2Store.now(app)
        try { for (hour in listOf(0, 5, 7, 9, 12, 16, 18, 19, 21)) { V2Store.update(app) { it.copy(light = -1, hour = hour.toFloat()) }; shown(330, 150, "widget-%02d".format(hour)) } }
        finally { V2Store.update(app) { before } }
    }
    @Test fun everySize() {
        for ((w, h) in listOf(110 to 50, 160 to 70, 250 to 110, 390 to 320)) {
            val v = shown(w, h, "widget-size-$w"); val talk = v.findViewById<View>(R.id.keepsakes_widget_talk)
            assertTrue("$w x $h: Talk is whole", talk.left >= 0 && talk.top >= 0 && talk.right <= w * 2 && talk.bottom <= h * 2 && talk.width > 0); assertTrue("$w x $h: big enough to hit, ${talk.height}", talk.height >= 84)
            assertEquals(if (w < 230) View.GONE else View.VISIBLE, v.findViewById<View>(R.id.keepsakes_widget_words).visibility)
        }
    }
    @Test fun itOpensRositAndReadsNothing() {
        val v = shown(330, 150); v.findViewById<View>(R.id.keepsakes_widget_talk).performClick()
        val talk = shadowOf(app).nextStartedActivity; assertEquals("rosit://talk", talk.dataString); assertEquals("com.peterish8.rosit.MainActivity", talk.component!!.className); assertEquals("Nothing in it could start the microphone", null, talk.extras)
        v.performClick(); assertEquals(Intent.ACTION_MAIN, shadowOf(app).nextStartedActivity.action)
        assertFalse("The library was not opened", app.getDatabasePath(RositData.DATABASE_NAME).exists())
    }
}
