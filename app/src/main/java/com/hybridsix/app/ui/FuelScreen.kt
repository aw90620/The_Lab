package com.hybridsix.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.data.*
import com.hybridsix.engine.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Bodyweight used for macros: the latest Sunday check-in average, else the Setup value. */
fun effectiveBodyweight(s: Settings, checkIns: List<CheckInRow>): Double =
    checkIns.filter { it.avgWeight.d() != null }.maxByOrNull { it.cycle * 100 + it.week }?.avgWeight?.d() ?: s.bodyweight

fun List<FoodEntry>.total(): Macros = fold(Macros(0, 0, 0)) { a, e ->
    a + Macros(roundHalfUp(e.protein * e.servings), roundHalfUp(e.carbs * e.servings), roundHalfUp(e.fat * e.servings))
}

@Composable
fun FuelScreen(s: Settings) {
    val app = App.instance; val dao = app.db.dao()
    var dateStr by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val date = LocalDate.parse(dateStr)
    val weekday = Weekday.values()[date.dayOfWeek.value - 1]
    val checkIns by dao.allCheckIns().collectAsStateWithLifecycle(emptyList())
    val entries by dao.entries(dateStr).collectAsStateWithLifecycle(emptyList())
    val foods by dao.foods().collectAsStateWithLifecycle(emptyList())
    val weekStart = date.minusDays((date.dayOfWeek.value - 1).toLong())
    val weekEntries by dao.entriesBetween(weekStart.toString(), weekStart.plusDays(6).toString()).collectAsStateWithLifecycle(emptyList())

    val bw = effectiveBodyweight(s, checkIns)
    val cfg = s.nutrition
    val tier = s.weekTiers[weekday] ?: Tier.HIGH
    val target = Nutrition.daily(bw, tier, cfg, s.adjust)
    val floor = Nutrition.proteinFloor(bw, cfg)
    val eaten = entries.total()
    val meals = Meals.plan(target, rest = tier == Tier.REST)
    val week = Nutrition.week(bw, cfg, s.weekTiers, s.adjust)
    val avg = Nutrition.weeklyAverage(week)
    var showAdd by remember { mutableStateOf(false) }

    SectionColumn(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp)) {
        // Date strip
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Btn("‹", small = true) { dateStr = date.minusDays(1).toString() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                H2(date.format(DateTimeFormatter.ofPattern("EEEE d MMM")), size = 22)
                MonoText("${tier.label()} day · ${s.goalMode.name.lowercase().replaceFirstChar { it.uppercase() }} · ${bw.kg()} kg", size = 11)
            }
            Btn("›", small = true) { dateStr = date.plusDays(1).toString() }
        }
        if (dateStr != LocalDate.now().toString()) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) { Btn("Today", small = true) { dateStr = LocalDate.now().toString() } }

        // Targets with progress
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                H3("Today's targets")
                MonoText("${eaten.kcal} / ${target.kcal} kcal", color = P.ink, size = 13)
            }
            Spacer(Modifier.height(8.dp))
            Bar("Calories", eaten.kcal, target.kcal, "kcal", P.ink)
            Bar("Protein", eaten.protein, target.protein, "g", P.acc, floorAt = floor)
            Bar("Carbs", eaten.carbs, target.carbs, "g", P.run)
            Bar("Fat", eaten.fat, target.fat, "g", P.warn)
            if (eaten.protein < floor) {
                Spacer(Modifier.height(6.dp))
                Note("Protein floor is $floor g today (${cfg.proteinFloorGkg} g/kg). Never finish below it.", color = P.warn)
            }
            val left = target.protein - eaten.protein
            if (left > 0 && java.time.LocalTime.now().hour >= 18 && dateStr == LocalDate.now().toString()) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(P.inset).padding(8.dp)) { Note("$left g protein to go. ${Plans.foods.tips.proteinRescue}", color = P.ink) }
            }
            val carbsLeft = target.carbs - eaten.carbs
            if (carbsLeft >= 50 && java.time.LocalTime.now().hour >= 18 && dateStr == LocalDate.now().toString()) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(P.inset).padding(8.dp)) { Note("$carbsLeft g carbs to go. ${Plans.foods.tips.carbAddOns}", color = P.ink) }
            }
        }

        // Food log
        Card {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                H3("Food log")
                Btn(if (showAdd) "Close" else "+ Add food", primary = !showAdd, small = true) { showAdd = !showAdd }
            }
            if (showAdd) { Spacer(Modifier.height(10.dp)); AddFood(foods, dateStr) { showAdd = false } }
            // Instant search: type, set servings inline, one tap to add. No screens.
            var q by remember { mutableStateOf("") }
            val qty = remember { mutableStateMapOf<String, Double>() }
            Spacer(Modifier.height(8.dp))
            Field(q, { q = it }, placeholder = "Search foods…  e.g. oats", mono = false)
            if (q.isNotBlank()) {
                foods.filter { it.name.contains(q, ignoreCase = true) }.take(8).forEach { f ->
                    val n = qty[f.id] ?: 1.0
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f)) { Note(f.name, color = P.ink, size = 14); MonoText("${f.serving} · ${roundHalfUp((4 * (f.protein + f.carbs) + 9 * f.fat) * n)} kcal · P ${roundHalfUp(f.protein * n)}", size = 11) }
                        Btn("−", small = true) { qty[f.id] = (n - 0.5).coerceAtLeast(0.5) }
                        MonoText(n.kg(), color = P.ink, size = 13)
                        Btn("+", small = true) { qty[f.id] = n + 0.5 }
                        Btn("Add", primary = true, small = true) { app.io { dao.insert(FoodEntry(date = dateStr, foodId = f.id, name = f.name, servings = n, protein = f.protein, carbs = f.carbs, fat = f.fat, ts = System.currentTimeMillis())) }; q = "" }
                    }
                }
                if (foods.none { it.name.contains(q, ignoreCase = true) }) Note("Nothing called \"$q\". + Add food → scan or type it once.", size = 12)
            }
            // Nothing logged yet: the plan is one tap away.
            if (q.isBlank()) {
                Spacer(Modifier.height(8.dp))
                val have = entries.map { it.foodId }.toSet()
                Btn(if (entries.isEmpty()) "Log the whole day as planned (${meals.size} meals)" else "Add the rest of the day as planned", primary = entries.isEmpty(), small = true) { app.io { dao.insertEntries(meals.filter { "meal:" + it.id !in have }.map { m -> FoodEntry(date = dateStr, foodId = "meal:" + m.id, name = m.name + " (as planned)", servings = 1.0, protein = m.macros.protein.toDouble(), carbs = m.macros.carbs.toDouble(), fat = m.macros.fat.toDouble(), ts = System.currentTimeMillis()) }) } }
            }
            // Recent: the last foods logged, one tap to repeat at the same servings. Copy yesterday when the day repeats.
            val recentAll by dao.entriesBetween(LocalDate.parse(dateStr).minusDays(14).toString(), dateStr).collectAsStateWithLifecycle(emptyList())
            val recent = recentAll.filter { it.date != dateStr && !it.foodId.startsWith("meal:") }.sortedByDescending { it.ts }.distinctBy { it.foodId }.take(8)
            val yesterday = recentAll.filter { it.date == LocalDate.parse(dateStr).minusDays(1).toString() }
            if (recent.isNotEmpty() || yesterday.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (yesterday.isNotEmpty() && entries.isEmpty()) Chip("Copy yesterday (${yesterday.size})", false) { app.io { dao.insertEntries(yesterday.map { it.copy(id = 0, date = dateStr, ts = System.currentTimeMillis()) }) } }
                    recent.forEach { r -> Chip("${r.name.take(22)} ×${r.servings.kg()}", false) { app.io { dao.insert(r.copy(id = 0, date = dateStr, ts = System.currentTimeMillis())) } } }
                }
            }
            if (entries.isEmpty()) { Spacer(Modifier.height(8.dp)); Note("Nothing logged yet. Tap a recent food, or + Add food.") }
            entries.forEach { e ->
                Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Note("${e.name} × ${e.servings.kg()}", color = P.ink, size = 14)
                        MonoText("P ${roundHalfUp(e.protein * e.servings)} · C ${roundHalfUp(e.carbs * e.servings)} · F ${roundHalfUp(e.fat * e.servings)} · ${roundHalfUp(4 * (e.protein + e.carbs) * e.servings + 9 * e.fat * e.servings)} kcal", size = 11)
                    }
                    Btn("×", small = true) { app.io { dao.delete(e) } }
                }
            }
        }

        // Meal timeline
        H2("Meals", modifier = Modifier.padding(top = 22.dp), key = "meals")
        Note("Fixed 18:00 training schedule from the Meal Timing sheet. Grams per meal add up to today's targets.")
        Card {
            val pre = Meals.preCarbsGkg(meals, bw)
            meals.forEachIndexed { i, m ->
                if (i > 0) Divider()
                val isTraining = i == 3
                if (i == 3) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MonoText("18:00", color = P.ink, size = 12); Spacer(Modifier.width(12.dp)); Note("Training", color = P.acc, size = 14)
                    }
                    Divider()
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MonoText(m.time, color = P.ink, size = 12)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Note(if (tier == Tier.REST && (m.id == "pre" || m.id == "post")) m.name + " (snack)" else m.name, color = P.ink, size = 14)
                        if (m.id == "pre" && tier != Tier.REST) Note("Carbs ${pre} g/kg (target 1–1.5). Low fat and fibre.")
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        MonoText("P ${m.macros.protein} · C ${m.macros.carbs} · F ${m.macros.fat}", color = P.ink, size = 12)
                        MonoText("${m.macros.kcal} kcal", size = 11)
                        val logged = entries.any { it.foodId == "meal:" + m.id }
                        Spacer(Modifier.height(4.dp))
                        if (logged) MonoText("LOGGED ✓", color = P.ok, size = 10)
                        else Btn("Log as planned", small = true) { app.io { dao.insert(FoodEntry(date = dateStr, foodId = "meal:" + m.id, name = m.name + " (as planned)", servings = 1.0, protein = m.macros.protein.toDouble(), carbs = m.macros.carbs.toDouble(), fat = m.macros.fat.toDouble(), ts = System.currentTimeMillis())) } }
                    }
                }
            }
        }

        // Week view
        H2("This week", modifier = Modifier.padding(top = 22.dp), key = "this-week")
        Card {
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) { Label("Day") }; Box(Modifier.weight(1f)) { Label("kcal") }; Box(Modifier.weight(0.8f)) { Label("P") }; Box(Modifier.weight(0.8f)) { Label("C") }; Box(Modifier.weight(0.8f)) { Label("F") }; Box(Modifier.weight(1f)) { Label("Eaten") }
            }
            Weekday.values().forEachIndexed { i, d ->
                val m = week[i]; val ds = weekStart.plusDays(i.toLong()).toString()
                val ate = weekEntries.filter { it.date == ds }.total()
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Box(Modifier.weight(1f)) { Note(d.name.lowercase().replaceFirstChar { it.uppercase() } + " " + (s.weekTiers[d] ?: Tier.HIGH).short(), color = if (d == weekday) P.acc else P.ink, size = 13) }
                    Box(Modifier.weight(1f)) { MonoText("${m.kcal}", color = P.ink, size = 13) }
                    Box(Modifier.weight(0.8f)) { MonoText("${m.protein}", color = P.ink, size = 13) }
                    Box(Modifier.weight(0.8f)) { MonoText("${m.carbs}", color = P.ink, size = 13) }
                    Box(Modifier.weight(0.8f)) { MonoText("${m.fat}", color = P.ink, size = 13) }
                    Box(Modifier.weight(1f)) { MonoText(if (ate.kcal > 0) "${ate.kcal}" else "–", size = 13) }
                }
            }
            Divider()
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Box(Modifier.weight(1f)) { Note("Average", color = P.ink, size = 13) }
                Box(Modifier.weight(1f)) { MonoText("${avg.kcal}", color = P.ink, size = 13, weight = FontWeight.Medium) }
                Box(Modifier.weight(0.8f)) { MonoText("${avg.protein}", color = P.ink, size = 13) }
                Box(Modifier.weight(0.8f)) { MonoText("${avg.carbs}", color = P.ink, size = 13) }
                Box(Modifier.weight(0.8f)) { MonoText("${avg.fat}", color = P.ink, size = 13) }
                Box(Modifier.weight(1f)) { MonoText("", size = 13) }
            }
            val fatPct = Math.round(avg.fatShare * 100).toInt()
            Note("Fat is $fatPct% of calories${if (Nutrition.fatShareWarning(avg.fatShare)) " — outside 20–35%, adjust the g/kg values in Setup" else " (20–35% is the range)"}.", color = if (Nutrition.fatShareWarning(avg.fatShare)) P.warn else P.mute, size = 12)
            if (s.carbAdjust.values.any { it != 0 }) Note("Check-in adjustments in force: " + s.carbAdjust.filter { it.value != 0 }.entries.joinToString(", ") { "${it.key.label()} ${if (it.value > 0) "+" else ""}${it.value} g" }, size = 12)
        }

        // Supplements
        H2("Supplements", modifier = Modifier.padding(top = 22.dp), key = "supplements")
        Card {
            val month = date.monthValue
            Plans.foods.supplements.forEachIndexed { i, sp ->
                val vitD = sp.name.startsWith("Vitamin D")
                if (vitD && !Nutrition.showVitaminD(month)) return@forEachIndexed
                if (i > 0) Divider()
                val dose = if (sp.name.startsWith("Caffeine")) "${Nutrition.caffeineMg(bw)} mg (~3 mg/kg)" else sp.dose
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(Modifier.weight(1f)) { Note(sp.name, color = P.ink, size = 14); Note(sp.evidence, size = 12) }
                    Column(horizontalAlignment = Alignment.End) { MonoText(dose, color = P.ink, size = 12); MonoText(sp.`when`, size = 11) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Bar(label: String, value: Int, target: Int, unit: String, color: Color, floorAt: Int? = null) {
    val frac = if (target == 0) 0f else (value.toFloat() / target).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MonoText(label, color = P.ink, size = 12)
            MonoText("$value / $target $unit" + if (value > target) "  (+${value - target})" else "", size = 12)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).padding(top = 3.dp).clip(RoundedCornerShape(4.dp)).background(P.inset)) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(color))
            if (floorAt != null && target > 0) Box(Modifier.fillMaxWidth((floorAt.toFloat() / target).coerceIn(0f, 1f)).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) { Box(Modifier.width(2.dp).fillMaxHeight().background(P.ink)) }
        }
    }
}

@Composable
private fun AddFood(foods: List<Food>, date: String, onAdded: () -> Unit) {
    val app = App.instance; val dao = app.db.dao()
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Food?>(null) }
    var servings by remember { mutableStateOf("1") }
    var custom by remember { mutableStateOf(false) }
    var recipe by remember { mutableStateOf(false) }
    val rItems = remember { mutableStateListOf<Pair<Food, Double>>() }
    var rName by remember { mutableStateOf("") }; var rPortions by remember { mutableStateOf("4") }; var rQ by remember { mutableStateOf("") }
    var cName by remember { mutableStateOf("") }; var cServ by remember { mutableStateOf("") }
    var cP by remember { mutableStateOf("") }; var cC by remember { mutableStateOf("") }; var cF by remember { mutableStateOf("") }

    var scanMsg by remember { mutableStateOf("") }
    val scan = androidx.activity.compose.rememberLauncherForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { res ->
        val code = res.contents ?: return@rememberLauncherForActivityResult
        scanMsg = "Looking up $code…"; custom = true
        app.io { val f = lookupBarcode(code); kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (f == null) scanMsg = "Not in Open Food Facts ($code). Type it from the label — it's saved for next time."
            else { cName = f.name; cServ = "100 g"; cP = f.protein.kg(); cC = f.carbs.kg(); cF = f.fat.kg(); scanMsg = "Per 100 g" + (f.kcal?.let { " · $it kcal" } ?: "") + (f.servingText.takeIf { it.isNotBlank() }?.let { " · pack serving $it" } ?: "") + ". Log servings as 100 g units (1.5 = 150 g)." }
        } }
    }
    if (custom) {
        if (scanMsg.isNotBlank()) { Note(scanMsg, color = P.ink, size = 12); Spacer(Modifier.height(6.dp)) }
        Labeled("Food name") { Field(cName, { cName = it }, mono = false) }
        Spacer(Modifier.height(8.dp)); Labeled("Serving (e.g. 100 g)") { Field(cServ, { cServ = it }, mono = false) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Labeled("Protein g", Modifier.weight(1f)) { Field(cP, { cP = it }, decimal = true, center = true) }
            Labeled("Carbs g", Modifier.weight(1f)) { Field(cC, { cC = it }, decimal = true, center = true) }
            Labeled("Fat g", Modifier.weight(1f)) { Field(cF, { cF = it }, decimal = true, center = true) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Save food", primary = true, small = true, enabled = cName.isNotBlank() && cP.d() != null && cC.d() != null && cF.d() != null) {
                app.io { dao.upsertFoods(listOf(Food("c" + System.currentTimeMillis(), cName.trim(), cServ.ifBlank { "1 serving" }, cP.d()!!, cC.d()!!, cF.d()!!))) }
                custom = false; cName = ""; cServ = ""; cP = ""; cC = ""; cF = ""; scanMsg = ""
            }
            Btn("Back", small = true) { custom = false; scanMsg = "" }
        }
        return
    }
    // Recipe: several foods → one food per portion. Saved as a custom food, so it logs like anything else.
    if (recipe) {
        Labeled("Recipe name") { Field(rName, { rName = it }, placeholder = "e.g. Chicken rice bowl", mono = false) }
        Spacer(Modifier.height(6.dp)); Field(rQ, { rQ = it }, placeholder = "add a food…", mono = false)
        if (rQ.isNotBlank()) foods.filter { it.name.contains(rQ, ignoreCase = true) }.take(6).forEach { f -> Row(Modifier.fillMaxWidth().clickable { rItems += f to 1.0; rQ = "" }.padding(vertical = 6.dp)) { Note(f.name, color = P.ink, size = 14); Spacer(Modifier.weight(1f)); MonoText(f.serving, size = 11) } }
        rItems.forEachIndexed { i, (f, n) ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) { Note(f.name, color = P.ink, size = 14); MonoText("${n.kg()} × ${f.serving}", size = 11) }
                Btn("−", small = true) { rItems[i] = f to (n - 0.5).coerceAtLeast(0.5) }; Btn("+", small = true) { rItems[i] = f to n + 0.5 }; Btn("✕", small = true) { rItems.removeAt(i) }
            }
        }
        val tp = rItems.sumOf { (f, n) -> f.protein * n }; val tc = rItems.sumOf { (f, n) -> f.carbs * n }; val tf = rItems.sumOf { (f, n) -> f.fat * n }
        val por = rPortions.d()?.takeIf { it > 0 } ?: 1.0
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Labeled("Portions it makes", Modifier.weight(1f)) { Field(rPortions, { rPortions = it }, decimal = true, center = true) }; Column(Modifier.weight(1.6f)) { MonoText("PER PORTION", size = 11); Note("P ${roundHalfUp(tp / por)} · C ${roundHalfUp(tc / por)} · F ${roundHalfUp(tf / por)} · ${roundHalfUp((4 * (tp + tc) + 9 * tf) / por)} kcal", color = P.ink, size = 13) } }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Save recipe", primary = true, small = true, enabled = rName.isNotBlank() && rItems.isNotEmpty()) {
                app.io { dao.upsertFoods(listOf(Food("r:" + System.currentTimeMillis(), rName.trim(), "1 portion", Math.round(tp / por * 10) / 10.0, Math.round(tc / por * 10) / 10.0, Math.round(tf / por * 10) / 10.0))) }
                recipe = false; rItems.clear(); rName = ""
            }
            Btn("Back", small = true) { recipe = false }
        }
        return
    }
    val p = picked
    if (p == null) {
        Field(query, { query = it }, placeholder = "Search foods", mono = false)
        Spacer(Modifier.height(6.dp))
        val list = foods.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
        list.forEach { f ->
            Row(Modifier.fillMaxWidth().clickable { picked = f; servings = "1" }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Note(f.name, color = P.ink, size = 14); MonoText("${f.serving} · P ${f.protein.kg()} C ${f.carbs.kg()} F ${f.fat.kg()} · ${roundHalfUp(4 * (f.protein + f.carbs) + 9 * f.fat)} kcal", size = 11) }
                if (!f.builtIn) Btn("×", small = true) { app.io { dao.delete(f) } }
            }
            Divider()
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Scan barcode", primary = true, small = true) { scan.launch(com.journeyapps.barcodescanner.ScanOptions().setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.PRODUCT_CODE_TYPES).setPrompt("Point at the barcode").setBeepEnabled(false).setOrientationLocked(true)) }
            Btn("+ New custom food", small = true) { custom = true }
            Btn("Recipe", small = true) { recipe = true }
        }
    } else {
        Note(p.name, color = P.ink, size = 15); MonoText("per ${p.serving}: P ${p.protein.kg()} · C ${p.carbs.kg()} · F ${p.fat.kg()}", size = 11)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Labeled("Servings", Modifier.weight(1f)) { Field(servings, { servings = it }, decimal = true, center = true) }
            listOf("0.5", "1", "2").forEach { q -> Chip("×$q", servings == q) { servings = q } }
        }
        val n = servings.d()
        if (n != null) { Spacer(Modifier.height(6.dp)); MonoText("Adds P ${roundHalfUp(p.protein * n)} · C ${roundHalfUp(p.carbs * n)} · F ${roundHalfUp(p.fat * n)} · ${roundHalfUp((4 * (p.protein + p.carbs) + 9 * p.fat) * n)} kcal", color = P.ink, size = 12) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Add", primary = true, small = true, enabled = n != null && n > 0) {
                app.io { dao.insert(FoodEntry(date = date, foodId = p.id, name = p.name, servings = n!!, protein = p.protein, carbs = p.carbs, fat = p.fat, ts = System.currentTimeMillis())) }
                picked = null; onAdded()
            }
            Btn("Back", small = true) { picked = null }
        }
    }
}
