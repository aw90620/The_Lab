package com.hybridsix.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hybridsix.app.App
import com.hybridsix.app.data.SessionLog
import com.hybridsix.app.data.Settings
import com.hybridsix.engine.Running
import com.hybridsix.engine.Watch

/** One line describing a cardio replacement: "45 min steady · 130–150 bpm". */
fun swapLine(s: Settings, ri: RunInfo): String { val z = Running.zone2(s.effectiveMaxHr); return "${Running.swapMinutes(ri.title + " " + ri.text)} min steady · ${z.first}–${z.last} bpm" }

/**
 * The run step when it has been replaced by a cardio machine: the run's time at a steady heart rate, logged as minutes + HR.
 * The watch fills it — from Health Connect with one tap, or from a Garmin file import — and the same record feeds the share card.
 */
@Composable
fun SwapRunCard(s: Settings, session: SessionLog, ri: RunInfo, save: ((SessionLog) -> SessionLog) -> Unit) {
    val ctx = LocalContext.current; val app = App.instance
    val sm = Running.swapMinutes(ri.title + " " + ri.text); val z = Running.zone2(s.effectiveMaxHr); val wt = Watch.parse(session.watch)
    var msg by remember { mutableStateOf("") }
    Card(accent = P.run) {
        H3("${session.runSwap} · $sm min")
        Note("Steady effort for the run's time, heart rate ${z.first}–${z.last} bpm. Judge it by HR, not speed — none of the run's pace targets apply.", color = P.ink, size = 15)
        ReplaceChips(session.runSwap) { v -> save { it.copy(runSwap = v) } }
    }
    Spacer(Modifier.height(8.dp))
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            MonoText("LOG", size = 11)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (wt != null) Btn("From the watch ⌚", small = true) { save { it.copy(runA = "${wt.minutes}", runHr = wt.hr?.toString() ?: "", runDistance = if (wt.km > 0.3) "%.2f".format(wt.km) else "", runNotes = "garmin") } }
                else if (s.healthOn) Btn("Pull from the watch ⌚", small = true, primary = true) { msg = "Reading Health Connect…"; app.io { msg = runCatching { val n = refreshHealth(ctx); if (n > 0) "Pulled $n activit${if (n == 1) "y" else "ies"}." else "Nothing new in Health Connect yet — open Garmin Connect so the watch syncs, then tap again." }.getOrElse { "Couldn't read: ${it.message}" } } }
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Labeled("Min", Modifier.weight(1f)) { Field(session.runA, { v -> save { it.copy(runA = v) } }, placeholder = "$sm", decimal = true) }
            Labeled("Avg HR", Modifier.weight(1f)) { Field(session.runHr, { v -> save { it.copy(runHr = v) } }, numeric = true, center = true) }
        }
        if (wt != null) MonoText("⌚ ${wt.sport} · ${Running.formatTime(wt.sec)}" + (wt.hr?.let { " · $it bpm" } ?: "") + (wt.kcal?.let { " · $it kcal" } ?: ""), size = 11, modifier = Modifier.padding(top = 6.dp))
        else if (s.healthOn) Note("The watch's minutes, HR and calories land here and on the share card once Garmin Connect has synced to Health Connect.", size = 12, modifier = Modifier.padding(top = 6.dp))
        else { Note("The watch fills this in through Health Connect — minutes, HR and calories here and on the share card.", size = 12, modifier = Modifier.padding(top = 6.dp)); Spacer(Modifier.height(6.dp)); ConnectHealthButton(s) { msg = it } }
        if (msg.isNotBlank()) Note(msg, color = P.ink, size = 12, modifier = Modifier.padding(top = 4.dp))
    }
}
