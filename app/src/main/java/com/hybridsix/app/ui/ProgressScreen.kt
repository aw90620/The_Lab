package com.hybridsix.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.data.*
import com.hybridsix.engine.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val RM_LIFTS = listOf("sq" to listOf("sq"), "bp" to listOf("bp"), "dl" to listOf("dl", "dl2"), "pu" to listOf("pu"), "ohp" to listOf("ohp"))

/** Absolute week number across cycles, for the check-in comparison. */
fun absWeek(cycle: Int, week: Int) = (cycle - 1) * 6 + week

fun CheckInRow.toEntry() = CheckInEntry(absWeek(cycle, week), avgWeight.d(), avgSleep.d(), energy.i(), soreness.i(), avgProtein.d()?.let { roundHalfUp(it) }, best)

@Composable
fun ProgressScreen(s: Settings) {
    val app = App.instance; val dao = app.db.dao()
    val plan = s.plan
    val sessions by dao.sessions(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val allSets by dao.allSets(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val allCheckIns by dao.allCheckIns().collectAsStateWithLifecycle(emptyList())
    val weekStart0 = s.start
    val weekEntries by dao.entriesBetween(weekStart0.toString(), weekStart0.plusDays(41).toString()).collectAsStateWithLifecycle(emptyList())
    val checkIns = allCheckIns.filter { it.cycle == s.cycle && it.plan == plan.id }
    val bw = effectiveBodyweight(s, allCheckIns)
    val cfg = s.nutrition
    val floor = Nutrition.proteinFloor(bw, cfg)
    val entries = allCheckIns.map { it.toEntry() }.sortedBy { it.week }
    val suggestions = CheckIn.suggest(entries, s.goalMode, s.targetWeight, floor)
    val latestRow = checkIns.filter { it.avgWeight.d() != null }.maxByOrNull { it.week }
    var openLift by remember { mutableStateOf<String?>(null) }

    SectionColumn(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp)) {
        if (allSets.none { it.done } && checkIns.isEmpty()) Card(accent = P.mute) { H3("Nothing here yet"); Note("After your first session the calendar fills in; after the first Sunday check-in the bodyweight and expenditure cards appear; lift charts start once a main lift is logged.", size = 13) }
        HistorySection(s, sessions, allSets)
        GarminCard(s)
        PhotosSection(s, latestRow?.avgWeight?.d())


        AnalyticsSection(s, allSets, sessions, bw, s.today().week.coerceIn(1, 6))
        H2("Estimated 1RM (kg)", modifier = Modifier.padding(top = 22.dp), key = "estimated-1rm-kg")
        Card {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row { Cell("Lift", 150, head = true); (1..6).forEach { Cell("W$it", 58, head = true) }; Cell("Change", 70, head = true) }
                    val liftChanges = ArrayList<Pair<String, Double?>>()
                    (plan.lifts.map { it.id to (if (it.id == "dl") listOf("dl", "dl2") else listOf(it.id)) }).forEach { (k, ids) ->
                        val vals = (1..6).map { w ->
                            val logged = allSets.filter { it.week == w && it.exerciseId in ids }.map { LoggedSet(it.kg.d(), it.reps.i() ?: 0, it.done) }
                            Lifting.estimated1RM(logged, if (k == "pu") bw else null)
                        }
                        val present = vals.filterNotNull()
                        val ch = if (present.size >= 2 && present.first() != present.last()) Lifting.percentChange(present.first(), present.last()) else null
                        liftChanges += (if (k == "pu") "Pull-up" else plan.lift(k).name) to (if (present.size >= 2) Lifting.percentChange(present.first(), present.last()) else null)
                        Divider()
                        Row(Modifier.clickable { openLift = if (openLift == k) null else k }, verticalAlignment = Alignment.CenterVertically) {
                            Cell((if (openLift == k) "▾ " else "▸ ") + (if (k == "pu") "Pull-up (bw + added)" else plan.lift(k).name), 150)
                            vals.forEach { v -> Box(Modifier.width(58.dp).padding(4.dp)) { MonoText(v?.let { "%.1f".format(it) } ?: "", color = P.ink, size = 13) } }
                            Box(Modifier.width(70.dp).padding(4.dp)) { MonoText(ch?.let { (if (it > 0) "+" else "") + "%.1f%%".format(it) } ?: "", color = if (ch == null) P.mute else if (ch > 0) P.ok else P.acc, size = 14, weight = FontWeight.Medium) }
                        }
                    }
                }
            }
            run {
                val rows = liftChanges.filter { it.second != null }.map { it.first to it.second!! }.sortedByDescending { it.second }
                val up = rows.filter { it.second > 0.5 }; val flat = rows.filter { it.second <= 0.5 }
                if (rows.isNotEmpty()) SoWhat(if (flat.isEmpty()) "Every tracked lift is up: ${up.first().first} fastest at +${"%.1f".format(up.first().second)}%, ${up.last().first} slowest at +${"%.1f".format(up.last().second)}%. On a cut that is the whole point." else "${up.joinToString(", ") { it.first }} up; ${flat.joinToString(", ") { it.first }} flat. A flat lift on a cut is normal; two flat weeks on a lift means repeat the load, don't add.", if (flat.isEmpty()) P.ok else null)
            }
            Note("Best completed set each week, Epley: load × (1 + reps ÷ 30). Tap a lift for its chart.", size = 12)
        }
        openLift?.let { k ->
            val ids = if (k == "dl") listOf("dl", "dl2") else listOf(k)
            val rm = (1..6).map { w -> Lifting.estimated1RM(allSets.filter { it.week == w && it.exerciseId in ids }.map { LoggedSet(it.kg.d(), it.reps.i() ?: 0, it.done) }, if (k == "pu") bw else null) }
            val vol = (1..6).map { w -> allSets.filter { it.week == w && it.exerciseId in ids && it.done }.sumOf { (it.kg.d() ?: 0.0) * (it.reps.i() ?: 0) } }
            val target = (1..6).map { w -> plan.target(s.liftConfig(k), w, s.deloadWeek) }
            Card(accent = P.acc) {
                H3(plan.lift(k).name, size = 20)
                Spacer(Modifier.height(6.dp)); MonoText("ESTIMATED 1RM (DOTS) VS TARGET LOAD (DASHED), KG", size = 10)
                LiftChart(rm, target)
                Spacer(Modifier.height(10.dp)); MonoText("VOLUME PER WEEK, KG LIFTED", size = 10)
                val mx = vol.maxOrNull()?.takeIf { it > 0 } ?: 1.0
                Row(Modifier.fillMaxWidth().height(70.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    vol.forEachIndexed { i, v -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { MonoText(if (v > 0) "${roundHalfUp(v)}" else "", size = 9); Box(Modifier.fillMaxWidth().height((56 * v / mx).dp.coerceAtLeast(if (v > 0) 3.dp else 0.dp)).clip(RoundedCornerShape(3.dp)).background(P.run)); MonoText("W${i + 1}", size = 9) } }
                }
            }
        }

        H2("Bodyweight", modifier = Modifier.padding(top = 22.dp), key = "bodyweight")
        Card {
            val pts = allCheckIns.mapNotNull { r -> r.avgWeight.d()?.let { absWeek(r.cycle, r.week) to it } }.sortedBy { it.first }
            if (pts.size < 1) Note("Enter a Sunday check-in to start the chart.")
            else {
                val weeks = CheckIn.weeksToTarget(entries, s.targetWeight)
                val projected = weeks?.let { w -> latestRow?.let { s.start.plusDays(((it.week - 1) * 7 + 6).toLong() + Math.round(w * 7)) } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KV("${pts.last().second.kg()}", "Latest avg (kg)", P.ink, Modifier.weight(1f))
                    KV("${s.targetWeight.kg()}", "Target (kg)", P.acc, Modifier.weight(1f))
                    KV(projected?.format(DateTimeFormatter.ofPattern("d MMM")) ?: "–", "Projected", P.run, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                BodyweightChart(pts, s.targetWeight, s.cycle)
                if (pts.size >= 2) run {
                    val a = pts[pts.size - 2].second; val b = pts.last().second; val wk = (pts.last().first - pts[pts.size - 2].first).coerceAtLeast(1)
                    val rate = (a - b) / wk / a * 100; val cut = s.goalMode == GoalMode.CUT
                    SoWhat(if (cut) when { rate in 0.5..1.1 -> "Losing ${"%.1f".format(rate)}% a week — the 0.5–1% band where strength holds. Nothing to change."; rate > 1.1 -> "Losing ${"%.1f".format(rate)}% a week, faster than 1% — that's muscle too. The Suggestion will add carbs; take it."; rate > 0 -> "Losing ${"%.1f".format(rate)}% a week, under the 0.5% floor. Two weeks of this and the check-in will trim carbs."; else -> "Weight went up ${"%.1f".format(-rate)}% this week. One week is noise (water, salt, a big Saturday); two in a row isn't." } else if (kotlin.math.abs(rate) <= 0.3) "Holding steady — exactly what Maintain should look like." else "Moving ${"%.1f".format(kotlin.math.abs(rate))}% a week on Maintain; the Expenditure card will nudge calories if it keeps up.", if (cut && rate in 0.5..1.1) P.ok else null)
                }
                Note(if (weeks != null) "Trend over the last ${minOf(4, pts.size)} check-ins reaches ${s.targetWeight.kg()} kg in about ${"%.0f".format(weeks)} weeks." else if (pts.size < 2) "Two check-ins are needed for a projection." else "Weight is not trending down yet.", size = 12)
            }
        }

        HealthCard(s, checkIns.maxByOrNull { it.week }?.soreness?.i())

        // Expenditure from the scale and the food log (MacroFactor-style), and a target intake for the chosen rate.
        run {
            val logs = (1..6).mapNotNull { w ->
                val ws = s.start.plusWeeks((w - 1).toLong()); val we = ws.plusDays(6)
                val days = weekEntries.filter { it.date >= ws.toString() && it.date <= we.toString() }.groupBy { it.date }
                val bwW = checkIns.firstOrNull { it.week == w }?.avgWeight?.d() ?: return@mapNotNull null
                val kcal = days.values.map { d -> d.sumOf { 4 * (it.protein + it.carbs) * it.servings + 9 * it.fat * it.servings } }
                Adapt.WeekLog(w, bwW, if (kcal.isEmpty()) 0.0 else kcal.average(), kcal.size)
            }
            val t = Adapt.tdee(logs)
            if (t != null) H2("Expenditure", modifier = Modifier.padding(top = 22.dp), key = "expenditure")
            if (t != null) Card {
                if (t == null) Note("Needs two consecutive weeks with a Sunday weigh-in and at least four logged days each. Then the app works out what you actually burn and sets calories from it.", size = 13)
                else {
                    val rate = if (s.goalMode == GoalMode.CUT) 0.75 else 0.0
                    val want = Adapt.intakeFor(t.kcal, bw, rate)
                    val planAvg = Nutrition.weeklyAverage(Nutrition.week(bw, cfg, s.weekTiers, s.adjust)).kcal
                    val delta = Adapt.carbDelta(planAvg, want)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KV("${t.kcal}", "Burn / day (est.)", P.ink, Modifier.weight(1f)); KV("$want", if (rate > 0) "Eat / day for −${rate}%/wk" else "Eat / day to hold", P.acc, Modifier.weight(1f)); KV("$planAvg", "Plan avg now", P.run, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Note("From ${t.weeksUsed} week${if (t.weeksUsed > 1) "s" else ""} of weigh-ins against what you logged. " + if (kotlin.math.abs(delta) < 15) "The plan is already within ${kotlin.math.abs(want - planAvg)} kcal — leave it." else "The plan is ${if (delta < 0) "high" else "low"} by about ${kotlin.math.abs(want - planAvg)} kcal/day.", size = 12)
                    if (kotlin.math.abs(delta) >= 15) { Spacer(Modifier.height(6.dp)); Btn("Apply ${if (delta > 0) "+" else ""}$delta g carbs every day", primary = true, small = true) { app.save { it.copy(carbAdjust = CarbAdjust(it.carbAdjust).plus(Tier.values().toList(), delta).byTier) } } }
                }
            }
        }

        // Training load and the acute:chronic ratio.
        run {
            val loads = (1..6).map { w ->
                var l = 0.0
                Weekday.values().forEach { d -> val def = plan.day(d); val ses = sessions.firstOrNull { it.week == w && it.day == d.name }
                    if (ses?.runLogged() == true) { val secs = Running.parseTime(ses.runA)?.let { x -> if (ses.runA.contains(":")) x else null } ?: (ses.runA.d()?.let { (it * 60).toInt() }) ?: (Regex("\\d+").find(def.duration)?.value?.toIntOrNull() ?: 40) * 60; l += Adapt.runLoad(secs / 60.0, def.run) }
                    l += Adapt.liftLoad(allSets.count { it.week == w && it.day == d.name && it.done && !it.exerciseId.startsWith("wu:") }) }
                l
            }
            val cur = s.today().week.coerceIn(1, 6)
            val upTo = loads.take(cur); val ratio = Adapt.acwr(upTo.filter { it > 0 }.ifEmpty { upTo })
            if (upTo.any { it > 0 }) {
                H2("Training load", modifier = Modifier.padding(top = 22.dp), key = "training-load")
                Card {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KV("${upTo.last().toInt()}", "This week", P.ink, Modifier.weight(1f))
                        KV(ratio?.let { "%.2f".format(it) } ?: "–", "Acute : chronic", if (ratio == null) P.mute else if (ratio in 0.8..1.3) P.ok else if (ratio <= 1.5) P.warn else P.acc, Modifier.weight(1f))
                        KV(ratio?.let { Adapt.acwrLabel(it) } ?: "needs 2 weeks", "", P.mute, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                        val mx = loads.max().coerceAtLeast(1.0)
                        loads.forEachIndexed { i, l -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.fillMaxWidth().height((4 + 50 * l / mx).dp).clip(RoundedCornerShape(3.dp)).background(if (i + 1 == cur) P.acc else if (i + 1 < cur) P.run else P.inset)); MonoText("W${i + 1}", size = 10) } }
                    }
                    Note("Load = run minutes × intensity + 1.5 per lifted set.", size = 12)
                    SoWhat(when { ratio == null -> "Two weeks of logging and this becomes a yes/no on whether you are ramping too fast."; ratio > 1.5 -> "This week is ${Math.round((ratio - 1) * 100)}% above your recent average. That is the zone where niggles turn into injuries — do not add anything this week."; ratio > 1.3 -> "This week is ${Math.round((ratio - 1) * 100)}% above your recent average: a spike. Fine once; keep next week level."; ratio < 0.8 -> "This week is ${Math.round((1 - ratio) * 100)}% below your recent average — a deload or missed sessions. Either way, don't jump straight back to full load."; else -> "Load is rising at a rate your body has already absorbed (${"%.2f".format(ratio)}). This is the sweet spot; the plan is doing its job." }, when { ratio == null -> null; ratio > 1.3 -> P.warn; ratio < 0.8 -> null; else -> P.ok })
                }
            }
        }

        H2("Weekly check-in", modifier = Modifier.padding(top = 22.dp), key = "weekly-check-in")
        Note("Fill in every Sunday: the week's average morning weight (3–4 weigh-ins), sleep, energy and soreness. Average protein fills in from the food log.")
        val todayWeek = s.today().week
        var openWeeks by remember { mutableStateOf(setOf(todayWeek)) }
        (1..todayWeek.coerceIn(1, 6)).forEach { w ->
            val row = checkIns.firstOrNull { it.week == w } ?: CheckInRow(CheckInRow.id(plan.id, s.cycle, w), s.cycle, w, plan = plan.id)
            if (w !in openWeeks) {
                Card { Row(Modifier.fillMaxWidth().clickable { openWeeks = openWeeks + w }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { H3("W$w", size = 18); MonoText(if (row.avgWeight.isNotBlank()) "${row.avgWeight} kg · sleep ${row.avgSleep.ifBlank { "–" }} h · energy ${row.energy.ifBlank { "–" }} · soreness ${row.soreness.ifBlank { "–" }}" else "not filled in · tap", size = 11) } }
                return@forEach
            }
            val n = Weekday.values().take(6).count { d -> sessions.any { it.week == w && it.day == d.name && it.done } }
            val ws = s.start.plusDays(((w - 1) * 7).toLong()); val we = ws.plusDays(6)
            val days = weekEntries.filter { it.date >= ws.toString() && it.date <= we.toString() }.groupBy { it.date }
            val avgP = if (days.isEmpty()) null else days.values.map { it.total().protein }.average()
            fun save(f: (CheckInRow) -> CheckInRow) = app.io { dao.upsert(f(row)) }
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    H3("W$w"); MonoText("$n/6 sessions · ${ws.format(DateTimeFormatter.ofPattern("d MMM"))}–${we.format(DateTimeFormatter.ofPattern("d MMM"))}", size = 12)
                }
                // Quick check-in: everything the phone already knows, one tap. Edit the boxes below if you'd rather.
                if (row.avgWeight.isBlank() && w == todayWeek) {
                    val qw = s.healthWeight ?: s.bodyweight; val qs = s.healthSleepAvg ?: s.healthSleepH
                    Spacer(Modifier.height(8.dp))
                    Btn("Quick check-in: ${qw.kg()} kg · sleep ${qs?.let { "%.1f h".format(it) } ?: "–"} · energy 3 · soreness 2" + (avgP?.let { " · protein %.0f g".format(it) } ?: ""), primary = true, small = true) {
                        save { it.copy(avgWeight = qw.kg(), avgSleep = qs?.let { x -> "%.1f".format(x) } ?: it.avgSleep, energy = it.energy.ifBlank { "3" }, soreness = it.soreness.ifBlank { "2" }, avgProtein = it.avgProtein.ifBlank { avgP?.let { x -> "%.0f".format(x) } ?: "" }) }
                    }
                    Note(if (s.healthWeight != null) "Weight from Health Connect." else "Weight is your setup value — type this week's average if it differs.", size = 11)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Labeled("Avg bodyweight (kg)", Modifier.weight(1f)) { Field(row.avgWeight, { v -> save { it.copy(avgWeight = v) } }, decimal = true) }
                    Labeled("Avg sleep (h)", Modifier.weight(1f)) { Field(row.avgSleep, { v -> save { it.copy(avgSleep = v) } }, decimal = true) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Labeled("Energy 1–5", Modifier.weight(1f)) { Field(row.energy, { v -> save { it.copy(energy = v) } }, numeric = true) }
                    Labeled("Soreness 1–5", Modifier.weight(1f)) { Field(row.soreness, { v -> save { it.copy(soreness = v) } }, numeric = true) }
                    Labeled("Avg protein (g)", Modifier.weight(1f)) { Field(row.avgProtein, { v -> save { it.copy(avgProtein = v) } }, numeric = true, placeholder = avgP?.let { "%.0f".format(it) } ?: "") }
                }
                if (avgP != null && row.avgProtein.isBlank()) Note("From the food log: ${"%.0f".format(avgP)} g a day over ${days.size} logged day${if (days.size == 1) "" else "s"}. Tap Use to fill it in.", size = 12)
                if (avgP != null && row.avgProtein.isBlank()) { Spacer(Modifier.height(4.dp)); Btn("Use ${"%.0f".format(avgP)} g", small = true) { save { it.copy(avgProtein = "%.0f".format(avgP)) } } }
                Spacer(Modifier.height(8.dp)); Labeled("Best performance") { Field(row.best, { v -> save { it.copy(best = v) } }, mono = false) }
                if (row.applied.isNotBlank()) { Spacer(Modifier.height(6.dp)); MonoText("Applied: ${row.applied}", color = P.ok, size = 11) }
            }
        }

        // Suggestion — only when there is one to make.
        if (suggestions.any { !it.text.contains("needed before") }) Card {
            H3("Suggestion", size = 18)
            if (latestRow != null) MonoText("Based on W${latestRow.week}" + (entries.firstOrNull { it.week == absWeek(s.cycle, latestRow.week) - 2 }?.let { " vs two weeks earlier" } ?: ""), size = 11)
            suggestions.forEach { sg ->
                Spacer(Modifier.height(8.dp))
                Note(sg.text, color = P.ink, size = 14)
                when (sg) {
                    is Suggestion.AdjustCarbs -> if (latestRow != null && !latestRow.applied.contains("carbs")) {
                        Spacer(Modifier.height(6.dp))
                        Btn("Apply ${if (sg.grams > 0) "+" else ""}${sg.grams} g carbs", primary = true, small = true) {
                            app.save { it.copy(carbAdjust = CarbAdjust(it.carbAdjust).plus(sg.tiers, sg.grams).byTier) }
                            app.io { dao.upsert(latestRow.copy(applied = (latestRow.applied + " ${if (sg.grams > 0) "+" else ""}${sg.grams} g carbs on ${sg.tiers.joinToString("/") { it.short() }}").trim())) }
                        }
                    }
                    is Suggestion.SwitchToMaintain -> if (s.goalMode == GoalMode.CUT) {
                        Spacer(Modifier.height(6.dp))
                        Btn("Switch to maintain", primary = true, small = true) {
                            app.save { it.copy(goalMode = GoalMode.MAINTAIN, carbAdjust = emptyMap()) }
                            if (latestRow != null) app.io { dao.upsert(latestRow.copy(applied = (latestRow.applied + " switched to maintain").trim())) }
                        }
                    }
                    else -> {}
                }
            }
            if (s.carbAdjust.values.any { it != 0 }) {
                Spacer(Modifier.height(8.dp))
                Note("In force: " + s.carbAdjust.filter { it.value != 0 }.entries.joinToString(", ") { "${it.key.label()} ${if (it.value > 0) "+" else ""}${it.value} g" }, size = 12)
                Spacer(Modifier.height(4.dp)); Btn("Clear adjustments", small = true) { app.save { it.copy(carbAdjust = emptyMap()) } }
            }
        }


        Running.parseTime(s.current5k)?.let { t5 ->
        H2("Race predictor", modifier = Modifier.padding(top = 22.dp), key = "race-predictor")
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Predict.races(t5).forEach { r -> KV(Running.formatTime(r.seconds), r.name, if (r.name == "5 km") P.ink else P.run, Modifier.weight(1f)) } }
                Note("From your ${s.current5k} 5 k. Riegel's formula assumes the endurance is there; add 2–4% if your long runs are under an hour.", size = 12)
            }
        }
        if (s.today().week >= 5 || s.today().complete) {
        H2("Next cycle", modifier = Modifier.padding(top = 22.dp), key = "next-cycle")
        Card {
            Note("Cycle ${s.cycle} started ${s.start.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}. Start next cycle sets each lift's start load to its last completed Week 6 load (or keeps the current start if none was logged), moves the start date on 6 weeks and keeps every log.")
            var arm by remember { mutableStateOf(false) }
            Spacer(Modifier.height(8.dp))
            Btn(if (arm) "Tap again to start cycle ${s.cycle + 1}" else "Start next cycle", primary = arm, small = true) {
                if (!arm) { arm = true; return@Btn }
                val newLifts = s.lifts.toMutableMap()
                plan.lifts.forEach { l ->
                    val ids = if (l.id == "dl") listOf("dl", "dl2") else listOf(l.id)
                    val best = allSets.filter { it.week == 6 && it.exerciseId in ids && it.done }.mapNotNull { it.kg.d() }.maxOrNull()
                    val cur = s.lifts[l.id] ?: LiftSetting(l.start, l.increment)
                    if (best != null) newLifts[l.id] = cur.copy(start = best)
                }
                app.save { it.copy(cycle = it.cycle + 1, startDate = it.start.plusDays(42).toString(), lifts = newLifts, deloadWeek = null) }
                arm = false
            }
        }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BodyweightChart(pts: List<Pair<Int, Double>>, target: Double, cycle: Int) {
    val ink = P.ink; val acc = P.acc; val line = P.line; val run = P.run
    val minW = pts.first().first; val maxW = maxOf(pts.last().first, minW + 5)
    val lo = minOf(target, pts.minOf { it.second }) - 1; val hi = maxOf(target, pts.maxOf { it.second }) + 1
    var sel by remember { mutableStateOf(-1) }
    val reveal by androidx.compose.animation.core.animateFloatAsState(1f, androidx.compose.animation.core.tween(900), label = "bw")
    val sm = Adapt.smooth(pts.map { it.second })
    Box {
    Canvas(Modifier.fillMaxWidth().height(150.dp).pointerInput(pts) { detectTapGestures { o -> val padL = 36f; val i = pts.indices.minByOrNull { kotlin.math.abs(padL + (pts[it].first - minW).toFloat() / (maxW - minW) * (size.width - padL - 8f) - o.x) } ?: -1; sel = if (sel == i) -1 else i } }) {
        val w = size.width; val h = size.height; val padL = 36f; val padB = 18f
        fun x(wk: Int) = padL + (wk - minW).toFloat() / (maxW - minW) * (w - padL - 8f)
        fun y(kg: Double) = ((hi - kg) / (hi - lo)).toFloat() * (h - padB)
        drawLine(line, Offset(padL, 0f), Offset(padL, h - padB), 2f)
        drawLine(line, Offset(padL, h - padB), Offset(w, h - padB), 2f)
        drawLine(acc, Offset(padL, y(target)), Offset(w, y(target)), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
        // Area under the smoothed trend, faded — gives the line weight.
        val path = smoothPath(pts.map { Offset(x(it.first), y(sm[pts.indexOf(it)])) })
        val fill = androidx.compose.ui.graphics.Path().apply { addPath(path); lineTo(x(pts.last().first), h - padB); lineTo(x(pts.first().first), h - padB); close() }
        drawPath(fill, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(acc.copy(alpha = 0.35f), acc.copy(alpha = 0f)), endY = h - padB))
        for (i in 1 until pts.size) drawLine(run.copy(alpha = 0.6f), Offset(x(pts[i - 1].first), y(pts[i - 1].second)), Offset(x(pts[i].first), y(pts[i].second)), 3f, cap = StrokeCap.Round)
        drawPath(path, acc, style = androidx.compose.ui.graphics.drawscope.Stroke(5f, cap = StrokeCap.Round))
        pts.forEachIndexed { i, it -> drawCircle(if (i == sel) acc else ink, if (i == sel) 10f else 7f, Offset(x(it.first), y(it.second))) }
        for (wk in minW..maxW) drawCircle(line, 3f, Offset(x(wk), h - padB))
    }
    if (sel >= 0) Box(Modifier.align(Alignment.TopEnd).padding(end = 8.dp)) { Pill("W${pts[sel].first} · ${pts[sel].second.kg()} kg · trend ${sm[sel].kg()}", P.acc) }
    }
    Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        MonoText("W${pts.first().first}", size = 10); MonoText("target ${target.kg()} kg (dashed) · tap a point", size = 10); MonoText("W${maxOf(pts.last().first, pts.first().first + 5)}", size = 10)
    }
}

/** Catmull-Rom through the points, as a cubic path. */
fun smoothPath(p: List<Offset>): androidx.compose.ui.graphics.Path {
    val path = androidx.compose.ui.graphics.Path()
    if (p.isEmpty()) return path
    path.moveTo(p[0].x, p[0].y)
    for (i in 0 until p.size - 1) {
        val p0 = p[maxOf(i - 1, 0)]; val p1 = p[i]; val p2 = p[i + 1]; val p3 = p[minOf(i + 2, p.size - 1)]
        path.cubicTo(p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f, p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f, p2.x, p2.y)
    }
    return path
}

@Composable
private fun LiftChart(rm: List<Double?>, target: List<Double>) {
    val ink = P.ink; val acc = P.acc; val line = P.line
    val all = rm.filterNotNull() + target
    val lo = (all.minOrNull() ?: 0.0) - 5; val hi = (all.maxOrNull() ?: 100.0) + 5
    var sel by remember { mutableStateOf(-1) }
    Box {
    Canvas(Modifier.fillMaxWidth().height(120.dp).pointerInput(rm) { detectTapGestures { o -> val i = (0 until 6).minByOrNull { kotlin.math.abs(8f + it / 5f * (size.width - 16f) - o.x) } ?: -1; sel = if (sel == i || rm.getOrNull(i) == null) -1 else i } }) {
        val w = size.width; val h = size.height; val padL = 8f; val padB = 4f
        fun x(i: Int) = padL + i / 5f * (w - padL - 8f)
        fun y(v: Double) = ((hi - v) / (hi - lo)).toFloat() * (h - padB)
        drawLine(line, Offset(padL, h - padB), Offset(w, h - padB), 2f)
        for (i in 1 until 6) drawLine(acc, Offset(x(i - 1), y(target[i - 1])), Offset(x(i), y(target[i])), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        val have = rm.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
        if (have.size >= 2) {
            val path = smoothPath(have)
            val fill = androidx.compose.ui.graphics.Path().apply { addPath(path); lineTo(have.last().x, h - padB); lineTo(have.first().x, h - padB); close() }
            drawPath(fill, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(ink.copy(alpha = 0.25f), ink.copy(alpha = 0f)), endY = h - padB))
            drawPath(path, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(4f, cap = StrokeCap.Round))
        }
        rm.forEachIndexed { i, v -> if (v != null) drawCircle(if (i == sel) acc else ink, if (i == sel) 10f else 7f, Offset(x(i), y(v))) }
    }
    if (sel >= 0) Box(Modifier.align(Alignment.TopEnd).padding(end = 8.dp)) { Pill("W${sel + 1} · e1RM ${rm[sel]!!.kg()} · plan ${target[sel].kg()}", P.acc) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { (1..6).forEach { MonoText("W$it", size = 9) } }
}
