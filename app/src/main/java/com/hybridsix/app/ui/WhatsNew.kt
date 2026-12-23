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
    "1.55" to listOf(
        "Today's burn — steps and calories from the phone and the watch — on Today and Fuel. Needs the steps & calories permission: the button below asks for it.",
        "Replaced a run with Stairmaster/bike? Train → the day shows a time card; \"Pull from the watch\" fills minutes, HR and calories.",
        "Run-day share card: minutes · HR · kcal · km, no sets/kg.",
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
