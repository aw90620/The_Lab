package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.layoutId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import androidx.compose.runtime.getValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun H1(text: String, color: Color = P.ink, size: Int = 26) =
    Text(text.uppercase(), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = size.sp, color = color, lineHeight = (size * 1.0).sp, letterSpacing = 0.5.sp)

/**
 * Section header. With a [key] it becomes foldable: a chevron, tap to collapse, remembered in Settings.
 * Folding works when the header sits directly in a [SectionColumn], which hides everything after it until the next header.
 */
@Composable
fun H2(text: String, size: Int = 24, modifier: Modifier = Modifier, key: String? = null) {
    if (key == null) { Text(text.uppercase(), fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp, color = P.mute, modifier = modifier.padding(top = 6.dp, bottom = 2.dp)); return }
    val s by App.instance.settings.flow.collectAsStateWithLifecycle(initialValue = null)
    val off = isFolded(s, key)
    val rot by androidx.compose.animation.core.animateFloatAsState(if (off) -90f else 0f, label = "chev")
    Row(modifier.fillMaxWidth().layoutId("sec:$key").clickable { App.instance.save { st -> val cur = isFolded(st, key); st.copy(collapsed = if (cur) st.collapsed - key else st.collapsed + key, foldsTouched = st.foldsTouched + key) } }, verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp, color = P.mute, modifier = Modifier.weight(1f))
        Text("⌄", fontSize = 18.sp, color = P.mute, modifier = Modifier.graphicsLayer { rotationZ = rot })
    }
}

/** One plain sentence under a card: what the numbers mean for this person. */
@Composable
fun SoWhat(text: String, tone: Color? = null) {
    if (text.isBlank()) return
    val bar = tone ?: P.acc; val barPx = with(androidx.compose.ui.platform.LocalDensity.current) { 3.dp.toPx() }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(0.dp, 8.dp, 8.dp, 0.dp)).background(P.inset).drawBehind { drawRect(bar, size = androidx.compose.ui.geometry.Size(barPx, size.height)) }) {
        Text(text, fontFamily = Body, fontSize = 13.sp, lineHeight = 18.sp, color = P.ink, modifier = Modifier.padding(start = 13.dp, end = 10.dp, top = 8.dp, bottom = 8.dp))
    }
}

/** Sections folded until the user opens them once. */
val DEFAULT_FOLDED = setOf("meals", "running", "progression", "race-predictor", "advanced-nutrition", "advanced-tier-per-weekday", "cloud-sync")
fun isFolded(s: com.hybridsix.app.data.Settings?, key: String): Boolean = if (s == null) false else if (key in s.foldsTouched) key in s.collapsed else key in s.collapsed || key in DEFAULT_FOLDED

/**
 * A vertical column that knows about foldable headers: every child after a collapsed `H2(key=…)` is left out
 * until the next header. Everything else behaves like a plain Column.
 */
@Composable
fun SectionColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val s by App.instance.settings.flow.collectAsStateWithLifecycle(initialValue = null)
    val collapsed = s?.let { st -> (st.collapsed + DEFAULT_FOLDED.filter { it !in st.foldsTouched }).toSet() } ?: emptySet()
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, constraints ->
        val c = constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity, minWidth = 0)
        var hidden = false
        val placed = ArrayList<androidx.compose.ui.layout.Placeable>()
        measurables.forEach { m ->
            val id = m.layoutId as? String
            if (id != null && id.startsWith("sec:")) hidden = id.removePrefix("sec:") in collapsed
            else if (hidden) return@forEach
            placed += m.measure(c)
        }
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else placed.maxOfOrNull { it.width } ?: 0
        val h = placed.sumOf { it.height }.coerceIn(constraints.minHeight, if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE)
        layout(w, h) { var y = 0; placed.forEach { it.placeRelative(0, y); y += it.height } }
    }
}

@Composable
fun H3(text: String, size: Int = 22) =
    Text(text.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = size.sp, color = P.ink, lineHeight = (size * 1.0).sp)

@Composable
fun Note(text: String, color: Color = P.mute, size: Int = 13, modifier: Modifier = Modifier) =
    Text(text, fontFamily = Body, fontSize = size.sp, color = color, lineHeight = (size * 1.4).sp, modifier = modifier)

@Composable
fun MonoText(text: String, color: Color = P.mute, size: Int = 12, weight: FontWeight = FontWeight.Medium, modifier: Modifier = Modifier) =
    Text(text, fontFamily = Mono, fontSize = size.sp, color = color, fontWeight = weight, modifier = modifier)

@Composable
fun Label(text: String) =
    Text(text.uppercase(), fontFamily = Mono, fontSize = 11.sp, color = P.mute, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp, modifier = Modifier.padding(bottom = 4.dp))

@Composable
fun Card(accent: Color? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(P.card)
    ) {
        // The accent bar is drawn, not laid out: measuring the content by intrinsic size squeezed complex children (the calendar grid) to nothing.
        val barPx = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
        Column(Modifier.fillMaxWidth().then(if (accent != null) Modifier.drawBehind { drawRect(accent, size = androidx.compose.ui.geometry.Size(barPx, size.height)) } else Modifier).padding(start = if (accent != null) 5.dp else 0.dp).padding(12.dp), content = content)
    }
}

@Composable
fun Pill(text: String, color: Color) {
    Text(
        text, fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color, letterSpacing = 0.8.sp,
        modifier = Modifier.border(1.dp, color, RoundedCornerShape(99.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun Chip(text: String, on: Boolean, current: Boolean = false, dot: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (on) P.acc else P.card
    val fg = if (on) P.accInk else if (current) P.acc else P.ink
    val border = if (on) P.acc else if (current) P.acc else P.line
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp)).background(bg).border(1.dp, border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = fg)
        if (dot) Box(Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(6.dp).clip(CircleShape).background(P.ok))
    }
}

@Composable
fun Btn(text: String, primary: Boolean = false, on: Boolean = false, small: Boolean = false, enabled: Boolean = true, inverse: Boolean = false, dark: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = when { on -> P.ok; primary -> P.acc; dark -> P.accInk; else -> Color.Transparent }
    val fg = when { on -> Color.White; primary -> P.accInk; dark -> P.acc; inverse -> P.bg; else -> P.ink }
    val border = if (on) P.ok else if (dark) P.accInk else if (inverse) P.bg else if (primary) P.acc else P.line
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp)).background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .border(1.5.dp, border.copy(alpha = if (enabled) 1f else 0.4f), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (small) 12.dp else 16.dp, vertical = if (small) 8.dp else 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = if (small) 13.sp else 15.sp, color = fg) }
}

@Composable
fun CheckBtn(done: Boolean, size: Int = 48, onClick: () -> Unit) {
    // Spring pop when it turns green — the one bit of motion you feel every set.
    val scale by androidx.compose.animation.core.animateFloatAsState(if (done) 1f else 0.96f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 900f), label = "tick")
    val bg by androidx.compose.animation.animateColorAsState(if (done) P.ok else P.bg, label = "tickbg")
    Box(
        Modifier.size(size.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(8.dp)).semantics { role = androidx.compose.ui.semantics.Role.Checkbox; stateDescription = if (done) "done" else "not done" }
            .background(bg)
            .border(1.5.dp, if (done) P.ok else P.line, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.Check, contentDescription = if (done) "Done" else "Mark done", tint = if (done) Color.White else P.mute, modifier = Modifier.size((size / 2).dp)) }
}

/**
 * A text box that keeps its own text while typing and reports every change.
 * `key` resets the local text when the underlying value changes from elsewhere (e.g. restore, auto-fill).
 */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    numeric: Boolean = false,
    decimal: Boolean = false,
    center: Boolean = false,
    mono: Boolean = true,
    okBorder: Boolean = false,
    singleLine: Boolean = true,
) {
    var text by remember(value) { mutableStateOf(value) }
    val style = TextStyle(
        fontFamily = if (mono) Mono else Body, fontSize = if (mono) 17.sp else 16.sp, color = P.ink,
        fontWeight = if (mono) FontWeight.Medium else FontWeight.Normal, textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
    BasicTextField(
        value = text,
        onValueChange = { text = it; onChange(it) },
        textStyle = style,
        singleLine = singleLine,
        cursorBrush = SolidColor(P.acc),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else if (numeric) KeyboardType.Number else KeyboardType.Text),
        modifier = modifier.defaultMinSize(minHeight = 46.dp),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp).clip(RoundedCornerShape(6.dp)).background(P.bg)
                    .border(1.dp, if (okBorder) P.ok else P.line, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = if (center) Alignment.Center else Alignment.CenterStart,
            ) {
                if (text.isEmpty()) Text(placeholder, style = style.copy(color = P.mute.copy(alpha = 0.6f)))
                inner()
            }
        },
    )
}

@Composable
fun Labeled(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier) { Label(label); content() }
}

@Composable
fun KV(value: String, label: String, color: Color = P.ink, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(P.inset).padding(10.dp)) {
        Text(value, fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, color = color, lineHeight = 30.sp)
        Text(label.uppercase(), fontFamily = Mono, fontSize = 11.sp, color = P.mute, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp)
    }
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))

fun Double.kg(): String = if (this % 1.0 == 0.0) "%.0f".format(this) else "%.2f".format(this).trimEnd('0').trimEnd('.')
fun String.d(): Double? = trim().replace(',', '.').toDoubleOrNull()
fun String.i(): Int? = trim().toIntOrNull()




val CARDIO_ALTS = listOf("Stairmaster", "Bike", "Row", "SkiErg", "Elliptical", "Walk", "Swim", "Rest")

/** Chips to replace a run or conditioning block with another mode for today; remembered on the session. */
@Composable
fun ReplaceChips(current: String, expanded: Boolean = false, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(expanded) }
    Column(Modifier.padding(top = 8.dp)) {
        if (current.isBlank() && !open) { MonoText("CAN'T DO IT TODAY? ›", size = 10, modifier = Modifier.clickable { open = true }); return@Column }
        if (!expanded || current.isNotBlank()) MonoText(if (current.isBlank()) "REPLACE WITH" else "REPLACED WITH", size = 10)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CARDIO_ALTS.forEach { a -> Chip(a, current == a) { onPick(if (current == a) "" else a) } }
            if (current.isNotBlank()) Chip("Undo", false) { onPick("") }
        }
    }
}

/**
 * A button that does slow work: a spinner replaces the label while it runs, then the button itself shows the outcome
 * (✓ 2 pulled · nothing new · failed) with no sentence under it. [work] returns the short outcome, or null for "nothing new".
 */
@Composable
fun AsyncBtn(label: String, primary: Boolean = false, small: Boolean = true, modifier: Modifier = Modifier, work: suspend () -> String?) {
    var state by remember { mutableStateOf(0) } // 0 idle, 1 running, 2 ok, 3 nothing, 4 failed
    var outcome by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val fg = when (state) { 2 -> P.ok; 3 -> P.mute; 4 -> P.warn; else -> if (primary) P.accInk else P.ink }
    val border = when (state) { 2 -> P.ok; 3 -> P.line; 4 -> P.warn; else -> if (primary) P.acc else P.line }
    val bg = if (primary && state < 2) P.acc else Color.Transparent
    Box(
        modifier.clip(RoundedCornerShape(8.dp)).background(bg).border(1.5.dp, border, RoundedCornerShape(8.dp))
            .clickable(enabled = state != 1) { state = 1; scope.launch { val r = runCatching { work() }; state = if (r.isFailure) 4 else if (r.getOrNull() == null) 3 else 2; outcome = r.getOrNull() ?: ""; if (state != 2) { kotlinx.coroutines.delay(2500); state = 0 } } }
            .padding(horizontal = if (small) 12.dp else 16.dp, vertical = if (small) 8.dp else 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            1 -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), color = if (primary) P.accInk else P.acc, strokeWidth = 2.dp)
            2 -> Text("✓ $outcome", fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = if (small) 13.sp else 15.sp, color = fg)
            3 -> Text("Nothing new", fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = if (small) 13.sp else 15.sp, color = fg)
            4 -> Text("Failed", fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = if (small) 13.sp else 15.sp, color = fg)
            else -> Text(label, fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = if (small) 13.sp else 15.sp, color = fg)
        }
    }
}
