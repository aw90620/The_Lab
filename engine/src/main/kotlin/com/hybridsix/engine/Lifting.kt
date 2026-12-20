package com.hybridsix.engine

import kotlin.math.floor

/** A main lift's progression settings. Week is 1-based throughout. */
data class LiftConfig(val id: String, val start: Double, val increment: Double, val step: Double = 2.5)

object Lifting {
    /** Weekly target = start + (week − 1) × increment. */
    fun target(cfg: LiftConfig, week: Int, deloadWeek: Int? = null): Double {
        val t = cfg.start + (week - 1) * cfg.increment
        return if (deloadWeek == week) roundToStep(t * 0.9, cfg.step) else t
    }

    /** Thursday speed bench: pct (62.5%) of the week's bench target, rounded to 2.5 kg. */
    fun speedLoad(cfg: LiftConfig, week: Int, pct: Double, deloadWeek: Int? = null): Double =
        roundToStep(target(cfg, week, deloadWeek) * pct, 2.5)

    fun roundToStep(x: Double, step: Double): Double = floor(x / step + 0.5) * step

    /** Epley: load × (1 + reps ÷ 30). Pull-ups pass bodyweight + added load. */
    fun epley(load: Double, reps: Int): Double = load * (1 + reps / 30.0)

    /** Best completed set of a week → estimated 1RM, or null if none. */
    fun estimated1RM(sets: List<LoggedSet>, bodyweightForPullUp: Double? = null): Double? =
        sets.filter { it.done && it.reps >= 1 && it.kg != null }
            .maxOfOrNull { epley(it.kg!! + (bodyweightForPullUp ?: 0.0), it.reps) }

    /** Start load helper: 75% of Epley 1RM from a recent best set, rounded to the lift's step. */
    fun suggestedStart(load: Double, reps: Int, step: Double): Double = roundToStep(epley(load, reps) * 0.75, step)

    /** Missed-rep hint: any completed set last week below its target reps. */
    fun missedLastWeek(lastWeek: List<LoggedSet>, targetReps: Int): LoggedSet? =
        lastWeek.firstOrNull { it.done && it.reps < targetReps }

    fun percentChange(first: Double, last: Double): Double = (last / first - 1) * 100
}

data class LoggedSet(val kg: Double?, val reps: Int, val done: Boolean)
