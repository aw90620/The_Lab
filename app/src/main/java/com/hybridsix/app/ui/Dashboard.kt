package com.hybridsix.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.hybridsix.app.App
import com.hybridsix.app.Tab
import com.hybridsix.app.data.CheckInRow
import com.hybridsix.app.data.SessionLog
import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.today
import com.hybridsix.engine.Lifting
import com.hybridsix.engine.Weekday
import java.time.LocalDate

/* ---------- data helpers ---------- */

/** The weight series the dashboard and Progress share: the weight log (Log weight / scale) merged with Sunday check-ins, date → kg, oldest first. */
fun weightSeries(s: Settings, checkIns: List<CheckInRow>): List<Pair<LocalDate, Double>> {
    val m = HashMap<LocalDate, Double>()
    checkIns.forEach { c -> c.avgWeight.toDoubleOrNull()?.let { kg -> m[s.start.plusWeeks((c.week - 1).toLong()).plusDays(6)] = kg } }
    s.weights.forEach { (d, kg) -> runCatching { LocalDate.parse(d) }.getOrNull()?.let { m[it] = kg } }
    return m.entries.sortedBy { it.key }.map { it.key to it.value }
}

/** Latest weight and the change over the last week (kg/week), from whatever weights exist. */
fun weightTrend(series: List<Pair<LocalDate, Double>>): Pair<Double?, Double?> {
    val last = series.lastOrNull() ?: return null to null
    val weekAgo = series.lastOrNull { it.first <= last.first.minusDays(6) } ?: return last.second to null
    val days = java.time.temporal.ChronoUnit.DAYS.between(weekAgo.first, last.first).coerceAtLeast(1)
    return last.second to (last.second - weekAgo.second) * 7.0 / days
}

/* ---------- pieces ---------- */

@Composable
private fun Spark(values: List<Double?>, color: Color, modifier: Modifier = Modifier) {
    val pts = values.map { it }
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val xs = pts.filterNotNull(); if (xs.size < 2) return@Canvas
        val mn = xs.min(); val mx = xs.max(); val span = (mx - mn).takeIf { it > 0.0 } ?: 1.0
        val n = pts.size; val path = Path(); var started = false
        pts.forEachIndexed { i, v -> if (v == null) return@forEachIndexed
            val x = size.width * i / (n - 1).coerceAtLeast(1); val y = size.height - ((v - mn) / span).toFloat() * (size.height - 2f) - 1f
            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y) }
        drawPath(path, color, style = Stroke(width = 2f))
    }
}

@Composable
private fun Tile(value: String, label: String, color: Color, spark: List<Double?>, sparkColor: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(P.card).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(8.dp, 8.dp, 8.dp, 6.dp)) {
        Text(value, fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 22.sp, color = color)
        MonoText(label, size = 9, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(4.dp)); Spark(spark, sparkColor)
    }
}

/** Five tiles: readiness, sleep, weight, burn, steps — each with the last seven days. */
@Composable
fun GlanceStrip(s: Settings, checkIns: List<CheckInRow>, onOpen: (Tab) -> Unit) {
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()).toString() }
    val vit = days.map { s.daily[it] }
    val ready = if (s.hasReadiness()) readiness(s, null) else null
    val readyNow = ready?.score ?: vit.last()?.readiness
    val sleepNow = s.morning[days.last()]?.sleepH ?: (if (s.healthOn && s.healthAt > 0) s.healthSleepH else null) ?: vit.last()?.sleepH
    val series = weightSeries(s, checkIns); val (kg, perWeek) = weightTrend(series)
    val kgSpark = (6 downTo 0).map { d -> val day = today.minusDays(d.toLong()); series.lastOrNull { it.first <= day }?.second }
    val burn = s.burnToday()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Tile(readyNow?.toString() ?: "–", if (ready != null) ready.label.uppercase() else "READY", if ((readyNow ?: 0) >= 75) P.ok else if ((readyNow ?: 0) >= 55) P.warn else if (readyNow == null) P.mute else P.acc, vit.map { it?.readiness?.toDouble() }, P.ok, Modifier.weight(1f)) { onOpen(Tab.PROG) }
        Tile(sleepNow?.let { "%.1f".format(it) } ?: "–", "SLEEP H", P.ink, vit.map { it?.sleepH }, P.run, Modifier.weight(1f)) { onOpen(Tab.PROG) }
        Tile(kg?.let { "%.1f".format(it) } ?: "–", if (perWeek != null) "KG ${if (perWeek >= 0) "▲" else "▼"}${"%.1f".format(kotlin.math.abs(perWeek))}" else "KG", P.ink, kgSpark, P.acc, Modifier.weight(1f)) { onOpen(Tab.PROG) }
        Tile(burn?.first?.let { "%,d".format(it) } ?: "–", "BURNED", if (burn?.first != null) P.acc else P.mute, vit.map { it?.kcal?.toDouble() }, P.acc, Modifier.weight(1f)) { onOpen(Tab.FUEL) }
        Tile(burn?.third?.let { if (it >= 1000) "%.1fk".format(it / 1000.0) else "$it" } ?: "–", "STEPS", if (burn?.third != null) P.ink else P.mute, vit.map { it?.steps?.toDouble() }, P.mute, Modifier.weight(1f)) { onOpen(Tab.FUEL) }
    }
}

/** This week as seven dots: trained, missed, today, ahead; rest days dimmed. */
@Composable
fun WeekStrip(s: Settings, sessions: List<SessionLog>, week: Int, streak: Int) {
    val plan = s.plan; val t = s.today(); val today = LocalDate.now()
    val trainDays = plan.days.filter { it.tier != com.hybridsix.engine.Tier.REST }.map { it.day }
    val done = sessions.filter { it.week == week && it.done }.map { it.day }.toSet()
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Weekday.values().forEach { d ->
            val date = s.start.plusWeeks((week - 1).toLong()).plusDays(d.ordinal.toLong())
            val isTrain = d in trainDays; val isDone = d.name in done; val isToday = date == today; val past = date.isBefore(today)
            val col = when { isDone -> P.ok; isTrain && past -> P.warn; else -> P.inset }
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(col.copy(alpha = if (!isTrain && !isDone) 0.5f else 1f)).then(if (isToday) Modifier.border(2.dp, P.acc, RoundedCornerShape(4.dp)) else Modifier))
        }
        MonoText("${done.size}/${trainDays.size}" + (if (streak > 1) " · $streak-WK" else ""), size = 10, modifier = Modifier.padding(start = 4.dp))
    }
}

/** One line that says what to do with today, with the ease-off action attached when it matters. */
@Composable
fun Verdict(s: Settings, ready: com.hybridsix.engine.Readiness.Score?, eased: Boolean) {
    val app = App.instance; val d = LocalDate.now().toString()
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ready != null) { Pill(if (eased) "EASED TODAY" else "READINESS ${ready.score} · ${ready.label.uppercase()}", if (eased) P.run else if (ready.score >= 75) P.ok else if (ready.score >= 55) P.warn else P.acc); Spacer(Modifier.width(8.dp)) }
        MonoText(when { eased -> "One set fewer per accessory; hard run becomes easy."; ready == null -> "No readiness yet — morning check or the watch."; else -> ready.advice }, color = P.ink, size = 11, modifier = Modifier.weight(1f))
        if (ready != null && (ready.score < 55 || eased)) Btn(if (eased) "Undo" else "Ease off", small = true, primary = !eased) { app.save { it.copy(easeDays = if (eased) it.easeDays - d else it.easeDays + d) } }
    }
}

/** Yesterday in one line with Share. */
@Composable
fun YesterdayCard(s: Settings, sessions: List<SessionLog>, sets: List<com.hybridsix.app.data.SetLog>) {
    val y = LocalDate.now().minusDays(1); val t = s.today(y); if (!t.started || t.complete) return
    val def = s.plan.day(t.day); val ses = sessions.firstOrNull { it.week == t.week && it.day == t.day.name } ?: return
    val daySets = sets.filter { it.week == t.week && it.day == t.day.name && it.done && !it.isWarmup }
    if (!ses.done && daySets.isEmpty() && !ses.runLogged() && ses.watch.isBlank()) return
    val w = com.hybridsix.engine.Watch.parse(ses.watch)
    val line = listOfNotNull(
        if (ses.runSwap.isNotBlank() && ses.runSwap != "Rest") ses.runSwap else if (def.run != null && ses.runLogged()) "Run" else null,
        w?.let { "${it.minutes} min" } ?: ses.runA.takeIf { it.isNotBlank() }?.let { "$it min" },
        w?.hr?.let { "$it bpm" } ?: ses.runHr.takeIf { it.isNotBlank() }?.let { "$it bpm" },
        w?.kcal?.let { "$it kcal" },
        if (daySets.isNotEmpty()) "${daySets.size} sets" else null,
    ).joinToString(" · ").ifBlank { def.title }
    val ctx = LocalContext.current
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { MonoText("YESTERDAY · ${t.day.name}", size = 10); Note(line, color = P.ink, size = 14) }
            Btn("Share", small = true) { runCatching { shareSummary(ctx, s, def.title, t.week, summarise(s, daySets, emptyList(), def, null, w, ses, t.week), y) } }
        }
    }
}

/** Quick actions: pull the watch, morning check, log weight, share yesterday. */
@Composable
fun QuickActions(s: Settings, onMorning: () -> Unit, onShare: (() -> Unit)?) {
    val app = App.instance; val ctx = LocalContext.current
    var weighing by remember { mutableStateOf(false) }; var kg by remember { mutableStateOf("") }
    @Composable fun Action(icon: String, label: String, modifier: Modifier, onClick: () -> Unit) {
        Column(modifier.clip(RoundedCornerShape(12.dp)).background(P.card).clickable(onClick = onClick).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, fontSize = 18.sp, color = P.ink); MonoText(label, size = 9, modifier = Modifier.padding(top = 4.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.healthOn) Box(Modifier.weight(1f)) { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.card).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { AsyncBtn("⌚ Pull", small = true) { val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { refreshHealth(ctx) }; if (n > 0) "$n pulled" else null }; MonoText("WATCH", size = 9, modifier = Modifier.padding(top = 2.dp)) } }
        else Box(Modifier.weight(1f)) { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.card).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { ConnectHealthButton(s, "⌚ Connect", primary = false); MonoText("WATCH", size = 9, modifier = Modifier.padding(top = 2.dp)) } }
        Action("☼", "MORNING", Modifier.weight(1f), onMorning)
        Action("⚖", "LOG WEIGHT", Modifier.weight(1f)) { weighing = true }
        Action("↗", "SHARE", Modifier.weight(1f)) { onShare?.invoke() }
    }
    if (weighing) Card {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Labeled("Weight today (kg)", Modifier.weight(1f)) { Field(kg, { kg = it }, decimal = true, placeholder = "%.1f".format(s.bodyweight)) }
            Btn("Save", primary = true, small = true) { kg.toDoubleOrNull()?.let { v -> app.save { it.copy(weights = it.weights + (LocalDate.now().toString() to v)) }; weighing = false; kg = "" } }
            Btn("Cancel", small = true) { weighing = false }
        }
    }
}

/** Bodyweight goal with ETA from the trend, and this week's main-lift targets. */
@Composable
fun GoalCard(s: Settings, checkIns: List<CheckInRow>, week: Int) {
    val series = weightSeries(s, checkIns); val (kg, perWeek) = weightTrend(series)
    val start = series.firstOrNull()?.second ?: s.bodyweight; val target = s.targetWeight; val cur = kg ?: s.bodyweight
    val frac = if (start != target) ((start - cur) / (start - target)).coerceIn(0.0, 1.0) else 1.0
    val eta = if (perWeek != null && perWeek < -0.05 && cur > target) LocalDate.now().plusDays(((cur - target) / -perWeek * 7).toLong()) else null
    val lifts = s.plan.lifts.take(3).map { l -> l.id.uppercase() to Lifting.target(s.liftConfig(l.id), week, s.deloadWeek) }
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MonoText("BODYWEIGHT ${"%.0f".format(start)} → ${"%.0f".format(target)} KG", size = 10)
            MonoText("%.1f".format(cur) + (eta?.let { " · ETA ${it.format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))}" } ?: if (cur <= target) " · THERE" else ""), color = P.ink, size = 10)
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(P.inset)) { Box(Modifier.fillMaxWidth(frac.toFloat()).fillMaxHeight().background(P.acc)) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            MonoText("WEEK $week TARGETS", size = 10)
            MonoText(lifts.joinToString(" · ") { "${it.first} ${s.dk(it.second)}" }, color = P.ink, size = 10)
        }
    }
}
