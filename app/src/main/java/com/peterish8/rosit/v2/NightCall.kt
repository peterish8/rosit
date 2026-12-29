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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.peterish8.rosit.MainActivity
import com.peterish8.rosit.R
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import com.peterish8.rosit.data.discard
import kotlinx.coroutines.withContext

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

    private const val RANG = "rang"
    private const val RING_DAY = "ring_day"
    /** A call nobody took is over. Rosit opened much later must not still show it ringing. */
    fun over(intent: Intent, now: Long = System.currentTimeMillis()) = intent.getLongExtra(RANG, 0L).let { it > 0 && now - it > 5 * 60_000 }
    private const val PROOF = "proof"
    private fun proofs(context: Context) = context.getSharedPreferences("night_call", Context.MODE_PRIVATE)
    /** True once for the Answer button of the last call. The activity is open to other apps, so the link alone is not enough. */
    fun placed(context: Context, intent: Intent): Boolean {
        val stored = proofs(context)
        val wanted = stored.getString(PROOF, null) ?: return false
        if (intent.getStringExtra(PROOF) != wanted) return false
        stored.edit().remove(PROOF).apply()
        return System.currentTimeMillis() - stored.getLong(RANG, 0L) in 0L..300_000L
    }

    fun journalDay(context: Context): java.time.LocalDate {
        val now = System.currentTimeMillis()
        val stored = proofs(context)
        val rang = stored.getLong(RANG, 0L)
        if (now - rang in 0L..300_000L) stored.getString(RING_DAY, null)?.let {
            return java.time.LocalDate.parse(it)
        }
        return java.time.LocalDate.now()
    }
    fun answered(context: Context) {
        proofs(context).edit().remove(PROOF).apply()
        hush(context)
        plan(context, skipToday = true)
    }
    fun hush(context: Context) = NotificationManagerCompat.from(context).cancel(NOTE)

    /** Null when it can ring; otherwise what to tell the owner. */
    fun blocked(context: Context): String? = when {
        Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
            !NotificationManagerCompat.from(context).areNotificationsEnabled() -> "Rosit needs to be allowed to notify you, or the call can not ring."
        context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE -> "The nightly call is switched off in Android’s notification settings."
        else -> null
    }

    // On the minute, also while the phone sleeps. Only where the owner took that right away may Android ring it a few minutes late.
    private fun arm(context: Context, at: Long) = alarms(context).run {
        if (Build.VERSION.SDK_INT < 31 || canScheduleExactAlarms()) setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring(context)) else setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring(context))
    }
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
        val proof = java.util.UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        proofs(context).edit().putString(PROOF, proof).putLong(RANG, now)
            .putString(RING_DAY, java.time.Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toString()).apply()
        val face = PendingIntent.getActivity(context, 2, open(context, "ring").putExtra(RANG, now), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val answer = PendingIntent.getActivity(context, 3, open(context).putExtra(PROOF, proof).putExtra(RANG, now), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val again = PendingIntent.getBroadcast(context, 4, Intent(context, NightCallReceiver::class.java).setAction(AGAIN), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ph_heart).setContentTitle("How was today?").setContentText("Your nightly call")
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX).setSound(sound)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true).setTimeoutAfter(45_000)
            // Without this Android 12 and newer refuse the call and stop the app. It also wakes a locked phone.
            .setContentIntent(face).setFullScreenIntent(face, true)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(Person.Builder().setName("Rosit").setImportant(true).build(), again, answer))
        try { NotificationManagerCompat.from(context).notify(NOTE, note.build().apply { flags = flags or android.app.Notification.FLAG_INSISTENT }) } catch (_: SecurityException) { }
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

/** The owner's photo for the call. A small square copy that stays on this phone; the one it came from is not touched. */
object CallPhoto {
    private fun file(context: Context, at: Long) = File(context.filesDir, "call-photo/$at.jpg")
    suspend fun read(context: Context, at: Long): ImageBitmap? = if (at == 0L) null else withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file(context, at).path)?.asImageBitmap() }
    /** False when that photo could not be opened. The one before it then stays. */
    suspend fun choose(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val copy = File.createTempFile("call", null, context.cacheDir); val at = System.currentTimeMillis(); val made = file(context, at)
        try {
            checkNotNull(context.contentResolver.openInputStream(uri)).use { from -> copy.outputStream().use(from::copyTo) }
            // Faces are mostly in the upper part of a tall photo.
            val all = decodePhoto(copy); val side = minOf(all.width, all.height)
            val square = Bitmap.createScaledBitmap(Bitmap.createBitmap(all, (all.width - side) / 2, (all.height - side) / 3, side, side), 512, 512, true)
            made.parentFile?.mkdirs(); check(made.outputStream().use { square.compress(Bitmap.CompressFormat.JPEG, 90, it) })
            use(context, at); true
        } catch (_: Exception) { made.discard(); false } finally { copy.discard() }
    }
    /** 0 brings the moon back. */
    fun use(context: Context, at: Long) { V2Store.update(context) { it.copy(callPhoto = at) }; file(context, at).let { keep -> keep.parentFile?.listFiles()?.filter { it != keep }?.forEach(File::delete) } }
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
