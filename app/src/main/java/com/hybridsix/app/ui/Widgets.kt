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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@Composable
fun H2(text: String, size: Int = 24, modifier: Modifier = Modifier) =
    Text(text.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = size.sp, color = P.ink, lineHeight = (size * 1.0).sp, modifier = modifier)

@Composable
fun H3(text: String, size: Int = 22) =
    Text(text.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = size.sp, color = P.ink, lineHeight = (size * 1.0).sp)

@Composable
fun Note(text: String, color: Color = P.mute, size: Int = 13) =
    Text(text, fontFamily = Body, fontSize = size.sp, color = color, lineHeight = (size * 1.4).sp)

@Composable
fun MonoText(text: String, color: Color = P.mute, size: Int = 12, weight: FontWeight = FontWeight.Medium) =
    Text(text, fontFamily = Mono, fontSize = size.sp, color = color, fontWeight = weight)

@Composable
fun Label(text: String) =
    Text(text.uppercase(), fontFamily = Mono, fontSize = 11.sp, color = P.mute, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp, modifier = Modifier.padding(bottom = 4.dp))

@Composable
fun Card(accent: Color? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(P.card)
            .border(1.dp, P.line, RoundedCornerShape(10.dp))
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            if (accent != null) Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
            Column(Modifier.weight(1f).padding(14.dp), content = content)
        }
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
fun CheckBtn(done: Boolean, size: Int = 44, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(8.dp))
            .background(if (done) P.ok else P.bg)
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
        fontFamily = if (mono) Mono else Body, fontSize = if (mono) 19.sp else 16.sp, color = P.ink,
        fontWeight = if (mono) FontWeight.Medium else FontWeight.Normal, textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
    BasicTextField(
        value = text,
        onValueChange = { text = it; onChange(it) },
        textStyle = style,
        singleLine = singleLine,
        cursorBrush = SolidColor(P.acc),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else if (numeric) KeyboardType.Number else KeyboardType.Text),
        modifier = modifier.defaultMinSize(minHeight = 50.dp),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp).clip(RoundedCornerShape(6.dp)).background(P.bg)
                    .border(1.dp, if (okBorder) P.ok else P.line, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 11.dp),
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


/** A number with − / + buttons either side, for one-thumb adjustments mid-set. */
@Composable
fun Stepper(value: String, placeholder: String, step: Double, onChange: (String) -> Unit, modifier: Modifier = Modifier, decimal: Boolean = true, ok: Boolean = false) {
    fun cur(): Double = value.d() ?: placeholder.d() ?: 0.0
    fun fmt(x: Double) = if (decimal) x.kg() else x.toInt().toString()
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(width = 40.dp, height = 50.dp).clip(RoundedCornerShape(6.dp)).background(P.inset).clickable { onChange(fmt((cur() - step).coerceAtLeast(0.0))) }, contentAlignment = Alignment.Center) { Text("−", fontFamily = Mono, fontSize = 22.sp, color = P.ink) }
        Field(value, onChange, Modifier.weight(1f).defaultMinSize(minWidth = 64.dp), placeholder = placeholder, decimal = decimal, numeric = !decimal, center = true, okBorder = ok)
        Box(Modifier.size(width = 40.dp, height = 50.dp).clip(RoundedCornerShape(6.dp)).background(P.inset).clickable { onChange(fmt(cur() + step)) }, contentAlignment = Alignment.Center) { Text("+", fontFamily = Mono, fontSize = 22.sp, color = P.ink) }
    }
}
