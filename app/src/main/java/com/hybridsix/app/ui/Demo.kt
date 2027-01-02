package com.hybridsix.app.ui

import android.content.Context
import com.hybridsix.app.App
import com.hybridsix.app.data.FoodEntry
import com.hybridsix.app.data.SessionLog
import com.hybridsix.app.data.SetLog
import com.hybridsix.app.data.exercises
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDate

/** Demo state for screenshots (debug builds): ATHX week 1 starting this Monday, Wednesday's run replaced by the Stairmaster with the watch's record, Health Connect "connected" with today's burn. */
object Demo {
    fun seed(ctx: Context, kind: String) = runBlocking {
        val app = App.instance; val monday = LocalDate.now().with(DayOfWeek.MONDAY); val today = LocalDate.now().toString()
        // Every seed starts from nothing: wipe the database and settings so states never bleed into each other.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.db.clearAllTables() }; app.settings.update { com.hybridsix.app.data.Settings() }; app.seedFoods()
        val light = kind.endsWith("-light"); val kind = kind.removeSuffix("-light")
        val hc = kind != "plain" && kind != "fresh" && kind != "tour"; val fb = kind == "fb"; val hy = kind == "hyrox"; val fc = kind == "fcut"
        app.settings.update { it.copy(theme = if (light) "light" else "dark", onboarded = kind != "fresh", tourSeen = kind != "tour", planId = if (fb) "fullbody" else if (hy) "hyrox" else if (fc) "fcut" else "athx", startDate = monday.toString(), cycle = 1, bodyweight = 95.0, whatsNewSeen = if (kind == "plain") "" else com.hybridsix.app.BuildConfig.VERSION_NAME, healthPromptSeen = false,
            healthOn = hc, healthAt = if (hc) System.currentTimeMillis() else 0, healthSleepH = 7.2, healthRhr = 52, healthRhrBase = 54, healthHrv = 61.0, healthHrvBase = 58.0,
            healthKcal = 2140, healthActiveKcal = 610, healthSteps = 8420, healthBurnDay = today,
            daily = if (hc) (6 downTo 0).associate { i -> LocalDate.now().minusDays(i.toLong()).toString() to com.hybridsix.app.data.DayVitals(listOf(72, 80, 65, 88, 84, 78, 90)[6 - i], listOf(6.8, 7.4, 6.1, 7.9, 7.2, 6.9, 7.2)[6 - i], listOf(2310, 2480, 1990, 2620, 2210, 2050, 2140)[6 - i], listOf(9100, 11200, 6400, 12800, 8900, 7300, 8420)[6 - i]) } else emptyMap(),
            weights = if (hc) (13 downTo 0).associate { i -> LocalDate.now().minusDays(i.toLong()).toString() to (95.0 - (13 - i) * 0.07 + listOf(0.2, -0.1, 0.3, 0.0, -0.2, 0.1, 0.0)[i % 7]) } else emptyMap(),
            targetDate = if (hc) LocalDate.now().plusWeeks(6).toString() else "", cardioBefore = if (hc) 15 else 0, cardioAfter = if (hc) 30 else 0, cardioMode = "Stairmaster",
            bodyFat = if (hc) (13 downTo 0).associate { i -> LocalDate.now().minusDays(i.toLong()).toString() to (24.6 - (13 - i) * 0.05) } else emptyMap(),
            scaleDays = if (hc) (13 downTo 0).map { i -> LocalDate.now().minusDays(i.toLong()).toString() }.toSet() else emptySet()) }
        if (fc) app.settings.update { it.withPlan("fcut").copy(bodyweight = 78.0, targetWeight = 70.0, targetDate = LocalDate.now().plusWeeks(6).toString(), cardioBefore = 0, cardioAfter = 0, weights = (13 downTo 0).associate { i -> LocalDate.now().minusDays(i.toLong()).toString() to (79.0 - (13 - i) * 0.09 + listOf(0.2, -0.1, 0.3, 0.0, -0.2, 0.1, 0.0)[i % 7]) }, bodyFat = (13 downTo 0).associate { i -> LocalDate.now().minusDays(i.toLong()).toString() to (31.5 - (13 - i) * 0.06) }) }
        val dao = app.db.dao()
        if (hy) {
            dao.upsert(SessionLog(SessionLog.id("hyrox", 1, 1, "MON"), 1, 1, "MON", plan = "hyrox", watch = "3900|151|172|720|hiit|", done = true))
        }
        if (kind != "plain" && !hy && kind != "fresh" && kind != "tour") {
            val mon = SessionLog(SessionLog.id("athx", 1, 1, "MON"), 1, 1, "MON", plan = "athx", runSwap = "Stairmaster", watch = "2460|142|160|410|Stairmaster|", runA = "41", runHr = "142", runNotes = "health", done = kind == "done")
            dao.upsert(mon)
        }
        if (fb) {
            // The user's case: Full Body Wednesday (Easy run + strides + mobility), run replaced by the Stairmaster, mobility ticked, watch record attached.
            dao.upsert(SessionLog(SessionLog.id("fullbody", 1, 1, "WED"), 1, 1, "WED", plan = "fullbody", runSwap = "Stairmaster", watch = "2460|142|160|410|Stairmaster|", runA = "41", runHr = "142", runNotes = "health", done = true))
            val mob = app.settings.current().exercises(app.settings.current().plan.day(com.hybridsix.engine.Weekday.WED)).lastOrNull()
            if (mob != null) dao.upsert(SetLog(SetLog.id("fullbody", 1, 1, "WED", mob.id, 0), 1, 1, "WED", mob.id, 0, kg = "", reps = "1", done = true, ts = System.currentTimeMillis() - 600000, plan = "fullbody"))
        }
        if (kind == "done") {
            // Monday's lifting logged: the first three exercises, every set, plus a run-only Tuesday with the watch and no lifting.
            val exs = app.settings.current().exercises(app.settings.current().plan.day(com.hybridsix.engine.Weekday.MON)).take(3)
            val now = System.currentTimeMillis()
            for ((ei, e) in exs.withIndex()) for (i in 0 until 4) dao.upsert(SetLog(SetLog.id("athx", 1, 1, "MON", e.id, i), 1, 1, "MON", e.id, i, kg = if (e.lift != null) "${100 - ei * 30}" else "", reps = "5", done = true, ts = now - (3 - i) * 180000L - ei * 900000L, plan = "athx"))
            dao.upsert(SessionLog(SessionLog.id("athx", 1, 1, "TUE"), 1, 1, "TUE", plan = "athx", watch = "2520|158|176|480|running|6.1", runA = "42:00", runDistance = "6.10", runHr = "158", runNotes = "health", done = true))
        }
        if (kind == "demo-food") dao.insert(FoodEntry(date = today, foodId = "oats", name = "Oats", servings = 1.0, protein = 13.0, carbs = 60.0, fat = 7.0, ts = System.currentTimeMillis()))
    }
}
