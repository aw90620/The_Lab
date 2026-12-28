package com.hybridsix.app.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.hybridsix.app.App
import com.hybridsix.app.data.Backup
import com.hybridsix.app.data.Settings
import com.hybridsix.app.data.Sync
import com.hybridsix.engine.Readiness
import com.hybridsix.engine.Predict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/* ---------- Cloud sync ---------- */

/** Uploads this phone's backup if sync is configured. Safe to call from the background; swallows errors. */
suspend fun autoSync(ctx: Context) {
    val app = App.instance; val s = app.settings.current()
    if (s.syncUrl.isBlank() || s.syncPass.isBlank()) return
    runCatching { val json = Backup.export(app.db.dao(), s); val at = withContext(Dispatchers.IO) { Sync.push(s.syncUrl, s.syncPass, json) }; app.settings.update { it.copy(syncAt = at) } }
}

@Composable
fun SyncCard(s: Settings) {
    val app = App.instance; val ctx = LocalContext.current
    var msg by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    H2("Cloud sync", modifier = Modifier.padding(top = 22.dp), key = "cloud-sync")
    Card(accent = P.run) {
        Note("Your own relay (sync-worker/README.md in the repo). Encrypted with the passphrase before it leaves the phone; same URL and passphrase on every device.", size = 12)
        Spacer(Modifier.height(8.dp))
        Labeled("Relay URL") { Field(s.syncUrl, { v -> app.save { it.copy(syncUrl = v.trim()) } }, placeholder = "https://wolf-sync.you.workers.dev", mono = false) }
        Spacer(Modifier.height(8.dp))
        Labeled("Passphrase") { Field(s.syncPass, { v -> app.save { it.copy(syncPass = v) } }, placeholder = "long and memorable", mono = false) }
        Spacer(Modifier.height(8.dp))
        val ready = s.syncUrl.startsWith("http") && s.syncPass.length >= 6
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Sync now ↑", primary = true, small = true, enabled = ready && !busy) {
                busy = true; msg = "Uploading…"
                app.io { runCatching { val json = Backup.export(app.db.dao(), app.settings.current()); val at = Sync.push(s.syncUrl, s.syncPass, json); app.settings.update { it.copy(syncAt = at) }; msg = "Uploaded ${json.length / 1024} KB." }.onFailure { msg = "Upload failed: ${it.message}" }; busy = false }
            }
            Btn("Restore from cloud ↓", small = true, enabled = ready && !busy) {
                busy = true; msg = "Downloading…"
                app.io { runCatching { val p = Sync.pull(s.syncUrl, s.syncPass); if (p == null) msg = "Nothing stored under that passphrase yet." else { val r = Backup.import(p.text, app.db.dao(), app.settings); msg = when (r) { is Backup.Result.Ok -> r.message + " (cloud copy from ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(p.updatedAt))})"; is Backup.Result.Err -> r.message }; app.settings.update { it.copy(syncUrl = s.syncUrl, syncPass = s.syncPass, syncAt = p.updatedAt) } } }.onFailure { msg = "Download failed: ${it.message}" }; busy = false }
            }
        }
        if (msg.isNotBlank()) { Spacer(Modifier.height(6.dp)); Note(msg, color = P.ink, size = 12) }
        if (s.syncAt > 0) Note("Last sync: " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(s.syncAt)) + ". Uploads automatically when the app goes to the background.", size = 11)
        Note("Restore replaces everything on this phone with the cloud copy. Progress photos stay on the phone they were taken on.", size = 11)
    }
}

/* ---------- Health Connect ---------- */

val HC_PERMS = setOf(
    HealthPermission.getReadPermission(SleepSessionRecord::class), HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
    HealthPermission.getReadPermission(RestingHeartRateRecord::class), HealthPermission.getReadPermission(WeightRecord::class),
    HealthPermission.getReadPermission(ExerciseSessionRecord::class), HealthPermission.getReadPermission(DistanceRecord::class), HealthPermission.getReadPermission(HeartRateRecord::class), HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
    HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class), HealthPermission.getReadPermission(StepsRecord::class),
    HealthPermission.getReadPermission(BodyFatRecord::class),
)

data class HealthSnap(val sleepH: Double?, val hrv: Double?, val hrvBase: Double?, val rhr: Int?, val rhrBase: Int?, val weightKg: Double?, val sleepAvg: Double?, val kcal: Int? = null, val activeKcal: Int? = null, val steps: Int? = null)

/** Reads last night's sleep, the latest HRV and resting HR with 28-day baselines, and the latest weight. */
suspend fun readHealth(ctx: Context): HealthSnap {
    val c = HealthConnectClient.getOrCreate(ctx); val now = Instant.now()
    val sleeps = c.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(now.minus(7, ChronoUnit.DAYS), now))).records
    val sleep = sleeps.filter { it.endTime.isAfter(now.minus(36, ChronoUnit.HOURS)) }.maxByOrNull { it.endTime }
    val sleepH = sleep?.let { ChronoUnit.MINUTES.between(it.startTime, it.endTime) / 60.0 }?.takeIf { it in 1.0..16.0 }
    val sleepAvg = sleeps.map { ChronoUnit.MINUTES.between(it.startTime, it.endTime) / 60.0 }.filter { it in 1.0..16.0 }.takeIf { it.isNotEmpty() }?.average()
    val hrvs = c.readRecords(ReadRecordsRequest(HeartRateVariabilityRmssdRecord::class, TimeRangeFilter.between(now.minus(28, ChronoUnit.DAYS), now))).records.sortedBy { it.time }
    val rhrs = c.readRecords(ReadRecordsRequest(RestingHeartRateRecord::class, TimeRangeFilter.between(now.minus(28, ChronoUnit.DAYS), now))).records.sortedBy { it.time }
    val weight = c.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(now.minus(7, ChronoUnit.DAYS), now))).records.maxByOrNull { it.time }?.weight?.inKilograms
    // Today's burn so far: Health Connect merges the phone's steps with the watch's calories, so one read covers both. Each is optional (permission may be missing).
    val dayStart = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant(); val todayRange = TimeRangeFilter.between(dayStart, now)
    val steps = runCatching { c.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), todayRange))[StepsRecord.COUNT_TOTAL]?.toInt() }.getOrNull()
    val kcal = runCatching { c.aggregate(AggregateRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), todayRange))[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.toInt() }.getOrNull()?.takeIf { it > 0 }
    val active = runCatching { c.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), todayRange))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.toInt() }.getOrNull()?.takeIf { it > 0 }
    return HealthSnap(sleepH, hrvs.lastOrNull()?.heartRateVariabilityMillis, hrvs.takeIf { it.size >= 3 }?.map { it.heartRateVariabilityMillis }?.average(), rhrs.lastOrNull()?.beatsPerMinute?.toInt(), rhrs.takeIf { it.size >= 3 }?.map { it.beatsPerMinute.toDouble() }?.average()?.toInt(), weight, sleepAvg, kcal, active, steps)
}

/** Runs recorded by the watch in the last 14 days, as activities (distance and average HR aggregated over each session). */
suspend fun readHealthRuns(ctx: Context): List<com.hybridsix.engine.Activity> {
    val c = HealthConnectClient.getOrCreate(ctx); val now = Instant.now()
    val sessions = c.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(now.minus(14, ChronoUnit.DAYS), now))).records
    return sessions.mapNotNull { ses ->
        val isRun = ses.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING || ses.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
        val sport = when (ses.exerciseType) { ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "running"; ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "strength"; ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "hiit"; ExerciseSessionRecord.EXERCISE_TYPE_ROWING, ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "rowing"; ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "cycling"; ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "walking"; else -> "training" }
        // Core numbers first; calories separately, because a connection made before v1.50 hasn't granted that permission yet and must not lose the activity.
        val agg = runCatching { c.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL, HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX), TimeRangeFilter.between(ses.startTime, ses.endTime))) }.getOrNull() ?: return@mapNotNull null
        val kcal = runCatching { c.aggregate(AggregateRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), TimeRangeFilter.between(ses.startTime, ses.endTime)))[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.toInt() }.getOrNull()?.takeIf { it > 0 }
        val km = agg[DistanceRecord.DISTANCE_TOTAL]?.inKilometers ?: 0.0
        if (isRun && km <= 0.0) return@mapNotNull null
        val laps = ses.laps.mapNotNull { l -> val d = l.length?.inKilometers ?: return@mapNotNull null; com.hybridsix.engine.Lap(d, ChronoUnit.SECONDS.between(l.startTime, l.endTime).toInt(), null) }
        com.hybridsix.engine.Activity(ses.startTime.epochSecond, sport, km, ChronoUnit.SECONDS.between(ses.startTime, ses.endTime).toInt(), agg[HeartRateRecord.BPM_AVG]?.toInt(), ses.title ?: "", laps,
            calories = kcal, maxHr = agg[HeartRateRecord.BPM_MAX]?.toInt())
    }
}

/** Refreshes the Health Connect snapshot into Settings and pulls new runs into the log, if connected. Quiet on any failure. */
suspend fun refreshHealth(ctx: Context): Int {
    val app = App.instance; val s = app.settings.current()
    if (!s.healthOn || HealthConnectClient.getSdkStatus(ctx) != HealthConnectClient.SDK_AVAILABLE) return 0
    runCatching { val h = readHealth(ctx); app.settings.update { it.copy(healthSleepH = h.sleepH, healthHrv = h.hrv, healthHrvBase = h.hrvBase, healthRhr = h.rhr, healthRhrBase = h.rhrBase, healthWeight = h.weightKg, healthSleepAvg = h.sleepAvg, healthAt = System.currentTimeMillis(), healthKcal = h.kcal, healthActiveKcal = h.activeKcal, healthSteps = h.steps, healthBurnDay = java.time.LocalDate.now().toString()) } }
    val scaleNew = runCatching { readScale(ctx, app) }.getOrDefault(0)
    recordToday(app)
    return scaleNew + runCatching { val runs = readHealthRuns(ctx).filter { !it.isRun || it.distanceKm > 0.3 }; if (runs.isNotEmpty()) applyRuns(app.settings.current(), app.db.dao(), runs, "health").first else 0 }.getOrDefault(0)
}

/** Writes today's vitals (readiness, sleep, burn, steps) into the daily history the dashboard draws from. */
/** The scale's history: the last 90 days of weight and body fat from Health Connect (Garmin Connect writes the Index readings there). Last reading of each day wins; scale days are protected from manual edits. */
suspend fun readScale(ctx: Context, app: App): Int {
    val c = HealthConnectClient.getOrCreate(ctx); val now = Instant.now(); val zone = ZoneId.systemDefault()
    val w = runCatching { c.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(now.minus(90, ChronoUnit.DAYS), now))).records }.getOrDefault(emptyList())
    val f = runCatching { c.readRecords(ReadRecordsRequest(BodyFatRecord::class, TimeRangeFilter.between(now.minus(90, ChronoUnit.DAYS), now))).records }.getOrDefault(emptyList())
    val kgByDay = w.sortedBy { it.time }.associate { it.time.atZone(zone).toLocalDate().toString() to Math.round(it.weight.inKilograms * 10) / 10.0 }
    val fatByDay = f.sortedBy { it.time }.associate { it.time.atZone(zone).toLocalDate().toString() to Math.round(it.percentage.value * 10) / 10.0 }
    if (kgByDay.isEmpty() && fatByDay.isEmpty()) return 0
    val before = app.settings.current()
    app.settings.update { it.copy(weights = it.weights + kgByDay, bodyFat = it.bodyFat + fatByDay, scaleDays = it.scaleDays + kgByDay.keys, bodyweight = kgByDay.values.lastOrNull() ?: it.bodyweight) }
    return kgByDay.keys.count { it !in before.weights || before.weights[it] != kgByDay[it] }
}

suspend fun recordToday(app: App) {
    val s = app.settings.current(); val d = java.time.LocalDate.now().toString()
    val r = if (s.hasReadiness()) readiness(s, null).score else null
    val sleep = s.morning[d]?.sleepH ?: s.healthSleepH
    val v = com.hybridsix.app.data.DayVitals(r, sleep, s.healthKcal?.takeIf { s.healthBurnDay == d }, s.healthSteps?.takeIf { s.healthBurnDay == d })
    app.settings.update { it.copy(daily = (it.daily + (d to v)).toSortedMap().entries.toList().takeLast(60).associate { e -> e.key to e.value }) }
}

fun readiness(s: Settings, soreness: Int?): Readiness.Score {
    val today = java.time.LocalDate.now().toString(); val m = s.morning[today]
    val fresh = s.healthOn && s.healthAt > 0
    val past = s.morning.filterKeys { it < today }.entries.sortedByDescending { it.key }.take(14).map { it.value }
    val rhrBase = s.healthRhrBase ?: past.mapNotNull { it.rhr }.takeIf { it.size >= 3 }?.average()?.toInt()
    val hrvBase = s.healthHrvBase ?: past.mapNotNull { it.hrv }.takeIf { it.size >= 3 }?.average()
    return Readiness.score(m?.sleepH ?: if (fresh) s.healthSleepH else null, m?.hrv ?: if (fresh) s.healthHrv else null, hrvBase, m?.rhr ?: if (fresh) s.healthRhr else null, rhrBase, m?.sore ?: soreness)
}
/** True when there is anything to score today: a watch reading or a typed morning check. */
fun Settings.hasReadiness(): Boolean = (healthOn && healthAt > 0) || morning.containsKey(java.time.LocalDate.now().toString())

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HealthCard(s: Settings, soreness: Int?) {
    val app = App.instance; val ctx = LocalContext.current
    val status = remember { HealthConnectClient.getSdkStatus(ctx) }
    var msg by remember { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.containsAll(HC_PERMS)) { app.save { it.copy(healthOn = true) }; app.io { runCatching { val h = readHealth(ctx); app.settings.update { it.copy(healthOn = true, healthSleepH = h.sleepH, healthHrv = h.hrv, healthHrvBase = h.hrvBase, healthRhr = h.rhr, healthRhrBase = h.rhrBase, healthWeight = h.weightKg, healthSleepAvg = h.sleepAvg, healthKcal = h.kcal, healthActiveKcal = h.activeKcal, healthSteps = h.steps, healthBurnDay = java.time.LocalDate.now().toString(), healthAt = System.currentTimeMillis()) }; val runs = readHealthRuns(ctx).filter { it.distanceKm > 0.3 }; val (n, _) = if (runs.isEmpty()) 0 to emptyList<String>() else applyRuns(app.settings.current(), app.db.dao(), runs, "health"); msg = "Connected. Sleep ${h.sleepH?.let { "%.1f h".format(it) } ?: "–"}, resting HR ${h.rhr ?: "–"}, HRV ${h.hrv?.let { "%.0f".format(it) } ?: "–"}; $n run${if (n == 1) "" else "s"} from the last 14 days logged." }.onFailure { msg = "Couldn't read: ${it.message}" } } }
        else msg = "Permissions not granted — nothing read."
    }
    H2("Readiness", modifier = Modifier.padding(top = 22.dp), key = "readiness")
    Card(accent = P.ok) {
        val r = readiness(s, soreness)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KV("${r.score}", r.label, if (r.score >= 75) P.ok else if (r.score >= 55) P.warn else P.acc, Modifier.weight(1f))
            KV(s.healthSleepH?.let { "%.1f h".format(it) } ?: "–", "sleep", P.ink, Modifier.weight(1f))
            KV(s.healthHrv?.let { "%.0f".format(it) } ?: "–", "HRV ms" + (s.healthHrvBase?.let { " (base %.0f)".format(it) } ?: ""), P.ink, Modifier.weight(1f))
            KV(s.healthRhr?.toString() ?: "–", "rest HR" + (s.healthRhrBase?.let { " (base $it)" } ?: ""), P.ink, Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp)); Note(r.advice, color = P.ink, size = 13)
        s.healthSleepAvg?.let { avg -> val debt = Predict.sleepDebt(avg, 7); MonoText("7-night average %.1f h · %s".format(avg, if (debt > 1.0) "sleep debt %.1f h vs 7.5".format(debt) else "no sleep debt"), color = if (debt > 3.5) P.warn else P.mute, size = 11) }
        if (r.parts.isNotEmpty()) MonoText(r.parts.joinToString(" · ") { "${it.first} ${it.second}" }, size = 11)
        Spacer(Modifier.height(8.dp))
        when {
            status == HealthConnectClient.SDK_UNAVAILABLE -> Note("Health Connect isn't available on this phone. Soreness from the check-in still counts.", size = 12)
            status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Note("Health Connect needs updating in the Play Store.", size = 12)
            !s.healthOn -> { Btn("Connect Health Connect", primary = true, small = true) { ask.launch(HC_PERMS) }; Note("One-time setup on the phone: Garmin Connect app → More → Settings → Health Connect → turn on, and allow it to write sleep, heart rate, HRV and activities. Then this reads sleep, HRV, resting HR and your runs from there every time the app opens — no exporting.", size = 12) }
            else -> androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncBtn("Refresh") { val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { refreshHealth(ctx) }; if (n > 0) "$n pulled" else null }
                var needCal by remember { mutableStateOf(false) }
                LaunchedEffect(s.healthAt) { needCal = runCatching { val g = HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions(); HC_PERMS.any { it !in g } }.getOrDefault(false) }
                if (needCal) Btn("Allow steps & calories", small = true) { ask.launch(HC_PERMS) }
                Btn("Disconnect", small = true) { app.save { it.copy(healthOn = false, healthSleepH = null, healthHrv = null, healthHrvBase = null, healthRhr = null, healthRhrBase = null) } }
            }
        }
        if (msg.isNotBlank()) { Spacer(Modifier.height(4.dp)); Note(msg, size = 12) }
        if (s.healthAt > 0) Note("Read " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(s.healthAt)) + ".", size = 11)
    }
}
