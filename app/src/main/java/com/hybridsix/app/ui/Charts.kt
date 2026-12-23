package com.hybridsix.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** One chart language for the whole app: axes, gridlines, labelled points, bold legend. */
data class Series(val name: String, val color: Color, val points: List<Triple<Int, Double, String?>>, val dashed: Boolean = false)
data class Target(val y: Double, val label: String)

fun niceTicks(lo: Double, hi: Double, n: Int = 4): List<Double> {
    val span = (hi - lo).takeIf { it > 0 } ?: 1.0; val raw = span / n
    val mag = 10.0.pow(floor(log10(raw))); val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= raw }
    val a = floor(lo / step) * step; val b = ceil(hi / step) * step
    val out = ArrayList<Double>(); var v = a; while (v <= b + 1e-9) { out += v; v += step }
    return out
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun Legend(items: List<Pair<String, Color>>) {
    // Wraps: a legend that doesn't fit one row must not squeeze its last label into a letter-per-line column.
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (n, c) -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(14.dp, 10.dp).clip(RoundedCornerShape(2.dp)).background(c)); Spacer(Modifier.width(6.dp)); MonoText(n, color = P.ink, size = 11, weight = FontWeight.Bold) } }
    }
}

@Composable
fun LineChart(series: List<Series>, xLabels: List<String>, yFmt: (Double) -> String, target: Target? = null, height: Int = 170, invertY: Boolean = false) {
    val tm = rememberTextMeasurer(); val ink = P.ink; val mute = P.mute; val line = P.line; val card = P.card; val acc = P.acc
    val ys = series.flatMap { s -> s.points.map { it.second } } + listOfNotNull(target?.y); if (ys.isEmpty()) return
    var lo = ys.min(); var hi = ys.max(); val pad = ((hi - lo).takeIf { it > 0 } ?: (kotlin.math.abs(hi) * 0.1).takeIf { it > 0 } ?: 1.0) * 0.08; lo -= pad; hi += pad
    val ticks = niceTicks(lo, hi); lo = minOf(lo, ticks.first()); hi = maxOf(hi, ticks.last())
    val small = TextStyle(fontFamily = Mono, fontSize = 9.sp, color = mute); val bold = TextStyle(fontFamily = Mono, fontSize = 10.sp, color = ink, fontWeight = FontWeight.Bold)
    Canvas(Modifier.fillMaxWidth().height(height.dp).padding(top = 8.dp)) {
        val L = 44.dp.toPx(); val R = 10.dp.toPx(); val T = 12.dp.toPx(); val B = 24.dp.toPx(); val n = xLabels.size
        fun x(i: Int) = L + if (n <= 1) (size.width - L - R) / 2 else i / (n - 1).toFloat() * (size.width - L - R)
        fun y(v: Double) = (if (invertY) T + (v - lo) / (hi - lo) * (size.height - T - B) else T + (hi - v) / (hi - lo) * (size.height - T - B)).toFloat()
        ticks.forEach { v -> drawLine(line, Offset(L, y(v)), Offset(size.width - R, y(v)), 1f); val m = tm.measure(yFmt(v), small); drawText(m, topLeft = Offset(L - 6.dp.toPx() - m.size.width, y(v) - m.size.height / 2)) }
        xLabels.forEachIndexed { i, lb -> val m = tm.measure(lb, small); drawText(m, topLeft = Offset(x(i) - m.size.width / 2, size.height - m.size.height)) }
        target?.let { tg -> drawLine(acc, Offset(L, y(tg.y)), Offset(size.width - R, y(tg.y)), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))); val m = tm.measure(tg.label, bold.copy(color = acc)); drawText(m, topLeft = Offset(size.width - R - m.size.width, y(tg.y) - m.size.height - 2.dp.toPx())) }
        series.forEach { sr ->
            val pts = sr.points; if (pts.isEmpty()) return@forEach
            if (pts.size >= 2) { val path = Path(); pts.forEachIndexed { i, q -> if (i == 0) path.moveTo(x(q.first), y(q.second)) else path.lineTo(x(q.first), y(q.second)) }; drawPath(path, sr.color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, pathEffect = if (sr.dashed) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null)) }
            pts.forEach { q -> drawCircle(card, 6.dp.toPx(), Offset(x(q.first), y(q.second))); drawCircle(sr.color, 4.dp.toPx(), Offset(x(q.first), y(q.second))); val lbl = q.third ?: yFmt(q.second); if (lbl.isNotBlank()) { val m = tm.measure(lbl, bold); drawText(m, topLeft = Offset(x(q.first) - m.size.width / 2, if (invertY) y(q.second) + 7.dp.toPx() else y(q.second) - m.size.height - 7.dp.toPx())) } }
        }
    }
    Legend(series.map { it.name to it.color } + listOfNotNull(target?.let { it.label to acc }))
}

data class Bar(val label: String, val parts: List<Pair<Double, Color>>)

@Composable
fun BarChart(bars: List<Bar>, legend: List<Pair<String, Color>> = emptyList(), highlight: Int = -1, height: Int = 150, yFmt: (Double) -> String = { "${Math.round(it)}" }) {
    val tm = rememberTextMeasurer(); val ink = P.ink; val mute = P.mute; val line = P.line
    val tot = bars.map { b -> b.parts.sumOf { it.first } }; val mx = maxOf(1.0, tot.maxOrNull() ?: 1.0); val ticks = niceTicks(0.0, mx, 3); val top = ticks.last()
    val small = TextStyle(fontFamily = Mono, fontSize = 9.sp, color = mute); val bold = TextStyle(fontFamily = Mono, fontSize = 10.sp, color = ink, fontWeight = FontWeight.Bold)
    Canvas(Modifier.fillMaxWidth().height(height.dp).padding(top = 8.dp)) {
        val L = 34.dp.toPx(); val R = 6.dp.toPx(); val T = 16.dp.toPx(); val B = 20.dp.toPx(); val n = bars.size; val bw = (size.width - L - R) / n
        fun y(v: Double) = (T + (1 - v / top) * (size.height - T - B)).toFloat()
        ticks.forEach { v -> drawLine(line, Offset(L, y(v)), Offset(size.width - R, y(v)), 1f); val m = tm.measure(yFmt(v), small); drawText(m, topLeft = Offset(L - 5.dp.toPx() - m.size.width, y(v) - m.size.height / 2)) }
        bars.forEachIndexed { i, b -> var acc = 0.0; val x0 = L + i * bw + bw * 0.18f; val w = bw * 0.64f
            b.parts.forEach { (v, c) -> if (v > 0) { drawRoundRect(c.copy(alpha = if (highlight < 0 || i == highlight) 1f else 0.8f), Offset(x0, y(acc + v)), Size(w, y(acc) - y(acc + v)), CornerRadius(2.dp.toPx())); acc += v } }
            if (tot[i] > 0) { val m = tm.measure(yFmt(tot[i]), bold); drawText(m, topLeft = Offset(x0 + w / 2 - m.size.width / 2, y(tot[i]) - m.size.height - 2.dp.toPx())) }
            val m = tm.measure(b.label, if (i == highlight) bold else small); drawText(m, topLeft = Offset(x0 + w / 2 - m.size.width / 2, size.height - m.size.height))
        }
    }
    if (legend.isNotEmpty()) Legend(legend)
}
