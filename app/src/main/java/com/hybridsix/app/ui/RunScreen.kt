package com.hybridsix.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.TimeTrial
import com.hybridsix.engine.Running
import com.hybridsix.engine.Predict

@Composable
fun RunContent(s: Settings) {
    val app = App.instance; val dao = app.db.dao()
    val tt by dao.timeTrial(s.plan.id, s.cycle).collectAsStateWithLifecycle(null)
    val trial = tt ?: TimeTrial("${s.plan.id}|tt|${s.cycle}", s.cycle, plan = s.plan.id)
    val hr = s.effectiveMaxHr; val z2 = Running.zone2(hr); val hard = Running.hardReps(hr)
    val cur = Running.parseTime(s.current5k) ?: 28 * 60; val goal = Running.parseTime(s.goal5k) ?: 25 * 60

    SectionColumn(Modifier.fillMaxWidth()) {
        H2("Running", modifier = Modifier.padding(top = 22.dp), key = "running")
        Note("Three runs a week: Zone 2 on Monday, VO2 max intervals on Tuesday, intervals on Thursday. Goal ${s.goal5k} for 5 km from ${s.current5k}.")
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KV("${z2.first}–${z2.last}", "Zone 2 HR (bpm)", P.run, Modifier.weight(1f))
            KV("${hard.first}–${hard.last}", "Hard rep HR (bpm)", P.run, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KV("$hr", "Max HR (bpm)" + if (s.maxHr == null && s.age != null) " · from age" else "", P.run, Modifier.weight(1f))
            KV(Running.formatTime(Running.pacePerKm(cur)), "Current 5 km pace /km", P.run, Modifier.weight(1f))
        }

        H2("Progression", modifier = Modifier.padding(top = 22.dp), key = "progression")
        Card {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row { Cell("Weeks", 60, head = true); Cell("Mon Zone 2", 100, head = true); Cell("Tue VO2 max", 200, head = true); Cell("Thu intervals", 180, head = true) }
                    (0..2).forEach { g ->
                        Divider()
                        Row { Cell("${g * 2 + 1}–${g * 2 + 2}", 60); Cell(Running.ZONE2[g], 100); Cell(Running.VO2MAX[g], 200); Cell(Running.INTERVALS[g], 180) }
                    }
                }
            }
        }
        Card {
            H3("Suggested hard-rep pace", size = 18)
            Note("Equal steps from your current 5 km pace in Week 1 to goal pace in Week 6. Adjust by heart rate on the day.")
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                (1..6).forEach { w ->
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        MonoText("W$w", size = 11)
                        MonoText(Running.formatTime(Running.weekPace(cur, goal, w)), color = P.ink, size = 14)
                    }
                }
            }
        }

        GarminCard(s)

        if (s.plan.id == "hyrox") {
            val t = com.hybridsix.engine.Hyrox.targets(s.hyroxGoal)
            H2("Hyrox targets", modifier = Modifier.padding(top = 22.dp), key = "hyrox-targets")
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KV("${s.hyroxGoal / 60}:${"%02d".format(s.hyroxGoal % 60)}", "goal", P.ink, Modifier.weight(1f))
                    KV(Running.formatTime(t.runPaceSec) + "/km", "race pace", P.run, Modifier.weight(1f))
                    KV(Running.formatTime(t.stationSec), "per station", P.acc, Modifier.weight(1f))
                    KV(Running.formatTime(t.ergSplit500) + "/500", "erg split", P.run, Modifier.weight(1f))
                }
                Note("Budget for a ${s.hyroxGoal}-minute finish: runs ~50% of the clock, stations ~42%, roxzone ~8% (${Running.formatTime(t.roxzoneSec)}). Change the goal in Setup.", size = 12)
                com.hybridsix.engine.Hyrox.STATIONS.forEachIndexed { i, st -> Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) { Note(st, color = P.ink, size = 13); MonoText(com.hybridsix.engine.Hyrox.OPEN_LOADS[i], size = 11) } }
            }
        }
        // Race predictor from the 5 k time (Riegel).
        Running.parseTime(s.current5k)?.let { t5 ->
            H2("Race predictor", modifier = Modifier.padding(top = 22.dp), key = "race-predictor")
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Predict.races(t5).forEach { r -> KV(Running.formatTime(r.seconds), r.name, if (r.name == "5 km") P.ink else P.run, Modifier.weight(1f)) } }
                Note("From your ${s.current5k} 5 k. Riegel's formula assumes the endurance is there; add 2–4% if your long runs are under an hour.", size = 12)
            }
        }

        H2("5 km test", modifier = Modifier.padding(top = 22.dp), key = "5-km-test")
        Card {
            Note("Optional. Run one in Week 1 and again in Week 6 to see the change.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                Labeled("Week 1 (m:ss)", Modifier.weight(1f)) { Field(trial.week1, { v -> app.io { dao.upsert(trial.copy(week1 = v)) } }, placeholder = s.current5k) }
                Labeled("Week 6 (m:ss)", Modifier.weight(1f)) { Field(trial.week6, { v -> app.io { dao.upsert(trial.copy(week6 = v)) } }, placeholder = s.goal5k) }
            }
            val a = Running.parseTime(trial.week1); val b = Running.parseTime(trial.week6)
            if (a != null && b != null && a > 0) {
                val r = Running.timeTrial(a, b)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KV((if (r.savedSeconds >= 0) "−" else "+") + Running.formatTime(kotlin.math.abs(r.savedSeconds)), "Time saved", if (r.savedSeconds > 0) P.ok else P.acc, Modifier.weight(1f))
                    KV("%.1f%%".format(r.improvementPct), "Improvement", P.run, Modifier.weight(1f))
                }
            } else { Spacer(Modifier.height(6.dp)); Note("Enter both times to see the change.", size = 12) }
        }
    }
}

@Composable
fun Cell(text: String, w: Int, head: Boolean = false) {
    Box(Modifier.width(w.dp).padding(horizontal = 4.dp, vertical = 7.dp)) { if (head) MonoText(text, size = 11) else Note(text, color = P.ink) }
}
