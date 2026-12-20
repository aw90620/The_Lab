package com.hybridsix.app.ui

import com.hybridsix.app.data.Settings
import com.hybridsix.engine.DayDef
import com.hybridsix.engine.Running

/** Run guidance for a day: a title, the session text, and up to two stats (value, label). Works for both plan styles. */
data class RunInfo(val title: String, val text: String, val stats: List<Pair<String, String>>, val warmup: String = "")

fun runInfo(s: Settings, def: DayDef, week: Int): RunInfo? {
    val run = def.run ?: return null
    val hr = s.effectiveMaxHr
    val cur = Running.parseTime(s.current5k) ?: 28 * 60
    val goal = Running.parseTime(s.goal5k) ?: 25 * 60
    val plan = s.plan
    if (plan.paces || def.runByWeek.isNotEmpty()) {
        val b = Running.bands(cur, hr)
        val session = def.runByWeek.getOrNull(week - 1) ?: ""
        return when (run) {
            "EASY" -> RunInfo("Easy run · $session", "Full sentences. 5 km pace + 80–110 s/km. If HR drifts over ${b.easyHrMax}, slow down or walk.",
                listOf(Running.paceRange(b.easyPace) to "easy pace", "< ${b.easyHrMax}" to "bpm"), def.runWarmup)
            else -> RunInfo("Hard run", session + ". Hit the target rep times; don't run rep 1 faster than target.",
                listOf(Running.paceRange(b.intervalPace) to "interval pace", "${b.intervalHr.first}–${b.intervalHr.last}" to "bpm by end of rep", Running.paceRange(b.thresholdPace) to "threshold pace", "${b.thresholdHr.first}–${b.thresholdHr.last}" to "threshold bpm"), def.runWarmup)
        }
    }
    val g = Running.progressionGroup(week); val z2 = Running.zone2(hr); val hard = Running.hardReps(hr)
    val pace = Running.formatTime(Running.weekPace(cur, goal, week))
    return when (run) {
        "ZONE2" -> RunInfo("Zone 2 · ${Running.ZONE2[g]}", "Heart rate ${z2.first}–${z2.last} bpm. Easy enough to talk in full sentences.", listOf("${z2.first}–${z2.last}" to "bpm", "easy" to "talk pace"))
        "VO2MAX" -> RunInfo("VO2 max · ${Running.VO2MAX[g]}", "Heart rate ${hard.first}–${hard.last} bpm on the hard reps. Suggested pace about $pace/km, adjust by heart rate.", listOf("${hard.first}–${hard.last}" to "bpm hard reps", pace to "/km target"))
        else -> RunInfo("Intervals · ${Running.INTERVALS[g]}", "Heart rate ${hard.first}–${hard.last} bpm on the hard reps. Suggested pace about $pace/km, adjust by heart rate.", listOf("${hard.first}–${hard.last}" to "bpm hard reps", pace to "/km target"))
    }
}
