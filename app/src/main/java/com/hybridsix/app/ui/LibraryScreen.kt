package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.Settings
import com.hybridsix.engine.ExerciseDef
import com.hybridsix.engine.ExerciseGuide
import com.hybridsix.engine.LibEx
import com.hybridsix.engine.Plans

private data class Entry(val id: String, val g: ExerciseGuide, val lib: LibEx?)

/**
 * Every exercise: the plan's own (drawn diagrams and cues) plus the 897 public-domain library entries with photos.
 * Search, filter by muscle and equipment, tap for the guide.
 */
@Composable
fun LibraryScreen(s: Settings) {
    var q by rememberSaveable { mutableStateOf("") }
    var muscle by rememberSaveable { mutableStateOf("") }
    var equip by rememberSaveable { mutableStateOf("") }
    var only by rememberSaveable { mutableStateOf("plan") }
    var shownN by rememberSaveable { mutableStateOf(60) }
    var open by remember { mutableStateOf<ExerciseDef?>(null) }
    val all = remember(s.customExercises) {
        // One entry per exercise name: the same lift under two plans (bench press in ATHX and Full Body) is one row.
        val plan = (Plans.guide.keys + s.customExercises.keys).distinct().mapNotNull { id -> s.guide(id)?.let { Entry(id, it, s.libEx(id)) } }.distinctBy { it.g.name.lowercase().trim() }
        val big = Plans.library.map { x -> Entry("lib:${x.id}", ExerciseGuide(x.name, x.muscles, "", "", x.steps, "", emptyList(), x.name), x) }
        (plan + big).sortedBy { it.g.name.lowercase() }
    }
    val muscles = remember(all) { all.flatMap { it.g.muscles }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(14) }
    val eqs = listOf("barbell", "dumbbell", "body only", "cable", "machine", "kettlebells", "bands", "other")
    val shown = all.filter { e ->
        (q.isBlank() || e.g.name.contains(q, true) || e.g.muscles.any { it.contains(q, true) }) &&
            (muscle.isBlank() || muscle in e.g.muscles) &&
            (equip.isBlank() || (e.lib?.eq ?: "plan") == equip) &&
            (only.isBlank() || (only == "plan") == !e.id.startsWith("lib:"))
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) { H1("Library", size = 30); MonoText("${shown.size} OF ${all.size}", size = 11) }
        Spacer(Modifier.height(8.dp))
        Field(q, { q = it; shownN = 60 }, Modifier.fillMaxWidth(), placeholder = "Search exercises or muscles", mono = false)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("ALL", only.isBlank()) { only = "" }; Chip("IN YOUR PLANS", only == "plan") { only = "plan" }; Chip("FULL LIBRARY", only == "lib") { only = "lib" }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            muscles.forEach { m -> Chip(m.uppercase(), muscle == m) { muscle = if (muscle == m) "" else m } }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            eqs.forEach { e -> Chip(e.uppercase(), equip == e) { equip = if (equip == e) "" else e } }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown.take(shownN), key = { it.id }) { e ->
                Card(modifier = Modifier.clickable { open = ExerciseDef(id = e.id, name = e.g.name) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.width(96.dp).height(64.dp).clip(RoundedCornerShape(8.dp)).background(P.inset)) {
                            val x = e.lib
                            if (x != null && x.img > 0) LibImage(x, 0, Modifier.fillMaxSize())
                            else if (e.g.pattern.isNotBlank()) Diagram(e.g.pattern, Modifier.fillMaxSize())
                        }
                        Column(Modifier.weight(1f)) {
                            H3(e.g.name)
                            MonoText((e.g.muscles.take(3).joinToString(" · ") + (e.lib?.let { " · ${it.eq}" } ?: "")).uppercase(), size = 10)
                            e.lib?.let { MonoText("${it.lvl} · ${it.cat}", size = 10) } ?: e.g.cues.firstOrNull()?.let { Note(it, size = 12) }
                        }
                        Pill(if (e.lib != null) "OPEN" else "HOW", P.mute)
                    }
                }
            }
            if (shown.size > shownN) item { Spacer(Modifier.height(8.dp)); Btn("Show more (${shown.size - shownN} left)") { shownN += 60 } }
            if (q.isBlank() && muscle.isBlank() && equip.isBlank()) item { SupplementsCard() }
            item { Spacer(Modifier.height(8.dp)); Note("Photos and instructions for the full library come from the public-domain free-exercise-db; they load from the web app and are cached on the phone. Your plan exercises keep their drawn diagrams and cues.", size = 11); Spacer(Modifier.height(24.dp)) }
        }
    }
    open?.let { ExerciseSheet(s, it, onDismiss = { open = null }) }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) P.acc else P.inset).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)) {
        MonoText(label, color = if (on) P.accInk else P.ink, size = 11)
    }
}

/** Reference card: the few supplements with evidence behind them. Lives here because it never changes. */
@Composable
fun SupplementsCard() {
    Spacer(Modifier.height(16.dp))
    H2("Supplements", key = "supplements")
    Card {
        val month = java.time.LocalDate.now().monthValue
        com.hybridsix.engine.Plans.foods.supplements.forEachIndexed { i, sp ->
            if (sp.name.startsWith("Vitamin D") && !com.hybridsix.engine.Nutrition.showVitaminD(month)) return@forEachIndexed
            if (i > 0) Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(Modifier.weight(1f)) { Note(sp.name, color = P.ink, size = 14); Note(sp.evidence, size = 12) }
                Column(horizontalAlignment = Alignment.End) { MonoText(sp.dose, color = P.ink, size = 12); MonoText(sp.`when`, size = 11) }
            }
        }
    }
}


/** Library photo: tries the current web address, then the old one (the repo was renamed), so it works before and after. */
@Composable
fun LibImage(x: LibEx, i: Int, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    var fallback by remember(x.id, i) { mutableStateOf(false) }
    coil.compose.AsyncImage(model = if (fallback) x.imageUrlOld(i) else x.imageUrl(i), contentDescription = null, modifier = modifier, contentScale = contentScale, onError = { if (!fallback) fallback = true })
}
