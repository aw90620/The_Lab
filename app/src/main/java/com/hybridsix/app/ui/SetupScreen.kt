package com.hybridsix.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hybridsix.app.App
import com.hybridsix.app.BuildConfig
import com.hybridsix.app.data.LiftSetting
import com.hybridsix.app.data.ModeSetting
import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.TierSetting
import com.hybridsix.engine.*

@Composable
fun SetupScreen(s: Settings) {
    val app = App.instance
    fun save(f: (Settings) -> Settings) = app.save(f)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp)) {
        H2("You")
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Bodyweight (kg)", Modifier.weight(1f)) { Field(s.bodyweight.kg(), { v -> v.d()?.let { x -> save { it.copy(bodyweight = x) } } }, decimal = true) }
                Labeled("Target weight (kg)", Modifier.weight(1f)) { Field(s.targetWeight.kg(), { v -> v.d()?.let { x -> save { it.copy(targetWeight = x) } } }, decimal = true) }
            }
            Spacer(Modifier.height(10.dp)); Label("Goal mode")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Cut", s.goalMode == GoalMode.CUT, modifier = Modifier.weight(1f)) { save { it.copy(goalMode = GoalMode.CUT) } }
                Chip("Maintain", s.goalMode == GoalMode.MAINTAIN, modifier = Modifier.weight(1f)) { save { it.copy(goalMode = GoalMode.MAINTAIN) } }
            }
            Note("Cut switches to Maintain when a Sunday check-in average reaches the target. Bodyweight updates from the latest check-in.", size = 12)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Max HR (bpm)", Modifier.weight(1f)) { Field(s.maxHr?.toString() ?: "", { v -> save { it.copy(maxHr = v.i()) } }, numeric = true, placeholder = "190") }
                Labeled("Age", Modifier.weight(1f)) { Field(s.age?.toString() ?: "", { v -> save { it.copy(age = v.i()) } }, numeric = true, placeholder = "for max HR") }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Current 5 km (m:ss)", Modifier.weight(1f)) { Field(s.current5k, { v -> save { it.copy(current5k = v) } }, placeholder = "28:00") }
                Labeled("5 km goal (m:ss)", Modifier.weight(1f)) { Field(s.goal5k, { v -> save { it.copy(goal5k = v) } }, placeholder = "25:00") }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Plan start (Monday)", Modifier.weight(1f)) { Field(s.startDate, { v -> save { it.copy(startDate = v) } }, placeholder = "yyyy-mm-dd") }
                Labeled("Deload week (blank = none)", Modifier.weight(1f)) { Field(s.deloadWeek?.toString() ?: "", { v -> save { it.copy(deloadWeek = v.i()?.takeIf { w -> w in 1..6 }) } }, numeric = true, placeholder = "1–6") }
            }
            Note("A deload week drops lift targets to 90% for that week. Calories stay the same.", size = 12)
        }

        H2("Start loads", modifier = Modifier.padding(top = 22.dp))
        Note("Targets rise by the weekly increment every week. Edit any start load or increment and the targets recalculate.")
        Card {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row { SCell("Lift", 150, head = true); SCell("Start", 64, head = true); SCell("+/wk", 64, head = true); (1..6).forEach { SCell("W$it", 56, head = true) }; SCell("Sets × reps", 150, head = true) }
                    Plan.programme.lifts.forEach { l ->
                        val cur = s.lifts[l.id] ?: LiftSetting(l.start, l.increment)
                        val cfg = s.liftConfig(l.id)
                        Divider()
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            SCell(l.name, 150)
                            Box(Modifier.width(64.dp).padding(2.dp)) { Field(cur.start.kg(), { v -> v.d()?.let { x -> save { it.copy(lifts = it.lifts + (l.id to cur.copy(start = x))) } } }, decimal = true, center = true) }
                            Box(Modifier.width(64.dp).padding(2.dp)) { Field(cur.increment.kg(), { v -> v.d()?.let { x -> save { it.copy(lifts = it.lifts + (l.id to cur.copy(increment = x))) } } }, decimal = true, center = true) }
                            (1..6).forEach { w -> SCell(Lifting.target(cfg, w, s.deloadWeek).kg(), 56, big = true, accent = s.deloadWeek == w) }
                            SCell(schemeString(l), 150)
                        }
                    }
                }
            }
        }

        H2("Start load helper", modifier = Modifier.padding(top = 22.dp))
        Note("Optional. Enter a recent best set and the app suggests a start load: 75% of the Epley estimated 1RM, rounded to the lift's step.")
        Card { BestSetHelper(s) }

        H2("Nutrition", modifier = Modifier.padding(top = 22.dp))
        Note("Grams per kg of bodyweight. Carbs follow the day's training load; fat and protein stay close to flat.")
        ModeCard("Cut", s.cut) { m -> save { it.copy(cut = m) } }
        ModeCard("Maintain", s.maintain) { m -> save { it.copy(maintain = m) } }

        H2("Tier per weekday", modifier = Modifier.padding(top = 22.dp))
        Card {
            Weekday.values().forEach { d ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    MonoText(d.name, color = P.ink, size = 13); Spacer(Modifier.width(10.dp))
                    Tier.values().forEach { t ->
                        Chip(t.short(), s.weekTiers[d] == t, modifier = Modifier.weight(1f).padding(horizontal = 2.dp)) { save { it.copy(weekTiers = it.weekTiers + (d to t)) } }
                    }
                }
            }
            Note("VH very high · H high · M moderate · R rest", size = 12)
        }

        H2("ATHX loads", modifier = Modifier.padding(top = 22.dp))
        Card {
            Note("Optional. These show on Saturday.", size = 12)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                Labeled("Treadmill (km/h)", Modifier.weight(1f)) { Field(s.athxSpeed, { v -> save { it.copy(athxSpeed = v) } }, decimal = true) }
                Labeled("DB snatch (kg)", Modifier.weight(1f)) { Field(s.athxSnatch, { v -> save { it.copy(athxSnatch = v) } }, decimal = true) }
                Labeled("KB swing (kg)", Modifier.weight(1f)) { Field(s.athxKb, { v -> save { it.copy(athxKb = v) } }, decimal = true) }
            }
        }

        H2("Rest timer and reminders", modifier = Modifier.padding(top = 22.dp))
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Main lifts (s)", Modifier.weight(1f)) { Field(s.restMainSec.toString(), { v -> v.i()?.let { x -> save { it.copy(restMainSec = x) } } }, numeric = true) }
                Labeled("Accessories (s)", Modifier.weight(1f)) { Field(s.restAccessorySec.toString(), { v -> v.i()?.let { x -> save { it.copy(restAccessorySec = x) } } }, numeric = true) }
            }
            Spacer(Modifier.height(10.dp))
            Toggle("Rest timer after each ticked set", s.restTimerOn) { save { it.copy(restTimerOn = !it.restTimerOn) } }
            Toggle("Sunday check-in reminder", s.remindCheckIn) { save { it.copy(remindCheckIn = !it.remindCheckIn) } }
            Toggle("Supplement reminders (creatine daily, caffeine Tue/Thu)", s.remindSupplements) { save { it.copy(remindSupplements = !it.remindSupplements) } }
            Note("Reminders are scheduled from Phase 5.", size = 12)
        }

        H2("Data", modifier = Modifier.padding(top = 22.dp))
        Card {
            Note("Export, backup and restore arrive in Phase 5. Logs save to this phone.", size = 13)
            Spacer(Modifier.height(6.dp))
            MonoText("Hybrid Six v${BuildConfig.VERSION_NAME} · cycle ${s.cycle}", size = 12)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SCell(text: String, w: Int, head: Boolean = false, big: Boolean = false, accent: Boolean = false) {
    Box(Modifier.width(w.dp).padding(horizontal = 4.dp, vertical = 7.dp)) {
        if (head) MonoText(text, size = 11)
        else if (big) MonoText(text, color = if (accent) P.warn else P.ink, size = 15, weight = FontWeight.Medium)
        else Note(text, color = P.ink)
    }
}

fun schemeString(l: LiftDef): String {
    val out = mutableListOf<String>(); var i = 0
    while (i < 6) {
        var j = i
        while (j + 1 < 6 && l.setsReps[j + 1] == l.setsReps[i]) j++
        val a = l.setsReps[i]
        out += "${a[0]}×${a[1]}" + if (i == 0 && j == 5) "" else " W${i + 1}" + (if (j > i) "–${j + 1}" else "")
        i = j + 1
    }
    return out.joinToString(" · ")
}

fun Tier.short() = when (this) { Tier.VERY_HIGH -> "VH"; Tier.HIGH -> "H"; Tier.MODERATE -> "M"; Tier.REST -> "R" }

@Composable
private fun ModeCard(title: String, m: ModeSetting, onChange: (ModeSetting) -> Unit) {
    Card {
        H3(title, size = 18)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            Labeled("Protein g/kg", Modifier.weight(1f)) { Field(m.proteinGkg.kg(), { v -> v.d()?.let { onChange(m.copy(proteinGkg = it)) } }, decimal = true, center = true) }
            Labeled("Protein floor g/kg", Modifier.weight(1f)) { Field(m.floorGkg.kg(), { v -> v.d()?.let { onChange(m.copy(floorGkg = it)) } }, decimal = true, center = true) }
        }
        Spacer(Modifier.height(8.dp))
        Row { Box(Modifier.weight(1.2f)) { Label("Tier") }; Box(Modifier.weight(1f)) { Label("Carbs g/kg") }; Box(Modifier.weight(1f)) { Label("Fat g/kg") } }
        Tier.values().forEach { t ->
            val tv = m.tiers[t] ?: TierSetting(0.0, 0.0)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Box(Modifier.weight(1.2f)) { Note(t.label(), color = P.ink, size = 14) }
                Box(Modifier.weight(1f).padding(end = 6.dp)) { Field(tv.carbs.kg(), { v -> v.d()?.let { onChange(m.copy(tiers = m.tiers + (t to tv.copy(carbs = it)))) } }, decimal = true, center = true) }
                Box(Modifier.weight(1f)) { Field(tv.fat.kg(), { v -> v.d()?.let { onChange(m.copy(tiers = m.tiers + (t to tv.copy(fat = it)))) } }, decimal = true, center = true) }
            }
        }
    }
}

@Composable
private fun BestSetHelper(s: Settings) {
    var liftId by remember { mutableStateOf("sq") }
    var load by remember { mutableStateOf("") }
    var reps by remember { mutableStateOf("") }
    val def = Plan.lift(liftId)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Plan.programme.lifts.forEach { l -> Chip(l.name.substringBefore(" (").take(14), liftId == l.id) { liftId = l.id } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
        Labeled(if (liftId == "pu") "Added kg (best set)" else "Load (kg)", Modifier.weight(1f)) { Field(load, { load = it }, decimal = true, center = true) }
        Labeled("Reps", Modifier.weight(1f)) { Field(reps, { reps = it }, numeric = true, center = true) }
    }
    val l = load.d(); val r = reps.i()
    if (l != null && r != null && r >= 1) {
        val oneRm = Lifting.epley(l, r); val sug = Lifting.suggestedStart(l, r, def.step)
        Spacer(Modifier.height(8.dp))
        Note("Estimated 1RM ${oneRm.kg()} kg${if (liftId == "pu") " added" else ""} → suggested start ${sug.kg()} kg", color = P.ink, size = 14)
        Spacer(Modifier.height(8.dp))
        Btn("Use ${sug.kg()} kg as ${def.name.substringBefore(" (")} start", small = true) {
            val cur = s.lifts[liftId] ?: LiftSetting(def.start, def.increment)
            App.instance.save { it.copy(lifts = it.lifts + (liftId to cur.copy(start = sug))) }
        }
    }
}

@Composable
fun Toggle(text: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        CheckBtn(on, onClick); Spacer(Modifier.width(12.dp)); Note(text, color = P.ink, size = 14)
    }
}
