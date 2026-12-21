package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.LiftSetting
import com.hybridsix.app.data.Settings
import com.hybridsix.engine.GoalMode

/** First launch: the essentials. Everything is editable later in Setup. */
@Composable
fun Onboarding(initial: Settings, onDone: (Settings) -> Unit) {
    var s by remember { mutableStateOf(initial) }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row { H1("The ", size = 32); H1("Wolf", color = P.acc, size = 32) }
        MonoText(s.plan.name, color = P.ink, size = 12)
        Spacer(Modifier.height(6.dp))
        Note("Two minutes of setup. Every target in the app comes from these numbers, and you can change any of them later.", size = 14)

        H2("Profile", modifier = Modifier.padding(top = 22.dp))
        Card { ProfileEditor(s, s.profileName) { s = s.copy(profileName = it) } }

        H2("You", modifier = Modifier.padding(top = 22.dp))
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Bodyweight (kg)", Modifier.weight(1f)) { Field(s.bodyweight.kg(), { s = s.copy(bodyweight = it.d() ?: s.bodyweight) }, decimal = true) }
                Labeled("Target weight (kg)", Modifier.weight(1f)) { Field(s.targetWeight.kg(), { s = s.copy(targetWeight = it.d() ?: s.targetWeight) }, decimal = true) }
            }
            Spacer(Modifier.height(10.dp))
            Label("Goal")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Cut to target", s.goalMode == GoalMode.CUT, modifier = Modifier.weight(1f)) { s = s.copy(goalMode = GoalMode.CUT) }
                Chip("Maintain", s.goalMode == GoalMode.MAINTAIN, modifier = Modifier.weight(1f)) { s = s.copy(goalMode = GoalMode.MAINTAIN) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Max HR (bpm)", Modifier.weight(1f)) { Field(s.maxHr?.toString() ?: "", { s = s.copy(maxHr = it.i()) }, numeric = true, placeholder = "190") }
                Labeled("Age (if max HR blank)", Modifier.weight(1f)) { Field(s.age?.toString() ?: "", { s = s.copy(age = it.i()) }, numeric = true) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Labeled("Current 5 km (m:ss)", Modifier.weight(1f)) { Field(s.current5k, { s = s.copy(current5k = it) }, placeholder = "28:00") }
                Labeled("5 km goal (m:ss)", Modifier.weight(1f)) { Field(s.goal5k, { s = s.copy(goal5k = it) }, placeholder = "25:00") }
            }
            Spacer(Modifier.height(10.dp))
            Labeled("Plan start (a Monday, yyyy-mm-dd)") { Field(s.startDate, { s = s.copy(startDate = it) }, placeholder = Settings.nextMonday().toString()) }
        }

        H2("Start loads", modifier = Modifier.padding(top = 22.dp))
        Note("Week 1 working weight and the weekly increase, in kg. Targets rise every week.")
        Card {
            s.plan.lifts.forEachIndexed { i, l ->
                if (i > 0) { Spacer(Modifier.height(8.dp)); Divider(); Spacer(Modifier.height(8.dp)) }
                val cur = s.lifts[l.id] ?: LiftSetting(l.start, l.increment)
                Note(l.name, color = P.ink, size = 14)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Labeled("Start", Modifier.weight(1f)) { Field(cur.start.kg(), { v -> v.d()?.let { s = s.copy(lifts = s.lifts + (l.id to cur.copy(start = it))) } }, decimal = true, center = true) }
                    Labeled("+ per week", Modifier.weight(1f)) { Field(cur.increment.kg(), { v -> v.d()?.let { s = s.copy(lifts = s.lifts + (l.id to cur.copy(increment = it))) } }, decimal = true, center = true) }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Btn("Start the plan", primary = true, modifier = Modifier.fillMaxWidth()) { onDone(s) }
        Spacer(Modifier.height(24.dp))
    }
}
