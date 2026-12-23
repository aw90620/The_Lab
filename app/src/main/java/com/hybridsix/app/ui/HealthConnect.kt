package com.hybridsix.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import com.hybridsix.app.App
import com.hybridsix.app.data.Settings

/**
 * One button that connects Health Connect from wherever the data is wanted: Today, Fuel, the replacement card, the session summary.
 * Asks for every permission the app uses, saves healthOn, reads everything once, and reports what it got.
 */
@Composable
fun ConnectHealthButton(s: Settings, label: String = "Connect Health Connect", primary: Boolean = true, small: Boolean = true, onMsg: (String) -> Unit = {}) {
    val app = App.instance; val ctx = LocalContext.current
    val status = remember { HealthConnectClient.getSdkStatus(ctx) }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.containsAll(HC_PERMS) || granted.isNotEmpty()) {
            app.io { app.settings.update { it.copy(healthOn = true, healthPromptSeen = true) }; val n = runCatching { refreshHealth(ctx) }.getOrDefault(0); val cur = app.settings.current()
                onMsg(listOfNotNull(cur.healthSteps?.let { "$it steps" }, cur.healthKcal?.let { "$it kcal burned" }, if (n > 0) "$n activit${if (n == 1) "y" else "ies"}" else null).takeIf { it.isNotEmpty() }?.joinToString(" · ")?.let { "Connected · $it" } ?: "Connected · nothing for today yet. Open Garmin Connect so the watch syncs, then Refresh.") }
        } else onMsg("Permissions not granted — nothing read.")
    }
    when (status) {
        HealthConnectClient.SDK_UNAVAILABLE -> Note("Health Connect isn't on this phone.", size = 12)
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Note("Update Health Connect in the Play Store, then connect.", size = 12)
        else -> Btn(label, primary = primary, small = small) { ask.launch(HC_PERMS) }
    }
}

/** A one-time prompt on Today until Health Connect is connected (or dismissed): what it feeds, and the button. */
@Composable
fun HealthPrompt(s: Settings) {
    val ctx = LocalContext.current
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(s.healthOn, s.healthAt) { missing = s.healthOn && runCatching { HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE && HC_PERMS.any { it !in HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions() } }.getOrDefault(false) }
    if ((s.healthOn && !missing) || (!s.healthOn && s.healthPromptSeen)) return
    val app = App.instance; var msg by remember { mutableStateOf("") }
    Card(accent = P.ok) {
        MonoText("PHONE + WATCH", size = 11)
        H3(if (missing) "Allow steps & calories" else "Connect Health Connect")
        Note("Steps and calories burned today, the watch's workouts (minutes, heart rate, calories on the share card), sleep, HRV and resting HR for readiness. One permission screen; Garmin Connect must have Health Connect switched on.", color = P.ink, size = 14)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConnectHealthButton(s, if (missing) "Allow steps & calories" else "Connect Health Connect") { msg = it; missing = false }
            if (!missing) Btn("Not now", small = true) { app.save { it.copy(healthPromptSeen = true) } }
        }
        if (msg.isNotBlank()) Note(msg, color = P.ink, size = 12, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(8.dp))
}
