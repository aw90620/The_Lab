package com.hybridsix.app.ui

import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.exercises
import com.hybridsix.engine.*

/** One block of the day as shown in the numbered plan. */
data class Block(val kind: String, val title: String, val detail: String, val done: Boolean, val minutes: Int?)

/** The day's blocks in order, with a one-line detail each. Short on purpose: this is the glance view. */
/** "4:18 on|4:27 on||summary" → a short line for the cards. */
fun lapsLine(runLaps: String): String? { if (runLaps.isBlank()) return null; val parts = runLaps.split("||"); val reps = parts[0].split("|").filter { it.isNotBlank() }; return "Reps: " + reps.joinToString("  ") { val (p, v) = it.split(" "); p + (if (v == "on") " ✓" else if (v == "fast") " ↑" else " ↓") } }
fun lapsSummary(runLaps: String): String? = runLaps.split("||").getOrNull(1)?.takeIf { it.isNotBlank() }

fun dayBlocks(s: Settings, def: DayDef, week: Int, resolved: List<Plans.Resolved>, setsDone: Int, setsTotal: Int, sessionDone: Boolean, runLogged: Boolean, condLogged: Boolean, runLaps: String = "", runSwap: String = "", condSwap: String = "", date: java.time.LocalDate? = null): List<Block> {
    val core = dayBlocksCore(s, def, week, resolved, setsDone, setsTotal, sessionDone, runLogged, condLogged, runLaps, runSwap, condSwap)
    // Cardio add-on: easy minutes before and after a lifting day. Off on run days and rest days; the warm-up doubles as the first block.
    val isLift = s.exercises(def).any { it.lift != null } || core.any { it.kind == "lift" }
    if (!isLift || (s.cardioBefore <= 0 && s.cardioAfter <= 0)) return core
    val d = (date ?: java.time.LocalDate.now()).toString()
    val pre = if (s.cardioBefore > 0) listOf(Block("cardio-pre", "${s.cardioMode} · easy", "${s.cardioBefore} min Zone 2, warm-up pace · before the lift", "$d|pre" in s.cardioDone, s.cardioBefore)) else emptyList()
    val post = if (s.cardioAfter > 0) listOf(Block("cardio-post", "${s.cardioMode} · easy", "${s.cardioAfter} min Zone 2 · after the lift, fat-loss minutes", "$d|post" in s.cardioDone, s.cardioAfter)) else emptyList()
    val liftIdx = core.indexOfFirst { it.kind == "lift" }.let { if (it < 0) core.size - 1 else it }
    return core.take(liftIdx) + pre + core[liftIdx] + post + core.drop(liftIdx + 1)
}

private fun dayBlocksCore(s: Settings, def: DayDef, week: Int, resolved: List<Plans.Resolved>, setsDone: Int, setsTotal: Int, sessionDone: Boolean, runLogged: Boolean, condLogged: Boolean, runLaps: String, runSwap: String, condSwap: String): List<Block> {
    val plan = s.plan
    val order = def.order.ifEmpty { listOfNotNull(if (s.exercises(def).isNotEmpty()) "lift" else null, if (def.conditioning.isNotBlank()) "conditioning" else null, if (def.run != null) "run" else null, if (def.recovery.isNotEmpty()) "recovery" else null) }
    val active = resolved.filter { !it.skipped }
    val liftMin = (active.sumOf { it.sets } * 45 + active.sumOf { it.rest * (it.sets - 1).coerceAtLeast(0) }) / 60
    return order.mapNotNull { k ->
        when (k) {
            "run" -> runInfo(s, def, week)?.let { ri -> Block("run", if (runSwap == "Rest") "Rest · run skipped" else if (runSwap.isNotBlank()) runSwap else ri.title, if (runSwap == "Rest") "" else if (runSwap.isNotBlank()) swapLine(s, ri) else lapsLine(runLaps) ?: ri.stats.take(2).joinToString(" · ") { it.first + " " + it.second }, runLogged, null) }
            "lift" -> if (s.exercises(def).isEmpty()) null else {
                val isLift = active.any { it.targetKg != null }
                Block("lift", if (isLift) "Lift · ${def.title}" else if (def.day == Weekday.WED && plan.id == "fullbody") "Strides + mobility" else if ("+" in def.title) def.title.substringAfterLast("+").trim() else def.title, "${active.size} exercise${if (active.size == 1) "" else "s"} · $setsDone/$setsTotal sets" + (if (plan.deloadWeek == week) " · deload" else if (plan.testWeek == week) " · test week" else ""), sessionDone || (setsTotal > 0 && setsDone >= setsTotal), liftMin.takeIf { it > 0 })
            }
            "conditioning" -> def.conditioningFor(week).takeIf { it.isNotBlank() && it != "None." }?.let { c -> Block("conditioning", if (condSwap.isNotBlank()) "$condSwap · replacing the conditioning" else if (def.title == "Engine") "Engine" else if (def.athx) "ATHX" else if (def.order.size == 1) def.title else "Conditioning", c.take(90) + if (c.length > 90) "…" else "", condLogged, (if (def.order.size == 1) Regex("\\d+").find(def.duration)?.value?.toIntOrNull() else null) ?: if (def.title == "Engine") 55 else 12) }
            "finisher" -> def.finisherFor(week)?.let { f -> Block("finisher", "Finisher · ${def.finisher}", f, condLogged || f.startsWith("skip"), if (f.startsWith("skip")) null else Regex("\\d+").find(f)?.value?.toIntOrNull()?.takeIf { f.contains("min") }) }
            "recovery" -> Block("recovery", "Recovery", def.recovery.joinToString(" · ") { it[0] }, sessionDone, null)
            else -> null
        }
    }
}
