package com.hybridsix.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.RestTimer
import com.hybridsix.app.data.*
import com.hybridsix.engine.*
import kotlinx.coroutines.delay
import java.io.File

/**
 * Workout mode: one exercise (or one superset group) at a time, warm-up ramp, big target, ticks with RIR,
 * a full-width rest countdown between sets, and a summary card at the end.
 */
@Composable
fun WorkoutScreen(s: Settings, week: Int, day: Weekday, onExit: () -> Unit) {
    val app = App.instance; val dao = app.db.dao(); val ctx = LocalContext.current
    val plan = s.plan; val def = plan.day(day)
    val cfgs = s.liftConfigs
    val resolved = remember(week, day, s) { s.exercises(def).map { resolveEx(s, plan, it, week, day) } }
    val groups = remember(resolved) { groups(resolved.map { it.name }) }
    val setsLoaded by dao.sets(plan.id, s.cycle, week, day.name).collectAsStateWithLifecycle(null)
    val sets = setsLoaded ?: emptyList()
    val prevSets by dao.sets(plan.id, s.cycle, week - 1, day.name).collectAsStateWithLifecycle(emptyList())
    val allSets by dao.allSets(plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
    val sessionsLoaded by dao.sessions(plan.id, s.cycle).collectAsStateWithLifecycle(null)
    val sessions = sessionsLoaded ?: emptyList()
    val session = sessions.firstOrNull { it.week == week && it.day == day.name } ?: SessionLog(SessionLog.id(plan.id, s.cycle, week, day.name), s.cycle, week, day.name, plan = plan.id)
    val setMap = sets.associateBy { it.id }
    fun doneCount(i: Int) = sets.count { it.exerciseId == s.exercises(def)[i].id && it.done }
    // The exercise in view. −1 until the sets have loaded, then the first unfinished group; survives rotation and re-opening.
    var gi by rememberSaveable(plan.id, week, day) { mutableStateOf(-1) }
    var finished by remember { mutableStateOf(com.hybridsix.app.LaunchTab.summary) }
    LaunchedEffect(setsLoaded != null) { if (gi < 0 && setsLoaded != null) gi = groups.indices.firstOrNull { g -> groups[g].any { i -> !resolved[i].skipped && doneCount(i) < resolved[i].sets } } ?: (groups.size - 1).coerceAtLeast(0) }
    if (gi < 0) { Box(Modifier.fillMaxSize().background(P.bg)); return }
    var plateKg by remember { mutableStateOf<Double?>(null) }
    val prs = remember { mutableStateListOf<String>() }
    var showWarmup by remember { mutableStateOf(setOf<String>()) }
    val clock = SessionClock(sets)
    BackHandler { onExit() }
    val endAt by RestTimer.endAt.collectAsStateWithLifecycle()
    val restLabel by RestTimer.label.collectAsStateWithLifecycle()
    plateKg?.let { PlateSheet(it) { plateKg = null } }
    var guideFor by remember { mutableStateOf<ExerciseDef?>(if (com.hybridsix.app.LaunchTab.guide) s.exercises(def).firstOrNull() else null) }
    var historyFor by remember { mutableStateOf<Pair<String, String>?>(if (com.hybridsix.app.LaunchTab.history) s.exercises(def).firstOrNull()?.let { it.id to (it.name ?: Plans.guide[it.id]?.name ?: it.id) } else null) }
    guideFor?.let { ExerciseSheet(s, it) { guideFor = null } }
    historyFor?.let { HistorySheet(s, it.first, it.second) { historyFor = null } }
    // Keep the screen on while the workout is open.
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(s.keepScreenOn) { view.keepScreenOn = s.keepScreenOn; onDispose { view.keepScreenOn = false } }
    // Auto-advance: when every set in the current group is done and the rest timer ends, move on.
    val groupDone = groups.getOrNull(gi)?.all { i -> resolved[i].skipped || doneCount(i) >= resolved[i].sets } == true
    // Auto-advance only after a tick in this visit — reopening a done session to edit must not bounce back to the summary.
    var tickedHere by remember { mutableStateOf(false) }
    LaunchedEffect(groupDone, endAt, tickedHere) {
        if (s.autoAdvance && groupDone && tickedHere && !finished && s.exercises(def).isNotEmpty()) {
            tickedHere = false
            val end = endAt
            if (end != null) delay((end - System.currentTimeMillis()).coerceAtLeast(0)) else delay(1200)
            if (gi < groups.size - 1) gi++ else { RestTimer.cancel(ctx); finished = true }
        }
    }
    // Finishing lifting marks the session done; one tap less.
    // Never write the session before it has loaded: an upsert of the blank default would erase the run log and the watch record.
    LaunchedEffect(finished, sessionsLoaded != null) { if (finished && sessionsLoaded != null && !session.done) app.io { dao.upsert(session.copy(done = true)) } }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { MonoText("${day.full()} · W$week" + (clock?.let { " · $it" } ?: ""), size = 11); H1(def.title, size = 22) }
            Btn("Exit", small = true) { val n = sets.count { it.done && !it.exerciseId.startsWith("wu:") }; if (n > 0 && !finished) android.widget.Toast.makeText(ctx, "Saved · $n set" + (if (n == 1) "" else "s"), android.widget.Toast.LENGTH_SHORT).show(); onExit() }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            groups.forEachIndexed { g, idxs ->
                val all = idxs.all { i -> resolved[i].skipped || doneCount(i) >= resolved[i].sets }
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (g == gi) P.acc else if (all) P.ok else P.line))
            }
        }

        if (s.exercises(def).isEmpty() || finished) {
            SummaryView(s, def, week, day, sets, prs, session, clock, loaded = sessionsLoaded != null, onEdit = { finished = false }, onReopen = { finished = false; app.io { dao.upsert(session.copy(done = false)) } }) { onExit() }
            return@Column
        }
        // A session already marked done stays fully editable; one tap back to its summary.
        if (session.done) Row(Modifier.fillMaxWidth().background(P.card).clickable { finished = true }.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { MonoText("SESSION DONE · EDITING", color = P.ok, size = 11); MonoText("SUMMARY ›", size = 11) }

        val idxs = groups[gi]
        val isSuperset = idxs.size > 1
        // Logging one set: fills kg/reps from the plan, flags PRs, starts the rest timer with the lock-screen chain.
        fun tick(gpos: Int, i: Int, log: SetLog) {
            val e = s.exercises(def)[i]; val r = resolved[i]; val tk: Double? = r.targetKg
            val i2 = log.setIndex; val nowDone = !log.done
            var n = log.copy(done = nowDone, ts = System.currentTimeMillis())
            if (nowDone) {
                tickedHere = true
                haptic(ctx, s, Haptic.SET)
                if (n.kg.isBlank() && tk != null && !e.noLoad) n = n.copy(kg = tk.kg())
                if (n.reps.isBlank() && r.targetReps != null) n = n.copy(reps = r.targetReps.toString())
                if (e.isMainLift && isPr(allSets.filter { it.id != n.id && !it.isWarmup }, e.id, n.kg.d(), n.reps.i() ?: 0)) { if (!prs.contains(e.id)) prs += e.id; haptic(ctx, s, Haptic.PR) }
                val last = i2 == r.sets - 1
                val next = if (isSuperset && gpos < idxs.size - 1) resolved[idxs[gpos + 1]].name.take(28) else if (isSuperset && !last) resolved[idxs[0]].name.take(28) + " set ${i2 + 2}" else if (last) "next exercise" else "${r.name.take(28)} set ${i2 + 2}"
                val spec = if (!last && !isSuperset) com.hybridsix.app.NextSet(plan.id, s.cycle, week, day.name, e.id, i2 + 1, r.sets, tk?.takeIf { !e.noLoad }?.kg() ?: "", r.targetReps?.toString() ?: r.reps, r.rest, r.name.take(28)) else null
                if (s.restTimerOn && r.rest > 0) RestTimer.start(ctx, r.rest, next, spec)
            } else haptic(ctx, s, Haptic.TAP)
            app.io { dao.upsert(n) }
        }
        // The next set to log in this group: supersets alternate, so it's the exercise with the fewest done sets.
        val nextUndone: Triple<Int, Int, SetLog>? = idxs.withIndex().filter { !resolved[it.value].skipped && doneCount(it.value) < resolved[it.value].sets }
            .minByOrNull { doneCount(it.value) }?.let { (gpos, i) -> val k = doneCount(i); val id = SetLog.id(plan.id, s.cycle, week, day.name, s.exercises(def)[i].id, k); Triple(gpos, i, setMap[id] ?: SetLog(id, s.cycle, week, day.name, s.exercises(def)[i].id, k, plan = plan.id)) }

        var dragX by remember { mutableStateOf(0f) }
        Column(Modifier.weight(1f).pointerInput(gi) { detectHorizontalDragGestures(onDragStart = { dragX = 0f }, onDragEnd = { if (dragX < -120f && gi < groups.size - 1) gi++ else if (dragX > 120f && gi > 0) gi-- }) { _, dx -> dragX += dx } }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(14.dp))
            // Tap the header for the list of exercises and jump anywhere.
            var jump by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().clickable { jump = !jump }, horizontalArrangement = Arrangement.SpaceBetween) {
                MonoText(if (isSuperset) "SUPERSET ${supersetKey(resolved[idxs[0]].name)} · ${gi + 1} OF ${groups.size} · ALTERNATE SETS" else "EXERCISE ${gi + 1} OF ${groups.size}", size = 11)
                MonoText(if (jump) "▾ LIST" else "▸ LIST", size = 11)
            }
            if (jump) Card {
                groups.forEachIndexed { g, gIdx ->
                    val done = gIdx.sumOf { doneCount(it) }; val tot = gIdx.sumOf { if (resolved[it].skipped) 0 else resolved[it].sets }
                    Row(Modifier.fillMaxWidth().clickable { gi = g; jump = false }.padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) { StepDot(g, tot > 0 && done >= tot); Spacer(Modifier.width(10.dp)); Note(gIdx.joinToString(" + ") { resolved[it].name }, color = if (g == gi) P.acc else P.ink, size = 14) }
                        MonoText("$done/$tot", size = 11)
                    }
                }
            }
            idxs.forEachIndexed { gpos, i ->
                val e = s.exercises(def)[i]; val r = resolved[i]; val tk: Double? = r.targetKg
                val bwLift = e.lift == "pu" || e.lift == "chin"
                if (gpos > 0) { Spacer(Modifier.height(14.dp)); Divider(); Spacer(Modifier.height(10.dp)) }
                // Name, the three numbers, then the table — above the fold. Everything else folds under DETAILS.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.weight(1f).clickable { historyFor = e.id to r.name }) { H1(r.name, size = if (isSuperset) 26 else 32) }; Box(Modifier.clickable { historyFor = e.id to r.name }) { Pill("HISTORY", P.mute) }; Box(Modifier.clickable { guideFor = e }) { Pill("HOW", P.mute) } }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (tk != null) Box(Modifier.weight(1.2f).clickable { if (!bwLift) plateKg = tk }) { Stat((if (bwLift) "+" else "") + s.dk(tk), if (r.pctLabel != null) "${s.units} · ${r.pctLabel!!.lowercase()}" else if (!bwLift) "${s.units} · tap for plates" else "${s.units} added", Modifier, P.acc) }
                    Stat("${r.sets}×${r.reps}", "sets × ${if (e.isMainLift) "reps" else e.repLabel}", Modifier.weight(1f))
                    Stat(if (r.rest > 0) Running.formatTime(r.rest) else "—", "rest", Modifier.weight(1f), P.run)
                }
                if (r.skipped) { Spacer(Modifier.height(12.dp)); Note("Skipped this week. Move on.", color = P.warn, size = 14) }
                androidx.compose.animation.AnimatedVisibility(prs.contains(e.id), enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.4f)) + androidx.compose.animation.fadeIn()) { Column { Spacer(Modifier.height(8.dp)); PrBanner() } }
                if (!r.skipped) {
                    val rows = (0 until r.sets).map { i2 -> val id = SetLog.id(plan.id, s.cycle, week, day.name, e.id, i2); SetRow(i2, setMap[id] ?: SetLog(id, s.cycle, week, day.name, e.id, i2, plan = plan.id), lastTime(prevSets, e.id, i2)) }
                    val miss = r.targetReps?.let { tr -> rows.filter { it.log.done }.maxByOrNull { it.index }?.let { last -> val reps = last.log.reps.i(); val kgUsed = last.log.kg.d() ?: tk; if (reps != null && reps > 0 && reps < tr && kgUsed != null && rows.any { !it.log.done }) Triple(last.index + 1, tr - reps, Adapt.nextSetLoad(kgUsed, tr - reps)!!) else null } }
                    if (miss != null) { Spacer(Modifier.height(6.dp)); Note("Set ${miss.first} was ${miss.second} short → next set ${if (bwLift) "+" else ""}${miss.third.kg()} kg (−${if (miss.second >= 3) 10 else 5}%).", color = P.warn, size = 13) }
                    Spacer(Modifier.height(8.dp))
                    SetTable(
                        rows, showKg = !e.noLoad, kgPlaceholder = (if (miss != null && !bwLift) s.dk(miss.third) else tk?.let { s.dk(it) }) ?: s.units, repsPlaceholder = r.targetReps?.toString() ?: r.reps,
                        repsLabel = if (e.isMainLift) "reps" else e.repLabel, repsNumeric = r.targetReps != null,
                        onKg = { log, v -> app.io { dao.upsert(log.copy(kg = v, ts = System.currentTimeMillis())) } },
                        onReps = { log, v -> app.io { dao.upsert(log.copy(reps = v, ts = System.currentTimeMillis())) } },
                        onTick = { log -> tick(gpos, i, log) },
                        unit = s.units, toDisplay = { s.dkStr(it) }, fromDisplay = { s.fromDk(it) },
                    )
                }
                // DETAILS: warm-up, effort, notes, one-tap "all as planned".
                val hasDetails = (e.isMainLift && tk != null && !r.skipped) || r.effort.isNotBlank() || e.note.isNotEmpty() || s.exNotes[e.id] != null
                if (hasDetails) {
                    val open = e.id in showWarmup
                    Row(Modifier.fillMaxWidth().clickable { showWarmup = if (open) showWarmup - e.id else showWarmup + e.id }.padding(top = 8.dp)) { MonoText(if (open) "▾ DETAILS" else "▸ DETAILS" + (if (e.isMainLift && tk != null) " · WARM-UP" else "") + (if (e.note.isNotEmpty() || s.exNotes[e.id] != null) " · NOTES" else ""), size = 11) }
                    if (open) {
                        if (r.effort.isNotBlank()) { Spacer(Modifier.height(4.dp)); MonoText("Effort: ${r.effort}", color = P.ink, size = 12) }
                        if (e.note.isNotEmpty()) { Spacer(Modifier.height(4.dp)); Note(e.note, size = 13) }
                        s.exNotes[e.id]?.let { Spacer(Modifier.height(4.dp)); MonoText("YOUR NOTE · $it", color = P.ink, size = 11) }
                        if (e.isMainLift && tk != null && !r.skipped) warmups(tk, bwLift).forEachIndexed { wi, w ->
                            val id = SetLog.id(plan.id, s.cycle, week, day.name, "wu:" + e.id, wi)
                            val log = setMap[id] ?: SetLog(id, s.cycle, week, day.name, "wu:" + e.id, wi, plan = plan.id)
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MonoText("w${wi + 1}", size = 11)
                                Note((w.kg?.let { "${it.kg()} kg" } ?: "bodyweight") + " × ${w.reps}", color = P.ink, size = 14)
                                MonoText(w.label, size = 11)
                                Spacer(Modifier.weight(1f))
                                CheckBtn(log.done) { app.io { dao.upsert(log.copy(done = !log.done, kg = w.kg?.kg() ?: "", reps = w.reps.toString(), ts = System.currentTimeMillis())) } }
                            }
                        }
                        if (!r.skipped && doneCount(i) < r.sets) {
                            Spacer(Modifier.height(8.dp))
                            Btn("All ${r.sets} sets as planned", small = true) {
                                val now = System.currentTimeMillis()
                                val rows = (0 until r.sets).map { k -> val id = SetLog.id(plan.id, s.cycle, week, day.name, e.id, k); val log = setMap[id] ?: SetLog(id, s.cycle, week, day.name, e.id, k, plan = plan.id); log.copy(done = true, kg = if (log.kg.isBlank() && tk != null && !e.noLoad) tk.kg() else log.kg, reps = if (log.reps.isBlank()) (r.targetReps?.toString() ?: r.reps) else log.reps, ts = now) }
                                app.io { dao.upsertSets(rows) }; haptic(ctx, s, Haptic.SET)
                                if (s.restTimerOn && r.rest > 0 && !(isSuperset && gpos < idxs.size - 1)) RestTimer.start(ctx, r.rest, if (gi < groups.size - 1) "next exercise" else "finish")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(90.dp))
        }
        val end = endAt
        if (end != null) {
            var now by remember { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(end) { while (true) { now = System.currentTimeMillis(); delay(200) } }
            val left = kotlin.math.ceil((end - now) / 1000.0).toLong().coerceAtLeast(0)
            val restTotal by RestTimer.total.collectAsStateWithLifecycle()
            val total = restTotal.coerceAtLeast(1)
            Column(Modifier.fillMaxWidth().background(P.acc).padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        MonoText(if (left == 0L) "REST OVER" else "REST", color = P.accInk.copy(alpha = 0.7f), size = 11)
                        Text(Running.formatTime(left.toInt()), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 48.sp, color = P.accInk, lineHeight = 48.sp)
                        MonoText("then: $restLabel", color = P.accInk.copy(alpha = 0.7f), size = 11)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("+30 s", small = true, dark = true) { RestTimer.extend(ctx, 30) }
                        Btn(if (left == 0L) "Go" else "Skip", small = true, dark = true) { RestTimer.cancel(ctx) }
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).padding(top = 2.dp).clip(RoundedCornerShape(3.dp)).background(P.accInk.copy(alpha = 0.25f))) { Box(Modifier.fillMaxWidth((left.toFloat() / total).coerceIn(0f, 1f)).fillMaxHeight().background(P.accInk)) }
            }
        }
        // Bottom bar, thumb reach: previous · the next set, one tap · next. The rest banner sits above it.
        val nu = nextUndone
        Row(Modifier.fillMaxWidth().background(P.card).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Btn("‹", small = true, enabled = gi > 0) { gi-- }
            if (nu != null) { val (gpos, i, log) = nu; val r = resolved[i]; val e = s.exercises(def)[i]
                val timedSec = Regex("^(\\d+)\\s*s(ec)?$").find((log.reps.ifBlank { r.reps }).trim())?.groupValues?.get(1)?.toIntOrNull() ?: if (e.repLabel == "s" || e.repLabel == "sec") (log.reps.ifBlank { r.reps }).trim().toIntOrNull() else null
                if (timedSec != null) {
                    // Timed set: the button runs the clock, then logs the set itself.
                    var tEnd by remember(log.id) { mutableStateOf<Long?>(null) }
                    var tNow by remember { mutableStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(tEnd) { val e2 = tEnd ?: return@LaunchedEffect; while (System.currentTimeMillis() < e2) { tNow = System.currentTimeMillis(); delay(200) }; tEnd = null; haptic(ctx, s, Haptic.SET); tick(gpos, i, log.copy(reps = "$timedSec s")) }
                    val leftT = tEnd?.let { kotlin.math.ceil((it - tNow) / 1000.0).toInt().coerceAtLeast(0) }
                    Btn(if (leftT != null) "Hold… $leftT s" else "Start set ${log.setIndex + 1} · $timedSec s ▶", primary = true, modifier = Modifier.weight(1f)) { if (tEnd == null) { haptic(ctx, s, Haptic.TAP); tEnd = System.currentTimeMillis() + timedSec * 1000L } }
                } else Btn("Set ${log.setIndex + 1} done ✓ · ${(log.kg.ifBlank { r.targetKg?.let { s.dk(it) } ?: "" })}${if (log.kg.isNotBlank() || r.targetKg != null) " ${s.units} × " else ""}${log.reps.ifBlank { r.targetReps?.toString() ?: r.reps }}", primary = true, modifier = Modifier.weight(1f)) { tick(gpos, i, log) }
            } else if (gi < groups.size - 1) Btn("Next exercise ›", primary = true, modifier = Modifier.weight(1f)) { gi++ }
            else Btn("Finish lifting ✓", primary = true, modifier = Modifier.weight(1f)) { RestTimer.cancel(ctx); finished = true }
            Btn("›", small = true, enabled = gi < groups.size - 1) { gi++ }
        }

    }
}

data class BestLine(val name: String, val best: String, val sets: Int, val pr: Boolean)

fun summarise(s: Settings, sets: List<SetLog>, prs: List<String>, def: DayDef, clock: String?, watch: com.hybridsix.engine.Watch? = null, session: SessionLog? = null, week: Int = 1): Summary {
    val work = sets.filter { it.done && !it.isWarmup }
    val vol = work.sumOf { (it.kg.d() ?: 0.0) * (it.reps.i() ?: 0) }
    val ts = work.map { it.ts }.filter { it > 0 }
    // The day's run (or its replacement): headline on a run day, a line on a lift day.
    val ri = session?.let { runInfo(s, def, week) }
    val swapped = session != null && session.runSwap.isNotBlank() && session.runSwap != "Rest"
    val runMin = session?.runA?.takeIf { it.isNotBlank() }?.let { a -> if (a.contains(":")) Running.parseTime(a)?.div(60) else a.toDoubleOrNull()?.toInt() }
    val runHr = session?.runHr?.trim()?.toIntOrNull()
    val runKm = session?.runDistance?.toDoubleOrNull() ?: 0.0
    val runLine = if (ri != null && session != null && session.runSwap != "Rest") BestLine(
        if (swapped) "${session.runSwap} (for the run)" else ri.title,
        listOfNotNull((watch?.minutes ?: runMin)?.let { "$it min" }, if (runKm > 0.3) "%.1f km".format(runKm) else null, (watch?.hr ?: runHr)?.let { "$it bpm" }).joinToString(" · ").ifBlank { if (session.runLogged()) "✓" else "–" }, 0, false) else null
    val title = if (swapped && vol > 0) "${def.title} + ${session!!.runSwap}" else if (swapped) session!!.runSwap else def.title
    val liftMin = clock?.let { Running.parseTime(it) }?.div(60) ?: if (ts.size >= 2) ((ts.max() - ts.min()) / 60000).toInt() else 0
    val watchIsLift = watch != null && Regex("strength|training|hiit|cardio|gym", RegexOption.IGNORE_CASE).containsMatchIn(watch.sport)
    val cardioMin = watch?.takeIf { !watchIsLift }?.minutes ?: runMin
    // Watch covered the whole session → its minutes; watch covered only the cardio → cardio + the lifting clock.
    val mins = if (watch != null && (watchIsLift || vol <= 0.0)) watch.minutes else (cardioMin ?: 0) + liftMin
    val exs = s.exercises(def)
    val best = exs.mapNotNull { e ->
        val ss = work.filter { it.exerciseId == e.id }; if (ss.isEmpty()) return@mapNotNull null
        val top = ss.maxByOrNull { (it.kg.d() ?: 0.0) * 1000 + (it.reps.i() ?: 0) }!!
        val name = (s.swaps[e.id] ?: e.name ?: s.plan.lift(e.lift!!).name).replace(Regex("^[A-D]\\d "), "")
        BestLine(name, if (top.kg.isBlank() && (top.reps.isBlank() || top.reps.trim() == "1")) "✓" else (if (top.kg.isNotBlank()) "${s.dkStr(top.kg)} ${s.units} × " else "") + top.reps.ifBlank { "✓" }, ss.size, e.id in prs)
    }
    val prNames = prs.mapNotNull { id -> exs.firstOrNull { it.id == id }?.let { it.name ?: s.plan.lift(it.lift!!).name } }
    return Summary(mins, work.size, roundHalfUp(vol), prNames, best, watch, title, runLine, if (watch != null && watch.km > 0.3) watch.km else runKm, watch?.hr ?: runHr)
}

/** The four numbers on the card. From the watch when it recorded the day (minutes, HR, calories, then kg or km); otherwise what the app counted. */
fun tilesOf(s: Settings, sum: Summary): List<Triple<String, String, Int>> {
    val w = sum.watch; val lifted = sum.volumeKg > 0
    val out = ArrayList<Triple<String, String, Int>>()
    out += Triple("${sum.minutes}", "MIN", 0)
    if (w != null) { out += Triple(w.hr?.toString() ?: "–", "AVG BPM", 0); out += Triple(w.kcal?.toString() ?: "–", "KCAL", 0) }
    else if (sum.run != null) { sum.runHr?.let { out += Triple("$it", "AVG BPM", 0) } }
    if (sum.runKm > 0.3) out += Triple("%.1f".format(sum.runKm), "KM", 1)
    if (lifted) { if (w == null) out += Triple("${sum.sets}", "SETS", 0); out += Triple(s.dk(sum.volumeKg.toDouble()), "${s.units.uppercase()} LIFTED", 1) }
    if (lifted || sum.prs.isNotEmpty()) out += Triple("${sum.prs.size}", "PR${if (sum.prs.size == 1) "" else "S"}", if (sum.prs.isNotEmpty()) 2 else 0)
    if (out.size == 1 && sum.sets > 0) out += Triple("${sum.sets}", "SETS", 0)
    return out.take(4)
}

@Composable
private fun SummaryView(s: Settings, def: DayDef, week: Int, day: Weekday, sets: List<SetLog>, prs: List<String>, session: SessionLog, clock: String?, loaded: Boolean = true, onEdit: () -> Unit = {}, onReopen: () -> Unit = {}, onExit: () -> Unit) {
    val app = App.instance; val dao = app.db.dao(); val ctx = LocalContext.current
    val plan = s.plan
    val sum = summarise(s, sets, prs, def, clock, com.hybridsix.engine.Watch.parse(session.watch), session, week)
    // Finishing marks the session done; no extra tap.
    LaunchedEffect(loaded, session.done) { if (loaded && !session.done) dao.upsert(session.copy(done = true)) }
    LaunchedEffect(loaded) { if (loaded && com.hybridsix.app.LaunchTab.share) runCatching { shareSummary(ctx, s, def.title, week, sum, s.start.plusWeeks((week - 1).toLong()).plusDays(day.ordinal.toLong())) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp))) {
            Image(painterResource(if (s.theme == "light") com.hybridsix.app.R.drawable.wolf_done_white else com.hybridsix.app.R.drawable.wolf_done), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, if (s.theme == "light") Color(0xCCFBF9F5) else Color(0xCC0A0A0B)))))
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) { MonoText("${sum.title.uppercase()} · W$week · ${s.start.plusWeeks((week - 1).toLong()).plusDays(day.ordinal.toLong()).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM"))}", color = P.ink, size = 11); H1(if (sum.run != null && sum.volumeKg == 0) "Session complete" else "Workout complete", size = 34) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tilesOf(s, sum).forEach { (v, l, tone) -> Stat(v, l.lowercase(), Modifier.weight(1f), when (tone) { 1 -> P.acc; 2 -> P.ok; else -> if (v == "–") P.mute else P.ink }) }
        }
        sum.watch?.let { w -> MonoText("⌚ ${w.sport} · ${Running.formatTime(w.sec)}" + (w.maxHr?.let { " · max $it bpm" } ?: "") + (if (w.km > 0.3) " · %.2f km".format(w.km) else ""), size = 11, modifier = Modifier.padding(top = 6.dp)) }
            ?: run {
                var hmsg by remember { mutableStateOf("") }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Note(if (s.healthOn) "From the watch:" else "HR and kcal come from the watch via Health Connect.", size = 11, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    if (s.healthOn) AsyncBtn("Pull from the watch ⌚", primary = true) { val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { refreshHealth(ctx) }; if (n > 0) "$n pulled" else null }
                    else ConnectHealthButton(s) { hmsg = it }
                }
                if (hmsg.isNotBlank()) Note(hmsg, color = P.ink, size = 12)
            }
        Spacer(Modifier.height(12.dp))
        Card {
            (listOfNotNull(sum.run) + sum.bestLines).forEachIndexed { i, b ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) { Note(b.name, color = P.ink, size = 15); if (b.pr) { Spacer(Modifier.width(8.dp)); Pill("PR", P.ok) } }
                    Column(horizontalAlignment = Alignment.End) { MonoText(b.best, color = P.ink, size = 13); if (b.sets > 1 || (b.sets == 1 && b.best != "✓")) MonoText("${b.sets} set${if (b.sets == 1) "" else "s"}", size = 10) }
                }
            }
            if (sum.bestLines.isEmpty() && sum.run == null) Note("No sets logged.", size = 13)
        }
        Spacer(Modifier.height(16.dp))
        if (!s.shareHint) Note("Share makes a picture card of today's numbers.", size = 12, modifier = Modifier.fillMaxWidth())
        Btn("Share", primary = true, modifier = Modifier.fillMaxWidth()) { if (!s.shareHint) App.instance.save { it.copy(shareHint = true) }; runCatching { shareSummary(ctx, s, def.title, week, sum, s.start.plusWeeks((week - 1).toLong()).plusDays(day.ordinal.toLong())) } }
        Spacer(Modifier.height(8.dp))
        Btn("Done", modifier = Modifier.fillMaxWidth()) { onExit() }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Edit sets", small = true) { onEdit() }; Btn("Not finished yet", small = true) { onReopen() } }
        Note("Edit keeps it done · Not finished reopens it.", size = 11)
        Spacer(Modifier.height(16.dp))
    }
}

/** Share card (1080×1350): your profile photo as the background, the session name, four numbers, the lifts. */
fun shareSummary(ctx: Context, s: Settings, title: String, week: Int, sum: Summary, date: java.time.LocalDate = java.time.LocalDate.now()) {
    val w = 1080; val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
    c.drawColor(0xFF0A0A0B.toInt())
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    // Background: the profile photo (or the wolf), cover-scaled, under a gradient that keeps the numbers readable.
    val photo = s.avatarFile.takeIf { it.isNotBlank() }?.let { File(ctx.filesDir, it) }?.takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
        ?: android.graphics.BitmapFactory.decodeResource(ctx.resources, if (s.theme == "light") com.hybridsix.app.R.drawable.wolf_done_white else com.hybridsix.app.R.drawable.wolf_done)
    if (photo != null) {
        val sc = maxOf(w.toFloat() / photo.width, h.toFloat() / photo.height)
        val dw = photo.width * sc; val dh = photo.height * sc
        c.drawBitmap(photo, null, android.graphics.RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0x55000000, 0x99000000.toInt(), 0xF20A0A0B.toInt()), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
    val acc = 0xFFE8851C.toInt(); val ink = 0xFFFFFFFF.toInt(); val mute = 0xFFC9C4BC.toInt(); val ok = 0xFF62C48C.toInt()
    fun text(t: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = true, right: Boolean = false) { p.color = color; p.textSize = size; p.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL); p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT; p.setShadowLayer(6f, 0f, 2f, 0x99000000.toInt()); c.drawText(t, x, y, p); p.clearShadowLayer() }
    // Only the session name and the date above the numbers.
    text(date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")).uppercase() + " · W$week", 80f, 640f, 26f, mute)
    val ttl = sum.title.ifBlank { title }
    text(ttl.uppercase(), 80f, 730f, if (ttl.length > 14) 72f else 92f, ink)
    val tiles = tilesOf(s, sum)
    val tw = (w - 160 - (tiles.size - 1) * 16) / tiles.size.toFloat()
    tiles.forEachIndexed { i, (v, l, tone) -> val x = 80f + i * (tw + 16); p.color = 0x8C101012.toInt(); c.drawRoundRect(x, 780f, x + tw, 930f, 20f, 20f, p); text(v, x + 20f, 876f, if (v.length > 4) 48f else 64f, when (tone) { 1 -> acc; 2 -> ok; else -> ink }); text(l, x + 20f, 912f, 22f, mute) }
    var y = 1010f
    (listOfNotNull(sum.run) + sum.bestLines).take(5).forEach { b ->
        p.textSize = 32f; p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL); val room = (w - 160f) - p.measureText(b.best) - 24f
        var nm = b.name; while (nm.length > 4 && p.measureText(nm + (if (b.pr) "  ★ PR" else "")) > room) nm = nm.dropLast(2).trimEnd() + "…"
        text(nm + (if (b.pr) "  ★ PR" else ""), 80f, y, 32f, if (b.pr) ok else ink, bold = false)
        text(b.best, w - 80f, y, 32f, ink, right = true)
        y += 50f
    }
    if (sum.bestLines.size > 5) text("+${sum.bestLines.size - 5} more lifts", 80f, h - 70f, 24f, mute, bold = false)
    sum.watch?.let { wt -> text("⌚ " + listOfNotNull(wt.sport.uppercase(), Running.formatTime(wt.sec), wt.maxHr?.let { "MAX $it BPM" }, if (wt.km > 0.3) "%.2f KM".format(wt.km) else null).joinToString(" · "), w - 80f, h - 70f, 22f, mute, bold = false, right = true) }
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = File(dir, "wolf-workout.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    if (com.hybridsix.app.BuildConfig.DEBUG && com.hybridsix.app.LaunchTab.share) { f.copyTo(File(ctx.getExternalFilesDir(null), "share.png"), overwrite = true); return }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share workout"))
}


/** The PR moment: a pulsing gold card. Shown the instant the set that beats your best is ticked. */
@Composable
fun PrBanner() {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "pr")
    val glow by inf.animateFloat(initialValue = 0.55f, targetValue = 1f, animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "glow")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.ok.copy(alpha = glow)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        androidx.compose.material3.Text("🏆", fontSize = 22.sp)
        Column { androidx.compose.material3.Text("NEW PR", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White, lineHeight = 18.sp); MonoText("Best estimated 1RM on this lift", color = Color.White.copy(alpha = 0.85f), size = 11) }
    }
}
