package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hybridsix.engine.Plans
import com.hybridsix.engine.Programme

/** First screen: the plans so far. Picking one leads into onboarding. */
@Composable
fun Welcome(onPick: (Programme) -> Unit) {
    var picked by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Spacer(Modifier.height(24.dp))
        Row { H1("The ", size = 44); H1("Wolf", color = P.acc, size = 44) }
        Spacer(Modifier.height(6.dp))
        Note("Six-week hybrid programmes with the day's lifts, rest, calories and run in one place. Pick a plan to start. You can switch plans later in Setup; the macros follow the plan.", size = 14)
        Spacer(Modifier.height(18.dp))
        Plans.all.forEach { p -> PlanCard(p, picked == p.id) { picked = p.id } }
        PlanSlot()
        Spacer(Modifier.height(20.dp))
        val p = Plans.all.firstOrNull { it.id == picked }
        Btn(if (p == null) "Choose a plan" else "Start ${p.name}", primary = true, enabled = p != null, modifier = Modifier.fillMaxWidth()) { p?.let(onPick) }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PlanCard(p: Programme, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    if (compact && !selected) { Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(P.card).border(1.dp, P.line, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { H3(p.name, size = 18); MonoText("${p.weeks} WEEKS · TAP", size = 10) }; return }
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(10.dp)).background(P.card)
            .border(if (selected) 2.dp else 1.dp, if (selected) P.acc else P.line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            H3(p.name, size = 24)
            if (selected) Pill("SELECTED", P.acc) else Pill("${p.weeks} WEEKS", P.mute)
        }
        Spacer(Modifier.height(4.dp)); Note(p.tagline, color = P.ink, size = 14)
        if (!compact && !selected) { Spacer(Modifier.height(6.dp)); Note(p.description, size = 13) }
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { p.summary.forEach { Pill(it.uppercase(), P.run) } }
    }
}

@Composable
private fun PlanSlot() {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, P.line, RoundedCornerShape(10.dp)).padding(14.dp)) {
        H3("Plan three", size = 24); Spacer(Modifier.height(4.dp)); Note("Coming next. Plans are data files, so a new six-week block drops in without a rebuild.")
    }
}
