package com.hybridsix.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybridsix.engine.Macros

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Placeholder() }
    }
}

/** Phase 0 placeholder in the template's palette: concrete grey page, plate-red accent. */
@Composable
fun Placeholder() {
    val bg = Color(0xFFE6E8E5); val ink = Color(0xFF14181B); val acc = Color(0xFFC3301D)
    Column(
        Modifier.fillMaxSize().background(bg).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row {
            Text("HYBRID ", color = ink, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            Text("SIX", color = acc, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(12.dp))
        Text("Phase 1 build · v${BuildConfig.VERSION_NAME}", color = ink.copy(alpha = 0.6f), fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        Text("Engine check: ${Macros(209, 523, 76).kcal} kcal", color = ink, fontSize = 16.sp)
    }
}
