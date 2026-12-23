package com.hybridsix.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hybridsix.app.App
import com.hybridsix.app.data.*
import com.hybridsix.engine.*
import kotlin.math.roundToInt
import java.io.File
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/* ---------- Progress photos ---------- */

fun savePhoto(ctx: Context, uri: Uri): String? = runCatching {
    val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) } ?: return null
    val scale = 1200f / maxOf(src.width, src.height)
    val out = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
    val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
    val name = "p_${System.currentTimeMillis()}.jpg"
    File(dir, name).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    name
}.getOrNull()

fun photoFile(ctx: Context, p: Photo) = File(File(ctx.filesDir, "photos"), p.file)

@Composable
private fun PhotoImage(p: Photo, modifier: Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(p.file) { photoFile(ctx, p).takeIf { it.exists() }?.let { f -> BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 }) } }
    if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = p.date, contentScale = ContentScale.Crop, modifier = modifier.clip(RoundedCornerShape(8.dp)))
    else Box(modifier.clip(RoundedCornerShape(8.dp)).background(P.inset))
}

/** Upload or take a photo, see them by date, compare any two side by side (first vs latest by default). */
@Composable
fun PhotosSection(s: Settings, latestWeight: Double?) {
    val app = App.instance; val dao = app.db.dao(); val ctx = LocalContext.current
    val photos by dao.photos().collectAsStateWithLifecycle(emptyList())
    var pendingCamera by remember { mutableStateOf<File?>(null) }
    fun add(uri: Uri) { savePhoto(ctx, uri)?.let { f -> app.io { dao.insert(Photo(date = LocalDate.now().toString(), file = f, weightKg = latestWeight?.kg() ?: "")) } } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) add(uri) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val f = pendingCamera; if (ok && f != null) add(Uri.fromFile(f)); pendingCamera = null }
    var a by remember { mutableStateOf<Long?>(null) }; var b by remember { mutableStateOf<Long?>(null) }
    var selected by remember { mutableStateOf<Photo?>(null) }

    H2("Progress photos", modifier = Modifier.padding(top = 22.dp), key = "progress-photos")
    Card {
        if (photos.isEmpty()) Note("Same spot, same light, same pose, Sunday mornings.", size = 12)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Upload", primary = true, small = true) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            Btn("Take photo", small = true) {
                val dir = File(ctx.cacheDir, "share").apply { mkdirs() }; val f = File(dir, "camera.jpg"); pendingCamera = f
                camera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f))
            }
        }
        if (photos.isNotEmpty()) {
            // Compare: first vs latest unless two are picked.
            val left = photos.firstOrNull { it.id == a } ?: photos.first(); val right = photos.firstOrNull { it.id == b } ?: photos.last()
            if (photos.size >= 2 && left.id != right.id) {
                Spacer(Modifier.height(10.dp)); MonoText("COMPARE · TAP TWO BELOW TO CHANGE", size = 11)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(left, right).forEach { p -> Column(Modifier.weight(1f)) { PhotoImage(p, Modifier.fillMaxWidth().height(220.dp)); MonoText(p.date + (p.weightKg.takeIf { it.isNotBlank() }?.let { " · $it kg" } ?: ""), size = 11, modifier = Modifier.padding(top = 4.dp)) } }
                }
            }
            Spacer(Modifier.height(10.dp))
            photos.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { p ->
                        val on = p.id == a || p.id == b
                        Column(Modifier.weight(1f).clickable { when { a == null || (a != null && b != null) -> { a = p.id; b = null }; else -> b = p.id }; selected = p }) {
                            PhotoImage(p, Modifier.fillMaxWidth().height(96.dp).then(if (on) Modifier.background(P.acc, RoundedCornerShape(8.dp)).padding(2.dp) else Modifier))
                            MonoText(p.date.substring(5), size = 10)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            selected?.let { p ->
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field(p.note, { v -> app.io { dao.update(p.copy(note = v)) } }, Modifier.weight(1f), placeholder = "note for ${p.date}")
                    Btn("Delete", small = true) { photoFile(ctx, p).delete(); app.io { dao.delete(p) }; selected = null; if (a == p.id) a = null; if (b == p.id) b = null }
                }
            }
        }
    }
}

/* ---------- Workout history calendar ---------- */

/** A month grid: green = session done, amber = something logged, blue dot = run logged. Tap a day to see what was logged. */
@Composable
fun HistorySection(s: Settings, sessions: List<SessionLog>, allSets: List<SetLog>) {
    val plan = s.plan
    var month by remember { mutableStateOf(YearMonth.now()) }
    var open by remember { mutableStateOf<LocalDate?>(null) }
    fun info(d: LocalDate): Triple<Int, Weekday, DayDef>? { val t = s.today(d); return if (t.started && !t.complete) Triple(t.week, t.day, plan.day(t.day)) else null }
    H2("History", key = "history")
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Btn("‹", small = true) { month = month.minusMonths(1) }
            MonoText(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")).uppercase(), color = P.ink, size = 12)
            Btn("›", small = true) { month = month.plusMonths(1) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) { listOf("M", "T", "W", "T", "F", "S", "S").forEach { MonoText(it, size = 10, modifier = Modifier.weight(1f)) } }
        val first = month.atDay(1); val lead = first.dayOfWeek.value - 1; val days = month.lengthOfMonth()
        val cells = (0 until lead).map { null } + (1..days).map { month.atDay(it) }
        run {
            val todayD = LocalDate.now(); var planned = 0; var doneN = 0; var partial = 0
            cells.filterNotNull().forEach { d -> val i = info(d) ?: return@forEach; if (i.second == Weekday.SUN || d.isAfter(todayD) || i.third.tier == Tier.REST) return@forEach; val sesT = sessions.firstOrNull { it.week == i.first && it.day == i.second.name }; if (d == todayD && sesT?.done != true) return@forEach; planned++; val ses = sessions.firstOrNull { it.week == i.first && it.day == i.second.name }; val any = allSets.any { it.week == i.first && it.day == i.second.name && it.done }; if (ses?.done == true) doneN++ else if (any || ses?.runLogged() == true || ses?.condLogged() == true) partial++ }
            val missed = planned - doneN - partial
            if (planned > 0) SoWhat(if (missed == 0 && partial == 0) "$doneN of $doneN planned sessions done this month. Green all the way." else "$doneN of $planned planned sessions done this month" + (if (partial > 0) ", $partial started but not finished" else "") + (if (missed > 0) ", $missed missed" else "") + ". " + (if (missed >= 3) "Three or more missed in a month is the point where it makes sense to ease the plan rather than chase it." else "Tap a day to see or edit what happened."), if (missed >= 3) P.warn else if (missed == 0) P.ok else null)
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { d ->
                    if (d == null) { Spacer(Modifier.weight(1f)); return@forEach }
                    val i = info(d)
                    val ses = i?.let { (w, day, _) -> sessions.firstOrNull { it.week == w && it.day == day.name } }
                    val setsN = i?.let { (w, day, _) -> allSets.count { it.week == w && it.day == day.name && it.done && !it.exerciseId.startsWith("wu:") } } ?: 0
                    val run = ses?.runLogged() == true
                    val col = when { ses?.done == true -> P.ok; setsN > 0 || run || ses?.condLogged() == true -> P.warn; i != null && i.third.day != Weekday.SUN && !d.isAfter(LocalDate.now()) -> P.inset; else -> P.card }
                    Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(6.dp)).background(col).clickable { open = if (open == d) null else d }, contentAlignment = Alignment.Center) {
                        Text("${d.dayOfMonth}", fontSize = 12.sp, fontWeight = if (d == LocalDate.now()) FontWeight.ExtraBold else FontWeight.Medium, color = if (col == P.ok) androidx.compose.ui.graphics.Color.White else P.ink)
                        if (run) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp).clip(RoundedCornerShape(3.dp)).background(P.run))
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        open?.let { d ->
            val i = info(d)
            Spacer(Modifier.height(10.dp)); Divider(); Spacer(Modifier.height(8.dp))
            if (i == null) Note("${d.format(DateTimeFormatter.ofPattern("EEE d MMM"))} · outside this cycle", size = 12)
            else {
                val (w, day, def) = i
                MonoText("${d.format(DateTimeFormatter.ofPattern("EEE d MMM")).uppercase()} · W$w · ${def.title.uppercase()}", color = P.ink, size = 11)
                val ses = sessions.firstOrNull { it.week == w && it.day == day.name }
                val logged = allSets.filter { it.week == w && it.day == day.name && it.done && !it.exerciseId.startsWith("wu:") }
                if (ses?.runLogged() == true) Note("Run: " + listOfNotNull(ses.runA.takeIf { it.isNotBlank() && it != "done" }, ses.runDistance.takeIf { it.isNotBlank() }?.let { "$it km" }, ses.runHr.takeIf { it.isNotBlank() }?.let { "$it bpm" }).joinToString(" · ").ifBlank { "done" }, color = P.ink, size = 13)
                lapsLine(ses?.runLaps ?: "")?.let { MonoText(it, color = P.ink, size = 12); lapsSummary(ses!!.runLaps)?.let { sm -> Note(sm, size = 12) } }
                if (ses?.condLogged() == true) Note("Conditioning: " + listOfNotNull(ses.condTime.takeIf { it.isNotBlank() }, ses.condRounds.takeIf { it.isNotBlank() }?.let { "$it rounds" }, ses.condNotes.takeIf { it.isNotBlank() }).joinToString(" · "), color = P.ink, size = 13)
                if (logged.isNotEmpty()) { val ctx2 = LocalContext.current; Spacer(Modifier.height(6.dp)); Btn("Share this session", small = true) { runCatching { shareSummary(ctx2, s, def.title, w, summarise(s, allSets.filter { it.week == w && it.day == day.name }, emptyList(), def, null, com.hybridsix.engine.Watch.parse(ses?.watch ?: ""), ses, w)) } }; Spacer(Modifier.height(4.dp)) }
                if (logged.isEmpty() && ses?.runLogged() != true && ses?.condLogged() != true) Note("Nothing logged.", size = 12)
                else s.exercises(def).forEach { e ->
                    val sets = logged.filter { it.exerciseId == e.id }.sortedBy { it.setIndex }
                    if (sets.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) { Note(e.name ?: plan.lift(e.lift!!).name, color = P.ink, size = 13); MonoText(sets.joinToString(" ") { (it.kg.takeIf { k -> k.isNotBlank() }?.let { k -> "$k×" } ?: "") + it.reps.ifBlank { "✓" } }, size = 11) }
                }
            }
        }
    }
}

/* ---------- Garmin ---------- */

/** Writes runs into their day's session (unless that day already has a hand-logged run). Returns one line per run for the message. */
suspend fun applyRuns(s: Settings, dao: LogDao, runs: List<Activity>, source: String): Pair<Int, List<String>> {
    val plan = s.plan; val lines = ArrayList<String>(); val toSave = ArrayList<SessionLog>()
    val existing = dao.sessions(plan.id, s.cycle).first().associateBy { it.id }
    val pending = HashMap<String, SessionLog>()
    runs.forEach { a ->
        val date = java.time.Instant.ofEpochSecond(a.startUtc).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val t = s.today(date)
        if (!t.started || t.complete) { lines += "${date.format(DateTimeFormatter.ofPattern("d MMM"))}: outside the cycle, skipped"; return@forEach }
        val def = plan.day(t.day); val timed = def.run == "ZONE2" || def.run == "EASY"
        val id = SessionLog.id(plan.id, s.cycle, t.week, t.day.name); val cur0 = pending[id] ?: existing[id]
        // The watch's record of the day — duration, HR, calories — for the share card. The longest activity of the day wins.
        val prev = com.hybridsix.engine.Watch.parse(cur0?.watch ?: "")
        val withWatch = if (prev == null || a.seconds >= prev.sec) (cur0 ?: SessionLog(id, s.cycle, t.week, t.day.name, plan = plan.id)).copy(watch = a.watch().encode()) else cur0
        if (withWatch !== cur0) { pending[id] = withWatch!! }
        val cur = pending[id] ?: cur0
        val sw = cur?.runSwap ?: ""
        if (sw.isNotBlank() && sw != "Rest") {
            val base = cur ?: SessionLog(id, s.cycle, t.week, t.day.name, plan = plan.id)
            if (base.runA.isBlank() || base.runNotes in setOf("", "garmin", "health")) pending[id] = base.copy(runA = "${(a.seconds / 60.0).roundToInt()}", runHr = a.avgHr?.toString() ?: "", runDistance = if (a.distanceKm > 0.3) "%.2f".format(a.distanceKm) else "", runNotes = source)
            lines += "${t.day.name.lowercase().replaceFirstChar { it.uppercase() }} W${t.week}: $sw · ${(a.seconds / 60.0).roundToInt()} min" + (a.avgHr?.let { " · $it bpm" } ?: "") + (a.calories?.let { " · $it kcal" } ?: ""); return@forEach
        }
        if (!a.isRun || a.distanceKm <= 0.3) { lines += "${t.day.name.lowercase().replaceFirstChar { it.uppercase() }} W${t.week}: ${a.sport} · ${Running.formatTime(a.seconds)}" + (a.avgHr?.let { " · $it bpm" } ?: "") + (a.calories?.let { " · $it kcal" } ?: ""); return@forEach }
        if (cur != null && cur.runLogged() && cur.runNotes !in setOf("", "done", "garmin", "health")) { lines += "${t.day.name.lowercase().replaceFirstChar { it.uppercase() }} W${t.week}: already logged by hand, kept"; return@forEach }
        // Rep-by-rep verdicts when the session is intervals and the watch recorded laps.
        val ri = runInfo(s, def, t.week)
        val laps = if (ri?.hard == true && ri.band != null && a.laps.size >= 2) Intervals.score(a.laps, ri.repKm, ri.band, ri.repSec) else null
        val lapsText = laps?.let { r -> r.reps.joinToString("|") { "${Running.formatTime(it.paceSecPerKm)} ${it.verdict}" } + "||" + r.summary } ?: ""
        val simN = if (plan.id == "hyrox") com.hybridsix.engine.Hyrox.simCount(def.runByWeek.getOrNull(t.week - 1) ?: "") else null
        val simJson = if (simN != null && a.laps.isNotEmpty()) { val sm = com.hybridsix.engine.Hyrox.Sim.parse(cur?.sim ?: ""); val fl = com.hybridsix.engine.Hyrox.runsFromLaps(a.laps, simN); lines += "  ${fl.count { it != null }} km laps → simulation runs"; sm.copy(runs = sm.runs.mapIndexed { i, v -> v ?: fl[i] }).encode() } else cur?.sim ?: ""
        val n = (cur ?: SessionLog(id, s.cycle, t.week, t.day.name, plan = plan.id)).copy(sim = simJson, runA = Garmin.runA(a, timed), runDistance = "%.2f".format(a.distanceKm), runHr = a.avgHr?.toString() ?: "", runNotes = source, runLaps = lapsText)
        pending[id] = n
        lines += "${t.day.name.lowercase().replaceFirstChar { it.uppercase() }} W${t.week}: %.2f km · ${Running.formatTime(a.seconds)}".format(a.distanceKm) + (a.avgHr?.let { " · $it bpm" } ?: "") + (if (def.run == null) " (no run planned that day)" else "") + (laps?.let { " · ${it.on}/${it.reps.size} reps on target" } ?: "")
    }
    toSave += pending.values
    if (toSave.isNotEmpty()) dao.upsertSessions(toSave)
    return toSave.size to lines
}


/** Import a Garmin file (FIT / TCX / GPX / Activities CSV) into the run logs; export the week's planned runs as a calendar. */
@Composable
fun GarminCard(s: Settings) {
    val app = App.instance; val dao = app.db.dao(); val ctx = LocalContext.current
    val plan = s.plan
    var result by remember { mutableStateOf("") }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = runCatching { ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (c.moveToFirst() && i >= 0) c.getString(i) else null } }.getOrNull() ?: "file"
        val bytes = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull() ?: run { result = "Couldn't read that file."; return@rememberLauncherForActivityResult }
        val acts = runCatching { Garmin.parse(name, bytes) }.getOrElse { result = "Couldn't parse $name: ${it.message}"; return@rememberLauncherForActivityResult }
        val runs = acts.filter { it.isRun && it.distanceKm > 0.3 }
        if (runs.isEmpty()) { result = "No runs found in $name (${acts.size} activities)."; return@rememberLauncherForActivityResult }
        app.io { val (n, lines) = applyRuns(s, dao, runs, "garmin"); result = "Imported $n run${if (n == 1) "" else "s"}:\n" + lines.joinToString("\n") }
    }
    H2("Garmin", modifier = Modifier.padding(top = 22.dp), key = "garmin")
    Card(accent = P.run) {
        Note(if (s.healthOn) "Runs arrive by themselves through Health Connect each time the app opens. The file import below is the fallback for anything older." else "Connect Health Connect (Progress → Readiness) and runs arrive by themselves. Until then, import files from Garmin Connect: open the run → ⋯ → Export (TCX / GPX / Original), or Activities → Export CSV for the lot.", color = P.ink, size = 13)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Import file", primary = true, small = true) { open.launch(arrayOf("*/*")) }
            Btn("Week's runs → calendar", small = true) {
                val t = s.today(); val week = t.week.coerceIn(1, plan.weeks)
                val monday = s.start.plusWeeks((week - 1).toLong())
                val events = Weekday.values().mapNotNull { d -> val def = plan.day(d); val ri = runInfo(s, def, week) ?: return@mapNotNull null
                    IcsEvent("${plan.id}-${s.cycle}-$week-${d.name}", monday.plusDays(d.ordinal.toLong()).format(DateTimeFormatter.BASIC_ISO_DATE) + "T180000", 60, "Run · ${ri.title}", ri.text + "\n" + ri.stats.joinToString(" · ") { it.first + " " + it.second } + if (ri.warmup.isNotBlank()) "\n" + ri.warmup else "") }
                if (events.isEmpty()) { result = "No runs this week."; return@Btn }
                val dir = File(ctx.cacheDir, "share").apply { mkdirs() }; val f = File(dir, "wolf-runs-w$week.ics"); f.writeText(Garmin.ics(events))
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Add runs to calendar"))
            }
        }
        if (result.isNotBlank()) { Spacer(Modifier.height(6.dp)); Note(result, color = P.ink, size = 12) }
        var how by remember { mutableStateOf(false) }
        if (how) Note("In Garmin Connect open the run → ⋯ → Export to TCX / GPX / Original (FIT), or Activities → Export CSV for the lot. Each run lands on its date's session. Garmin doesn't let apps push workouts to the watch without a partner licence, so the calendar carries the targets instead.", size = 11)
        else MonoText("HOW DOES IT WORK?", size = 10, modifier = Modifier.clickable { how = true })
    }
}
