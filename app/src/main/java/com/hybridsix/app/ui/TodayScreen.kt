package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.Tab
import com.hybridsix.app.data.SessionLog
import androidx.compose.ui.platform.LocalContext
import com.hybridsix.app.data.*
import com.hybridsix.engine.Tier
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
    val resolved = s.exercises(def).map { resolveEx(s, plan, it, week, day) }
    val active = resolved.filter { !it.skipped }
    val totalSets = active.sumOf { it.sets }; val doneSets = sets.count { it.done }
    val restTotal = resolved.sumOf { it.rest * (it.sets - 1).coerceAtLeast(0) }
    val estMin = (totalSets * 45 + restTotal) / 60 + (if (def.conditioningFor(week).isNotBlank() && def.conditioningLog) 12 else 0) + (if (def.finisherFor(week) != null && !def.finisherFor(week)!!.startsWith("skip")) 10 else 0)
    val bw = effectiveBodyweight(s, checkIns); val cfg = s.nutrition
    val tier = s.weekTiers[day] ?: def.tier
    val target = Nutrition.daily(bw, tier, cfg, s.adjust); val eaten = entries.total()
    val meals = Meals.plan(target, rest = tier == Tier.REST)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        val trainDays = plan.days.filter { it.tier != Tier.REST }.map { it.day.name }
        val weekDone = sessions.count { it.week == week && it.done && it.day in trainDays }
        val streak = remember(sessions) { streakWeeks(sessions, trainDays, week) }

        // First open: a four-card tour, dismissed once.
        if (!s.tourSeen) {
            var page by rememberSaveable { mutableStateOf(0) }
            val cards = listOf(
                "Today is the whole day" to "The session card lists what to do in order. Tap Start — it walks you through the run, the lift and the finisher, and resumes wherever you stopped.",
                "In the workout" to "One exercise per screen. The big button at the bottom logs the next set with the plan's numbers; the rest timer and lock-screen Set done keep you off the phone. Tap a name for how-to, swaps and history.",
                "Fuel follows the plan" to "Calories and macros change with the day. When nothing's logged, one tap logs the plan; otherwise search, recents or scan a barcode.",
                "Sunday sets next week" to "Weigh in, check in, and the app adjusts food, flags readiness and reads your Garmin through Health Connect. Progress holds the charts, photos and history.",
            )
            Card(accent = P.acc) {
                MonoText("HOW IT WORKS · ${page + 1} OF ${cards.size}", size = 11)
                H3(cards[page].first); Note(cards[page].second, color = P.ink, size = 14)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (page < cards.size - 1) Btn("Next", primary = true, small = true) { page++ } else Btn("Got it", primary = true, small = true) { app.save { it.copy(tourSeen = true) } }
                    Btn("Skip", small = true) { app.save { it.copy(tourSeen = true) } }
                }
            }
        }

        if (s.tourSeen) { if (whatsNewPending(s)) WhatsNewCard(s) else HealthPrompt(s) }
        // Readiness, when the watch feeds Health Connect; otherwise a quiet one-line ease-off.
        if (!s.hasReadiness() && today.day != Weekday.SUN) {
            val eased = s.isEased(); val d = java.time.LocalDate.now().toString()
            var morning by remember { mutableStateOf(false) }
            if (eased) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Note("Eased today: one set fewer per accessory; hard run becomes easy.", color = P.warn, size = 12, modifier = Modifier.weight(1f)); Btn("Undo", small = true) { app.save { it.copy(easeDays = it.easeDays - d) } } }
            else if (!morning) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) { MonoText("MORNING CHECK ›", size = 10, color = P.acc, modifier = Modifier.clickable { morning = true }); Spacer(Modifier.width(16.dp)); MonoText("EASE OFF TODAY", size = 10, modifier = Modifier.clickable { app.save { it.copy(easeDays = it.easeDays + d) } }) }
            if (morning && !eased) MorningCheck(s, openNow = true)
        }
        val ready = if (s.hasReadiness()) readiness(s, null) else null
        val easedNow = s.isEased()
        var morningOpen by remember { mutableStateOf(false) }

        // 1 · Glance strip, 4 · week, 5 · verdict
        GlanceStrip(s, checkIns, onOpen)
        if (today.started && !today.complete) WeekStrip(s, sessions, week, streak)
        Verdict(s, ready, easedNow)
        if (morningOpen && !s.hasReadiness()) { Spacer(Modifier.height(8.dp)); MorningCheck(s, openNow = true) }
        Spacer(Modifier.height(4.dp))

        // 2 · The session, in order, with clock times from the training start
        val condLogged = session?.condLogged() == true
        val runLogged = session?.runLogged() == true
        val blocks = dayBlocks(s, def, week, resolved, doneSets, totalSets, session?.done == true, runLogged, condLogged, session?.runLaps ?: "", session?.runSwap ?: "", session?.condSwap ?: "", LocalDate.now())
        val skipped = session?.skipped == true
        var cant by remember { mutableStateOf(com.hybridsix.app.LaunchTab.cant) }
        fun saveSes(f: (SessionLog) -> SessionLog) { app.io { dao.upsert(f(session ?: SessionLog(SessionLog.id(plan.id, s.cycle, week, day.name), s.cycle, week, day.name, plan = plan.id))) } }
        Card(accent = if (skipped) P.mute else if (day == Weekday.SUN) P.ok else P.acc) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) { MonoText("${day.full().uppercase()} · $weekDone/${trainDays.size} THIS WEEK", size = 11); H1(def.title, size = 34) }
                Pill(if (skipped) "SKIPPED" else def.tag, if (skipped) P.mute else when (def.load) { "HARD" -> P.acc; "MODERATE" -> P.warn; else -> P.ok })
            }
            Spacer(Modifier.height(8.dp))
            var clock = runCatching { java.time.LocalTime.parse(s.trainStart) }.getOrDefault(java.time.LocalTime.of(18, 0))
            blocks.forEachIndexed { i, b ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(44.dp)) { MonoText(clock.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), color = if (b.done) P.ok else P.mute, size = 11) }
                    Column(Modifier.weight(1f)) { Note(b.title, color = if (b.done || skipped) P.mute else P.ink, size = 15); Note(b.detail, size = 12) }
                    if (b.done) MonoText("✓", color = P.ok, size = 14, weight = FontWeight.Bold) else b.minutes?.let { MonoText("~$it min", size = 11) }
                }
                clock = clock.plusMinutes((b.minutes ?: 10).toLong())
            }
            Spacer(Modifier.height(10.dp))
            val allDone = blocks.isNotEmpty() && blocks.all { it.done }
            if (!skipped) Btn(if (allDone) "Day done ✓ · review or edit" else if (blocks.any { it.done }) "Continue" else "Start", primary = !allDone, on = allDone, modifier = Modifier.fillMaxWidth()) { onStartWorkout(week, day) }
            else Btn("Skipped today · undo", modifier = Modifier.fillMaxWidth()) { saveSes { it.copy(skipped = false) } }
            // Can't do it today: replace the run or conditioning, ease off, or skip the day on purpose.
            if (!skipped && !allDone && day != Weekday.SUN) {
                Spacer(Modifier.height(6.dp))
                if (!cant) Btn("Can't do it today?", small = true, modifier = Modifier.fillMaxWidth()) { cant = true }
                else {
                    MonoText("CAN'T DO IT TODAY?", size = 10)
                    if (def.run != null) { MonoText("THE RUN", size = 9, modifier = Modifier.padding(top = 6.dp)); ReplaceChips(session?.runSwap ?: "", expanded = true) { v -> saveSes { it.copy(runSwap = v) } } }
                    if (def.conditioningFor(week).isNotBlank() && def.conditioningFor(week) != "None.") { MonoText("THE CONDITIONING", size = 9, modifier = Modifier.padding(top = 6.dp)); ReplaceChips(session?.condSwap ?: "", expanded = true) { v -> saveSes { it.copy(condSwap = v) } } }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!easedNow) Btn("Ease off today", small = true) { app.save { it.copy(easeDays = it.easeDays + dateStr) }; cant = false }
                        Btn("Skip the day", small = true) { saveSes { it.copy(skipped = true) }; cant = false }
                        Btn("Close", small = true) { cant = false }
                    }
                    Note("Skipping counts as a missed session; the loads still assume you did it.", size = 11, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        // 3 · Fuel: eaten against the target, what's left, the macros. Tap for the Fuel tab.
        val burn = s.burnToday()
        Card(accent = P.warn, modifier = Modifier.clickable { onOpen(Tab.FUEL) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column { MonoText("FUEL · ${tier.label().uppercase()} DAY", size = 11); Row(verticalAlignment = Alignment.Bottom) { Text("${eaten.kcal}", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, color = P.ink, lineHeight = 40.sp); Spacer(Modifier.width(6.dp)); MonoText("/ ${target.kcal} kcal", color = P.ink, size = 13) } }
                Column(horizontalAlignment = Alignment.End) { MonoText("TO GO", size = 10); Text("${"%,d".format((target.kcal - eaten.kcal).coerceAtLeast(0))}", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = P.acc, lineHeight = 22.sp); MonoText("${(target.protein - eaten.protein).coerceAtLeast(0)} g protein", size = 10) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MacroMini("protein", eaten.protein, target.protein, P.acc, Modifier.weight(1f))
                MacroMini("carbs", eaten.carbs, target.carbs, P.run, Modifier.weight(1f))
                MacroMini("fat", eaten.fat, target.fat, P.warn, Modifier.weight(1f))
            }
        }

        // 6 · Yesterday, 7 · quick actions, 8 · goal
        val allSets by dao.allSets(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
        YesterdayCard(s, sessions, allSets)
        val ctx = LocalContext.current
        val y = LocalDate.now().minusDays(1); val ty = s.today(y)
        QuickActions(s, onMorning = { morningOpen = !morningOpen }, onShare = if (ty.started && !ty.complete) ({ val ydef = plan.day(ty.day); val yses = sessions.firstOrNull { it.week == ty.week && it.day == ty.day.name }; runCatching { shareSummary(ctx, s, ydef.title, ty.week, summarise(s, allSets.filter { it.week == ty.week && it.day == ty.day.name }, emptyList(), ydef, null, com.hybridsix.engine.Watch.parse(yses?.watch ?: ""), yses, ty.week), y) } }) else null)
        Spacer(Modifier.height(8.dp))
        GoalCard(s, checkIns, week)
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
        val f by androidx.compose.animation.core.animateFloatAsState(if (t == 0) 0f else (v.toFloat() / t).coerceIn(0f, 1f), androidx.compose.animation.core.tween(500), label = "macro")
        Box(Modifier.fillMaxWidth().height(6.dp).padding(top = 2.dp).clip(RoundedCornerShape(3.dp)).background(P.inset)) { Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(color)) }
    }
}


/** Consecutive weeks (ending with the current or previous one) where every training day was finished. */
fun streakWeeks(sessions: List<SessionLog>, trainDays: List<String>, week: Int): Int {
    fun full(w: Int) = trainDays.all { d -> sessions.any { it.week == w && it.day == d && it.done } }
    var n = 0; var w = if (full(week)) week else week - 1
    while (w >= 1 && full(w)) { n++; w-- }
    return n
}



/** Twenty-second morning check: sleep, resting HR, optional HRV, soreness. Gives readiness without a watch. */
@Composable
fun MorningCheck(s: Settings, openNow: Boolean = false) {
    val app = App.instance; val d = java.time.LocalDate.now().toString()
    var open by remember { mutableStateOf(openNow) }
    if (!open) { Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.CenterEnd) { MonoText("MORNING CHECK ›", size = 10, color = P.acc, modifier = Modifier.clickable { open = true }) }; return }
    var sleep by remember { mutableStateOf("") }; var rhr by remember { mutableStateOf("") }; var hrv by remember { mutableStateOf("") }; var sore by remember { mutableStateOf(0) }
    Card(accent = P.acc) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Morning check", size = 18); MonoText("SLEEP · PULSE · SORENESS", size = 10) }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Labeled("Sleep (h)", Modifier.weight(1f)) { Field(sleep, { sleep = it }, decimal = true, center = true, placeholder = "7.5") }
            Labeled("Resting HR", Modifier.weight(1f)) { Field(rhr, { rhr = it }, numeric = true, center = true, placeholder = "52") }
            Labeled("HRV (opt.)", Modifier.weight(1f)) { Field(hrv, { hrv = it }, numeric = true, center = true, placeholder = "—") }
        }
        MonoText("SORENESS", size = 10, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { (1..5).forEach { n -> Chip(if (n == 1) "1 fresh" else if (n == 5) "5 wrecked" else "$n", sore == n) { sore = n } } }
        Spacer(Modifier.height(8.dp))
        Btn("Score today", primary = true, enabled = sleep.d() != null || rhr.i() != null || sore > 0, modifier = Modifier.fillMaxWidth()) {
            app.save { it.copy(morning = it.morning + (d to com.hybridsix.app.data.Morning(sleep.d(), rhr.i(), hrv.d(), sore.takeIf { x -> x > 0 }))) }; app.io { kotlinx.coroutines.delay(300); recordToday(app) }
        }
        Note("Resting HR from the watch or a 30-second count. Three mornings set your baseline.", size = 11)
    }
}

/** One macro: eaten / target with a thin bar. */
@Composable
fun MacroMini(label: String, eaten: Int, target: Int, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        MonoText(label.uppercase(), size = 10); MonoText("$eaten / $target g", color = P.ink, size = 12)
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(P.inset)) { Box(Modifier.fillMaxWidth((if (target > 0) eaten.toFloat() / target else 0f).coerceIn(0f, 1f)).fillMaxHeight().background(color)) }
    }
}
