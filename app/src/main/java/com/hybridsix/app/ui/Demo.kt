package com.hybridsix.app.ui

import android.content.Context
import com.hybridsix.app.App
import com.hybridsix.app.data.FoodEntry
import com.hybridsix.app.data.SessionLog
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDate

/** Demo state for screenshots (debug builds): ATHX week 1 starting this Monday, Wednesday's run replaced by the Stairmaster with the watch's record, Health Connect "connected" with today's burn. */
object Demo {
    fun seed(ctx: Context, kind: String) = runBlocking {
        val app = App.instance; val monday = LocalDate.now().with(DayOfWeek.MONDAY); val today = LocalDate.now().toString()
        app.settings.update { it.copy(onboarded = true, tourSeen = true, planId = "athx", startDate = monday.toString(), cycle = 1, bodyweight = 95.0, whatsNewSeen = "", healthPromptSeen = false,
            healthOn = kind.startsWith("demo"), healthAt = if (kind.startsWith("demo")) System.currentTimeMillis() else 0, healthSleepH = 7.2, healthRhr = 52, healthRhrBase = 54, healthHrv = 61.0, healthHrvBase = 58.0,
            healthKcal = 2140, healthActiveKcal = 610, healthSteps = 8420, healthBurnDay = today) }
        val dao = app.db.dao()
        val wed = SessionLog(SessionLog.id("athx", 1, 1, "WED"), 1, 1, "WED", plan = "athx", runSwap = "Stairmaster", watch = "2460|142|160|410|Stairmaster|", runA = "41", runHr = "142", runNotes = "health")
        dao.upsert(wed)
        if (kind == "demo-food") dao.insert(FoodEntry(date = today, foodId = "oats", name = "Oats", servings = 1.0, protein = 13.0, carbs = 60.0, fat = 7.0, ts = System.currentTimeMillis()))
    }
}
