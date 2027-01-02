package com.hybridsix.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.hybridsix.app.App
import com.hybridsix.app.BuildConfig
import com.hybridsix.app.data.LiftSetting
import com.hybridsix.app.data.ModeSetting
import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.TierSetting
import com.hybridsix.engine.*

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(s: Settings) {
    val app = App.instance
    fun save(f: (Settings) -> Settings) = app.save(f)

    SectionColumn(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp)) {
        H2("Profile", key = "profile")
        Card { ProfileEditor(s, s.profileName) { v -> save { it.copy(profileName = v) } } }

        H2("Plan", modifier = Modifier.padding(top = 22.dp), key = "plan")
        Card {
            Spacer(Modifier.height(8.dp))
            Plans.all.forEach { p -> PlanCard(p, s.planId == p.id, compact = true) { if (s.planId != p.id) save { it.withPlan(p.id).copy(tierOverride = null) } } }
        }

        if (s.plan.id == "hyrox") { var goalTxt by remember(s.hyroxGoal) { mutableStateOf(s.hyroxGoal.toString()) }; Spacer(Modifier.height(8.dp)); Labeled("Hyrox goal finish time (minutes)") { Field(goalTxt, { v -> goalTxt = v; v.toIntOrNull()?.let { g -> if (g in 45..180) save { it.copy(hyroxGoal = g) } } }, placeholder = "90") } }
        H2("You", modifier = Modifier.padding(top = 22.dp), key = "you")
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
            Spacer(Modifier.height(10.dp))
            Labeled("Target date (optional)") { Field(s.targetDate, { v -> save { it.copy(targetDate = v.trim()) } }, placeholder = "2027-02-08") }
            run {
                val td = runCatching { java.time.LocalDate.parse(s.targetDate) }.getOrNull()
                if (td != null && td.isAfter(java.time.LocalDate.now())) {
                    val wks = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), td) / 7.0; val need = (s.bodyweight - s.targetWeight) / wks; val pct = need / s.bodyweight * 100
                    Note(if (need <= 0) "Already there." else "Needs ${"%.1f".format(need)} kg a week (${"%.1f".format(pct)}% of bodyweight). " + when { pct <= 1.05 -> "Inside the 0.5–1% band — doable while keeping strength."; pct <= 1.5 -> "Above 1% — expect some strength loss; cardio add-on and tight logging make it possible."; else -> "Well above 1% a week — that pace costs muscle. At 1%/week you'd reach about ${"%.1f".format(s.bodyweight * Math.pow(0.99, wks))} kg by then." }, color = if (pct <= 1.05) P.ok else if (pct <= 1.5) P.warn else P.acc, size = 12)
                }
            }
            Note("Cut switches to Maintain at the target. Bodyweight follows the scale, or the Sunday check-in.", size = 12)
            Spacer(Modifier.height(14.dp)); Label("Cardio add-on · lifting days")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Before (min)", Modifier.weight(1f)) { Field(if (s.cardioBefore > 0) "${s.cardioBefore}" else "", { v -> save { it.copy(cardioBefore = v.trim().toIntOrNull() ?: 0) } }, placeholder = "0") }
                Labeled("After (min)", Modifier.weight(1f)) { Field(if (s.cardioAfter > 0) "${s.cardioAfter}" else "", { v -> save { it.copy(cardioAfter = v.trim().toIntOrNull() ?: 0) } }, placeholder = "0") }
            }
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Bike", "Stairmaster", "Row", "Incline walk", "Ski erg").forEach { m -> Chip(m, s.cardioMode == m) { save { it.copy(cardioMode = m) } } }
            }
            Note("Easy Zone 2 minutes around the lift, shown as their own blocks on Today and in the flow. Before = the warm-up; after = fat-loss minutes (~8–10 kcal/min). Only on days with a lift.", size = 12)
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
            Note(if (s.plan.deloadWeek != null) "This plan has a built-in deload in Week ${s.plan.deloadWeek} (about half the sets, ~90% loads). The field above is ignored." else "A deload week drops lift targets to 90% for that week. Calories stay the same.", size = 12)
        }

        H2("Start loads", modifier = Modifier.padding(top = 22.dp), key = "start-loads")
        Note(if (s.plan.deloadWeek != null) "Week 4 deloads to 90% of Week 3 and Week 6 holds the Week 5 load (tested lifts: a single). Edit any start load or increment and the targets recalculate." else "Targets rise by the weekly increment every week. Edit any start load or increment and the targets recalculate.")
        Card {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                    Row { SCell("Lift", 150, head = true); SCell("Start", 64, head = true); SCell("+/wk", 64, head = true); SCell("W6", 56, head = true); SCell("Sets × reps", 150, head = true) }
                    s.plan.lifts.forEach { l ->
                        val cur = s.lifts[l.id] ?: LiftSetting(l.start, l.increment)
                        val cfg = s.liftConfig(l.id)
                        Divider()
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            SCell(l.name, 150)
                            Box(Modifier.width(64.dp).padding(2.dp)) { Field(cur.start.kg(), { v -> v.d()?.let { x -> save { it.copy(lifts = it.lifts + (l.id to cur.copy(start = x))) } } }, decimal = true, center = true) }
                            Box(Modifier.width(64.dp).padding(2.dp)) { Field(cur.increment.kg(), { v -> v.d()?.let { x -> save { it.copy(lifts = it.lifts + (l.id to cur.copy(increment = x))) } } }, decimal = true, center = true) }
                            SCell(s.plan.target(cfg, 6, s.deloadWeek).kg(), 56, big = true)
                            SCell(schemeString(l), 150)
                        }
                    }
                }
            }
        }

        H3("From a recent set", size = 16)
        Note("Enter a recent best set and the app suggests a start load: 75% of the Epley estimated 1RM, rounded to the lift's step.")
        Card { BestSetHelper(s) }

        H2("Advanced · nutrition", modifier = Modifier.padding(top = 22.dp), key = "advanced-nutrition")
        Note("Grams per kg of bodyweight. Carbs follow the day's training load; fat and protein stay close to flat.")
        ModeCard("Cut", s.cut) { m -> save { it.copy(cut = m) } }
        ModeCard("Maintain", s.maintain) { m -> save { it.copy(maintain = m) } }

        H2("Advanced · tier per weekday", modifier = Modifier.padding(top = 22.dp), key = "advanced-tier-per-weekday")
        Card {
            Weekday.values().forEach { d ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    MonoText(d.name, color = P.ink, size = 13); Spacer(Modifier.width(10.dp))
                    Tier.values().forEach { t ->
                        Chip(t.short(), s.weekTiers[d] == t, modifier = Modifier.weight(1f).padding(horizontal = 2.dp)) { save { it.copy(tierOverride = it.weekTiers + (d to t)) } }
                    }
                }
            }
            Note("VH very high · H high · M moderate · R rest. Defaults come from the plan.", size = 12)
            if (s.tierOverride != null) { Spacer(Modifier.height(6.dp)); Btn("Reset to plan defaults", small = true) { save { it.copy(tierOverride = null) } } }
        }

        H2("ATHX loads", modifier = Modifier.padding(top = 22.dp), key = "athx-loads")
        Card {
            Note("Optional. These show on Saturday.", size = 12)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                Labeled("Treadmill (km/h)", Modifier.weight(1f)) { Field(s.athxSpeed, { v -> save { it.copy(athxSpeed = v) } }, decimal = true) }
                Labeled("DB snatch (kg)", Modifier.weight(1f)) { Field(s.athxSnatch, { v -> save { it.copy(athxSnatch = v) } }, decimal = true) }
                Labeled("KB swing (kg)", Modifier.weight(1f)) { Field(s.athxKb, { v -> save { it.copy(athxKb = v) } }, decimal = true) }
            }
        }


        H2("Rest timer and reminders", modifier = Modifier.padding(top = 22.dp), key = "rest-timer-and-reminders")
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Main lifts (s)", Modifier.weight(1f)) { Field(s.restMainSec.toString(), { v -> v.i()?.let { x -> save { it.copy(restMainSec = x) } } }, numeric = true) }
                Labeled("Accessories (s)", Modifier.weight(1f)) { Field(s.restAccessorySec.toString(), { v -> v.i()?.let { x -> save { it.copy(restAccessorySec = x) } } }, numeric = true) }
            }
            Spacer(Modifier.height(10.dp))
            Toggle("Rest timer after each ticked set", s.restTimerOn) { save { it.copy(restTimerOn = !it.restTimerOn) } }
            Toggle("Auto-advance to the next exercise when rest ends", s.autoAdvance) { save { it.copy(autoAdvance = !it.autoAdvance) } }
            Toggle("Keep the screen on during a workout", s.keepScreenOn) { save { it.copy(keepScreenOn = !it.keepScreenOn) } }
            Toggle("Beeps at 3-2-1 and go", s.restBeeps) { save { it.copy(restBeeps = !it.restBeeps) } }
            Toggle("Haptics: set done · PR · rest over", s.haptics) { save { it.copy(haptics = !it.haptics) } }
            Toggle("Show loads in lb (plan and logs stay in kg)", s.units == "lb") { save { it.copy(units = if (it.units == "lb") "kg" else "lb") } }
            Note("Lock-screen countdown with a Set done button.", size = 12)
            Toggle("Sunday check-in reminder", s.remindCheckIn) { save { it.copy(remindCheckIn = !it.remindCheckIn) } }
            Toggle("Supplement reminders (creatine daily, caffeine Tue/Thu)", s.remindSupplements) { save { it.copy(remindSupplements = !it.remindSupplements) } }
            Note("Sunday 18:00 (nudge 20:00) · creatine 09:00 · caffeine 17:00 Tue/Thu.", size = 12)
        }

        SyncCard(s)

        H2("Data", modifier = Modifier.padding(top = 22.dp), key = "data")
        Card { DataSection(s) }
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
    var liftId by remember(s.plan.id) { mutableStateOf(s.plan.lifts.firstOrNull { it.id == "sq" }?.id ?: s.plan.lifts.first().id) }
    var load by remember { mutableStateOf("") }
    var reps by remember { mutableStateOf("") }
    val def = s.plan.lift(liftId)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        s.plan.lifts.forEach { l -> Chip(l.name.substringBefore(" (").take(14), liftId == l.id) { liftId = l.id } }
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
        CheckBtn(on, onClick = onClick); Spacer(Modifier.width(12.dp)); Note(text, color = P.ink, size = 14)
    }
}

@Composable
private fun DataSection(s: Settings) {
    val app = App.instance; val dao = app.db.dao(); val ctx = androidx.compose.ui.platform.LocalContext.current
    var msg by remember { mutableStateOf("") }
    var arm by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val saveXlsx = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri == null) { msg = "Export cancelled."; return@rememberLauncherForActivityResult }
        scope.launch {
            runCatching { val b = com.hybridsix.app.data.Xlsx.bytes(dao, s); ctx.contentResolver.openOutputStream(uri)!!.use { it.write(b) } }
                .onSuccess { msg = "Spreadsheet saved." }.onFailure { msg = "Export failed: ${it.message}" }
        }
    }
    val saveJson = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) { msg = "Save cancelled."; return@rememberLauncherForActivityResult }
        scope.launch {
            runCatching { val b = com.hybridsix.app.data.Backup.export(dao, s); ctx.contentResolver.openOutputStream(uri)!!.use { it.write(b.toByteArray()) } }
                .onSuccess { msg = "Backup file saved." }.onFailure { msg = "Save failed: ${it.message}" }
        }
    }
    val openJson = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText() }.getOrNull()
            msg = if (text == null) "Could not read that file." else when (val r = com.hybridsix.app.data.Backup.import(text, dao, app.settings)) {
                is com.hybridsix.app.data.Backup.Result.Ok -> r.message; is com.hybridsix.app.data.Backup.Result.Err -> r.message
            }
        }
    }
    Note("Excel export: a sheet per day, nutrition, check-ins, 1RM.", size = 13)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn("Export spreadsheet", primary = true, small = true) { saveXlsx.launch("The Lab log.xlsx") }
        Btn("Save backup file", small = true) { saveJson.launch("The Lab backup.json") }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Btn(if (arm) "Tap again to erase" else "Erase all logs", small = true) {
            if (!arm) { arm = true; scope.launch { kotlinx.coroutines.delay(4000); arm = false }; return@Btn }
            scope.launch { dao.clearSets(); dao.clearSessions(); dao.clearRecovery(); dao.clearEntries(); dao.clearCheckIns(); dao.clearTimeTrials(); msg = "All logs erased. Settings kept."; arm = false }
        }
    }
    Spacer(Modifier.height(16.dp)); H3("Restore from a backup", size = 18)
    Note("A Lab backup file. Replaces everything in the app.", size = 12)
    Spacer(Modifier.height(8.dp))
    Btn("Open backup file", small = true) { openJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }
    Spacer(Modifier.height(6.dp)); Note("Hevy / Strong CSV export: sets come in, main lifts match by name.", size = 12)
    Btn("Import Hevy / Strong CSV", small = true) { openJson.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) }
    if (msg.isNotBlank()) { Spacer(Modifier.height(8.dp)); Note(msg, color = P.ink) }
    Spacer(Modifier.height(10.dp))
    MonoText("The Lab v${BuildConfig.VERSION_NAME} · ${s.plan.name} · cycle ${s.cycle}", size = 12)
}
