package com.hybridsix.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.RestTimer
import com.hybridsix.app.data.*
import com.hybridsix.engine.*
import kotlinx.coroutines.delay

/** Workout mode: one exercise at a time, big target, ticks, and a full-width rest countdown between sets. */
@Composable
fun WorkoutScreen(s: Settings, week: Int, day: Weekday, onExit: () -> Unit) {
    val app = App.instance; val dao = app.db.dao(); val ctx = LocalContext.current
    val plan = s.plan; val def = plan.day(day)
    val cfgs = s.liftConfigs
    val resolved = remember(week, day, s) { def.exercises.map { Plans.resolve(plan, it, week, cfgs, s.deloadWeek) } }
    val sets by dao.sets(plan.id, s.cycle, week, day.name).collectAsStateWithLifecycle(emptyList())
    val prevSets by dao.sets(plan.id, s.cycle, week - 1, day.name).collectAsStateWithLifecycle(emptyList())
    val allSets by dao.allSets(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    var plateKg by remember { mutableStateOf<Double?>(null) }
    var pr by remember { mutableStateOf<String?>(null) }
    val clock = SessionClock(sets)
    val sessions by dao.sessions(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val session = sessions.firstOrNull { it.week == week && it.day == day.name } ?: SessionLog(SessionLog.id(plan.id, s.cycle, week, day.name), s.cycle, week, day.name, plan = plan.id)
    val setMap = sets.associateBy { it.id }
    // Start on the first exercise with sets still to do.
    var idx by remember { mutableStateOf(def.exercises.indices.firstOrNull { i -> !resolved[i].skipped && sets.count { it.exerciseId == def.exercises[i].id && it.done } < resolved[i].sets } ?: 0) }
    var finished by remember { mutableStateOf(false) }
    BackHandler { onExit() }
    val endAt by RestTimer.endAt.collectAsStateWithLifecycle()
    val restLabel by RestTimer.label.collectAsStateWithLifecycle()

    plateKg?.let { PlateSheet(it) { plateKg = null } }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { MonoText("${day.full()} · W$week" + (clock?.let { " · $it" } ?: ""), size = 11); H2(def.title, size = 22) }
            Btn("Exit", small = true) { onExit() }
        }
        // Progress dots
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            resolved.forEachIndexed { i, r ->
                val d = sets.count { it.exerciseId == def.exercises[i].id && it.done }
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i == idx) P.acc else if (d >= r.sets) P.ok else P.line))
            }
        }

        if (def.exercises.isEmpty() || finished) {
            Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                H1(if (def.exercises.isEmpty()) "Conditioning day" else "Lifting done", size = 36)
                Spacer(Modifier.height(8.dp)); Note(def.conditioningFor(week), size = 14)
                def.finisherFor(week)?.let { f -> Spacer(Modifier.height(8.dp)); Note("Finisher · ${def.finisher}: $f", color = P.ink, size = 14); Note(def.finisherNote, size = 13) }
                Spacer(Modifier.height(20.dp))
                Btn(if (session.done) "Session done ✓" else "Mark session done", primary = !session.done, on = session.done) { app.io { dao.upsert(session.copy(done = !session.done)) } }
                Spacer(Modifier.height(10.dp)); Btn("Back to Today", small = true) { onExit() }
            }
            return@Column
        }

        val e = def.exercises[idx]; val r = resolved[idx]
        val tk: Double? = r.targetKg
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(14.dp))
            MonoText("EXERCISE ${idx + 1} OF ${resolved.size}", size = 11)
            H1(r.name, size = 34)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tk != null) Box(Modifier.weight(1.2f).clickable { if (e.lift != "pu" && e.lift != "chin") plateKg = tk }) { Stat((if (e.lift == "pu") "+" else "") + tk.kg(), if (r.pctLabel != null) "kg · ${r.pctLabel!!.lowercase()}" else if (e.lift != "pu" && e.lift != "chin") "kg · tap for plates" else "kg added", Modifier, P.acc) }
                Stat("${r.sets}×${r.reps}", "sets × ${if (e.isMainLift) "reps" else e.repLabel}", Modifier.weight(1f))
                Stat(if (r.rest > 0) Running.formatTime(r.rest) else "—", "rest", Modifier.weight(1f), P.run)
            }
            if (r.effort.isNotBlank()) { Spacer(Modifier.height(6.dp)); MonoText("Effort: ${r.effort}", color = P.ink, size = 12) }
            if (e.note.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Note(e.note, size = 13) }
            if (r.skipped) { Spacer(Modifier.height(12.dp)); Note("Skipped this week. Move on.", color = P.warn, size = 14) }
            val lastAll = (0 until r.sets).mapNotNull { lastTime(prevSets, e.id, it) }
            if (lastAll.isNotEmpty()) { Spacer(Modifier.height(6.dp)); MonoText("Last week: " + lastAll.joinToString(" · "), size = 11) }
            pr?.let { if (it == e.id) { Spacer(Modifier.height(6.dp)); Pill("NEW PR · BEST ESTIMATED 1RM", P.ok) } }
            Spacer(Modifier.height(10.dp))
            for (i in 0 until (if (r.skipped) 0 else r.sets)) {
                val id = SetLog.id(plan.id, s.cycle, week, day.name, e.id, i)
                val log = setMap[id] ?: SetLog(id, s.cycle, week, day.name, e.id, i, plan = plan.id)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MonoText("${i + 1}", size = 12)
                    if (!e.noLoad) { Field(log.kg, { v -> app.io { dao.upsert(log.copy(kg = v, ts = System.currentTimeMillis())) } }, Modifier.weight(1f), placeholder = tk?.kg() ?: "kg", decimal = true, center = true, okBorder = log.done); MonoText("kg", size = 12, weight = FontWeight.Normal) }
                    Field(log.reps, { v -> app.io { dao.upsert(log.copy(reps = v, ts = System.currentTimeMillis())) } }, Modifier.weight(1f), placeholder = r.targetReps?.toString() ?: "", numeric = true, center = true, okBorder = log.done)
                    MonoText(if (e.isMainLift) "reps" else e.repLabel, size = 12, weight = FontWeight.Normal)
                    CheckBtn(log.done) {
                        val nowDone = !log.done
                        var n = log.copy(done = nowDone, ts = System.currentTimeMillis())
                        if (nowDone) {
                            if (n.kg.isBlank() && tk != null && !e.noLoad) n = n.copy(kg = tk.kg())
                            if (n.reps.isBlank() && r.targetReps != null) n = n.copy(reps = r.targetReps.toString())
                            if (e.isMainLift && isPr(allSets.filter { it.id != n.id }, e.id, n.kg.d(), n.reps.i() ?: 0)) { pr = e.id; buzz(ctx, 120) }
                            val last = i == r.sets - 1
                            if (s.restTimerOn && r.rest > 0) RestTimer.start(ctx, r.rest, if (last) "next exercise" else "${r.name} set ${i + 2}")
                        }
                        app.io { dao.upsert(n) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Btn("‹ Previous", small = true, enabled = idx > 0) { idx-- }
                if (idx < resolved.size - 1) Btn("Next exercise ›", primary = true, small = true) { idx++ }
                else Btn("Finish lifting", primary = true, small = true) { finished = true }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Rest panel
        val end = endAt
        if (end != null) {
            var now by remember { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(end) { while (true) { now = System.currentTimeMillis(); delay(200) } }
            val left = ((end - now) / 1000).coerceAtLeast(0)
            LaunchedEffect(left == 0L) { if (left == 0L) buzz(ctx) }
            val total = r.rest.coerceAtLeast(1)
            Column(Modifier.fillMaxWidth().background(P.ink).padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        MonoText(if (left == 0L) "REST OVER" else "REST", color = P.bg.copy(alpha = 0.7f), size = 11)
                        Text(Running.formatTime(left.toInt()), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 56.sp, color = if (left == 0L) P.acc else P.bg, lineHeight = 56.sp)
                        MonoText(restLabel, color = P.bg.copy(alpha = 0.7f), size = 11)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("+30 s", small = true, inverse = true) { RestTimer.start(ctx, (left + 30).toInt(), restLabel) }
                        Btn(if (left == 0L) "Go" else "Skip", small = true, inverse = true) { RestTimer.cancel(ctx) }
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).padding(top = 2.dp).clip(RoundedCornerShape(3.dp)).background(P.bg.copy(alpha = 0.2f))) { Box(Modifier.fillMaxWidth((left.toFloat() / total).coerceIn(0f, 1f)).fillMaxHeight().background(P.acc)) }
            }
        }
    }
}
