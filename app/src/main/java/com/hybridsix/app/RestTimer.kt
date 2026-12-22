package com.hybridsix.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.hybridsix.app.data.SetLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The set that "Set done" on the notification will log next, and how to chain to the one after. */
@Serializable
data class NextSet(
    val plan: String, val cycle: Int, val week: Int, val day: String, val exerciseId: String,
    val setIndex: Int, val totalSets: Int, val kg: String, val reps: String, val restSec: Int, val name: String,
) {
    val label get() = "$name set ${setIndex + 1}"
}

/**
 * Countdown between sets — one source of truth. [endAt] is the absolute end time; the in-app banner, the notification
 * chronometer and the alarms all derive from it, so they can't drift. State is persisted so it survives the process
 * being killed mid-rest, and the banner stays up at 0 ("Rest over · Go") until the next set or Skip clears it.
 * Two exact alarms: one 3 s before the end for the beeps (works with the screen off), one at the end for the alert.
 */
object RestTimer {
    val endAt = MutableStateFlow<Long?>(null)
    val label = MutableStateFlow("")
    val next = MutableStateFlow<NextSet?>(null)
    /** Total seconds of the current rest, for the progress bar. */
    val total = MutableStateFlow(0)
    private val json = Json { ignoreUnknownKeys = true }
    const val NOTIF_ID = 1001
    const val ACTION_SET_DONE = "com.hybridsix.app.SET_DONE"
    const val ACTION_SKIP = "com.hybridsix.app.SKIP_REST"
    const val ACTION_CUE = "com.hybridsix.app.REST_CUE"
    private const val PREFS = "rest_timer"

    fun start(context: Context, seconds: Int, label: String, nextSet: NextSet? = null) = startAt(context, System.currentTimeMillis() + seconds * 1000L, seconds, label, nextSet)

    /** Adds seconds to the running rest and keeps the "Set done" chain. */
    fun extend(context: Context, seconds: Int) {
        val end = (endAt.value ?: System.currentTimeMillis()).coerceAtLeast(System.currentTimeMillis()) + seconds * 1000L
        startAt(context, end, total.value + seconds, label.value, next.value)
    }

    private fun startAt(context: Context, end: Long, totalSec: Int, label: String, nextSet: NextSet?) {
        endAt.value = end; this.label.value = label; next.value = nextSet; total.value = totalSec
        persist(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context); val cue = cueIntent(context)
        am.cancel(pi); am.cancel(cue)
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (canExact) { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi); if (end - System.currentTimeMillis() > 4000) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end - 3000, cue) }
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
        showCountdown(context, end, label, nextSet)
    }

    fun cancel(context: Context) {
        endAt.value = null; next.value = null; total.value = 0
        persist(context)
        val am = context.getSystemService(AlarmManager::class.java); am.cancel(alarmIntent(context)); am.cancel(cueIntent(context))
        context.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }

    /** Called once from App.onCreate: brings a rest that was running when the process died back onto the screen. */
    fun restore(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val end = p.getLong("end", 0L); if (end <= 0L) return
        if (end < System.currentTimeMillis() - 10 * 60 * 1000L) { p.edit().clear().apply(); return }   // stale: forget it
        endAt.value = end; label.value = p.getString("label", "") ?: ""; total.value = p.getInt("total", 0); next.value = decode(p.getString("next", null))
    }
    private fun persist(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        val end = endAt.value
        if (end == null) p.clear() else p.putLong("end", end).putString("label", label.value).putInt("total", total.value).putString("next", next.value?.let { json.encodeToString(NextSet.serializer(), it) })
        p.apply()
    }

    /** Short beeps that work with the screen off (3-2-1), plus a buzz. */
    fun cue(context: Context, beeps: Int = 3) {
        runCatching {
            val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 80)
            CoroutineScope(Dispatchers.Default).launch { repeat(beeps) { tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120); kotlinx.coroutines.delay(1000) }; tg.release() }
        }
        runCatching { val v = context.getSystemService(android.os.Vibrator::class.java); v.vibrate(android.os.VibrationEffect.createOneShot(40, 120)) }
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, 1, Intent(context, RestTimerReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun cueIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, 2, Intent(context, RestTimerReceiver::class.java).setAction(ACTION_CUE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun action(context: Context, action: String, nextSet: NextSet?): PendingIntent {
        val i = Intent(context, RestTimerReceiver::class.java).setAction(action)
        if (nextSet != null) i.putExtra("next", json.encodeToString(NextSet.serializer(), nextSet))
        return PendingIntent.getBroadcast(context, action.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun open(context: Context) = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Ongoing notification with a live countdown and a "Set done" action for the next set. */
    fun showCountdown(context: Context, end: Long, label: String, nextSet: NextSet?) {
        val b = NotificationCompat.Builder(context, App.CH_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Rest · then $label")
            .setContentText(nextSet?.let { "Next: ${it.kg.ifBlank { "–" }} kg × ${it.reps}" } ?: "")
            .setWhen(end).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(Notification.CATEGORY_WORKOUT).setContentIntent(open(context))
            .addAction(0, "Skip rest", action(context, ACTION_SKIP, null))
        if (nextSet != null) b.addAction(0, "Set done ✓", action(context, ACTION_SET_DONE, nextSet))
        runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, b.build()) }
    }

    /** "Rest over" alert, with the same action. */
    fun showRestOver(context: Context, label: String, nextSet: NextSet?) {
        val b = NotificationCompat.Builder(context, App.CH_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Rest over").setContentText("Go: $label" + (nextSet?.let { " · ${it.kg.ifBlank { "–" }} kg × ${it.reps}" } ?: ""))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(Notification.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL).setAutoCancel(true).setContentIntent(open(context))
        if (nextSet != null) b.addAction(0, "Set done ✓", action(context, ACTION_SET_DONE, nextSet))
        runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, b.build()) }
    }

    fun decode(s: String?): NextSet? = s?.let { runCatching { json.decodeFromString(NextSet.serializer(), it) }.getOrNull() }
}

class RestTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        when (intent.action) {
            RestTimer.ACTION_SKIP -> RestTimer.cancel(context)
            RestTimer.ACTION_CUE -> { val beeps = runCatching { kotlinx.coroutines.runBlocking { app.settings.current().restBeeps } }.getOrDefault(true); if (beeps) RestTimer.cue(context) }
            RestTimer.ACTION_SET_DONE -> {
                val n = RestTimer.decode(intent.getStringExtra("next")) ?: return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val id = SetLog.id(n.plan, n.cycle, n.week, n.day, n.exerciseId, n.setIndex)
                        app.db.dao().upsert(SetLog(id, n.cycle, n.week, n.day, n.exerciseId, n.setIndex, n.kg, n.reps, true, System.currentTimeMillis(), n.plan))
                        val after = if (n.setIndex + 1 < n.totalSets) n.copy(setIndex = n.setIndex + 1) else null
                        if (after != null) RestTimer.start(context, n.restSec, after.label, after)
                        else { RestTimer.cancel(context); RestTimer.showRestOver(context, "exercise done — open the app for the next one", null) }
                    } finally { pending.finish() }
                }
            }
            else -> { // alarm: rest ended. Keep endAt so the in-app banner shows "Rest over · Go"; the next tick or Skip clears it.
                RestTimer.showRestOver(context, RestTimer.label.value, RestTimer.next.value)
                runCatching { val v = context.getSystemService(android.os.Vibrator::class.java); v.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 120, 80, 120, 80, 200), -1)) }
            }
        }
    }
}
