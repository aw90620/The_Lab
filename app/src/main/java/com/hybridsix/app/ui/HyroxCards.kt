package com.hybridsix.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.SessionLog
import com.hybridsix.app.data.Settings
import com.hybridsix.engine.Hyrox
import com.hybridsix.engine.Running
import kotlinx.coroutines.delay

private fun fmtS(s: Int?) = s?.let { Running.formatTime(it) } ?: ""
private fun inSec(v: String): Int? = Running.parseTime(v)?.takeIf { it > 0 }

/** Race simulation logger: a split per run and station, roxzone, total, projection and where the time goes. */
@Composable
fun SimCard(s: Settings, session: SessionLog, n: Int, save: ((SessionLog) -> SessionLog) -> Unit) {
    val sim = remember(session.sim) { Hyrox.Sim.parse(session.sim) }
    val g = s.hyroxGoal; val t = Hyrox.targets(g)
    fun put(f: (Hyrox.Sim) -> Hyrox.Sim) = save { it.copy(sim = f(Hyrox.Sim.parse(it.sim)).encode()) }
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3(if (n >= 8) "Race simulation" else "Half simulation"); MonoText("${sim.logged(n)} / ${n * 2} SPLITS", size = 10) }
        @Composable fun row(label: String, v: Int?, budget: Int, onChange: (Int?) -> Unit) {
            var txt by remember(v) { mutableStateOf(fmtS(v)) }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Note(label, color = P.ink, size = 13, modifier = Modifier.weight(1.4f))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MonoText(if (v == null) "budget ${fmtS(budget)}" else (if (v - budget < 0) "−" else "+") + fmtS(kotlin.math.abs(v - budget)), color = if (v == null) P.mute else if (v <= budget) P.ok else P.warn, size = 11) }
                Field(txt, { txt = it; val sec = inSec(it); if (sec != null || it.isBlank()) onChange(sec) }, Modifier.width(76.dp), placeholder = "m:ss", center = true)
            }
        }
        for (i in 0 until n) {
            row("Run ${i + 1} · 1 km", sim.runs[i], t.runPaceSec) { v -> put { it.copy(runs = it.runs.toMutableList().also { l -> l[i] = v }) } }
            row(Hyrox.STATIONS[i], sim.st[i], t.stationSec) { v -> put { it.copy(st = it.st.toMutableList().also { l -> l[i] = v }) } }
        }
        row("Roxzone (all transitions)", sim.rox, if (n >= 8) t.roxzoneSec else t.roxzoneSec / 2) { v -> put { it.copy(rox = v) } }
        val proj = Hyrox.predictSim(g, sim, n)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KV(fmtS(sim.total(n)), "logged time", P.ink, Modifier.weight(1f))
            KV(fmtS(proj), "projected finish", if (proj <= g * 60) P.ok else P.acc, Modifier.weight(1f))
            KV("${g / 60}:${"%02d".format(g % 60)}:00", "goal", P.ink, Modifier.weight(1f))
        }
        if (sim.logged(n) > 0) {
            val gains = Hyrox.gains(g, sim, n).filter { it.second > 0 }.take(3)
            if (gains.isEmpty()) Note("Every logged split is inside the budget.", color = P.ok, size = 12)
            else Note("Where you'd gain most: " + gains.joinToString(" · ") { "${it.first} (+${fmtS(it.second)})" }, size = 12)
        } else Note("Type each split as you go, or import the Garmin run afterwards and the 1 km laps fill the runs.", size = 12)
    }
}

/** Brick timer: station → run → next round; each tap records a split, the total goes to the conditioning log. */
@Composable
fun BrickCard(session: SessionLog, rounds: Int, metres: Int, save: ((SessionLog) -> SessionLog) -> Unit) {
    val sim = remember(session.sim) { Hyrox.Sim.parse(session.sim) }
    val done = sim.brick
    var running by remember { mutableStateOf(false) }; var phaseRun by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf(0L) }; var stSec by remember { mutableStateOf(0) }; var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) { while (running) { now = System.currentTimeMillis(); delay(250) } }
    val elapsed = ((now - start) / 1000).toInt().coerceAtLeast(0)
    fun putBrick(b: List<List<Int>>) = save { s0 -> val sm = Hyrox.Sim.parse(s0.sim).copy(brick = b); val total = b.sumOf { it[0] + it[1] }; if (b.size >= rounds) s0.copy(sim = sm.encode(), condTime = Running.formatTime(total), condRounds = rounds.toString()) else s0.copy(sim = sm.encode()) }
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { H3("Brick timer"); MonoText("$rounds × (STATION + $metres M)", size = 10) }
        if (done.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { listOf("ROUND", "STATION", "RUN", "TOTAL").forEach { MonoText(it, size = 10, modifier = Modifier.weight(1f)) } }
            done.forEachIndexed { i, r -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) { listOf("${i + 1}", fmtS(r[0]), fmtS(r[1]), fmtS(r[0] + r[1])).forEach { MonoText(it, color = P.ink, size = 12, modifier = Modifier.weight(1f)) } } }
        }
        when {
            done.size >= rounds -> {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KV(fmtS(done.sumOf { it[0] + it[1] }), "work time", P.ink, Modifier.weight(1f)); KV(fmtS(done.sumOf { it[1] } / done.size), "avg run", P.run, Modifier.weight(1f)); KV(fmtS(done.sumOf { it[0] } / done.size), "avg station", P.acc, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp)); Btn("Clear and redo", modifier = Modifier.fillMaxWidth()) { save { it.copy(sim = Hyrox.Sim.parse(it.sim).copy(brick = emptyList()).encode(), condTime = "", condRounds = "") } }
            }
            !running -> { Spacer(Modifier.height(8.dp)); Btn("Start round ${done.size + 1} · station", primary = true, modifier = Modifier.fillMaxWidth()) { running = true; phaseRun = false; start = System.currentTimeMillis(); stSec = 0 } }
            else -> {
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    MonoText("ROUND ${done.size + 1} OF $rounds · " + if (phaseRun) "RUN $metres M" else "STATION", size = 11)
                    H1(fmtS(elapsed), size = 56)
                    if (phaseRun) MonoText("station ${fmtS(stSec)}", size = 11)
                }
                Btn(if (!phaseRun) "Station done → run" else if (done.size + 1 < rounds) "Run done ✓ → next station" else "Run done ✓ · finish", primary = true, modifier = Modifier.fillMaxWidth()) {
                    if (!phaseRun) { stSec = elapsed; phaseRun = true; start = System.currentTimeMillis() }
                    else { val b = done + listOf(listOf(stSec, elapsed)); putBrick(b); if (b.size >= rounds) running = false else { phaseRun = false; start = System.currentTimeMillis(); stSec = 0 } }
                }
                Spacer(Modifier.height(6.dp)); Btn("Cancel this round", small = true) { running = false }
            }
        }
    }
}
