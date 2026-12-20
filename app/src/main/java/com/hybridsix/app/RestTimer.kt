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
import kotlinx.coroutines.flow.MutableStateFlow

/** Countdown between sets. The UI counts down from [endAt]; an exact alarm posts a notification when it ends. */
object RestTimer {
    /** Epoch millis when the current rest ends, or null. */
    val endAt = MutableStateFlow<Long?>(null)
    val label = MutableStateFlow("")

    fun start(context: Context, seconds: Int, label: String) {
        val end = System.currentTimeMillis() + seconds * 1000L
        endAt.value = end; this.label.value = label
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, label)
        am.cancel(pi)
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pi)
    }

    fun cancel(context: Context) {
        endAt.value = null
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, label.value))
        context.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }

    private fun pending(context: Context, label: String): PendingIntent {
        val i = Intent(context, RestTimerReceiver::class.java).putExtra("label", label)
        return PendingIntent.getBroadcast(context, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    const val NOTIF_ID = 1001
}

class RestTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        RestTimer.endAt.value = null
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, App.CH_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Rest over")
            .setContentText(intent.getStringExtra("label")?.let { "Next set: $it" } ?: "Next set")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(Notification.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(RestTimer.NOTIF_ID, n) }
    }
}
