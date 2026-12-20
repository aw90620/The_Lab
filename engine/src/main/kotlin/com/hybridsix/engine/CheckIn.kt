package com.hybridsix.engine

data class CheckInEntry(
    val week: Int,
    val avgWeight: Double?,
    val avgSleep: Double? = null,
    val energy: Int? = null,
    val soreness: Int? = null,
    val avgProtein: Int? = null,
    val best: String = "",
)

sealed class Suggestion(val text: String) {
    object FixProtein : Suggestion("Average protein is below the floor. Fix protein first.")
    data class AdjustCarbs(val grams: Int, val tiers: List<Tier>, val reason: String) :
        Suggestion("$reason Suggest ${if (grams > 0) "+" else ""}$grams g carbs on ${tiers.joinToString(" and ") { it.label() }} days (${if (grams > 0) "+" else "−"}200 kcal).")
    data class Fatigue(val dropConditioning: Boolean) :
        Suggestion("Energy 2 or lower, or soreness 4 or higher, two weeks running: drop one conditioning session and check sleep and calories.")
    object SwitchToMaintain : Suggestion("Target weight reached. Switch to maintenance?")
    object Keep : Suggestion("On track. Keep it.")
    object NotYet : Suggestion("Two weeks of check-ins are needed before a suggestion.")
}

fun Tier.label() = when (this) {
    Tier.VERY_HIGH -> "Very high"; Tier.HIGH -> "High"; Tier.MODERATE -> "Moderate"; Tier.REST -> "Rest"
}

object CheckIn {
    const val STEP_GRAMS = 50
    val HARD_DAYS = listOf(Tier.VERY_HIGH, Tier.HIGH)
    val EASY_DAYS = listOf(Tier.MODERATE, Tier.REST)

    /** Cut: lose 1–2% over two weeks, from current weight. */
    fun cutBand(bw: Double): ClosedFloatingPointRange<Double> = (bw * 0.01)..(bw * 0.02)

    /** Maintain: within ±0.5% over two weeks. */
    fun maintainTolerance(bw: Double): Double = bw * 0.005

    /**
     * Suggestions for the newest check-in, in priority order. Compares this week's average with the
     * average two weeks earlier. Week 1 is never the "now" week of a comparison; the first comparison is W3 vs W1.
     */
    fun suggest(entries: List<CheckInEntry>, mode: GoalMode, targetWeight: Double, proteinFloor: Int?): List<Suggestion> {
        val byWeek = entries.filter { it.avgWeight != null }.associateBy { it.week }
        val latest = byWeek.keys.maxOrNull() ?: return listOf(Suggestion.NotYet)
        val now = byWeek.getValue(latest)
        val out = mutableListOf<Suggestion>()

        if (mode == GoalMode.CUT && now.avgWeight!! <= targetWeight) out += Suggestion.SwitchToMaintain
        if (proteinFloor != null && now.avgProtein != null && now.avgProtein < proteinFloor) out += Suggestion.FixProtein

        val before = byWeek[latest - 2]
        val fatigue = fatigue(entries, latest)
        if (before == null) {
            out += Suggestion.NotYet
            if (fatigue) out += Suggestion.Fatigue(true)
            return out
        }
        val change = now.avgWeight!! - before.avgWeight!!   // positive = gained
        val bw = now.avgWeight
        val carb: Suggestion? = when (mode) {
            GoalMode.CUT -> {
                val loss = -change; val band = cutBand(bw)
                when {
                    loss < band.start -> Suggestion.AdjustCarbs(-STEP_GRAMS, EASY_DAYS, "Losing slower than 0.5–1% a week.")
                    loss > band.endInclusive -> Suggestion.AdjustCarbs(+STEP_GRAMS, HARD_DAYS, "Losing faster than 0.5–1% a week.")
                    else -> null
                }
            }
            GoalMode.MAINTAIN -> {
                val tol = maintainTolerance(bw)
                when {
                    change > tol -> Suggestion.AdjustCarbs(-STEP_GRAMS, EASY_DAYS, "Weight up more than 0.5% over two weeks.")
                    change < -tol -> Suggestion.AdjustCarbs(+STEP_GRAMS, HARD_DAYS, "Weight down more than 0.5% over two weeks.")
                    else -> null
                }
            }
        }
        // Losing too fast plus fatigue: the +200 kcal suggestion comes first.
        if (carb != null) out += carb
        if (fatigue) out += Suggestion.Fatigue(true)
        if (carb == null && !fatigue && out.isEmpty()) out += Suggestion.Keep
        return out
    }

    /** Energy ≤ 2 or soreness ≥ 4 in both of the last two check-ins. */
    fun fatigue(entries: List<CheckInEntry>, latest: Int): Boolean {
        val a = entries.firstOrNull { it.week == latest } ?: return false
        val b = entries.firstOrNull { it.week == latest - 1 } ?: return false
        val lowE = { e: CheckInEntry -> (e.energy ?: 5) <= 2 }
        val sore = { e: CheckInEntry -> (e.soreness ?: 1) >= 4 }
        return (lowE(a) && lowE(b)) || (sore(a) && sore(b))
    }

    /** Linear trend over the last four weighed weeks → weeks until target, or null if not falling. */
    fun weeksToTarget(entries: List<CheckInEntry>, target: Double): Double? {
        val pts = entries.filter { it.avgWeight != null }.sortedBy { it.week }.takeLast(4)
        if (pts.size < 2) return null
        val n = pts.size
        val mx = pts.sumOf { it.week.toDouble() } / n
        val my = pts.sumOf { it.avgWeight!! } / n
        val sxx = pts.sumOf { (it.week - mx) * (it.week - mx) }
        if (sxx == 0.0) return null
        val slope = pts.sumOf { (it.week - mx) * (it.avgWeight!! - my) } / sxx   // kg per week
        if (slope >= 0) return null
        val last = pts.last()
        return (last.avgWeight!! - target) / -slope
    }
}
