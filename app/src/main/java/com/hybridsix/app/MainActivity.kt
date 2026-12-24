package com.hybridsix.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.data.Settings
import com.hybridsix.app.ui.*
import com.hybridsix.engine.Weekday
import com.hybridsix.app.BuildConfig

/** Launch flags for the screenshot harness. */
object LaunchTab { var tab: String? = null; var day: String? = null; var open: String? = null; var step: Int? = null; var lift = false; var summary = false; var share = false }

enum class Tab(val label: String) { TODAY("Today"), TRAIN("Train"), FUEL("Fuel"), PROG("Progress"), LIB("Library"), SETUP("Setup") }

class MainActivity : ComponentActivity() {
    override fun onStart() { super.onStart(); App.instance.io { com.hybridsix.app.ui.refreshHealth(this@MainActivity); com.hybridsix.app.widget.WolfWidget.refresh(this@MainActivity) } }
    override fun onStop() { super.onStop(); App.instance.io { com.hybridsix.app.ui.autoSync(this@MainActivity); com.hybridsix.app.widget.WolfWidget.refresh(this@MainActivity) } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Screenshot harness (debug builds only): `am start --es seed demo --es tab TRAIN --es day WED` seeds a demo state and opens that tab.
        if (BuildConfig.DEBUG) { intent.getStringExtra("seed")?.let { com.hybridsix.app.ui.Demo.seed(this, it) }; LaunchTab.tab = intent.getStringExtra("tab"); LaunchTab.day = intent.getStringExtra("day"); LaunchTab.open = intent.getStringExtra("open"); LaunchTab.step = intent.getStringExtra("step")?.toIntOrNull(); LaunchTab.lift = intent.getStringExtra("lift") == "1"; LaunchTab.summary = intent.getStringExtra("summary") == "1"; LaunchTab.share = intent.getStringExtra("share") == "1" }
        val crashFile = java.io.File(filesDir, "crash.txt")
        setContent {
            var crash by remember { mutableStateOf(if (crashFile.exists()) crashFile.readText() else null) }
            val dbErr = App.instance.dbError
            if (crash != null || dbErr != null) {
                // Something went wrong last time (or the database won't open): show it, offer Share, then carry on.
                val text = crash ?: android.util.Log.getStackTraceString(dbErr)
                HybridTheme("dark") {
                    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().padding(20.dp).verticalScroll(rememberScrollState())) {
                        H2(if (dbErr != null) "The database won't open" else "The app crashed last time")
                        Note("Send this to Fable and it gets fixed. Your data is untouched.", color = P.ink, size = 14)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Btn("Share the report", primary = true, small = true) { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Crash report")) }
                            Btn("Continue", small = true, enabled = dbErr == null) { crashFile.delete(); crash = null }
                        }
                        Spacer(Modifier.height(12.dp))
                        MonoText(text, color = P.mute, size = 10)
                    }
                }
            } else {
                val settings by App.instance.settings.flow.collectAsStateWithLifecycle(initialValue = null)
                HybridTheme(settings?.theme ?: "dark") { Root() }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Root() {
    val app = App.instance
    val settings by app.settings.flow.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    if (!s.onboarded) {
        val planId = chosen
        if (planId == null) Welcome { chosen = it.id }
        else Onboarding(s.copy(planId = planId, tierOverride = null)) { done -> app.save { done.copy(onboarded = true, avatarFile = it.avatarFile) } }
        return
    }
    Shell(s)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Shell(s: Settings) {
    var tab by rememberSaveable { mutableStateOf(LaunchTab.tab?.let { runCatching { Tab.valueOf(it) }.getOrNull() } ?: Tab.TODAY) }
    var workoutKey by rememberSaveable { mutableStateOf(LaunchTab.open?.replace(",", "|") ?: "") }
    val workout: Pair<Int, Weekday>? = workoutKey.split("|").takeIf { it.size == 2 }?.let { it[0].toIntOrNull()?.let { w -> runCatching { Weekday.valueOf(it[1]) }.getOrNull()?.let { d -> w to d } } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }

    val w = workout
    if (w != null) { DayFlowScreen(s, w.first, w.second) { workoutKey = "" }; return }

    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        // Top bar: menu top-left with a dropdown of the sections, wolf mark, current section
        Row(Modifier.fillMaxWidth().background(P.card).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Row(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable { menu = true }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Menu, contentDescription = "Menu", tint = P.ink)
                    Spacer(Modifier.width(8.dp))
                    Text(tab.label.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.sp, color = P.ink)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    Tab.values().forEach { t ->
                        DropdownMenuItem(
                            text = { Text(t.label.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.sp, color = if (t == tab) P.acc else P.ink) },
                            onClick = { tab = t; menu = false },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // Sun / moon: one tap between light and dark.
            val light = s.theme == "light"
            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).combinedClickable(onLongClick = { App.instance.save { st -> st.copy(theme = "system") }; android.widget.Toast.makeText(App.instance, "Theme follows the phone", android.widget.Toast.LENGTH_SHORT).show() }) { App.instance.save { st -> st.copy(theme = if (light) "dark" else "light") } }.semantics { contentDescription = if (light) "Switch to dark mode" else "Switch to light mode" }, contentAlignment = Alignment.Center) { Text(if (light) "☾" else "☀", fontSize = 20.sp, color = P.ink) }
            Row(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).clickable { tab = Tab.SETUP }.padding(start = 10.dp, top = 2.dp, bottom = 2.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.profileName.uppercase().ifBlank { "PROFILE" }, fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 1.sp, color = P.mute)
                Spacer(Modifier.width(8.dp))
                Avatar(s, 32)
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.TODAY -> TodayScreen(s, onOpen = { tab = it }, onStartWorkout = { wk, d -> workoutKey = "$wk|${d.name}" })
                Tab.TRAIN -> TrainScreen(s, onStart = { wk, d -> workoutKey = "$wk|${d.name}" }, initialDay = LaunchTab.day?.let { runCatching { Weekday.valueOf(it) }.getOrNull() })
                Tab.FUEL -> FuelScreen(s)
                Tab.PROG -> ProgressScreen(s)
                Tab.LIB -> LibraryScreen(s)
                Tab.SETUP -> SetupScreen(s)
            }
        }
        RestBar()
        Spacer(Modifier.navigationBarsPadding())
    }
}
