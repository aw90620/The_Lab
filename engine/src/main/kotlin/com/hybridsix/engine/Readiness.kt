package com.hybridsix.engine

import kotlin.math.roundToInt

/** A 0–100 readiness score from last night's sleep, HRV and resting HR against their baselines, and reported soreness. */
object Readiness {
    data class Score(val score: Int, val label: String, val advice: String, val parts: List<Pair<String, Int>>)

    /**
     * sleepH: last night's hours (null = unknown). hrv / hrvBase: RMSSD ms and the 28-day baseline. rhr / rhrBase: resting HR.
     * soreness: 1–5 from the last check-in. Missing inputs are scored neutral and reduce confidence, not the score.
     */
    fun score(sleepH: Double?, hrv: Double?, hrvBase: Double?, rhr: Int?, rhrBase: Int?, soreness: Int?): Score {
        val parts = ArrayList<Pair<String, Int>>()
        var total = 0.0; var weight = 0.0
        fun add(name: String, v: Double, w: Double) { val c = v.coerceIn(0.0, 100.0); parts += name to c.roundToInt(); total += c * w; weight += w }
        if (sleepH != null) add("Sleep", 100.0 * (sleepH / 7.5).coerceAtMost(1.0) - if (sleepH < 6) 10 else 0, 0.4)
        if (hrv != null && hrvBase != null && hrvBase > 0) add("HRV", 70 + (hrv / hrvBase - 1) * 150, 0.3)   // −20% HRV → 40, +20% → 100
        if (rhr != null && rhrBase != null && rhrBase > 0) add("Resting HR", 85 - (rhr - rhrBase) * 5.0, 0.2)    // +5 bpm → 60
        if (soreness != null) add("Soreness", 110.0 - soreness * 20, 0.2)                                       // 1 → 90, 5 → 10
        val s = if (weight == 0.0) 70 else (total / weight).roundToInt()
        val label = when { s >= 75 -> "ready"; s >= 55 -> "steady"; else -> "ease off" }
        val advice = when { s >= 75 -> "Go as planned."; s >= 55 -> "Train as planned, stop a rep short of failure, skip the finisher if it drags."; else -> "Keep the main lifts, drop one set per accessory, run easy instead of hard." }
        return Score(s, label, advice, parts)
    }
}
