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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.data.Settings
import com.hybridsix.app.ui.*

enum class Tab(val label: String) { TRAIN("Train"), RUN("Run"), FUEL("Fuel"), PROG("Progress"), SETUP("Setup") }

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
    if (!s.onboarded) { Onboarding(s) { done -> app.save { done.copy(onboarded = true) } }; return }
    Shell(s)
}

@Composable
fun Shell(s: Settings) {
    var tab by rememberSaveable { mutableStateOf(Tab.TRAIN) }
    val ctx = LocalContext.current
    // Ask for notification permission once, for the rest timer.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.TRAIN -> TrainScreen(s)
                Tab.RUN -> Placeholder("Run", "Phase 4")
                Tab.FUEL -> Placeholder("Fuel", "Phase 3")
                Tab.PROG -> Placeholder("Progress", "Phase 4")
                Tab.SETUP -> SetupScreen(s)
            }
        }
        RestBar()
        Row(Modifier.fillMaxWidth().background(P.card).navigationBarsPadding()) {
            Tab.values().forEach { t ->
                val on = t == tab
                Column(
                    Modifier.weight(1f).clickable { tab = t }.padding(top = 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) P.acc else androidx.compose.ui.graphics.Color.Transparent))
                    Text(
                        t.label.uppercase(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 1.sp,
                        color = if (on) P.ink else P.mute, modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun Placeholder(title: String, phase: String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        H1(title, size = 38)
        Spacer(Modifier.height(8.dp))
        Note("Coming in $phase · v${BuildConfig.VERSION_NAME}")
    }
}
