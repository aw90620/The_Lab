package com.hybridsix.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.data.SessionLog
import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.exercises
import com.hybridsix.engine.Hyrox
import com.hybridsix.engine.Running
import com.hybridsix.engine.ExerciseDef
import com.hybridsix.engine.Plans
import com.hybridsix.engine.Weekday

/**
 * The guided day: one block at a time, in the plan's order (run → lift → finisher …).
 * Start lands on the first unfinished block; each block ends with one "Done" button that moves on.
 */
@Composable
fun DayFlowScreen(s: Settings, week: Int, day: Weekday, onExit: () -> Unit) {
    val app = App.instance; val dao = app.db.dao()
    val plan = s.plan; val def = plan.day(day)
    val resolved = remember(week, day, s) { s.exercises(def).map { resolveEx(s, plan, it, week, day) } }
    val setsLoaded by dao.sets(plan.id, s.cycle, week, day.name).collectAsStateWithLifecycle(null)
    val sessionsLoaded by dao.sessions(plan.id, s.cycle).collectAsStateWithLifecycle(null)
    val sets = setsLoaded ?: emptyList(); val sessions = sessionsLoaded ?: emptyList()
    val session = sessions.firstOrNull { it.week == week && it.day == day.name } ?: SessionLog(SessionLog.id(plan.id, s.cycle, week, day.name), s.cycle, week, day.name, plan = plan.id)
    fun save(f: (SessionLog) -> SessionLog) = app.io { dao.upsert(f(session)) }
    val totalSets = resolved.filter { !it.skipped }.sumOf { it.sets }
    val doneSets = sets.count { it.done }
    val blocks = dayBlocks(s, def, week, resolved, doneSets, totalSets, session.done, session.runLogged(), session.condLogged(), session.runLaps, session.runSwap, session.condSwap)
    var step by rememberSaveable(plan.id, week, day) { mutableStateOf(-1) }
    var liftOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(setsLoaded != null && sessionsLoaded != null) { if (step < 0 && setsLoaded != null && sessionsLoaded != null) { step = blocks.indexOfFirst { !it.done }.let { if (it < 0) blocks.size else it }; if (blocks.getOrNull(step)?.kind == "lift") liftOpen = true } }
    if (step < 0) { Box(Modifier.fillMaxSize().background(P.bg)); return }
    var guideFor by remember { mutableStateOf<ExerciseDef?>(null) }
    guideFor?.let { ExerciseSheet(s, it) { guideFor = null } }
    BackHandler { if (liftOpen) liftOpen = false else onExit() }

    val cur = blocks.getOrNull(step)
    // The lift block is the full workout screen; it hands back when the lift is finished or left.
    if (cur?.kind == "lift" && liftOpen) {
        WorkoutScreen(s, week, day) { liftOpen = false; if (session.done || doneSets >= totalSets) step++ }
        return
    }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { MonoText("${day.full()} · W$week", size = 11); H2(def.title, size = 22) }
            Btn("Exit", small = true) { onExit() }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            blocks.forEachIndexed { i, b -> Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i == step) P.acc else if (b.done || i < step) P.ok else P.line)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(14.dp))
            if (cur == null) {
                MonoText("DAY COMPLETE", size = 11)
                H1("All done.", size = 34)
                Card { blocks.forEachIndexed { i, b -> Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { StepDot(i, true); Spacer(Modifier.width(12.dp)); Column { Note(b.title, color = P.ink, size = 15); Note(b.detail, size = 12) } } } }
                Spacer(Modifier.height(10.dp)); Btn("Back to Today", primary = true) { onExit() }
                if (s.exercises(def).isNotEmpty()) { Spacer(Modifier.height(8.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Edit the lifting", small = true) { step = blocks.indexOfFirst { it.kind == "lift" }.coerceAtLeast(0); liftOpen = true }; Btn("Reopen the day", small = true) { save { it.copy(done = false) }; step = 0 } } }
                return@Column
            }
            MonoText("STEP ${step + 1} OF ${blocks.size}" + (cur.minutes?.let { " · ~$it MIN" } ?: ""), size = 11)
            H1(cur.title, size = 34)
            when (cur.kind) {
                "run" -> if (session.runSwap.isNotBlank() && session.runSwap != "Rest") {
                    // A cardio replacement: the run's time at a steady heart rate, logged in minutes; the watch fills it.
                    val ri = runInfo(s, def, week)!!; val sm = Running.swapMinutes(ri.title + " " + ri.text); val z = Running.zone2(s.effectiveMaxHr); val wt = com.hybridsix.engine.Watch.parse(session.watch)
                    Card(accent = P.run) {
                        H3("${session.runSwap} · $sm min")
                        Note("Steady effort for the run's time, heart rate ${z.first}–${z.last} bpm. Judge it by HR, not speed — none of the run's pace targets apply.", color = P.ink, size = 15)
                        ReplaceChips(session.runSwap) { v -> save { it.copy(runSwap = v) } }
                    }
                    Card {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            MonoText("LOG", size = 11)
                            if (wt != null) Btn("From the watch ⌚", small = true) { save { it.copy(runA = "${wt.minutes}", runHr = wt.hr?.toString() ?: "", runDistance = if (wt.km > 0.3) "%.2f".format(wt.km) else "", runNotes = "garmin") } }
                        }
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Labeled("Min", Modifier.weight(1f)) { Field(session.runA, { v -> save { it.copy(runA = v) } }, placeholder = "$sm", decimal = true) }
                            Labeled("Avg HR", Modifier.weight(1f)) { Field(session.runHr, { v -> save { it.copy(runHr = v) } }, numeric = true, center = true) }
                        }
                        if (wt != null) MonoText("⌚ ${wt.sport} · ${Running.formatTime(wt.sec)}" + (wt.hr?.let { " · $it bpm" } ?: "") + (wt.kcal?.let { " · $it kcal" } ?: ""), size = 11, modifier = Modifier.padding(top = 6.dp))
                        else Note("Record it on the watch; import the activity (Progress → Garmin) or let Health Connect pull it, and the minutes, HR and calories fill in here and on the card.", size = 12, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Btn("${session.runSwap} done ✓", primary = true, modifier = Modifier.fillMaxWidth()) { if (!session.runLogged()) save { it.copy(runNotes = "done") }; step++ }
                } else if (session.runSwap == "Rest") {
                    Card(accent = P.run) { Note("Run skipped today — rest instead.", color = P.ink, size = 15); ReplaceChips(session.runSwap) { v -> save { it.copy(runSwap = v) } } }
                    Spacer(Modifier.height(4.dp))
                    Btn("Next ›", primary = true, modifier = Modifier.fillMaxWidth()) { step++ }
                } else {
                    val ri = runInfo(s, def, week)!!
                    if (plan.id == "hyrox") Hyrox.simCount(def.runByWeek.getOrNull(week - 1) ?: "")?.let { n -> SimCard(s, session, n) { f -> save(f) }; Spacer(Modifier.height(8.dp)) }
                    Card(accent = P.run) {
                        Note(ri.text, color = if (session.runSwap.isBlank()) P.ink else P.mute, size = 15)
                        ReplaceChips(session.runSwap) { v -> save { it.copy(runSwap = v) } }
                        ri.stats.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { (v, l) -> Stat(v, l, Modifier.weight(1f), P.run) } } }
                        if (ri.warmup.isNotBlank()) { Spacer(Modifier.height(6.dp)); Note(ri.warmup, size = 12) }
                        lapsLine(session.runLaps)?.let { Spacer(Modifier.height(8.dp)); MonoText(it, color = P.ink, size = 12); lapsSummary(session.runLaps)?.let { sm -> Note(sm, color = P.ink, size = 13) } }
                    }
                    Card {
                        MonoText("LOG (OPTIONAL)", size = 11)
                        val timed: Boolean = def.run == "ZONE2" || def.run == "EASY"
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Labeled(if (timed) "Min" else "Reps / times", Modifier.weight(1.2f)) { Field(session.runA, { v -> save { it.copy(runA = v) } }, placeholder = if (timed) "min" else "e.g. 4:10 ×5", decimal = timed) }
                            Labeled("km", Modifier.weight(0.8f)) { Field(session.runDistance, { v -> save { it.copy(runDistance = v) } }, decimal = true, center = true) }
                            Labeled("Avg HR", Modifier.weight(0.8f)) { Field(session.runHr, { v -> save { it.copy(runHr = v) } }, numeric = true, center = true) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Btn("Run done ✓", primary = true, modifier = Modifier.fillMaxWidth()) { if (!session.runLogged()) save { it.copy(runNotes = "done") }; step++ }
                }
                "lift" -> {
                    Card {
                        s.exercises(def).forEachIndexed { i, e -> val r = resolved[i]; if (!r.skipped) Row(Modifier.fillMaxWidth().clickable { guideFor = e }.padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) { Note(r.name, color = P.ink, size = 15); MonoText((r.targetKg?.let { (if (e.lift == "pu" || e.lift == "chin") "+" else "") + it.kg() + " kg · " } ?: "") + "${r.sets}×${r.reps}", color = P.ink, size = 13) } }
                    }
                    Spacer(Modifier.height(4.dp))
                    Btn(if (session.done) "Open the lifting (done)" else if (doneSets > 0) "Continue lifting" else "Start lifting", primary = true, modifier = Modifier.fillMaxWidth()) { liftOpen = true }
                    if (doneSets > 0 && !session.done) { Spacer(Modifier.height(8.dp)); Btn("Lifting done · next", small = true) { save { it.copy(done = true) }; step++ } }
                    if (session.done) { Spacer(Modifier.height(8.dp)); Btn("Next ›", small = true) { step++ } }
                }
                "conditioning", "finisher" -> {
                    val text = if (cur.kind == "finisher") def.finisherFor(week) ?: "" else def.conditioningFor(week)
                    Card(accent = P.warn) { Note(text, color = if (cur.kind == "conditioning" && session.condSwap.isNotBlank()) P.mute else P.ink, size = 15); if (cur.kind == "conditioning" && !text.startsWith("skip")) ReplaceChips(session.condSwap) { v -> save { it.copy(condSwap = v) } } }
                    if (plan.id == "hyrox" && cur.kind == "conditioning") Hyrox.brick(text)?.let { (r, m) -> BrickCard(session, r, m) { f -> save(f) } }
                    if (!text.startsWith("skip")) Card {
                        MonoText("LOG (OPTIONAL)", size = 11)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Labeled("Time / rounds", Modifier.weight(1f)) { Field(session.condTime, { v -> save { it.copy(condTime = v) } }, placeholder = "m:ss") }
                            Labeled("Notes", Modifier.weight(1.4f)) { Field(session.condNotes, { v -> save { it.copy(condNotes = v) } }) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Btn(if (text.startsWith("skip")) "Skipped · next" else "Done ✓", primary = true, modifier = Modifier.fillMaxWidth()) { if (!session.condLogged()) save { it.copy(condNotes = "done") }; step++ }
                }
                "recovery" -> {
                    Card(accent = P.ok) { def.recovery.forEach { r -> Row(Modifier.padding(vertical = 4.dp)) { Note("•  ", color = P.ink, size = 15); Column { Note(r[0], color = P.ink, size = 15); if (r.size > 1) Note(r[1], size = 12) else Unit } } } }
                    Note("Tick the checklist and do the Sunday check-in in Progress.", size = 12)
                    Spacer(Modifier.height(8.dp))
                    Btn("Recovery done ✓", primary = true, modifier = Modifier.fillMaxWidth()) { if (!session.done) save { it.copy(done = true) }; step++ }
                }
            }
            if (step > 0) { Spacer(Modifier.height(8.dp)); Btn("‹ Previous step", small = true) { step-- } }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun StepDot(i: Int, done: Boolean) {
    Box(Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(if (done) P.ok else P.inset), contentAlignment = Alignment.Center) {
        Text(if (done) "✓" else "${i + 1}", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = if (done) androidx.compose.ui.graphics.Color.White else P.ink)
    }
}

fun SessionLog.runLogged() = runA.isNotBlank() || runDistance.isNotBlank() || runNotes.isNotBlank()
fun SessionLog.condLogged() = condTime.isNotBlank() || condRounds.isNotBlank() || condNotes.isNotBlank()
