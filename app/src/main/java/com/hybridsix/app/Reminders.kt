package com.hybridsix.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.launch
import com.hybridsix.app.data.Settings
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Check-in (Sunday 18:00), creatine (daily 09:00), caffeine (Tue/Thu 17:00), backup (Sunday 20:00). Inexact alarms, rescheduled after each firing and on boot. */
object Reminders {
    private const val CHECKIN = 10; private const val CREATINE = 11; private const val CAFFEINE = 12; private const val BACKUP = 13

    fun schedule(context: Context, s: Settings) {
        val am = context.getSystemService(AlarmManager::class.java)
        fun set(id: Int, title: String, text: String, at: LocalDateTime?) {
            val pi = pending(context, id, title, text)
            am.cancel(pi)
            if (at == null) return
            val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
        val now = LocalDateTime.now()
        fun nextAt(day: DayOfWeek?, time: LocalTime): LocalDateTime {
            var t = now.toLocalDate().atTime(time)
            if (day != null) t = t.with(TemporalAdjusters.nextOrSame(day))
            if (!t.isAfter(now)) t = if (day == null) t.plusDays(1) else t.plusWeeks(1)
            return t
        }
        set(CHECKIN, "Sunday check-in", "Enter this week's average weight, sleep, energy and soreness.", if (s.remindCheckIn) nextAt(DayOfWeek.SUNDAY, LocalTime.of(18, 0)) else null)
        set(BACKUP, "Back up your log", "Setup → Save backup file. Uninstalling wipes local data.", if (s.remindCheckIn) nextAt(DayOfWeek.SUNDAY, LocalTime.of(20, 0)) else null)
        set(CREATINE, "Creatine", "3–5 g, any time today.", if (s.remindSupplements) nextAt(null, LocalTime.of(9, 0)) else null)
        val caf = if (s.remindSupplements) {
            val tue = nextAt(DayOfWeek.TUESDAY, LocalTime.of(17, 0)); val thu = nextAt(DayOfWeek.THURSDAY, LocalTime.of(17, 0))
            if (tue.isBefore(thu)) tue else thu
        } else null
        set(CAFFEINE, "Caffeine", "~3 mg/kg about 60 minutes before tonight's hard run. Skip it if it hurts your sleep.", caf)
    }

    private fun pending(context: Context, id: Int, title: String, text: String): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("text", text)
        return PendingIntent.getBroadcast(context, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val id = intent.getIntExtra("id", 0)
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && id != 0) {
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(context, App.CH_REMIND)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(intent.getStringExtra("title")).setContentText(intent.getStringExtra("text"))
                .setStyle(NotificationCompat.BigTextStyle().bigText(intent.getStringExtra("text")))
                .setAutoCancel(true).setContentIntent(open).build()
            runCatching { context.getSystemService(NotificationManager::class.java).notify(2000 + id, n) }
        }
        // Reschedule everything from current settings (also handles boot).
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try { Reminders.schedule(context, app.settings.current()) } finally { pending.finish() }
        }
    }
}
