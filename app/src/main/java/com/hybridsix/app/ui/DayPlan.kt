package com.hybridsix.app.ui

import com.hybridsix.app.data.Settings
import com.hybridsix.engine.*

/** One block of the day as shown in the numbered plan. */
data class Block(val kind: String, val title: String, val detail: String, val done: Boolean, val minutes: Int?)

/** The day's blocks in order, with a one-line detail each. Short on purpose: this is the glance view. */
fun dayBlocks(s: Settings, def: DayDef, week: Int, resolved: List<Plans.Resolved>, setsDone: Int, setsTotal: Int, sessionDone: Boolean, runLogged: Boolean, condLogged: Boolean): List<Block> {
    val plan = s.plan
    val order = def.order.ifEmpty { listOfNotNull(if (def.exercises.isNotEmpty()) "lift" else null, if (def.conditioning.isNotBlank()) "conditioning" else null, if (def.run != null) "run" else null, if (def.recovery.isNotEmpty()) "recovery" else null) }
    val active = resolved.filter { !it.skipped }
    val liftMin = (active.sumOf { it.sets } * 45 + active.sumOf { it.rest * (it.sets - 1).coerceAtLeast(0) }) / 60
    return order.mapNotNull { k ->
        when (k) {
            "run" -> runInfo(s, def, week)?.let { ri -> Block("run", ri.title, ri.stats.take(2).joinToString(" · ") { it.first + " " + it.second }, runLogged, null) }
            "lift" -> if (def.exercises.isEmpty()) null else {
                val isLift = active.any { it.targetKg != null }
                Block("lift", if (isLift) "Lift · ${def.title}" else if (def.day == Weekday.WED && plan.id == "fullbody") "Strides + mobility" else if ("+" in def.title) def.title.substringAfterLast("+").trim() else def.title, "${active.size} exercises · $setsDone/$setsTotal sets" + (if (plan.deloadWeek == week) " · deload" else if (plan.testWeek == week) " · test week" else ""), sessionDone || (setsTotal > 0 && setsDone >= setsTotal), liftMin.takeIf { it > 0 })
            }
            "conditioning" -> def.conditioningFor(week).takeIf { it.isNotBlank() && it != "None." }?.let { c -> Block("conditioning", if (def.title == "Engine") "Engine" else if (def.athx) "ATHX" else "Conditioning", c.take(90) + if (c.length > 90) "…" else "", condLogged, if (def.title == "Engine") 55 else 12) }
            "finisher" -> def.finisherFor(week)?.let { f -> Block("finisher", "Finisher · ${def.finisher}", f, condLogged || f.startsWith("skip"), if (f.startsWith("skip")) null else Regex("\\d+").find(f)?.value?.toIntOrNull()?.takeIf { f.contains("min") }) }
            "recovery" -> Block("recovery", "Recovery", def.recovery.joinToString(" · ") { it[0] }, sessionDone, null)
            else -> null
        }
    }
}
