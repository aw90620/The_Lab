package com.hybridsix.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hybridsix.app.App
import com.hybridsix.app.data.*
import com.hybridsix.engine.DayDef
import com.hybridsix.engine.Plans

/** Edit a plan day: reorder, remove, add from the library or make your own exercise. Main lifts stay (they drive the loads). */
@Composable
fun DayEditor(s: Settings, def: DayDef, onClose: () -> Unit) {
    val app = App.instance
    val key = s.plan.id + "|" + def.day.name
    val edit = s.dayEdits[key] ?: DayEdit()
    val list = s.exercises(def)
    fun save(e: DayEdit) = app.save { it.copy(dayEdits = it.dayEdits + (key to e)) }
    fun order() = list.map { it.id }
    var adding by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var nName by remember { mutableStateOf("") }; var nSets by remember { mutableStateOf("3") }; var nReps by remember { mutableStateOf("10") }; var nRest by remember { mutableStateOf("90") }; var nMuscles by remember { mutableStateOf("") }; var nPattern by remember { mutableStateOf("") }; var nNoLoad by remember { mutableStateOf(false) }

    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { H3("Edit ${def.day.full()}"); Btn("Done", primary = true, small = true) { onClose() } }
        Note("Hold ☰ and drag to reorder, ✕ to drop. Sets × reps · rest in seconds: blank = as the plan wrote it; a changed number applies every week. Main lifts stay — they drive the loads.", size = 12)
        // Drag to reorder: track the dragged index and its offset; rows shift live, order is saved on release.
        var dragFrom by remember { mutableStateOf(-1) }; var dragTo by remember { mutableStateOf(-1) }; var dragY by remember { mutableStateOf(0f) }
        val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.toPx() }
        val shown = if (dragFrom >= 0 && dragTo >= 0 && dragFrom != dragTo) list.toMutableList().also { it.add(dragTo, it.removeAt(dragFrom)) } else list
        shown.forEachIndexed { i, e ->
            val name = e.name ?: s.plan.lift(e.lift!!).name
            val dragging = dragFrom >= 0 && i == dragTo
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).height(46.dp)
                    .graphicsLayer { translationY = if (dragging) dragY else 0f; shadowElevation = if (dragging) 12f else 0f; scaleX = if (dragging) 1.02f else 1f; scaleY = if (dragging) 1.02f else 1f }
                    .background(if (dragging) P.inset else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(36.dp).pointerInput(list) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { dragFrom = i; dragTo = i; dragY = 0f },
                        onDrag = { change: androidx.compose.ui.input.pointer.PointerInputChange, d: androidx.compose.ui.geometry.Offset -> change.consume(); dragY += d.y; val steps = (dragY / rowPx).let { if (it > 0) kotlin.math.floor(it) else kotlin.math.ceil(it) }.toInt(); val nt = (dragFrom + steps).coerceIn(0, list.size - 1); dragTo = nt },
                        onDragEnd = { if (dragFrom >= 0 && dragTo >= 0 && dragFrom != dragTo) { val o = order().toMutableList(); o.add(dragTo, o.removeAt(dragFrom)); save(edit.copy(order = o)) }; dragFrom = -1; dragTo = -1; dragY = 0f },
                        onDragCancel = { dragFrom = -1; dragTo = -1; dragY = 0f },
                    )
                }, contentAlignment = Alignment.Center) { MonoText("☰", color = P.mute, size = 18) }
                val o = edit.over[e.id]
                Column(Modifier.weight(1f)) { Note(name, color = P.ink, size = 14); MonoText((if (e.isMainLift) "main lift · " else "") + (if (e.id.startsWith("c:")) "yours · " else "") + (if (o != null) "edited" else "as planned"), size = 10) }
                fun put(f: (com.hybridsix.app.data.Over) -> com.hybridsix.app.data.Over) { val n = f(o ?: com.hybridsix.app.data.Over()); save(edit.copy(over = if (n.sets == null && n.reps == null && n.rest == null) edit.over - e.id else edit.over + (e.id to n))) }
                Field(o?.sets?.toString() ?: "", { v -> put { it.copy(sets = v.toIntOrNull()) } }, Modifier.width(40.dp), placeholder = (e.sets ?: e.schedule?.firstOrNull()?.sets ?: e.setsReps?.getOrNull(0) ?: e.lift?.let { s.plan.lift(it).setsReps[0][0] } ?: 3).toString(), numeric = true, center = true)
                MonoText("×", size = 11)
                Field(o?.reps ?: "", { v -> put { it.copy(reps = v.ifBlank { null }) } }, Modifier.width(44.dp), placeholder = e.reps ?: e.schedule?.firstOrNull()?.reps ?: e.setsReps?.getOrNull(1)?.toString() ?: e.lift?.let { s.plan.lift(it).setsReps[0][1].toString() } ?: "5", center = true)
                Field(o?.rest?.toString() ?: "", { v -> put { it.copy(rest = v.toIntOrNull()) } }, Modifier.width(44.dp), placeholder = "${e.rest}s", numeric = true, center = true)
                Btn("✕", small = true, enabled = !e.isMainLift) { if (e.id in edit.added) save(edit.copy(added = edit.added - e.id, order = edit.order - e.id)) else save(edit.copy(removed = edit.removed + e.id, order = edit.order - e.id)) }
            }
        }
        if (edit.removed.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Note("Removed: " + edit.removed.joinToString { id -> def.exercises.firstOrNull { it.id == id }?.name ?: id }, size = 11); Btn("Restore the plan's exercises", small = true) { save(edit.copy(removed = emptyList())) } }
        Spacer(Modifier.height(10.dp))
        if (!adding) Btn("+ Add exercise", small = true) { adding = true }
        else {
            Label("From the library"); Field(q, { q = it }, placeholder = "search", mono = false)
            val lib = ((Plans.guide.entries.map { (id, g) -> Triple(id, g.name, g) } + s.customExercises.values.map { Triple(it.id, it.name, null) }).distinctBy { it.second }
                .filter { q.isNotBlank() && it.second.contains(q, ignoreCase = true) } + Plans.library.filter { q.isNotBlank() && it.name.contains(q, ignoreCase = true) }.take(10).map { Triple("lib:${it.id}", it.name, s.guide("lib:${it.id}")) }).take(12)
            lib.forEach { (id, name, g) ->
                Row(Modifier.fillMaxWidth().clickable {
                    val cid = if (id.startsWith("c:")) id else "c:$id:${System.currentTimeMillis() % 100000}"
                    val lx = if (id.startsWith("lib:")) Plans.libraryById[id.removePrefix("lib:")] else null
                    val ce = s.customExercises[cid] ?: CustomEx(cid, name, 3, "10", 90, g?.muscles ?: emptyList(), g?.pattern ?: "", noLoad = lx?.eq == "body only", lib = lx?.id)
                    app.save { it.copy(customExercises = it.customExercises + (cid to ce), dayEdits = it.dayEdits + (key to edit.copy(added = edit.added + cid))) }; adding = false; q = ""
                }.padding(vertical = 6.dp)) { Note(name, color = P.ink, size = 14); Spacer(Modifier.weight(1f)); MonoText(g?.muscles?.take(2)?.joinToString(", ") ?: "yours", size = 11) }
            }
            Spacer(Modifier.height(10.dp)); Label("Or make your own")
            Field(nName, { nName = it }, placeholder = "name", mono = false)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Labeled("Sets", Modifier.weight(1f)) { Field(nSets, { nSets = it }, numeric = true, center = true) }
                Labeled("Reps", Modifier.weight(1f)) { Field(nReps, { nReps = it }, center = true) }
                Labeled("Rest s", Modifier.weight(1f)) { Field(nRest, { nRest = it }, numeric = true, center = true) }
            }
            Spacer(Modifier.height(6.dp)); Field(nMuscles, { nMuscles = it }, placeholder = "muscles, e.g. chest, triceps", mono = false)
            Spacer(Modifier.height(6.dp)); MonoText("DIAGRAM", size = 11)
            Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("squat", "hinge", "bench", "ohp", "pullup", "row", "lunge", "curl", "triceps", "plank", "carry").forEach { pat -> Chip(pat, nPattern == pat) { nPattern = if (nPattern == pat) "" else pat } } }
            Spacer(Modifier.height(6.dp)); Toggle("No load (bodyweight / timed)", nNoLoad) { nNoLoad = !nNoLoad }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("Add to ${def.day.full()}", primary = true, small = true, enabled = nName.isNotBlank()) {
                    val cid = "c:" + nName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') + ":${System.currentTimeMillis() % 100000}"
                    val ce = CustomEx(cid, nName.trim(), nSets.toIntOrNull() ?: 3, nReps.ifBlank { "10" }, nRest.toIntOrNull() ?: 90, nMuscles.split(",").map { it.trim() }.filter { it.isNotBlank() }, nPattern, nNoLoad, if (nReps.trim().endsWith("s")) "s" else "reps")
                    app.save { it.copy(customExercises = it.customExercises + (cid to ce), dayEdits = it.dayEdits + (key to edit.copy(added = edit.added + cid))) }
                    adding = false; nName = ""; nMuscles = ""; nPattern = ""
                }
                Btn("Cancel", small = true) { adding = false }
            }
        }
    }
}
