package com.hybridsix.engine

import kotlin.math.roundToInt

/** In-session and week-to-week adaptation: failed sets, expenditure from the weight trend, training load, smoothing. */
object Adapt {
    /** Load for the next set after a missed one: −5% for 1–2 reps short, −10% for 3 or more. Null when nothing was missed. */
    fun nextSetLoad(kg: Double, missedBy: Int, step: Double = 2.5): Double? =
        if (missedBy <= 0) null else Lifting.roundToStep(kg * (if (missedBy >= 3) 0.90 else 0.95), step)

    data class WeekLog(val week: Int, val avgWeight: Double, val avgKcal: Double, val daysLogged: Int)
    data class Tdee(val kcal: Int, val weeksUsed: Int)

    /**
     * Expenditure from what you ate and what the scale did: for each pair of consecutive logged weeks,
     * expenditure ≈ intake − Δweight × 7700 / 7. Weeks need ≥ 4 logged days. The last three estimates count 3:2:1.
     */
    fun tdee(weeks: List<WeekLog>): Tdee? {
        val ok = weeks.filter { it.daysLogged >= 4 && it.avgKcal > 800 }.sortedBy { it.week }
        val est = ArrayList<Double>()
        for (i in 1 until ok.size) {
            val a = ok[i - 1]; val b = ok[i]
            if (b.week != a.week + 1) continue
            val delta = b.avgWeight - a.avgWeight
            est += (a.avgKcal + b.avgKcal) / 2 - delta * 7700 / 7
        }
        if (est.isEmpty()) return null
        val last = est.takeLast(3); val w = listOf(1.0, 2.0, 3.0).takeLast(last.size)
        return Tdee((last.zip(w).sumOf { it.first * it.second } / w.sum()).roundToInt(), last.size)
    }

    /** Daily intake that loses ratePct % of bodyweight a week from an expenditure estimate. */
    fun intakeFor(tdee: Int, bw: Double, ratePct: Double): Int = (tdee - bw * ratePct / 100 * 7700 / 7).roundToInt()

    /** Carb change (g/day, every tier) that moves the plan's weekly average to a kcal target. Clamped to ±100 g. */
    fun carbDelta(planAvgKcal: Int, targetKcal: Int): Int = ((targetKcal - planAvgKcal) / 4.0).roundToInt().coerceIn(-100, 100)

    /** Run load: minutes weighted by session type. Easy 1.0, threshold/tempo 1.5, intervals/VO2 2.0. */
    fun runLoad(minutes: Double, runType: String?): Double = minutes * when (runType?.uppercase()) {
        null, "" -> 0.0; "ZONE2", "EASY", "LONG" -> 1.0; "THRESHOLD", "TEMPO" -> 1.5; else -> 2.0
    }
    /** Lift load: about 1.5 load-minutes per working set. */
    fun liftLoad(sets: Int): Double = sets * 1.5

    /** Acute:chronic ratio — this week over the mean of up to four previous weeks. Null with fewer than two weeks. */
    fun acwr(loadsByWeek: List<Double>): Double? {
        if (loadsByWeek.size < 2) return null
        val prev = loadsByWeek.dropLast(1).takeLast(4); val mean = prev.average()
        return if (mean <= 0) null else loadsByWeek.last() / mean
    }
    fun acwrLabel(r: Double) = when { r < 0.8 -> "undertraining"; r <= 1.3 -> "sweet spot"; r <= 1.5 -> "caution"; else -> "spike" }

    /** Exponential smoothing for the weight trend (alpha 0.6 — weekly points already average seven weigh-ins). */
    fun smooth(values: List<Double>, alpha: Double = 0.6): List<Double> {
        val out = ArrayList<Double>(); var s = 0.0
        values.forEachIndexed { i, v -> s = if (i == 0) v else alpha * v + (1 - alpha) * s; out += s }
        return out
    }
}
