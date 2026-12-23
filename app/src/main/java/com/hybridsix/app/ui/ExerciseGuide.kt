package com.hybridsix.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.data.Settings
import com.hybridsix.engine.ExerciseDef
import com.hybridsix.engine.Plans
import com.hybridsix.engine.Programme
import com.hybridsix.engine.Weekday
import com.hybridsix.app.data.exercises
import com.hybridsix.app.data.isEased
import com.hybridsix.app.data.toDisplay
import com.hybridsix.app.data.fromDisplay

/** The built-in guide, or a thin one for your own exercises. */
fun Settings.guide(id: String): com.hybridsix.engine.ExerciseGuide? = Plans.guide[id] ?: libGuide(id) ?: customExercises[id]?.let { c -> c.lib?.let { libGuide("lib:$it") } ?: com.hybridsix.engine.ExerciseGuide(c.name, c.muscles, c.pattern, "", emptyList(), "", emptyList(), c.name) }
/** The library entry behind an id ("lib:<id>" or a custom exercise made from one). */
fun Settings.libEx(id: String): com.hybridsix.engine.LibEx? = if (id.startsWith("lib:")) Plans.libraryById[id.removePrefix("lib:")] else customExercises[id]?.lib?.let { Plans.libraryById[it] }
private fun libGuide(id: String): com.hybridsix.engine.ExerciseGuide? = if (!id.startsWith("lib:")) null else Plans.libraryById[id.removePrefix("lib:")]?.let { x -> com.hybridsix.engine.ExerciseGuide(x.name, x.muscles, "", "", x.steps, "", emptyList(), x.name) }

/** kg → the display unit, as text. */
fun Settings.dk(kg: Double): String = toDisplay(kg).let { if (units == "lb") Math.round(it).toString() else it.kg() }
fun Settings.dkStr(kg: String): String = kg.d()?.let { dk(it) } ?: kg
fun Settings.fromDk(v: String): String = if (units == "lb") v.d()?.let { fromDisplay(it).kg() } ?: v else v

/** Plans.resolve plus the user's swap and an eased day: a chosen alternative replaces the name, logs stay under the plan's id. */
fun resolveEx(s: Settings, plan: Programme, e: ExerciseDef, week: Int, day: Weekday? = null): Plans.Resolved {
    var r = Plans.resolve(plan, e, week, s.liftConfigs, s.deloadWeek)
    if (day != null && s.isEased(s.start.plusWeeks((week - 1).toLong()).plusDays(day.ordinal.toLong())) && !e.isMainLift && !r.skipped && r.sets > 1) r = r.copy(sets = r.sets - 1)
    val sw = s.swaps[e.id] ?: return r
    val prefix = Regex("^[A-D]\\d ").find(r.name)?.value ?: ""
    return r.copy(name = prefix + sw)
}

/** Start→finish stick figure for a movement pattern. */
@Composable
fun Diagram(pattern: String, modifier: Modifier = Modifier) {
    val frames = Plans.diagrams[pattern] ?: return
    val ink = P.ink; val mute = P.mute; val acc = P.acc
    Canvas(modifier.fillMaxWidth().height(120.dp)) {
        val fw = size.width / frames.size; val sc = minOf(fw, size.height) / 100f
        frames.forEachIndexed { fi, f ->
            val ox = fi * fw + (fw - 100f * sc) / 2
            fun p(x: Double, y: Double) = Offset(ox + x.toFloat() * sc, y.toFloat() * sc)
            f.rects.forEach { r -> drawRect(mute, p(r[0], r[1]), Size(r[2].toFloat() * sc, r[3].toFloat() * sc), style = Stroke(2f)) }
            f.lines.forEach { l -> drawLine(if (l[1] == 92.0 && l[3] == 92.0) mute else ink, p(l[0], l[1]), p(l[2], l[3]), strokeWidth = 3.5f, cap = StrokeCap.Round) }
            f.circles.forEachIndexed { ci, c -> drawCircle(if (ci == 0) ink else acc, c[2].toFloat() * sc, p(c[0], c[1]), style = Stroke(if (ci == 0) 3.5f else 4f)) }
            if (fi < frames.size - 1) { val ax = ox + 100f * sc + (fw - 100f * sc) / 2; drawLine(mute, Offset(ax - 8f, size.height / 2), Offset(ax + 8f, size.height / 2), 2f); drawLine(mute, Offset(ax + 2f, size.height / 2 - 6f), Offset(ax + 8f, size.height / 2), 2f); drawLine(mute, Offset(ax + 2f, size.height / 2 + 6f), Offset(ax + 8f, size.height / 2), 2f) }
        }
    }
}

/** How-to sheet: diagram, muscles, set-up, cues, the common mistake, a demo-video search, a swap and the user's own note. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ExerciseSheet(s: Settings, e: ExerciseDef, onDismiss: () -> Unit) {
    val g = s.guide(e.id)
    val ctx = LocalContext.current; val app = App.instance
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            val shown = s.swaps[e.id] ?: g?.name ?: e.name ?: e.id
            var histOpen by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { H2(shown, size = 24) }
                Btn("Watch ▶", small = true) { val q = java.net.URLEncoder.encode((g?.q?.takeIf { it.isNotBlank() } ?: shown) + " exercise form", "UTF-8"); runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/results?search_query=$q"))) } }
                Btn("History", small = true) { histOpen = true }
            }
            if (histOpen) HistorySheet(s, e.id, shown) { histOpen = false }
            if (g == null) { Note("No guide for this one yet.", size = 13) }
            else {
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { g.muscles.take(4).forEach { Pill(it.uppercase(), P.mute) } }
                val lx = s.libEx(e.id)
                if (lx != null && lx.img > 0) { Spacer(Modifier.height(8.dp)); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { (0 until lx.img).forEach { i -> LibImage(lx, i, Modifier.weight(1f).aspectRatio(1.33f).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(P.inset)) } }; MonoText("${lx.eq.uppercase()} · ${lx.lvl.uppercase()} · ${lx.cat.uppercase()}", size = 10) }
                else if (s.swaps[e.id] == null) { Spacer(Modifier.height(8.dp)); Diagram(g.pattern) }
                Spacer(Modifier.height(8.dp))
                if (s.swaps[e.id] == null) {
                    Label("Set-up"); Note(g.setup, color = P.ink, size = 14)
                    Spacer(Modifier.height(8.dp)); Label("Cues")
                    g.cues.forEachIndexed { i, c -> Row(Modifier.padding(top = 3.dp)) { MonoText("${i + 1}", color = P.acc, size = 13); Spacer(Modifier.width(10.dp)); Note(c, color = P.ink, size = 14) } }
                    Spacer(Modifier.height(8.dp)); Label("Watch for"); Note(g.mistake, color = P.warn, size = 13)
                }
                Spacer(Modifier.height(10.dp))
                Btn("Watch a demo ▸", small = true) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode((s.swaps[e.id] ?: g.q) + " form")))) }
                if (e.lift == null) {
                    val sw = s.swaps[e.id]
                    Spacer(Modifier.height(14.dp)); Label("Swap" + (if (sw != null) " · now $sw" else "") + " (same slot, if the kit is busy or you'd rather)")
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("Plan: ${g.name}", sw == null) { app.save { it.copy(swaps = it.swaps - e.id) } }
                        g.alts.forEach { a -> Chip(a, sw == a) { app.save { it.copy(swaps = it.swaps + (e.id to a)) } } }
                        if (sw != null && sw !in g.alts) Chip(sw, true) { }
                    }
                    var swq by remember { mutableStateOf("") }
                    Spacer(Modifier.height(8.dp)); Field(swq, { swq = it }, Modifier.fillMaxWidth(), placeholder = "Or search anything… e.g. stairmaster, leg press", mono = false)
                    if (swq.isNotBlank()) {
                        val names = (Plans.guide.values.map { it.name } + Plans.library.map { it.name }).distinct().filter { it.contains(swq, true) && it != g.name }.take(8)
                        names.forEach { n -> Row(Modifier.fillMaxWidth().clickable { app.save { it.copy(swaps = it.swaps + (e.id to n)) }; swq = "" }.padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) { Note(n, color = P.ink, size = 14); MonoText("USE", size = 10) }; Divider() }
                    }
                    Note("Logs stay under the plan's slot; the plan's loads don't apply to a swap.", size = 12)
                } else if (e.lift != null) { Spacer(Modifier.height(10.dp)); Note("Main lift — it drives the plan's loads, so it can't be swapped.", size = 12) }
            }
            // Every past set for this exercise, by week.
            val allSets by app.db.dao().allSets(s.plan.id, s.cycle).collectAsStateWithLifecycle(emptyList())
            val hist = allSets.filter { it.exerciseId == e.id && it.done }.groupBy { it.week }.toSortedMap()
            if (hist.isNotEmpty()) {
                Spacer(Modifier.height(14.dp)); Label("History")
                hist.forEach { (w, sets) -> Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) { MonoText("W$w", size = 11); MonoText(sets.sortedBy { it.setIndex }.joinToString(" ") { (it.kg.takeIf { k -> k.isNotBlank() }?.let { k -> "$k×" } ?: "") + it.reps.ifBlank { "✓" } }, color = P.ink, size = 12) } }
            }
            Spacer(Modifier.height(14.dp)); Label("Your note (seat height, grip, what worked)")
            var note by remember { mutableStateOf(s.exNotes[e.id] ?: "") }
            Field(note, { v -> note = v; app.save { it.copy(exNotes = if (v.isBlank()) it.exNotes - e.id else it.exNotes + (e.id to v)) } }, placeholder = "e.g. seat 4, neutral grip")
        }
    }
}
