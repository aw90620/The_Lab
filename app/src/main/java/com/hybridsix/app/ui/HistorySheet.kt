package com.hybridsix.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hybridsix.app.App
import com.hybridsix.app.data.SetLog
import com.hybridsix.app.data.Settings
import com.hybridsix.engine.Lifting
import kotlinx.coroutines.launch

private data class Page(val cycle: Int, val week: Int, val day: String, val sets: List<SetLog>, val best: Double?, val volume: Double)

/**
 * Every session of one exercise, newest first, one page per session — swipe between them.
 * Each page lists the sets with e1RM; the all-time best is marked. Opened from the exercise name.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HistorySheet(s: Settings, exerciseId: String, title: String, onDismiss: () -> Unit) {
    val app = App.instance; val dao = app.db.dao()
    var all by remember { mutableStateOf<List<SetLog>?>(null) }
    LaunchedEffect(exerciseId) { all = dao.allSetsOnce().filter { it.exerciseId == exerciseId && it.done && !it.isWarmup } }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            H2(title, size = 24); MonoText("HISTORY · SWIPE BETWEEN SESSIONS", size = 11)
            val sets = all
            if (sets == null) { Spacer(Modifier.height(20.dp)); Note("Loading…", size = 13) }
            else if (sets.isEmpty()) { Spacer(Modifier.height(12.dp)); Note("Nothing logged for this exercise yet.", size = 13); Spacer(Modifier.height(12.dp)) }
            else {
                val pages = sets.groupBy { Triple(it.cycle, it.week, it.day) }.map { (k, v) ->
                    val ordered = v.sortedBy { it.setIndex }
                    val e1 = ordered.mapNotNull { x -> x.kg.d()?.let { kg -> x.reps.i()?.let { r -> if (r >= 1) Lifting.epley(kg, r) else null } } }.maxOrNull()
                    Page(k.first, k.second, k.third, ordered, e1, ordered.sumOf { (it.kg.d() ?: 0.0) * (it.reps.i() ?: 0) })
                }.sortedWith(compareByDescending<Page> { it.cycle }.thenByDescending { it.week })
                val allBest = pages.mapNotNull { it.best }.maxOrNull()
                val pager = rememberPagerState { pages.size }
                val scope = rememberCoroutineScope()
                Spacer(Modifier.height(10.dp))
                // Trend strip: one bar per session, oldest left, tap to jump. Needs two sessions to be a trend.
                if (pages.size > 1) Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    pages.indices.reversed().forEach { i -> val p = pages[i]; val f = if (allBest == null || allBest == 0.0) 0.3f else ((p.best ?: 0.0) / allBest).toFloat().coerceIn(0.15f, 1f)
                        Box(Modifier.weight(1f).fillMaxHeight(f).clip(RoundedCornerShape(2.dp)).background(if (i == pager.currentPage) P.acc else P.inset).clickable { scope.launch { pager.animateScrollToPage(i) } })
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalPager(pager, Modifier.fillMaxWidth()) { i ->
                    val p = pages[i]
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            H3("Week ${p.week} · ${p.day}" + if (p.cycle == 0) " · imported" else if (p.cycle != s.cycle) " · cycle ${p.cycle}" else "")
                            MonoText("${i + 1} / ${pages.size}", size = 11)
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Stat(p.best?.let { s.dk(it) } ?: "—", "best e1rm · ${s.units}", Modifier.weight(1f), if (p.best != null && p.best == allBest) P.ok else P.ink)
                            Stat(s.dk(p.volume), "volume · ${s.units}", Modifier.weight(1f))
                            Stat("${p.sets.size}", "sets", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        var prShown = false
                        p.sets.forEach { x ->
                            val e1 = x.kg.d()?.let { kg -> x.reps.i()?.let { r -> if (r >= 1) Lifting.epley(kg, r) else null } }
                            val isPr = e1 != null && e1 == allBest && !prShown; if (isPr) prShown = true
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                MonoText("SET ${x.setIndex + 1}", size = 11)
                                MonoText((if (x.kg.isNotBlank()) "${s.dkStr(x.kg)} ${s.units} × " else "") + x.reps, color = P.ink, size = 14)
                                Row(verticalAlignment = Alignment.CenterVertically) { MonoText(e1?.let { "e1rm ${s.dk(it)}" } ?: "", size = 11); if (isPr) { Spacer(Modifier.width(6.dp)); Pill("PR", P.ok) } }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
