package com.hybridsix.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.hybridsix.app.data.AppDb
import com.hybridsix.app.data.Food
import com.hybridsix.app.data.SettingsStore
import com.hybridsix.engine.Plans
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    lateinit var db: AppDb
    lateinit var settings: SettingsStore
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Any crash is written to a file first, so the next open can show it with a Share button.
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            runCatching { java.io.File(filesDir, "crash.txt").writeText(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.UK).format(java.util.Date()) + " · v" + runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrDefault("?") + "\n" + android.util.Log.getStackTraceString(e)) }
            prev?.uncaughtException(th, e)
        }
        runCatching { RestTimer.restore(this) }
        db = AppDb.build(this)
        settings = SettingsStore(this)
        scope.launch { runCatching { seedFoods() }.onFailure { dbError = it } }
        scope.launch { settings.flow.collect { Reminders.schedule(this@App, it) } }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_TIMER, "Rest timer", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rest between sets is over"; enableVibration(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_REMIND, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** Built-in foods from the plan, inserted once. */
    private suspend fun seedFoods() {
        val dao = db.dao()
        if (dao.foodCount() == 0) {
            dao.upsertFoods(Plans.foods.foods.map { Food(it.id, it.name, it.serving, it.protein, it.carbs, it.fat, it.note, builtIn = true) })
        }
    }

    /** Fire-and-forget settings update from the UI. */
    fun save(f: (com.hybridsix.app.data.Settings) -> com.hybridsix.app.data.Settings) { scope.launch { settings.update(f) } }
    fun io(block: suspend () -> Unit) { scope.launch { block() } }

    /** Set when the database failed to open or migrate; the first screen shows it instead of crashing. */
    @Volatile var dbError: Throwable? = null

    companion object {
        lateinit var instance: App
        const val CH_TIMER = "rest_timer"
        const val CH_REMIND = "reminders"
    }
}
