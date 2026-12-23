package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.SetLog

/** One row of the set table. */
data class SetRow(val index: Int, val log: SetLog, val previous: String?)

private val COL_SET = 34.dp
private val COL_KG = 78.dp
private val COL_REPS = 66.dp
private val COL_TICK = 46.dp

/**
 * The set table used in Train and in workout mode: SET · PREVIOUS · KG · REPS · ✓.
 * Fixed-width number boxes, one line per set, no steppers. Ticking fills the target when a box is empty.
 */
@Composable
fun SetTable(
    rows: List<SetRow>,
    showKg: Boolean,
    kgPlaceholder: String,
    repsPlaceholder: String,
    repsLabel: String,
    repsNumeric: Boolean,
    onKg: (SetLog, String) -> Unit,
    onReps: (SetLog, String) -> Unit,
    onTick: (SetLog) -> Unit,
    unit: String = "kg",
    toDisplay: (String) -> String = { it },
    fromDisplay: (String) -> String = { it },
) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(COL_SET)) { Label("Set") }
        Box(Modifier.weight(1f)) { Label("Previous") }
        if (showKg) Box(Modifier.width(COL_KG), contentAlignment = Alignment.Center) { Label(unit) }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.width(COL_REPS), contentAlignment = Alignment.Center) { Label(repsLabel) }
        Spacer(Modifier.width(6.dp))
        Spacer(Modifier.width(COL_TICK))
    }
    rows.forEach { r ->
        val log = r.log
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(8.dp)).background(if (log.done) P.ok.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(COL_SET), contentAlignment = Alignment.Center) { MonoText("${r.index + 1}", color = P.ink, size = 14) }
            // Tap last time's numbers to copy them into this set.
            Box(Modifier.weight(1f).clickable(enabled = r.previous != null && !log.done) { r.previous?.let { pv -> val m = Regex("^([\\d.]+)\\s*×\\s*(\\S+)").find(pv); if (m != null) { onKg(log, m.groupValues[1]); onReps(log, m.groupValues[2]) } else onReps(log, pv.trim()) } }) { MonoText(r.previous ?: "—", size = 12, color = if (r.previous != null && !log.done) P.ink else P.mute) }
            if (showKg) Box(Modifier.width(COL_KG)) { Field(toDisplay(log.kg), { onKg(log, fromDisplay(it)) }, placeholder = kgPlaceholder, decimal = true, center = true, okBorder = log.done) }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.width(COL_REPS)) { Field(log.reps, { onReps(log, it) }, placeholder = repsPlaceholder, numeric = repsNumeric, center = true, okBorder = log.done) }
            Spacer(Modifier.width(6.dp))
            CheckBtn(log.done, size = 46) { onTick(log) }
        }
    }
}
