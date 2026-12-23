package com.hybridsix.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.hybridsix.app.App
import com.hybridsix.app.MainActivity
import com.hybridsix.app.data.today
import com.hybridsix.app.data.exercises
import com.hybridsix.app.ui.condLogged
import com.hybridsix.app.ui.dayBlocks
import com.hybridsix.app.ui.resolveEx
import com.hybridsix.app.ui.runLogged
import com.hybridsix.engine.Nutrition
import kotlinx.coroutines.flow.first

/** Home-screen widget: today's blocks in order with ticks, and the day's calories. Tap opens the app. */
class WolfWidget : GlanceAppWidget() {
    data class State(val title: String, val blocks: List<Pair<String, Boolean>>, val kcal: Int, val eaten: Int, val tier: String)

    private suspend fun load(): State {
        val app = App.instance; val s = app.settings.current(); val dao = app.db.dao()
        val t = s.today(); val plan = s.plan; val def = plan.day(t.day); val week = t.week
        val resolved = s.exercises(def).map { resolveEx(s, plan, it, week, t.day) }
        val sets = dao.sets(plan.id, s.cycle, week, t.day.name).first(); val ses = dao.sessions(plan.id, s.cycle).first().firstOrNull { it.week == week && it.day == t.day.name }
        val total = resolved.filter { !it.skipped }.sumOf { it.sets }; val done = sets.count { it.done }
        val blocks = dayBlocks(s, def, week, resolved, done, total, ses?.done == true, ses?.runLogged() == true, ses?.condLogged() == true)
        val tier = s.weekTiers.getValue(t.day); val target = Nutrition.daily(s.bodyweight, tier, s.nutrition, s.adjust)
        val eaten = dao.entries(java.time.LocalDate.now().toString()).first().sumOf { 4 * (it.protein + it.carbs) * it.servings + 9 * it.fat * it.servings }.toInt()
        return State(def.title, blocks.map { it.title to it.done }, target.kcal, eaten, tier.name.replace('_', ' ').lowercase())
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val st = runCatching { load() }.getOrNull()
        provideContent { Content(st) }
    }

    @Composable
    private fun Content(st: State?) {
        val bg = ColorProvider(Color(0xFF131315)); val ink = ColorProvider(Color(0xFFECE8E1)); val mute = ColorProvider(Color(0xFF8C8780)); val acc = ColorProvider(Color(0xFFE8851C)); val ok = ColorProvider(Color(0xFF62C48C))
        Column(GlanceModifier.fillMaxSize().background(bg).cornerRadius(16.dp).padding(14.dp).clickable(actionStartActivity<MainActivity>())) {
            if (st == null) { Text("The Wolf", style = TextStyle(color = acc, fontWeight = FontWeight.Bold, fontSize = 14.sp)); Text("Open the app to set up.", style = TextStyle(color = mute, fontSize = 12.sp)); return@Column }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("TODAY · ${st.title.uppercase()}", style = TextStyle(color = acc, fontWeight = FontWeight.Bold, fontSize = 12.sp))
                Spacer(GlanceModifier.defaultWeight())
                Text("${st.kcal} kcal", style = TextStyle(color = ink, fontWeight = FontWeight.Bold, fontSize = 13.sp))
            }
            Spacer(GlanceModifier.height(6.dp))
            st.blocks.take(4).forEachIndexed { i, (title, done) ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (done) "✓" else "${i + 1}", style = TextStyle(color = if (done) ok else acc, fontWeight = FontWeight.Bold, fontSize = 14.sp), modifier = GlanceModifier.width(20.dp))
                    Text(title, style = TextStyle(color = if (done) mute else ink, fontSize = 14.sp), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Text("${st.eaten} eaten · ${st.kcal - st.eaten} to go · ${st.tier} day", style = TextStyle(color = mute, fontSize = 11.sp))
        }
    }

    companion object { suspend fun refresh(ctx: Context) = runCatching { WolfWidget().updateAll(ctx) } }
}

class WolfWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WolfWidget() }
