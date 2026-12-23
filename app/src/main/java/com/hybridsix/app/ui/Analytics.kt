package com.hybridsix.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.SessionLog
import com.hybridsix.app.data.SetLog
import com.hybridsix.app.data.Settings
import com.hybridsix.engine.Lifting
import com.hybridsix.engine.Plans
import com.hybridsix.engine.Running
import com.hybridsix.engine.Weekday
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Strength standards (adult men, e1RM ÷ bodyweight): novice, intermediate, advanced, elite. */
private val STD = mapOf("sq" to listOf(1.25, 1.75, 2.25, 2.75), "bp" to listOf(1.0, 1.25, 1.5, 2.0), "dl" to listOf(1.5, 2.0, 2.5, 3.0), "ohp" to listOf(0.6, 0.8, 1.0, 1.3))
private val STD_LABEL = listOf("novice", "intermediate", "advanced", "elite")

private class Pal(val inset: Color, val warn: Color, val acc: Color, val ok: Color)
@Composable private fun pal() = Pal(P.inset, P.warn, P.acc, P.ok)
private fun heat(p: Pal, v: Double, mx: Double): Color { if (v <= 0) return p.inset; val f = (v / mx).coerceAtMost(1.0); return if (f < 0.34) p.warn else if (f < 0.67) p.acc else p.ok }

private fun SetLog.date(s: Settings): LocalDate = if (ts > 0) Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate() else s.start.plusDays(((week - 1) * 7 + Weekday.valueOf(day).ordinal).toLong())

/**
 * Body map, consistency heatmap, PR timeline, relative strength, volume trend and run pace.
 * Everything comes from the logged sets and sessions of the current plan; nothing needs a wearable.
 */
@Composable
fun AnalyticsSection(s: Settings, sets: List<SetLog>, sessions: List<SessionLog>, bw: Double, thisWeek: Int) {
    val done = sets.filter { it.done && !it.exerciseId.startsWith("wu:") }
    if (done.isEmpty()) return
    val plan = s.plan; val bm = Plans.bodyMap; val pp = pal()
    H2("Analytics", modifier = Modifier.padding(top = 22.dp), key = "analytics")

    // 1. Body map — this week's sets per muscle, secondary muscles count half.
    val counts = HashMap<String, Double>()
    done.filter { it.week == thisWeek }.forEach { log -> s.guide(log.exerciseId)?.muscles?.take(3)?.forEachIndexed { i, m -> val k = bm.key(m); counts[k] = (counts[k] ?: 0.0) + if (i == 0) 1.0 else 0.5 } }
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Body map · this week"); MonoText("SETS PER MUSCLE", size = 10) }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BodyFigure(counts, bm.front, Modifier.width(72.dp).height(158.dp)); BodyFigure(counts, bm.back, Modifier.width(72.dp).height(158.dp))
            Column(Modifier.weight(1f)) {
                val rows = counts.entries.sortedByDescending { it.value }.take(9)
                if (rows.isEmpty()) Note("Nothing logged this week yet.", size = 12)
                rows.forEach { (m, n) -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) { MonoText(m.uppercase(), size = 10); MonoText("${Math.round(n)}", color = P.ink, size = 11) } }
            }
        }
        run {
            val gm = mapOf("legs" to listOf("quads", "hamstrings", "glutes", "adductors", "calves"), "push" to listOf("chest", "shoulders", "triceps"), "pull" to listOf("lats", "upper back", "biceps", "traps", "forearms", "lower back"))
            val g = gm.mapValues { (_, ms) -> Math.round(ms.sumOf { counts[it] ?: 0.0 }).toInt() }
            val low = g.filter { it.value < 6 }.keys.toList(); val hi = g.maxByOrNull { it.value }
            val dayLeft = 6 - LocalDate.now().dayOfWeek.ordinal.coerceAtMost(6)
            if (counts.isNotEmpty() && hi != null) SoWhat(when {
                low.isNotEmpty() && dayLeft > 1 -> "${hi.key.replaceFirstChar { it.uppercase() }} is getting the work (${hi.value} sets); ${low.joinToString(" and ")} ${if (low.size > 1) "are" else "is"} under 6 so far with $dayLeft days left — the plan's later sessions cover it."
                low.isNotEmpty() -> "${low.joinToString(" and ")} finished the week under 6 sets: maintenance only. If that's not the plan's doing, add a day for it."
                else -> "Every muscle group is in the 6+ zone this week — balanced. Green (12+) is where size comes from."
            }, if (low.isEmpty()) P.ok else null)
        }
        Note("Amber under 6, orange 6–11, green 12+ hard sets. Secondary muscles count half.", size = 11)
    }

    // 2. Consistency — 16 weeks, one cell a day.
    val days = HashMap<LocalDate, Int>()
    done.forEach { val d = it.date(s); days[d] = (days[d] ?: 0) + 1 }
    sessions.filter { it.done || it.runA.isNotBlank() || it.runDistance.isNotBlank() || it.condTime.isNotBlank() }.forEach { ses -> val d = s.start.plusDays(((ses.week - 1) * 7 + Weekday.valueOf(ses.day).ordinal).toLong()); days[d] = maxOf(days[d] ?: 0, 1) }
    val today = LocalDate.now(); val end = today.plusDays((6 - today.dayOfWeek.ordinal).toLong()); val start = end.minusDays(16L * 7 - 1)
    val active = days.keys.count { !it.isBefore(start) }
    val plannedDone = run { var pl = 0; var dn = 0; val tw = thisWeek; for (w in maxOf(1, tw - 3)..tw) plan.days.filter { it.tier != com.hybridsix.engine.Tier.REST }.forEach { d -> val dd = s.start.plusDays(((w - 1) * 7 + d.day.ordinal).toLong()); if (dd.isAfter(today)) return@forEach; pl++; if (sessions.any { it.week == w && it.day == d.day.name && it.done } || done.any { it.week == w && it.day == d.day.name }) dn++ }; dn to pl }
    var streak = 0; run { var d = today; if ((days[d] ?: 0) == 0) d = d.minusDays(1); while ((days[d] ?: 0) > 0 && streak < 400) { streak++; d = d.minusDays(1) } }
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Showing up · 16 weeks"); MonoText("${plannedDone.first} / ${plannedDone.second} PLANNED", size = 10) }
        val inset = P.inset
        Canvas(Modifier.fillMaxWidth().height(92.dp).padding(top = 8.dp)) {
            val cols = 16; val gap = 3.dp.toPx(); val cw = (size.width - gap * (cols - 1)) / cols; val ch = (size.height - gap * 6) / 7
            for (c in 0 until cols) for (r in 0 until 7) { val d = start.plusDays((c * 7 + r).toLong()); val n = days[d] ?: 0; drawRoundRect(if (n > 0) heat(pp, n.toDouble(), 20.0) else inset, Offset(c * (cw + gap), r * (ch + gap)), Size(cw, ch), CornerRadius(2.dp.toPx())) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) { MonoText("EACH SQUARE IS A DAY · FILLED = TRAINED", size = 10); if (streak > 0) MonoText("$streak-day streak", color = P.ink, size = 11) }
        val (dn, pl) = plannedDone; val missed = pl - dn
        if (pl > 0) SoWhat(when { dn >= pl -> "Every planned session in the last ${minOf(4, thisWeek)} weeks done. The plan only works because of this."; dn.toDouble() / pl >= 0.8 -> "$missed planned session${if (missed == 1) "" else "s"} missed in the last few weeks — fine. Under 80% is where progress stalls."; else -> "$missed of $pl planned sessions missed. The loads assume you did them; if life is in the way, ease off rather than skip." }, if (dn.toDouble() / pl >= 0.8) P.ok else P.warn)
    }

    // 3. PR timeline — each time a main lift's e1RM beat everything before it.
    val mainIds = plan.lifts.map { it.id }.toSet() + "dl2"
    val best = HashMap<String, Double>()
    data class Pr(val ex: String, val e1: Double, val prev: Double?, val date: LocalDate, val kg: String, val reps: String)
    val events = ArrayList<Pr>()
    done.filter { it.exerciseId in mainIds && it.kg.d() != null && (it.reps.i() ?: 0) >= 1 }.sortedWith(compareBy({ it.ts }, { it.week })).forEach { log ->
        val ex = if (log.exerciseId == "dl2") "dl" else log.exerciseId
        val e1 = Lifting.epley(log.kg.d()!! + (if (ex == "pu") bw else 0.0), log.reps.i()!!)
        if (e1 > (best[ex] ?: 0.0) + 0.01) { events += Pr(ex, e1, best[ex], log.date(s), log.kg, log.reps); best[ex] = e1 }
    }
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("PR timeline"); MonoText("${events.size} PRS", size = 10) }
        if (events.isNotEmpty()) {
            val cutoff = LocalDate.now().minusDays(14); val rec14 = events.count { !it.date.isBefore(cutoff) }
            val byLift = events.groupBy { it.ex }; val gains = byLift.map { (ex, es) -> ex to (if (es.size >= 2) (es.last().e1 / es.first().e1 - 1) * 100 else 0.0) }.sortedByDescending { it.second }
            fun nm(id: String) = plan.lifts.firstOrNull { it.id == id }?.name ?: id
            val stale = byLift.filter { it.value.last().date.isBefore(LocalDate.now().minusDays(21)) }.keys.map { nm(it) }
            SoWhat(if (rec14 > 0) "$rec14 PR${if (rec14 == 1) "" else "s"} in the last two weeks; ${nm(gains[0].first)} is moving fastest (+${Math.round(gains[0].second)}% since you started)." + (if (stale.isNotEmpty()) " ${stale.joinToString(", ")} ${if (stale.size > 1) "haven't" else "hasn't"} moved in 3 weeks." else "") else "No PRs in two weeks. That's normal on a cut or a deload; if neither, check sleep and the check-in.")
        }
        events.takeLast(8).reversed().forEach { ev ->
            val name = plan.lifts.firstOrNull { it.id == ev.ex }?.name ?: ev.ex
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column { Note(name, color = P.ink, size = 14); MonoText("${ev.date.format(DateTimeFormatter.ofPattern("d MMM"))} · ${s.dkStr(ev.kg)} ${s.units} × ${ev.reps}", size = 10) }
                Column(horizontalAlignment = Alignment.End) { H3(s.dk(ev.e1), size = 18); MonoText(ev.prev?.let { "+" + s.dk(ev.e1 - it) } ?: "first", size = 10) }
            }
        }
    }

    // 4. Relative strength on the big four.
    val rel = listOf("sq", "bp", "dl", "ohp").filter { best[it] != null }
    if (rel.isNotEmpty()) Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Relative strength"); MonoText("E1RM ÷ ${bw.kg()} KG", size = 10) }
        rel.forEach { id ->
            val ratio = best[id]!! / bw; val bands = STD[id]!!; var lvl = 0; bands.forEachIndexed { i, b -> if (ratio >= b) lvl = i + 1 }; val next = bands[minOf(lvl, 3)]
            val name = plan.lifts.firstOrNull { it.id == id }?.name ?: id
            Column(Modifier.padding(vertical = 5.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Note(name, color = P.ink, size = 14); MonoText("%.2f× · %s".format(ratio, if (lvl == 0) "below novice" else STD_LABEL[lvl - 1]), color = P.ink, size = 11) }
                Box(Modifier.fillMaxWidth().height(8.dp).padding(top = 2.dp).clip(RoundedCornerShape(4.dp)).background(P.inset)) { Box(Modifier.fillMaxWidth((ratio / next).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(if (lvl >= 3) P.ok else if (lvl >= 1) P.acc else P.warn)) }
                MonoText(if (lvl < 4) "next: ${STD_LABEL[lvl]} at ${s.dk(next * bw)} ${s.units}" else "elite", size = 10)
            }
        }
        run {
            data class R(val id: String, val lvl: Int, val prog: Double, val ratio: Double)
            val rs = rel.map { id -> val ratio = best[id]!! / bw; val bands = STD[id]!!; var lvl = 0; bands.forEachIndexed { i, b -> if (ratio >= b) lvl = i + 1 }; R(id, lvl, ratio / bands[minOf(lvl, 3)], ratio) }
            val weakest = rs.sortedWith(compareBy({ it.lvl }, { it.prog })).firstOrNull(); val strongest = rs.sortedWith(compareByDescending<R> { it.lvl }.thenByDescending { it.prog }).firstOrNull()
            fun nm(id: String) = plan.lifts.firstOrNull { it.id == id }?.name ?: id
            if (rs.size >= 2 && weakest != null && strongest != null && weakest.id != strongest.id) SoWhat("${nm(weakest.id)} is the lift furthest behind for your bodyweight (${"%.2f".format(weakest.ratio)}×); ${nm(strongest.id)} is your best. At ${s.targetWeight.kg()} kg every ratio rises by itself — losing weight is strength gained here.")
        }
        Note("Bands are common strength standards for adult men by bodyweight. Rough guide, not a verdict.", size = 11)
    }

    // 5. Volume trend — sets per group, last 8 weeks, stacked.
    val groups = linkedMapOf("legs" to listOf("quads", "hamstrings", "glutes", "adductors", "calves"), "push" to listOf("chest", "shoulders", "triceps"), "pull" to listOf("lats", "upper back", "biceps", "traps", "forearms"), "core" to listOf("core", "lower back"))
    val gcol = mapOf("legs" to P.acc, "push" to P.run, "pull" to P.ok, "core" to P.warn)
    val weeks = (maxOf(1, thisWeek - 7)..thisWeek).toList()
    val per = weeks.map { w -> val c = linkedMapOf("legs" to 0, "push" to 0, "pull" to 0, "core" to 0); done.filter { it.week == w }.forEach { log -> val m = s.guide(log.exerciseId)?.muscles?.firstOrNull()?.let { bm.key(it) }; groups.entries.firstOrNull { m in it.value }?.let { c[it.key] = c[it.key]!! + 1 } }; c }
    val mx = maxOf(1, per.maxOf { it.values.sum() })
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Volume · 8 weeks"); MonoText("HARD SETS", size = 10) }
        Row(Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            per.forEachIndexed { i, c -> Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                listOf("legs", "push", "pull", "core").forEach { k -> val f = c[k]!!.toFloat() / mx; if (f > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(f / (1f)).background(gcol[k]!!)) }
            } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { weeks.forEach { w -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MonoText(if (w == thisWeek) "now" else "W$w", size = 9) } } }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { groups.keys.forEach { k -> MonoText("■ $k", color = gcol[k]!!, size = 10) } }
        run {
            val tot = per.map { it.values.sum() }; val now = tot.last(); val prev = tot.dropLast(1).filter { it > 0 }
            val avg = if (prev.isEmpty()) null else prev.average(); val d = avg?.let { Math.round((now / it - 1) * 100).toInt() }
            val dayLeft = 6 - LocalDate.now().dayOfWeek.ordinal.coerceAtMost(6)
            SoWhat(when {
                avg == null -> "$now hard sets so far this week. After a few weeks this line will tell you whether volume is climbing or slipping."
                d != null && d < -25 && dayLeft > 1 -> "$now sets so far, ${-d}% under your usual week with $dayLeft days to go — on track if the rest of the week happens."
                d != null && d < -25 -> "This week finished ${-d}% under your usual ($now vs ~${Math.round(avg)} sets). A deload is fine; a missed week isn't."
                d != null && d > 25 -> "$now sets, $d% over your usual. Watch the training-load ratio — more isn't better past 1.3."
                else -> "$now sets this week, in line with your usual ${Math.round(avg)}. Steady volume is what the loads are built on."
            })
        }
    }

    // 6. Run pace by week, from logged runs with a distance.
    data class R(val w: Int, val pace: Double, val hard: Boolean)
    val runs = sessions.mapNotNull { ses -> val dist = ses.runDistance.d(); val secs = if (ses.runA.contains(":")) Running.parseTime(ses.runA)?.toDouble() else ses.runA.d()?.let { it * 60 }; if (dist != null && dist > 0 && secs != null && secs > 0) R(ses.week, secs / dist, Regex("interval|tempo|threshold|hard|rep", RegexOption.IGNORE_CASE).containsMatchIn(plan.day(Weekday.valueOf(ses.day)).run ?: "")) else null }
    if (runs.size >= 2) Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Run pace · by week"); MonoText("MIN / KM · HIGHER = FASTER", size = 10) }
        val wks = runs.map { it.w }.distinct().sorted().takeLast(8)
        fun pace(w: Int, hard: Boolean) = runs.filter { it.w == w && it.hard == hard }.map { it.pace }.takeIf { it.isNotEmpty() }?.average()
        val lo = runs.minOf { it.pace } - 10; val hi = runs.maxOf { it.pace } + 10
        val run = P.run; val acc = P.acc
        Canvas(Modifier.fillMaxWidth().height(90.dp).padding(top = 6.dp)) {
            fun x(i: Int) = 10f + i / maxOf(1, wks.size - 1).toFloat() * (size.width - 20f)
            fun y(v: Double) = (8 + (v - lo) / (hi - lo) * (size.height - 20)).toFloat()
            listOf(false to run, true to acc).forEach { (hard, col) -> val pts = wks.mapIndexedNotNull { i, w -> pace(w, hard)?.let { Offset(x(i), y(it)) } }; for (i in 1 until pts.size) drawLine(col, pts[i - 1], pts[i], 3.dp.toPx(), cap = StrokeCap.Round); pts.forEach { drawCircle(col, 3.5.dp.toPx(), it) } }
        }
        fun fmt(v: Double?) = v?.let { "${(it / 60).toInt()}:${"%02d".format(Math.round(it % 60))}" } ?: "–"
        val lastE = wks.reversed().firstNotNullOfOrNull { pace(it, false) }; val lastH = wks.reversed().firstNotNullOfOrNull { pace(it, true) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { MonoText("■ easy ${fmt(lastE)}", color = P.run, size = 10); MonoText("■ hard ${fmt(lastH)}", color = P.acc, size = 10) }
        run {
            val firstE = wks.firstNotNullOfOrNull { pace(it, false) }
            val easyFast = Running.parseTime(s.current5k)?.let { Running.bands(it, s.effectiveMaxHr).easyPace.first }
            var s1 = ""
            if (lastE != null && firstE != null && wks.size >= 2) { val d = Math.round(firstE - lastE).toInt(); s1 = if (d > 5) "Easy runs are $d s/km faster than ${wks.size} weeks ago at the same effort — the aerobic base is building." else if (d < -5) "Easy runs have slowed ${-d} s/km — fatigue, heat or hills; not a problem unless the hard reps slow too." else "Easy pace is flat — expected; easy runs are meant to be easy." }
            if (lastE != null && easyFast != null && lastE < easyFast - 15) s1 += " Your easy pace (${fmt(lastE)}) is faster than the easy band (${fmt(easyFast.toDouble())}+): slow down, it's costing the hard days."
            SoWhat(s1)
        }
    }
}

/** One side of the body map: silhouette plus muscle ellipses shaded by this week's sets. */
@Composable
private fun BodyFigure(counts: Map<String, Double>, regions: Map<String, List<List<Double>>>, modifier: Modifier) {
    val inset = P.inset; val pp = pal()
    Canvas(modifier) {
        val sc = minOf(size.width / 100f, size.height / 220f)
        Plans.bodyMap.body.forEach { (x, y, w, h, r) -> drawRoundRect(inset, Offset(x.toFloat() * sc, y.toFloat() * sc), Size(w.toFloat() * sc, h.toFloat() * sc), CornerRadius(r.toFloat() * sc)) }
        regions.forEach { (m, els) -> val n = counts[m] ?: 0.0; els.forEach { e -> val (cx, cy, rx, ry) = e; drawOval(heat(pp, n, 12.0).copy(alpha = if (n > 0) (0.4 + 0.6 * (n / 12.0).coerceAtMost(1.0)).toFloat() else 0.35f), Offset(((cx - rx) * sc).toFloat(), ((cy - ry) * sc).toFloat()), Size((2 * rx * sc).toFloat(), (2 * ry * sc).toFloat())) } }
    }
}
