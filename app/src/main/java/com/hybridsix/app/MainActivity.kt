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
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Today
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
import com.hybridsix.app.data.today
import com.hybridsix.app.ui.*
import com.hybridsix.engine.Weekday
import com.hybridsix.app.BuildConfig

/** Launch flags for the screenshot harness. */
object LaunchTab { var tab: String? = null; var day: String? = null; var open: String? = null; var step: Int? = null; var lift = false; var summary = false; var share = false; var guide = false; var history = false; var editor = false; var fuel: String? = null; var lib = false; var cant = false; var cardio = false }

enum class Tab(val label: String) { TODAY("Today"), TRAIN("Train"), FUEL("Fuel"), PROG("Progress"), LIB("Library"), SETUP("Setup") }

class MainActivity : ComponentActivity() {
    override fun onStart() { super.onStart(); App.instance.io { com.hybridsix.app.ui.refreshHealth(this@MainActivity); com.hybridsix.app.widget.WolfWidget.refresh(this@MainActivity) } }
    override fun onStop() { super.onStop(); App.instance.io { com.hybridsix.app.ui.autoSync(this@MainActivity); com.hybridsix.app.widget.WolfWidget.refresh(this@MainActivity) } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Screenshot harness (debug builds only): `am start --es seed demo --es tab TRAIN --es day WED` seeds a demo state and opens that tab.
        if (BuildConfig.DEBUG) { intent.getStringExtra("seed")?.let { com.hybridsix.app.ui.Demo.seed(this, it) }; LaunchTab.tab = intent.getStringExtra("tab"); LaunchTab.day = intent.getStringExtra("day"); LaunchTab.open = intent.getStringExtra("open"); LaunchTab.step = intent.getStringExtra("step")?.toIntOrNull(); LaunchTab.lift = intent.getStringExtra("lift") == "1"; LaunchTab.summary = intent.getStringExtra("summary") == "1"; LaunchTab.share = intent.getStringExtra("share") == "1"; LaunchTab.guide = intent.getStringExtra("guide") == "1"; LaunchTab.history = intent.getStringExtra("history") == "1"; LaunchTab.editor = intent.getStringExtra("editor") == "1"; LaunchTab.fuel = intent.getStringExtra("fuel"); LaunchTab.lib = intent.getStringExtra("lib") == "1"; LaunchTab.cant = intent.getStringExtra("cant") == "1"; LaunchTab.cardio = intent.getStringExtra("cardio") == "1" }
        // Screenshot harness: log READY ~1 s after the first drawn frame so captures never catch the splash.
        if (BuildConfig.DEBUG) window.decorView.post { window.decorView.postDelayed({ android.util.Log.i("LabHarness", "READY") }, 1200) }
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

    var more by remember { mutableStateOf(false) }
    val plan = s.plan; val today = s.today()
    val context = when (tab) {
        Tab.TODAY -> java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")) + " · " + (when { !today.started -> "starts " + s.start.format(java.time.format.DateTimeFormatter.ofPattern("d MMM")); today.complete -> "cycle complete"; else -> "week ${today.week} of ${plan.weeks}" })
        Tab.TRAIN -> plan.name
        Tab.FUEL -> "${s.goalMode.name.lowercase().replaceFirstChar { it.uppercase() }} · ${s.bodyweight.kg()} kg"
        else -> ""
    }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        // Top bar: the page and its one line of context; theme and profile on the right. Navigation lives at the bottom.
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tab.label.uppercase(), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = 0.5.sp, color = P.ink, lineHeight = 24.sp)
                if (context.isNotBlank()) Text(context, fontFamily = Mono, fontSize = 11.sp, color = P.mute)
            }
            val light = s.theme == "light"
            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).combinedClickable(onLongClick = { App.instance.save { st -> st.copy(theme = "system") }; android.widget.Toast.makeText(App.instance, "Theme follows the phone", android.widget.Toast.LENGTH_SHORT).show() }) { App.instance.save { st -> st.copy(theme = if (light) "dark" else "light") } }, contentAlignment = Alignment.Center) {
                Text(if (light) "☾" else "☀", fontSize = 20.sp, color = if (light) P.ink else P.acc)
            }
            Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).clickable { tab = Tab.SETUP }.padding(4.dp)) { Avatar(s, 32) }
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
        // Bottom navigation: the four daily tabs, and More for Library and Setup.
        Row(Modifier.fillMaxWidth().background(P.card).padding(top = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(Tab.TODAY to Icons.Rounded.Today, Tab.TRAIN to Icons.Rounded.FitnessCenter, Tab.FUEL to Icons.Rounded.Restaurant, Tab.PROG to Icons.Rounded.Insights).forEach { (t, ic) ->
                val on = tab == t
                Column(Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).clickable { tab = t }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(ic, contentDescription = t.label, tint = if (on) P.acc else P.mute, modifier = Modifier.size(22.dp))
                    Text(t.label.uppercase(), fontFamily = Mono, fontSize = 10.sp, letterSpacing = 1.sp, color = if (on) P.ink else P.mute)
                }
            }
            Box(Modifier.weight(1f)) {
                val on = tab == Tab.LIB || tab == Tab.SETUP
                Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).clickable { more = true }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = if (on) P.acc else P.mute, modifier = Modifier.size(22.dp))
                    Text("MORE", fontFamily = Mono, fontSize = 10.sp, letterSpacing = 1.sp, color = if (on) P.ink else P.mute)
                }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    listOf(Tab.LIB, Tab.SETUP).forEach { t -> DropdownMenuItem(text = { Text(t.label.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp, color = if (t == tab) P.acc else P.ink) }, onClick = { tab = t; more = false }) }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
