package com.hybridsix.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import com.hybridsix.app.App
import com.hybridsix.app.BuildConfig
import com.hybridsix.app.data.Settings

/** What changed in the installed version, shown once at the top of Today, with the one action it needs. Keep to three lines; newest release first. */
private val NOTES: List<Pair<String, List<String>>> = listOf(
    "1.62" to listOf(
        "New plan: Lean 6 · Women's Cut — four lifting days, two easy cardio days, nutrition set for a cut. Setup → Plan to switch; pick it on a fresh install for a client.",
    ),
    "1.61" to listOf(
        "Cardio add-on (Setup → You): easy minutes before and after lifting days, as their own blocks with clock times. Target date: the goal card shows needed rate vs trend.",
        "Garmin Index scale: every reading and body fat come in through Health Connect with the watch pull — Progress → Bodyweight shows the daily line, 7-day trend, lean mass and ETA.",
        "Sunday check-in fills with the week's scale average. Log weight never overwrites a scale day.",
    ),
    "1.59" to listOf(
        "Today is a dashboard: glance tiles with 7-day trends, the week, the session with clock times, fuel left, yesterday, quick actions and your goal.",
        "Can't do it today? — on the session card: replace the run, ease off, or skip the day.",
        "Log weight from Today; it feeds the KG tile and the goal bar.",
    ),
    "1.55" to listOf(
        "Today's burn (steps + calories) on Today and Fuel — allow it below.",
        "Replaced runs are time cards; the watch fills minutes, HR and kcal.",
        "Share card shows the session's own date; run days get min · HR · kcal · km.",
    ),
)

fun whatsNewPending(s: Settings): Boolean { val v = BuildConfig.VERSION_NAME; return s.whatsNewSeen != v && NOTES.any { it.first == v.split(".").take(2).joinToString(".") } }

@Composable
fun WhatsNewCard(s: Settings) {
    val v = BuildConfig.VERSION_NAME; val major = v.split(".").take(2).joinToString(".")
    if (s.whatsNewSeen == v) return
    val notes = NOTES.firstOrNull { it.first == major }?.second ?: return
    val app = App.instance; val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(v) { missing = runCatching { HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE && HC_PERMS.any { it !in HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions() } }.getOrDefault(false) }
    Card(accent = P.acc) {
        MonoText("NEW IN $v", size = 11)
        notes.forEach { Row(Modifier.padding(top = 4.dp)) { Note("•", color = P.ink, size = 14); Spacer(Modifier.width(8.dp)); Note(it, color = P.ink, size = 14) } }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (missing) ConnectHealthButton(s, if (s.healthOn) "Allow steps & calories" else "Connect Health Connect") { msg = it; missing = false }
            Btn("Got it", small = true, primary = !missing) { app.save { it.copy(whatsNewSeen = v) } }
        }
        if (msg.isNotBlank()) Note(msg, color = P.ink, size = 12, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(8.dp))
}
