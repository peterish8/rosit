package com.peterish8.rosit.v2

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.R
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/** When tonight's (or tomorrow's) call falls, inside the chosen window. Pure, so it can be tested. */
fun nextCall(now: LocalDateTime, from: Int, until: Int, skipToday: Boolean, pick: (Int) -> Int): LocalDateTime {
    val length = until - from
    for (day in -1L..2L) {
        val start = now.toLocalDate().plusDays(day).atStartOfDay().plusMinutes(from.toLong())
        val end = start.plusMinutes(length.toLong())
        if (skipToday && !start.isAfter(now)) continue
        // With almost nothing left of the window, wait for the next one instead of ringing at once.
        val first = if (start.isAfter(now)) start else now.plusMinutes(1)
        val left = java.time.Duration.between(first, end).toMinutes().toInt()
        if (left < 5) continue
        return first.plusMinutes(pick(left + 1).toLong())
    }
    error("A window always comes round again")
}

/** One call a night. It is an alarm on this phone: nobody is on the other side and nothing is sent. */
object NightCall {
    private const val CHANNEL = "nightly_call"
    private const val NOTE = 7001
    private const val RING = "com.peterish8.rosit.v2.RING"
    const val AGAIN = "com.peterish8.rosit.v2.AGAIN"
    const val MISSED = "com.peterish8.rosit.v2.MISSED"

    fun set(context: Context, nightly: Boolean, from: Int, until: Int) {
        V2Store.update(context) { it.copy(nightly = nightly, from = from, until = until, again = false) }
        plan(context)
    }

    /** Works out the next ring from the settings. Safe to call at any time. */
    fun plan(context: Context, skipToday: Boolean = false) {
        val p = V2Store.now(context)
        if (!p.nightly) { alarms(context).cancel(ring(context)); V2Store.update(context) { it.copy(callAt = 0, again = false) }; return }
        val at = nextCall(LocalDateTime.now(), p.from, p.until, skipToday) { Random.nextInt(it) }.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        V2Store.update(context) { it.copy(callAt = at, again = false) }
        arm(context, at)
    }

    /** After a restart or a new clock: keep the promised time if it is still ahead. */
    fun restore(context: Context) {
        val p = V2Store.now(context)
        if (p.callAt > System.currentTimeMillis()) arm(context, p.callAt) else plan(context)
    }

    fun later(context: Context, again: Again) {
        hush(context)
        if (again.tomorrow) return plan(context, skipToday = true)
        val at = LocalDateTime.now().toLocalDate().atStartOfDay().plusMinutes(again.at.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        V2Store.update(context) { it.copy(callAt = at, again = true) }
        arm(context, at)
    }

    private const val PROOF = "proof"
    private fun proofs(context: Context) = context.getSharedPreferences("night_call", Context.MODE_PRIVATE)
    /** True once for the Answer button of the last call. The activity is open to other apps, so the link alone is not enough. */
    fun placed(context: Context, intent: Intent): Boolean {
        val wanted = proofs(context).getString(PROOF, null) ?: return false
        return (intent.getStringExtra(PROOF) == wanted).also { if (it) proofs(context).edit().remove(PROOF).apply() }
    }

    fun answered(context: Context) { hush(context); plan(context, skipToday = true) }
    fun hush(context: Context) = NotificationManagerCompat.from(context).cancel(NOTE)

    /** Null when it can ring; otherwise what to tell the owner. */
    fun blocked(context: Context): String? = when {
        Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
            !NotificationManagerCompat.from(context).areNotificationsEnabled() -> "Rosit needs to be allowed to notify you, or the call can not ring."
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE -> "The nightly call is switched off in Android’s notification settings."
        else -> null
    }

    // An ordinary alarm that also works while the phone sleeps. Android may ring it a few minutes late.
    private fun arm(context: Context, at: Long) = alarms(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring(context))
    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)
    private fun ring(context: Context) = PendingIntent.getBroadcast(context, 1, Intent(context, NightCallReceiver::class.java).setAction(RING), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    internal fun ringNow(context: Context) {
        plan(context, skipToday = true)
        if (blocked(context) != null) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Nightly call", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rings once a night so today gets told"
            setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
            enableVibration(true); vibrationPattern = longArrayOf(0, 500, 300, 500, 1_400, 500, 300, 500)
        })
        val proof = java.util.UUID.randomUUID().toString(); proofs(context).edit().putString(PROOF, proof).apply()
        val face = PendingIntent.getActivity(context, 2, open(context, "ring"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val answer = PendingIntent.getActivity(context, 3, open(context).putExtra(PROOF, proof), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val again = PendingIntent.getBroadcast(context, 4, Intent(context, NightCallReceiver::class.java).setAction(AGAIN), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ph_heart).setContentTitle("How was today?").setContentText("Your nightly call")
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX).setSound(sound)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true).setTimeoutAfter(45_000)
            .setContentIntent(face)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(Person.Builder().setName("Rosit").setImportant(true).build(), again, answer))
        try { NotificationManagerCompat.from(context).notify(NOTE, note.build()) } catch (_: SecurityException) { }
    }

    /** "ring" shows the incoming call, "call" goes straight to talking. */
    fun open(context: Context, screen: String = "call"): Intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("rosit://$screen"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun nextText(p: V2Prefs, now: LocalDateTime = LocalDateTime.now()): String {
        if (!p.nightly && !p.again) return "Not ringing"
        if (!p.again) return spanText(p.from, p.until)
        val at = Instant.ofEpochMilli(p.callAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
        return (if (at.toLocalDate() == now.toLocalDate()) "Tonight at " else "Tomorrow at ") + clock(at.hour * 60 + at.minute)
    }
}

class NightCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // The system's own events; anything else has to come from this app.
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> NightCall.restore(context)
            NightCall.AGAIN -> { val now = LocalDateTime.now(); NightCall.later(context, Again(now.hour * 60 + now.minute + 10)) }
            else -> if (V2Store.now(context).run { nightly || again }) NightCall.ringNow(context)
        }
    }
}
