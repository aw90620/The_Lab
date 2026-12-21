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
import com.hybridsix.engine.*
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter

@Composable
fun TrainScreen(s: Settings) {
    val app = App.instance; val dao = app.db.dao(); val ctx = LocalContext.current
    val today = remember(s.startDate) { s.today() }
    var week by rememberSaveable { mutableStateOf(today.week) }
    var dayIdx by rememberSaveable { mutableStateOf(today.day.ordinal) }
    val day = Weekday.values()[dayIdx]
    val plan = s.plan
    val def = plan.day(day)

    val sets by dao.sets(plan.id, s.cycle, week, day.name).collectAsStateWithLifecycle(emptyList())
    val prevSets by dao.sets(plan.id, s.cycle, week - 1, day.name).collectAsStateWithLifecycle(emptyList())
    val sessions by dao.sessions(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val ticks by dao.recovery(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val session = sessions.firstOrNull { it.week == week && it.day == day.name } ?: SessionLog(SessionLog.id(plan.id, s.cycle, week, day.name), s.cycle, week, day.name, plan = plan.id)
    val setMap = sets.associateBy { it.id }
    val liftConfigs = s.liftConfigs
    var plateKg by remember { mutableStateOf<Double?>(null) }
    plateKg?.let { PlateSheet(it) { plateKg = null } }
    var expanded by remember { mutableStateOf(setOf<String>()) }

    fun saveSession(f: (SessionLog) -> SessionLog) = app.io { dao.upsert(f(session)) }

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

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp)) {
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
                return@Column
            }

            if (def.why.isNotBlank()) Note(def.why, size = 13)
            var total = 0; var done = 0
            def.exercises.forEach { e ->
                val r = Plans.resolve(plan, e, week, liftConfigs, s.deloadWeek)
                val tk: Double? = r.targetKg
                if (r.skipped) { Card { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3(r.name); MonoText("SKIPPED THIS WEEK", size = 11) } }; return@forEach }
                total += r.sets
                val isPu = e.lift == "pu"
                val hint = if (e.isMainLift && e.pct == null && week > 1) {
                    val tr = Plans.resolve(plan, e, week - 1, liftConfigs, s.deloadWeek).targetReps ?: 0
                    val miss = Lifting.missedLastWeek(prevSets.filter { it.exerciseId == e.id }.map { LoggedSet(it.kg.d(), it.reps.i() ?: 0, it.done) }, tr)
                    miss?.let { "W${week - 1}: missed reps at ${it.kg?.kg() ?: "?"} kg. Repeat that load this week." }
                } else null

                val exDone = (0 until r.sets).count { setMap[SetLog.id(plan.id, s.cycle, week, day.name, e.id, it)]?.done == true }
                if (exDone >= r.sets && e.id !in expanded) {
                    done += exDone
                    Card(accent = P.ok) { Row(Modifier.fillMaxWidth().clickable { expanded = expanded + e.id }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Column { H3(r.name, size = 18); MonoText("${r.sets} sets done · " + (0 until r.sets).mapNotNull { setMap[SetLog.id(plan.id, s.cycle, week, day.name, e.id, it)] }.joinToString(" · ") { (if (it.kg.isNotBlank()) "${it.kg}×" else "") + it.reps }, size = 11) }; MonoText("TAP TO EDIT", size = 10) } }
                    return@forEach
                }
                Card(accent = if (e.isMainLift) P.acc else null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) { H3(r.name); MonoText("${r.sets}×${r.reps}" + (if (r.rest > 0) " · rest ${Running.formatTime(r.rest)}" else "") + (if (r.effort.isNotBlank()) " · ${r.effort}" else ""), size = 13) }
                        if (tk != null) Column(horizontalAlignment = Alignment.End, modifier = Modifier.clickable { if (!isPu && e.lift != "chin") plateKg = tk }) {
                            androidx.compose.material3.Text((if (isPu) "+" else "") + tk.kg(), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, color = P.acc, lineHeight = 40.sp)
                            MonoText(r.pctLabel ?: if (!isPu && e.lift != "chin") "KG · TAP FOR PLATES" else "KG ADDED", size = 11)
                        }
                    }
                    if (e.note.isNotEmpty()) Note(e.note)
                    if (hint != null) Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(6.dp)).background(P.inset).padding(8.dp)) { Note(hint, color = P.warn) }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Spacer(Modifier.width(22.dp)); if (!e.noLoad) Box(Modifier.weight(1f)) { Label("kg") }; Box(Modifier.weight(1f)) { Label(if (e.isMainLift) "reps" else e.repLabel) }; Spacer(Modifier.width(52.dp))
                    }
                    for (i in 0 until r.sets) {
                        val id = SetLog.id(plan.id, s.cycle, week, day.name, e.id, i)
                        val log = setMap[id] ?: SetLog(id, s.cycle, week, day.name, e.id, i, plan = plan.id)
                        if (log.done) done++
                        val repLabel = if (e.isMainLift) "reps" else e.repLabel
                        val lt = lastTime(prevSets, e.id, i)
                        if (lt != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { Spacer(Modifier.width(22.dp)); MonoText("last week $lt", size = 10) }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.width(22.dp)) { MonoText("${i + 1}", size = 13, weight = FontWeight.Medium) }
                            if (!e.noLoad) Field(log.kg, { v -> app.io { dao.upsert(log.copy(kg = v, ts = System.currentTimeMillis())) } }, Modifier.weight(1f), placeholder = tk?.kg() ?: "kg", decimal = true, center = true, okBorder = log.done)
                            Field(log.reps, { v -> app.io { dao.upsert(log.copy(reps = v, ts = System.currentTimeMillis())) } }, Modifier.weight(1f), placeholder = r.targetReps?.toString() ?: r.reps, numeric = r.targetReps != null, center = true, okBorder = log.done)
                            CheckBtn(log.done, size = 52) {
                                val nowDone = !log.done
                                var n = log.copy(done = nowDone, ts = System.currentTimeMillis())
                                if (nowDone) {
                                    if (n.kg.isBlank() && tk != null && !e.noLoad) n = n.copy(kg = tk.kg())
                                    if (n.reps.isBlank() && r.targetReps != null) n = n.copy(reps = r.targetReps.toString())
                                    if (s.restTimerOn && r.rest > 0) {
                                        val secs = r.rest
                                        RestTimer.start(ctx, secs, "${r.name} set ${i + 2}")
                                    }
                                }
                                app.io { dao.upsert(n) }
                            }
                        }
                    }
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
                H3(if (def.title == "Engine") "Engine" else "Conditioning"); Note(condText)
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
            if (ri != null) {
                Card(accent = P.run) {
                    H3(if (plan.paces) ri.title else "PM run · ${ri.title}"); Note(ri.text)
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

            Spacer(Modifier.height(16.dp))
            SessionBar("$done / $total sets", session) { saveSession { it.copy(done = !it.done) } }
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
    val label by RestTimer.label.collectAsStateWithLifecycle()
    val end = endAt ?: return
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    val left = ((end - now) / 1000).coerceAtLeast(0)
    LaunchedEffect(left == 0L) { if (left == 0L) buzz(ctx) }
    val st by App.instance.settings.flow.collectAsStateWithLifecycle(initialValue = null)
    CountdownCues(left, st?.restBeeps ?: true)
    Row(
        Modifier.fillMaxWidth().background(P.acc).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            androidx.compose.material3.Text(Running.formatTime(left.toInt()), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = P.accInk, lineHeight = 28.sp)
            MonoText(if (left == 0L) "Rest over · $label" else "Rest · $label", color = P.accInk.copy(alpha = 0.7f), size = 11)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("+30 s", small = true, dark = true) { RestTimer.start(ctx, (left + 30).toInt(), label) }
            Btn("Skip", small = true, dark = true) { RestTimer.cancel(ctx) }
        }
    }
}
