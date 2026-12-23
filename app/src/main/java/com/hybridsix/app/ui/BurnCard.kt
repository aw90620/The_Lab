package com.hybridsix.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hybridsix.app.data.Settings

/** Today's burn from Health Connect: steps from the phone, calories from the watch, merged by Health Connect. Null parts are simply not shown. */
fun Settings.burnToday(): Triple<Int?, Int?, Int?>? {
    if (!healthOn || healthBurnDay != java.time.LocalDate.now().toString()) return null
    if (healthKcal == null && healthActiveKcal == null && healthSteps == null) return null
    return Triple(healthKcal, healthActiveKcal, healthSteps)
}

@Composable
fun BurnCard(s: Settings, eatenKcal: Int? = null, bare: Boolean = false) {
    val b = s.burnToday() ?: return
    val (total, active, steps) = b
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KV(total?.let { "%,d".format(it) } ?: "–", "kcal burned so far", P.acc, Modifier.weight(1f))
            KV(active?.let { "%,d".format(it) } ?: "–", "active (steps + workouts)", P.ink, Modifier.weight(1f))
            KV(steps?.let { "%,d".format(it) } ?: "–", "steps", P.ink, Modifier.weight(1f))
        }
        val line = when {
            eatenKcal != null && total != null -> { val net = eatenKcal - total; if (net < 0) "Eaten ${"%,d".format(eatenKcal)} vs burned ${"%,d".format(total)} so far: ${"%,d".format(-net)} kcal in deficit right now. The day's target already assumes your usual burn — a big active number is a reason to add carbs, not to skip the deficit." else "Eaten ${"%,d".format(eatenKcal)} vs burned ${"%,d".format(total)} so far: ${"%,d".format(net)} kcal ahead of the burn. Evening training still to come counts against it." }
            else -> "Phone steps and the watch's workouts, merged by Health Connect. Updates each time the app opens or on Refresh."
        }
        SoWhat(line, P.ok)
    }
    if (bare) Column { body() } else Card { body() }
}
