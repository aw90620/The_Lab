package com.hybridsix.app.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.SetLog
import com.hybridsix.engine.Lifting
import com.hybridsix.engine.Running

/** Short buzz, used when a rest period ends in the app. */
fun buzz(ctx: Context, ms: Long = 300) {
    val v = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
    runCatching { v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)) }
}

/** Plates per side for a bar load. Standard 20 kg bar; add 1.25 kg microplates. */
fun plates(total: Double, bar: Double = 20.0): List<Double> {
    var side = (total - bar) / 2; if (side <= 0) return emptyList()
    val out = mutableListOf<Double>()
    for (p in listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)) { while (side >= p - 1e-9) { out += p; side -= p } }
    return out
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlateSheet(kg: Double, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState()
    var bar by remember { mutableStateOf(20.0) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            H2("Load the bar", size = 24)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(kg.kg(), "kg total", Modifier.weight(1f), P.acc)
                Stat(((kg - bar) / 2).coerceAtLeast(0.0).kg(), "kg per side", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp)); Label("Bar")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(20.0, 15.0, 10.0).forEach { b -> Chip("${b.kg()} kg", bar == b) { bar = b } } }
            Spacer(Modifier.height(12.dp))
            val ps = plates(kg, bar)
            if (ps.isEmpty()) Note("Empty bar.", color = P.ink, size = 14)
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ps.groupBy { it }.toSortedMap(compareByDescending { it }).forEach { (p, n) -> Pill("${n.size}× ${p.kg()}", P.ink) }
                }
                Spacer(Modifier.height(8.dp)); Note("Per side, heaviest plate on first: " + ps.joinToString(" · ") { it.kg() }, size = 13)
                val rem = kg - bar - 2 * ps.sum()
                if (rem > 0.01) Note("${rem.kg()} kg can't be made with standard plates.", color = P.warn, size = 12)
            }
        }
    }
}

/** "Last time" text for a set index from the previous week's logs. */
fun lastTime(prev: List<SetLog>, exerciseId: String, setIndex: Int): String? {
    val s = prev.firstOrNull { it.exerciseId == exerciseId && it.setIndex == setIndex && it.done } ?: return null
    return (if (s.kg.isNotBlank()) "${s.kg} kg × " else "") + s.reps
}

/** True when a just-completed set beats every previous completed set for the exercise by estimated 1RM. */
fun isPr(all: List<SetLog>, exerciseId: String, kg: Double?, reps: Int, bodyweight: Double? = null): Boolean {
    if (kg == null || reps < 1) return false
    val now = Lifting.epley(kg + (bodyweight ?: 0.0), reps)
    val best = all.filter { it.exerciseId == exerciseId && it.done }.mapNotNull { s -> s.kg.d()?.let { k -> s.reps.i()?.let { r -> if (r >= 1) Lifting.epley(k + (bodyweight ?: 0.0), r) else null } } }.maxOrNull() ?: return true
    return now > best + 0.01
}

/** Elapsed session time from the first completed set today. */
@Composable
fun SessionClock(sets: List<SetLog>): String? {
    val start = sets.filter { it.done && it.ts > 0 }.minOfOrNull { it.ts } ?: return null
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    return Running.formatTime(((now - start) / 1000).toInt().coerceAtLeast(0))
}

/** One warm-up set for a working load: 60% × 5, rounded to 2.5 kg (the bar × 8 for light loads; bodyweight × 5 for pull-ups and chin-ups). */
data class WarmupSet(val kg: Double?, val reps: Int, val label: String)
fun warmups(target: Double, bodyweightLift: Boolean, bar: Double = 20.0): List<WarmupSet> {
    if (bodyweightLift) return listOf(WarmupSet(null, 5, "bodyweight"))
    val k = Lifting.roundToStep(target * 0.6, 2.5)
    return listOf(if (k <= bar) WarmupSet(bar, 8, "bar") else WarmupSet(k, 5, "60%"))
}

/** Target RIR parsed from an effort string such as "2 RIR" or "1–2 RIR"; null for RPE/controlled. */
fun targetRir(effort: String): Int? = Regex("(\\d)(?:–\\d)? RIR").find(effort)?.groupValues?.get(1)?.toIntOrNull()

/** Superset letter from a name such as "A1 Close-grip bench" → "A". */
fun supersetKey(name: String): String? = Regex("^([A-D])[1-3] ").find(name)?.groupValues?.get(1)

/** Consecutive exercises sharing a superset letter form one group; others stand alone. */
fun groups(names: List<String>): List<List<Int>> {
    val out = mutableListOf<MutableList<Int>>()
    names.forEachIndexed { i, n ->
        val k = supersetKey(n)
        val last = out.lastOrNull()
        if (k != null && last != null && supersetKey(names[last.last()]) == k) last += i else out += mutableListOf(i)
    }
    return out
}

data class Summary(val minutes: Int, val sets: Int, val volumeKg: Int, val prs: List<String>, val bestLines: List<BestLine>, val watch: com.hybridsix.engine.Watch? = null, val title: String = "", val run: BestLine? = null, val runKm: Double = 0.0, val runHr: Int? = null)


/** Short beeps at 3-2-1 and a longer one at zero, so the clock need not be watched. */
object Beeper {
    private var tg: android.media.ToneGenerator? = null
    private fun gen() = tg ?: runCatching { android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 80) }.getOrNull().also { tg = it }
    fun tick() { runCatching { gen()?.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120) } }
    fun go() { runCatching { gen()?.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 500) } }
}

/** Fires the beeps as the countdown passes 3, 2, 1, 0. Call once per composition with the seconds left. */
@Composable
fun CountdownCues(left: Long, enabled: Boolean) {
    var last by remember { mutableStateOf(-1L) }
    LaunchedEffect(left) {
        if (!enabled || left == last) return@LaunchedEffect
        if (left in 1..3 && last != left) Beeper.tick()
        if (left == 0L && last > 0) Beeper.go()
        last = left
    }
}

/** Haptic profile: distinct patterns so you know what happened without looking. Off in Setup → haptics. */
enum class Haptic { TAP, SET, PR, REST_OVER }
fun haptic(ctx: Context, s: com.hybridsix.app.data.Settings, kind: Haptic) {
    if (!s.haptics) return
    val v = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") ctx.getSystemService(android.os.Vibrator::class.java)
    val fx = when (kind) {
        Haptic.TAP -> VibrationEffect.createOneShot(15, 80)
        Haptic.SET -> VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)
        Haptic.PR -> VibrationEffect.createWaveform(longArrayOf(0, 60, 60, 60, 60, 180), -1)
        Haptic.REST_OVER -> VibrationEffect.createWaveform(longArrayOf(0, 120, 80, 120, 80, 200), -1)
    }
    runCatching { v?.vibrate(fx) }
}
