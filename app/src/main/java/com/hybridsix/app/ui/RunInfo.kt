package com.hybridsix.app.ui

import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.isEased
import com.hybridsix.engine.DayDef
import com.hybridsix.engine.Running

/** Run guidance for a day: a title, the session text, and up to two stats (value, label). Works for both plan styles. */
data class RunInfo(val title: String, val text: String, val stats: List<Pair<String, String>>, val warmup: String = "", val band: IntRange? = null, val repKm: Double? = null, val hard: Boolean = false, val repSec: Int? = null)

/** "5 × 1000 m" / "6 × 800 m" → rep distance in km; null for time-based reps. */
fun repKmOf(text: String): Double? = Regex("\\d+\\s*[×x]\\s*(\\d+)\\s*m\\b").find(text)?.groupValues?.get(1)?.toDouble()?.div(1000.0)
/** "4 × 4 min" / "2 × 10 min" → rep length in seconds for time-based reps. */
fun repSecOf(text: String): Int? = Regex("\\d+\\s*[×x]\\s*(\\d+(?:\\.\\d+)?)\\s*min\\b").find(text)?.groupValues?.get(1)?.toDouble()?.times(60)?.toInt()

fun runInfo(s: Settings, def: DayDef, week: Int): RunInfo? {
    val run = def.run ?: return null
    val hr = s.effectiveMaxHr
    // Eased day: whatever was planned, run easy.
    if (run != "EASY" && run != "ZONE2" && s.isEased(s.start.plusWeeks((week - 1).toLong()).plusDays(def.day.ordinal.toLong()))) { val z = Running.zone2(hr); return RunInfo("Easy run instead (eased)", "30–40 min easy. Heart rate ${z.first}–${z.last}. The hard session isn't lost — it's traded for recovery.", listOf("${z.first}–${z.last}" to "bpm", "30–40" to "min")) }
    val cur = Running.parseTime(s.current5k) ?: 28 * 60
    val goal = Running.parseTime(s.goal5k) ?: 25 * 60
    val plan = s.plan
    if (plan.paces || def.runByWeek.isNotEmpty()) {
        val b = Running.bands(cur, hr)
        val session = def.runByWeek.getOrNull(week - 1) ?: ""
        return when (run) {
            "EASY" -> if (!plan.paces) { val z = Running.zone2(hr); RunInfo("Easy · $session", "Talking pace the whole way. Heart rate ${z.first}–${z.second}; run, walk, bike or cross-trainer — the minutes count.", listOf("${z.first}–${z.second}" to "bpm"), def.runWarmup) }
                else RunInfo("Easy run · $session", "Full sentences. 5 km pace + 80–110 s/km. If HR drifts over ${b.easyHrMax}, slow down or walk.",
                listOf(Running.paceRange(b.easyPace) to "easy pace", "< ${b.easyHrMax}" to "bpm"), def.runWarmup)
            else -> RunInfo("Hard run", session + ". Hit the target rep times; don't run rep 1 faster than target.", band = b.intervalPace, repKm = repKmOf(session), repSec = repSecOf(session), hard = true,
                stats = listOf(Running.paceRange(b.intervalPace) to "interval pace", "${b.intervalHr.first}–${b.intervalHr.last}" to "bpm by end of rep", Running.paceRange(b.thresholdPace) to "threshold pace", "${b.thresholdHr.first}–${b.thresholdHr.last}" to "threshold bpm"), warmup = def.runWarmup)
        }
    }
    val g = Running.progressionGroup(week); val z2 = Running.zone2(hr); val hard = Running.hardReps(hr)
    val pace = Running.formatTime(Running.weekPace(cur, goal, week))
    return when (run) {
        "ZONE2" -> RunInfo("Zone 2 · ${Running.ZONE2[g]}", "Heart rate ${z2.first}–${z2.last} bpm. Easy enough to talk in full sentences.", listOf("${z2.first}–${z2.last}" to "bpm", "easy" to "talk pace"))
        "VO2MAX" -> RunInfo("VO2 max · ${Running.VO2MAX[g]}", band = (Running.weekPace(cur, goal, week) - 8)..(Running.weekPace(cur, goal, week) + 8), repKm = repKmOf(Running.VO2MAX[g]), repSec = repSecOf(Running.VO2MAX[g]), hard = true, text = "Heart rate ${hard.first}–${hard.last} bpm on the hard reps. Suggested pace about $pace/km, adjust by heart rate.", stats = listOf("${hard.first}–${hard.last}" to "bpm hard reps", pace to "/km target"))
        else -> RunInfo("Intervals · ${Running.INTERVALS[g]}", band = (Running.weekPace(cur, goal, week) - 8)..(Running.weekPace(cur, goal, week) + 8), repKm = repKmOf(Running.INTERVALS[g]), repSec = repSecOf(Running.INTERVALS[g]), hard = true, text = "Heart rate ${hard.first}–${hard.last} bpm on the hard reps. Suggested pace about $pace/km, adjust by heart rate.", stats = listOf("${hard.first}–${hard.last}" to "bpm hard reps", pace to "/km target"))
    }
}
