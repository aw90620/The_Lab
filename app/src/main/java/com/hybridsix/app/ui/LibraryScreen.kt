package com.hybridsix.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.customExercises
import com.hybridsix.engine.ExerciseDef
import com.hybridsix.engine.Plans

/** Every exercise with a guide: diagram, muscles, search and a muscle filter. Tap one for the full guide. */
@Composable
fun LibraryScreen(s: Settings) {
    var q by rememberSaveable { mutableStateOf("") }
    var muscle by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<ExerciseDef?>(null) }
    val all = remember(s.customExercises) {
        (Plans.guide.keys + s.customExercises.keys).distinct().mapNotNull { id -> s.guide(id)?.let { id to it } }.sortedBy { it.second.name }
    }
    val muscles = remember(all) { all.flatMap { it.second.muscles }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(12) }
    val shown = all.filter { (_, g) -> (q.isBlank() || g.name.contains(q, true) || g.muscles.any { it.contains(q, true) }) && (muscle.isBlank() || muscle in g.muscles) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) { H1("Library", size = 30); MonoText("${shown.size} OF ${all.size}", size = 11) }
        Spacer(Modifier.height(8.dp))
        Field(q, { q = it }, Modifier.fillMaxWidth(), placeholder = "Search exercises or muscles", mono = false)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("ALL", muscle.isBlank()) { muscle = "" }
            muscles.forEach { m -> Chip(m.uppercase(), muscle == m) { muscle = if (muscle == m) "" else m } }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.first }) { (id, g) ->
                Card(modifier = Modifier.clickable { open = ExerciseDef(id = id, name = g.name) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.width(96.dp)) { Diagram(g.pattern) }
                        Column(Modifier.weight(1f)) {
                            H3(g.name)
                            MonoText(g.muscles.take(3).joinToString(" · ").uppercase(), size = 10)
                            if (g.cues.isNotEmpty()) Note(g.cues.first(), size = 12)
                        }
                        Pill("HOW", P.mute)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    open?.let { ExerciseSheet(s, it, onDismiss = { open = null }) }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(if (on) P.acc else P.inset).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)) {
        MonoText(label, color = if (on) P.accInk else P.ink, size = 11)
    }
}
