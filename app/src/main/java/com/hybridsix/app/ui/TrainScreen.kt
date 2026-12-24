package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.RestTimer
import com.hybridsix.app.data.*
import com.hybridsix.engine.Hyrox
import com.hybridsix.engine.*
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter

@Composable
fun TrainScreen(s: Settings, onStart: (Int, Weekday) -> Unit = { _, _ -> }, initialDay: Weekday? = null) {
    val app = App.instance; val dao = app.db.dao(); val ctx = LocalContext.current
    val today = remember(s.startDate) { s.today() }
    var week by rememberSaveable { mutableStateOf(today.week) }
    var dayIdx by rememberSaveable { mutableStateOf((initialDay ?: today.day).ordinal) }
    val day = Weekday.values()[dayIdx]
    val plan = s.plan
    val def = plan.day(day)

    val sets by dao.sets(plan.id, s.cycle, week, day.name).collectAsStateWithLifecycle(emptyList())
    val prevSets by dao.sets(plan.id, s.cycle, week - 1, day.name).collectAsStateWithLifecycle(emptyList())
    val sessionsLoaded by dao.sessions(plan.id, s.cycle).collectAsStateWithLifecycle(null)
    val sessions = sessionsLoaded ?: emptyList()
    val ticks by dao.recovery(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val session = sessions.firstOrNull { it.week == week && it.day == day.name } ?: SessionLog(SessionLog.id(plan.id, s.cycle, week, day.name), s.cycle, week, day.name, plan = plan.id)
    val setMap = sets.associateBy { it.id }
    val liftConfigs = s.liftConfigs
    var plateKg by remember { mutableStateOf<Double?>(null) }
    var guideFor by remember { mutableStateOf<ExerciseDef?>(null) }
    guideFor?.let { ExerciseSheet(s, it) { guideFor = null } }
    plateKg?.let { PlateSheet(it) { plateKg = null } }
    var expanded by remember { mutableStateOf(setOf<String>()) }

    // Writes go through the loaded row only: upserting the blank default before the DB answers would erase the day's run log and watch record.
    fun saveSession(f: (SessionLog) -> SessionLog) { if (sessionsLoaded != null) app.io { dao.upsert(f(session)) } }

    Column(Modifier.fillMaxSize()) {
        // Sticky top: brand, week chips, day chips
        Column(Modifier.fillMaxWidth().background(P.bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column { H1("Train", size = 30); MonoText(plan.name, size = 11) }
                MonoText(
                    when {
                        !today.started -> "Starts " + s.start.format(DateTimeFormatter.ofPattern("EEE d MMM"))
                        today.complete -> "Cycle complete"
                        else -> "Week ${today.week} of 6"
                    }
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..6).forEach { w -> Chip("W$w", week == w, current = w == today.week && today.started && !today.complete, modifier = Modifier.weight(1f)) { week = w } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Weekday.values().forEach { d ->
                    val done = sessions.any { it.week == week && it.day == d.name && it.done }
                    Chip(d.name.lowercase().replaceFirstChar { it.uppercase() }, dayIdx == d.ordinal, dot = done, modifier = Modifier.weight(1f)) { dayIdx = d.ordinal }
                }
            }
        }
        Divider()

        SectionColumn(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (!today.started) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(P.card).padding(10.dp)) {
                    Row { Box(Modifier.width(4.dp).height(36.dp).background(P.run)); Spacer(Modifier.width(10.dp)); Note("Your plan starts on ${s.start.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))}. Showing Week 1.", color = P.ink, size = 14) }
                }
                Spacer(Modifier.height(12.dp))
            }
            // Day header
            val tier = s.weekTiers[day] ?: def.tier
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    H1(day.full(), size = 38)
                    Note("${def.title}. ${def.subtitle}" + (if (def.duration.isNotBlank()) " ${def.duration}." else ""), size = 14)
                    if (plan.deloadWeek == week) Note("Deload week: fewer sets, ~90% loads, shorter runs and finishers.", color = P.warn)
                    if (plan.testWeek == week) Note("Test week: Monday 5 km time trial, Thursday heavy singles.", color = P.acc)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Pill(def.tag, when (def.load) { "HARD" -> P.acc; "MODERATE" -> P.warn; else -> P.ok })
                    Spacer(Modifier.height(4.dp))
                    MonoText("Fuel: ${tier.label()}", size = 11)
                }
            }
            // Any day can be run as the guided session, not just today — for a day moved or made up later.
            var editing by remember { mutableStateOf(false) }
            if (day != Weekday.SUN) { Spacer(Modifier.height(8.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Start this session", primary = true, small = true) { onStart(week, day) }; Btn(if (editing) "Close editor" else "Edit day", small = true) { editing = !editing }; if (sets.any { it.done && !it.isWarmup } || session.runLogged() || session.watch.isNotBlank()) Btn("Share", small = true) { runCatching { shareSummary(ctx, s, def.title, week, summarise(s, sets, emptyList(), def, null, com.hybridsix.engine.Watch.parse(session.watch), session, week), s.start.plusWeeks((week - 1).toLong()).plusDays(day.ordinal.toLong())) } } } }
            if (editing) DayEditor(s, def) { editing = false }

            if (day == Weekday.SUN) {
                Card {
                    def.recovery.forEachIndexed { i, item ->
                        if (i > 0) Divider()
                        val id = RecoveryTick.id(plan.id, s.cycle, week, i)
                        val on = ticks.firstOrNull { it.id == id }?.done == true
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CheckBtn(on) { app.io { dao.upsert(RecoveryTick(id, s.cycle, week, i, !on, plan.id)) } }
                            Spacer(Modifier.width(12.dp))
                            Column { Note(item[0], color = P.ink, size = 15); Note(item[1]) }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                SessionBar(null, session) { saveSession { it.copy(done = !it.done) } }
                return@SectionColumn
            }

            if (def.why.isNotBlank()) { var why by remember { mutableStateOf(false) }; MonoText(if (why) "▾ WHY THIS DAY" else "▸ WHY THIS DAY", color = P.ink, size = 11, modifier = Modifier.clickable { why = !why }); if (why) Note(def.why, size = 13) }
            var total = 0; var done = 0
            s.exercises(def).forEach { e ->
                val r = resolveEx(s, plan, e, week, day)
                val tk: Double? = r.targetKg
                if (r.skipped) { Card { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3(r.name); MonoText("SKIPPED THIS WEEK", size = 11) } }; return@forEach }
                total += r.sets
                val isPu = e.lift == "pu"
                val hint = if (e.isMainLift && e.pct == null && week > 1) {
                    val tr = resolveEx(s, plan, e, week - 1).targetReps ?: 0
                    val miss = Lifting.missedLastWeek(prevSets.filter { it.exerciseId == e.id }.map { LoggedSet(it.kg.d(), it.reps.i() ?: 0, it.done) }, tr)
                    miss?.let { "W${week - 1}: missed reps at ${it.kg?.kg() ?: "?"} kg. Repeat that load this week." }
                } else null

                val exDone = (0 until r.sets).count { setMap[SetLog.id(plan.id, s.cycle, week, day.name, e.id, it)]?.done == true }
                if (e.id !in expanded) {
                    done += exDone
                    if (exDone < r.sets) {
                        Card { Row(Modifier.fillMaxWidth().clickable { expanded = expanded + e.id }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Column { H3(r.name, size = 18); MonoText((r.targetKg?.let { s.dk(it) + " ${s.units} · " } ?: "") + "${r.sets}×${r.reps}" + (if (exDone > 0) " · $exDone / ${r.sets} done" else ""), size = 11) }; MonoText(if (exDone > 0) "CONTINUE" else "TAP TO LOG", size = 10) } }
                        return@forEach
                    }
                    Card(accent = P.ok) { Row(Modifier.fillMaxWidth().clickable { expanded = expanded + e.id }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Column { H3(r.name, size = 18); MonoText("${r.sets} sets done · " + (0 until r.sets).mapNotNull { setMap[SetLog.id(plan.id, s.cycle, week, day.name, e.id, it)] }.joinToString(" · ") { (if (it.kg.isNotBlank()) "${it.kg}×" else "") + it.reps }, size = 11) }; MonoText("TAP TO EDIT", size = 10) } }
                    return@forEach
                }
                Card(accent = if (e.isMainLift) P.acc else null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f).clickable { guideFor = e }) { H3(r.name); MonoText("${r.sets}×${r.reps}" + (if (r.rest > 0) " · rest ${Running.formatTime(r.rest)}" else "") + (if (r.effort.isNotBlank()) " · ${r.effort}" else ""), size = 13) }
                        if (tk != null) Column(horizontalAlignment = Alignment.End, modifier = Modifier.clickable { if (!isPu && e.lift != "chin") plateKg = tk }) {
                            androidx.compose.material3.Text((if (isPu) "+" else "") + tk.kg(), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, color = P.acc, lineHeight = 40.sp)
                            MonoText(r.pctLabel ?: if (!isPu && e.lift != "chin") "KG · TAP FOR PLATES" else "KG ADDED", size = 11)
                        }
                    }
                    if (e.note.isNotEmpty()) Note(e.note)
                    s.exNotes[e.id]?.let { MonoText("YOUR NOTE · $it", color = P.ink, size = 11, modifier = Modifier.padding(top = 4.dp)) }
                    if (hint != null) Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(6.dp)).background(P.inset).padding(8.dp)) { Note(hint, color = P.warn) }
                    val rows = (0 until r.sets).map { i -> val id = SetLog.id(plan.id, s.cycle, week, day.name, e.id, i); val log = setMap[id] ?: SetLog(id, s.cycle, week, day.name, e.id, i, plan = plan.id); if (log.done) done++; SetRow(i, log, lastTime(prevSets, e.id, i)) }
                    SetTable(
                        rows, showKg = !e.noLoad, kgPlaceholder = tk?.kg() ?: "kg", repsPlaceholder = r.targetReps?.toString() ?: r.reps,
                        repsLabel = if (e.isMainLift) "reps" else e.repLabel, repsNumeric = r.targetReps != null,
                        onKg = { log, v -> app.io { dao.upsert(log.copy(kg = v, ts = System.currentTimeMillis())) } },
                        onReps = { log, v -> app.io { dao.upsert(log.copy(reps = v, ts = System.currentTimeMillis())) } },
                        onTick = { log ->
                            val nowDone = !log.done
                            var n = log.copy(done = nowDone, ts = System.currentTimeMillis())
                            if (nowDone) {
                                if (n.kg.isBlank() && tk != null && !e.noLoad) n = n.copy(kg = tk.kg())
                                if (n.reps.isBlank() && r.targetReps != null) n = n.copy(reps = r.targetReps.toString())
                                if (s.restTimerOn && r.rest > 0) RestTimer.start(ctx, r.rest, "${r.name} set ${log.setIndex + 2}")
                            }
                            app.io { dao.upsert(n) }
                        },
                    )
                }
            }

            // Finisher
            def.finisherFor(week)?.let { f ->
                Card(accent = P.warn) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Finisher · ${def.finisher}"); MonoText(f.uppercase(), color = if (f.startsWith("skip")) P.mute else P.warn, size = 11) }
                    Note(def.finisherNote)
                    if (!f.startsWith("skip")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                            Labeled("Time / rounds", Modifier.weight(1f)) { Field(session.condTime, { v -> saveSession { it.copy(condTime = v) } }, placeholder = f) }
                            Labeled("Notes", Modifier.weight(2f)) { Field(session.condNotes, { v -> saveSession { it.copy(condNotes = v) } }, mono = false) }
                        }
                    }
                }
            }
            // Conditioning
            val condText = buildString {
                append(def.conditioningFor(week))
                if (def.athx) {
                    val bits = listOfNotNull(
                        s.athxSpeed.takeIf { it.isNotBlank() }?.let { "treadmill $it km/h" },
                        s.athxSnatch.takeIf { it.isNotBlank() }?.let { "snatch $it kg" },
                        s.athxKb.takeIf { it.isNotBlank() }?.let { "swing $it kg" },
                    )
                    if (bits.isNotEmpty()) append(" Using ${bits.joinToString(", ")}.")
                }
            }
            if (condText.isNotBlank()) Card(accent = P.run) {
                H3(if (session.condSwap.isNotBlank()) "${session.condSwap} · replacing the conditioning" else if (def.title == "Engine") "Engine" else "Conditioning"); Note(condText)
                ReplaceChips(session.condSwap) { v -> saveSession { it.copy(condSwap = v) } }
                if (def.athx) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                        Labeled("Total time", Modifier.weight(1f)) { Field(session.condTime, { v -> saveSession { it.copy(condTime = v) } }, placeholder = "m:ss") }
                        Labeled("Rounds done", Modifier.weight(1f)) { Field(session.condRounds, { v -> saveSession { it.copy(condRounds = v) } }, numeric = true) }
                    }
                    Spacer(Modifier.height(10.dp)); Labeled("Round times and notes") { Field(session.condNotes, { v -> saveSession { it.copy(condNotes = v) } }, mono = false) }
                } else if (def.conditioningLog && def.finisher.isBlank()) {
                    Spacer(Modifier.height(10.dp)); Labeled("Result and notes") { Field(session.condNotes, { v -> saveSession { it.copy(condNotes = v) } }, placeholder = "e.g. rounds or time", mono = false) }
                }
            }

            // Run
            val ri = runInfo(s, def, week)
            if (ri != null && session.runSwap.isNotBlank() && session.runSwap != "Rest") SwapRunCard(s, session, ri) { f -> saveSession(f) }
            else if (ri != null && session.runSwap == "Rest") Card(accent = P.run) { H3("Rest · run skipped"); Note("No run today — rest instead.", color = P.ink, size = 15); ReplaceChips(session.runSwap) { v -> saveSession { it.copy(runSwap = v) } } }
            else if (ri != null) {
                Card(accent = P.run) {
                    H3(if (plan.paces) ri.title else "PM run · ${ri.title}"); Note(ri.text, color = if (session.runSwap.isBlank()) P.mute else P.mute.copy(alpha = 0.6f))
                    ReplaceChips(session.runSwap) { v -> saveSession { it.copy(runSwap = v) } }
                    ri.stats.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { (v, l) -> Stat(v, l, Modifier.weight(1f), P.run) } } }
                    if (ri.warmup.isNotBlank()) Note(ri.warmup, size = 12)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                        if (def.run == "ZONE2" || def.run == "EASY") Labeled("Duration (min)", Modifier.weight(1f)) { Field(session.runA, { v -> saveSession { it.copy(runA = v) } }, decimal = true) }
                        else Labeled("Rep times", Modifier.weight(1f)) { Field(session.runA, { v -> saveSession { it.copy(runA = v) } }, placeholder = "e.g. 3:00 x 6") }
                        Labeled("Distance (km)", Modifier.weight(1f)) { Field(session.runDistance, { v -> saveSession { it.copy(runDistance = v) } }, decimal = true) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                        Labeled("Avg HR", Modifier.weight(1f)) { Field(session.runHr, { v -> saveSession { it.copy(runHr = v) } }, placeholder = "bpm", numeric = true) }
                        Labeled("Notes", Modifier.weight(2f)) { Field(session.runNotes, { v -> saveSession { it.copy(runNotes = v) } }, mono = false) }
                    }
                }
            }

            if (plan.id == "hyrox") {
                Hyrox.simCount(def.runByWeek.getOrNull(week - 1) ?: "")?.let { n -> Spacer(Modifier.height(12.dp)); SimCard(s, session, n) { f -> saveSession(f) } }
                Hyrox.brick(def.conditioningFor(week))?.let { (r, m) -> Spacer(Modifier.height(12.dp)); BrickCard(session, r, m) { f -> saveSession(f) } }
            }
            Spacer(Modifier.height(16.dp))
            SessionBar("$done / $total sets", session) { saveSession { it.copy(done = !it.done) } }
            RunContent(s)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SessionBar(count: String?, session: SessionLog, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        MonoText(count ?: "", size = 13)
        Btn(if (session.done) "Session done" else "Mark session done", primary = !session.done, on = session.done, onClick = onToggle)
    }
}

fun Weekday.full() = when (this) {
    Weekday.MON -> "Monday"; Weekday.TUE -> "Tuesday"; Weekday.WED -> "Wednesday"; Weekday.THU -> "Thursday"
    Weekday.FRI -> "Friday"; Weekday.SAT -> "Saturday"; Weekday.SUN -> "Sunday"
}

/** Countdown strip above the tab bar while a rest timer runs. */
@Composable
fun RestBar() {
    val endAt by RestTimer.endAt.collectAsStateWithLifecycle()
    androidx.compose.animation.AnimatedVisibility(visible = endAt != null, enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut()) {
        RestBarBody(endAt ?: 0L)
    }
}

@Composable
private fun RestBarBody(end: Long) {
    val label by RestTimer.label.collectAsStateWithLifecycle()
    val total by RestTimer.total.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    val left = kotlin.math.ceil((end - now) / 1000.0).toLong().coerceAtLeast(0)
    LaunchedEffect(left == 0L) { if (left == 0L) buzz(ctx) }
    val st by App.instance.settings.flow.collectAsStateWithLifecycle(initialValue = null)
    Column(Modifier.fillMaxWidth().background(P.acc)) {
    val frac = if (total <= 0) 0f else (1f - left.toFloat() / total).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(3.dp).background(P.accInk.copy(alpha = 0.2f))) { Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(P.accInk)) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            androidx.compose.material3.Text(Running.formatTime(left.toInt()), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = P.accInk, lineHeight = 28.sp)
            MonoText(if (left == 0L) "Rest over · $label" else "Rest · $label", color = P.accInk.copy(alpha = 0.7f), size = 11)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("+30 s", small = true, dark = true) { RestTimer.extend(ctx, 30) }
            Btn("Skip", small = true, dark = true) { RestTimer.cancel(ctx) }
        }
    }
    }
}
