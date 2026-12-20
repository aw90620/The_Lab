package com.hybridsix.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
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

enum class Tab(val label: String) { TODAY("Today"), TRAIN("Train"), FUEL("Fuel"), PROG("Progress"), SETUP("Setup") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HybridTheme { Root() } }
    }
}

@Composable
fun Root() {
    val app = App.instance
    val settings by app.settings.flow.collectAsStateWithLifecycle(initialValue = null)
    val s = settings ?: return
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    if (!s.onboarded) {
        val planId = chosen
        if (planId == null) Welcome { chosen = it.id }
        else Onboarding(s.copy(planId = planId, tierOverride = null)) { done -> app.save { done.copy(onboarded = true) } }
        return
    }
    Shell(s)
}

@Composable
fun Shell(s: Settings) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var workout by remember { mutableStateOf<Pair<Int, Weekday>?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }

    val w = workout
    if (w != null) { WorkoutScreen(s, w.first, w.second) { workout = null }; return }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.TODAY -> TodayScreen(s, onOpen = { tab = it }, onStartWorkout = { wk, d -> workout = wk to d })
                Tab.TRAIN -> TrainScreen(s)
                Tab.FUEL -> FuelScreen(s)
                Tab.PROG -> ProgressScreen(s)
                Tab.SETUP -> SetupScreen(s)
            }
        }
        RestBar()
        Row(Modifier.fillMaxWidth().background(P.card).navigationBarsPadding()) {
            Tab.values().forEach { t ->
                val on = t == tab
                Column(Modifier.weight(1f).clickable { tab = t }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) P.acc else androidx.compose.ui.graphics.Color.Transparent))
                    Text(t.label.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp, color = if (on) P.ink else P.mute, modifier = Modifier.padding(top = 12.dp, bottom = 12.dp))
                }
            }
        }
    }
}
