package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.Tab
import com.hybridsix.app.data.*
import com.hybridsix.engine.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Home: today's workout, its rest periods, today's calories and today's run. */
@Composable
fun TodayScreen(s: Settings, onOpen: (Tab) -> Unit, onStartWorkout: (week: Int, day: Weekday) -> Unit) {
    val app = App.instance; val dao = app.db.dao()
    val plan = s.plan
    val today = remember(s.startDate) { s.today() }
    val week = today.week; val day = today.day
    val def = plan.day(day)
    val dateStr = LocalDate.now().toString()
    val sets by dao.sets(plan.id, s.cycle, week, day.name).collectAsStateWithLifecycle(emptyList())
    val sessions by dao.sessions(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val checkIns by dao.allCheckIns().collectAsStateWithLifecycle(emptyList())
    val entries by dao.entries(dateStr).collectAsStateWithLifecycle(emptyList())
    val session = sessions.firstOrNull { it.week == week && it.day == day.name }
    val cfgs = s.liftConfigs
    val resolved = def.exercises.map { Plans.resolve(plan, it, week, cfgs, s.deloadWeek) }
    val active = resolved.filter { !it.skipped }
    val totalSets = active.sumOf { it.sets }; val doneSets = sets.count { it.done }
    val restTotal = resolved.sumOf { it.rest * (it.sets - 1).coerceAtLeast(0) }
    val estMin = (totalSets * 45 + restTotal) / 60 + (if (def.conditioningFor(week).isNotBlank() && def.conditioningLog) 12 else 0) + (if (def.finisherFor(week) != null && !def.finisherFor(week)!!.startsWith("skip")) 10 else 0)
    val bw = effectiveBodyweight(s, checkIns); val cfg = s.nutrition
    val tier = s.weekTiers[day] ?: def.tier
    val target = Nutrition.daily(bw, tier, cfg, s.adjust); val eaten = entries.total()
    val meals = Meals.plan(target, rest = tier == Tier.REST)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Column { H1("Today", size = 30); MonoText(plan.name, size = 11) }
            Column(horizontalAlignment = Alignment.End) {
                MonoText(LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d MMM")), color = P.ink, size = 12)
                MonoText(when { !today.started -> "Starts ${s.start.format(DateTimeFormatter.ofPattern("d MMM"))}"; today.complete -> "Cycle complete"; else -> "Week $week of ${plan.weeks}" }, size = 11)
            }
        }

        // This week
        val weekDone = sessions.count { it.week == week && it.done }
        val planned = plan.days.count { it.day != Weekday.SUN }
        val streak = (1 until week).reversed().takeWhile { w -> sessions.count { it.week == w && it.done } >= planned - 1 }.size
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("$weekDone/$planned", "sessions this week", Modifier.weight(1f))
            Stat("$streak", if (streak == 1) "full week in a row" else "full weeks in a row", Modifier.weight(1f), if (streak > 0) P.ok else P.ink)
        }

        // Workout hero
        Card(accent = if (day == Weekday.SUN) P.ok else P.acc) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    MonoText("TODAY'S SESSION", size = 11)
                    H1(def.title, size = 36)
                    Note(def.subtitle, size = 14)
                }
                Pill(def.tag, when (def.load) { "HARD" -> P.acc; "MODERATE" -> P.warn; else -> P.ok })
            }
            if (day == Weekday.SUN) {
                Spacer(Modifier.height(8.dp)); Note("Stretch, walk, mobility, sleep. Tick them off in Train. Tonight: Sunday check-in in Progress.", color = P.ink, size = 14)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Recovery checklist", primary = true, small = true) { onOpen(Tab.TRAIN) }; Btn("Check-in", small = true) { onOpen(Tab.PROG) } }
            } else {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("${active.size}", "exercises", Modifier.weight(1f))
                    Stat("$doneSets/$totalSets", "sets", Modifier.weight(1f))
                    Stat("~$estMin", "min", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                if (def.duration.isNotBlank()) { Spacer(Modifier.height(6.dp)); MonoText(def.duration + (if (plan.deloadWeek == week) " · DELOAD WEEK" else if (plan.testWeek == week) " · TEST WEEK" else ""), size = 11) }
                resolved.forEachIndexed { i, r ->
                    val e = def.exercises[i]
                    if (r.skipped) return@forEachIndexed
                    val d = sets.count { it.exerciseId == e.id && it.done }
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(if (d >= r.sets) P.ok else if (d > 0) P.warn else P.line))
                        Spacer(Modifier.width(10.dp))
                        Note(r.name, color = P.ink, size = 14, )
                        Spacer(Modifier.weight(1f))
                        MonoText((r.targetKg?.let { (if (e.lift == "pu") "+" else "") + it.kg() + " kg · " } ?: "") + "${r.sets}×${r.reps} · rest ${Running.formatTime(r.rest)}", size = 11)
                    }
                }
                val cond = def.conditioningFor(week)
                if (cond.isNotBlank() && cond != "None.") { Spacer(Modifier.height(6.dp)); Note(if (def.exercises.isEmpty()) cond else "Then: $cond", size = 13) }
                def.finisherFor(week)?.let { f -> Spacer(Modifier.height(6.dp)); Note("Finisher · ${def.finisher}: $f", color = if (f.startsWith("skip")) P.mute else P.ink, size = 13) }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (session?.done == true) Btn("Session done ✓", on = true, small = true) { onOpen(Tab.TRAIN) }
                    else Btn(if (doneSets > 0) "Continue workout" else "Start workout", primary = true, small = true) { onStartWorkout(week, day) }
                    Btn("Full session", small = true) { onOpen(Tab.TRAIN) }
                }
            }
        }

        // Fuel
        Card(accent = P.warn) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column { MonoText("TODAY'S FUEL · ${tier.label().uppercase()} DAY", size = 11); Row(verticalAlignment = Alignment.Bottom) { Text("${target.kcal}", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, color = P.ink, lineHeight = 44.sp); Spacer(Modifier.width(6.dp)); MonoText("kcal", color = P.ink, size = 13) } }
                Column(horizontalAlignment = Alignment.End) { MonoText("${eaten.kcal} eaten", color = P.ink, size = 13); MonoText("${(target.kcal - eaten.kcal).coerceAtLeast(0)} to go", size = 11) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Macro("Protein", eaten.protein, target.protein, P.acc, Modifier.weight(1f))
                Macro("Carbs", eaten.carbs, target.carbs, P.run, Modifier.weight(1f))
                Macro("Fat", eaten.fat, target.fat, P.warn, Modifier.weight(1f))
            }
            val next = nextMeal(meals)
            if (next != null) { Spacer(Modifier.height(8.dp)); Note("Next: ${next.name} at ${next.time} — P ${next.macros.protein} · C ${next.macros.carbs} · F ${next.macros.fat}", color = P.ink, size = 13) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Log food", primary = true, small = true) { onOpen(Tab.FUEL) }; Btn("Meal plan", small = true) { onOpen(Tab.FUEL) } }
        }

        // Run
        Card(accent = P.run) {
            MonoText("TODAY'S RUN", size = 11)
            val ri = runInfo(s, def, week)
            if (ri == null) { H3("No run today", size = 22); val cond = def.conditioningFor(week); Note(if (cond.isNotBlank() && cond != "None." && def.exercises.isNotEmpty()) "Engine instead: $cond" else if (cond.isNotBlank() && cond != "None.") cond else "Recovery for the legs.", size = 13) }
            else {
                H3(ri.title, size = 22)
                Note(ri.text, size = 13)
                ri.stats.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { (v, l) -> Stat(v, l, Modifier.weight(1f), P.run) } } }
                if (ri.warmup.isNotBlank()) { Spacer(Modifier.height(6.dp)); Note(ri.warmup, size = 12) }
                Spacer(Modifier.height(8.dp))
                val sess = session ?: SessionLog(SessionLog.id(plan.id, s.cycle, week, day.name), s.cycle, week, day.name, plan = plan.id)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Labeled(if (def.run == "ZONE2" || def.run == "EASY") "Min" else "Reps / times", Modifier.weight(1.2f)) { Field(sess.runA, { v -> app.io { dao.upsert(sess.copy(runA = v)) } }, placeholder = if (def.run == "ZONE2" || def.run == "EASY") "min" else "e.g. 4:10 ×5", decimal = def.run == "ZONE2" || def.run == "EASY") }
                    Labeled("km", Modifier.weight(0.8f)) { Field(sess.runDistance, { v -> app.io { dao.upsert(sess.copy(runDistance = v)) } }, decimal = true, center = true) }
                    Labeled("Avg HR", Modifier.weight(0.8f)) { Field(sess.runHr, { v -> app.io { dao.upsert(sess.copy(runHr = v)) } }, numeric = true, center = true) }
                }
                if (sess.runA.isNotBlank() || sess.runDistance.isNotBlank()) { Spacer(Modifier.height(6.dp)); MonoText("Logged ✓", color = P.ok, size = 11) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun nextMeal(meals: List<Meal>): Meal? {
    val now = java.time.LocalTime.now()
    return meals.firstOrNull { runCatching { java.time.LocalTime.parse(it.time) }.getOrNull()?.isAfter(now) == true }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = P.ink) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(P.inset).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(value, fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = color, lineHeight = 26.sp)
        MonoText(label.uppercase(), size = 10)
    }
}

@Composable
private fun Macro(label: String, v: Int, t: Int, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { MonoText(label, color = P.ink, size = 11); MonoText("$v/$t", size = 11) }
        Box(Modifier.fillMaxWidth().height(6.dp).padding(top = 2.dp).clip(RoundedCornerShape(3.dp)).background(P.inset)) { Box(Modifier.fillMaxWidth(if (t == 0) 0f else (v.toFloat() / t).coerceIn(0f, 1f)).fillMaxHeight().background(color)) }
    }
}
