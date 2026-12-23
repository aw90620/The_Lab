package com.hybridsix.app.data

import com.hybridsix.engine.Plans
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class BackupFile(
    val app: String = "The Lab",
    val v: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: Settings,
    val sets: List<SetLog>,
    val sessions: List<SessionLog>,
    val recovery: List<RecoveryTick>,
    val foods: List<Food>,
    val entries: List<FoodEntry>,
    val checkIns: List<CheckInRow>,
    val timeTrials: List<TimeTrial>,
)

object Backup {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    suspend fun export(dao: LogDao, settings: Settings): String = json.encodeToString(
        BackupFile.serializer(),
        BackupFile(
            settings = settings, sets = dao.allSetsOnce(), sessions = dao.allSessionsOnce(), recovery = dao.allRecoveryOnce(),
            foods = dao.foodsOnce(), entries = dao.allEntriesOnce(), checkIns = dao.allCheckInsOnce(), timeTrials = dao.allTimeTrialsOnce(),
        ),
    )

    sealed class Result { data class Ok(val message: String) : Result(); data class Err(val message: String) : Result() }

    /** Restores a Hybrid Six backup, or imports a Six Week Hybrid Log (HTML) backup. Replaces everything. */
    suspend fun import(text: String, dao: LogDao, store: SettingsStore): Result {
        if (Regex("^\\s*(title,start_time|\"?date\"?,\"?workout name)", RegexOption.IGNORE_CASE).containsMatchIn(text.take(200))) return importCsv(text, dao, store)
        val root = runCatching { json.parseToJsonElement(text.trim()).jsonObject }.getOrNull()
            ?: return Result.Err("That does not look like a backup. Copy the whole text again and retry.")
        return when {
            root["app"]?.jsonPrimitive?.contentOrNull in setOf("The Lab", "The Wolf", "Hybrid Six") -> restore(root, dao, store)
            root["cfg"] != null && root["logs"] != null -> importHtml(root, dao, store)
            root["cfg"] != null && root["sets"] != null -> Sync.importWeb(root, dao, store, store.current())
            else -> Result.Err("That text is not a Wolf or Six Week Hybrid Log backup.")
        }
    }

    private suspend fun clearAll(dao: LogDao) {
        dao.clearSets(); dao.clearSessions(); dao.clearRecovery(); dao.clearEntries(); dao.clearCheckIns(); dao.clearTimeTrials()
    }

    private suspend fun restore(root: JsonObject, dao: LogDao, store: SettingsStore): Result {
        val b = runCatching { json.decodeFromJsonElement(BackupFile.serializer(), root) }.getOrElse { return Result.Err("Could not read the backup: ${it.message}") }
        clearAll(dao)
        dao.upsertSets(b.sets); dao.upsertSessions(b.sessions); dao.upsertTicks(b.recovery)
        if (b.foods.isNotEmpty()) dao.upsertFoods(b.foods)
        dao.insertEntries(b.entries.map { it.copy(id = 0) }); dao.upsertCheckIns(b.checkIns); dao.upsertTimeTrials(b.timeTrials)
        store.replace(b.settings.copy(onboarded = true, avatarFile = if (b.settings.avatarFile.isNotBlank() && java.io.File(com.hybridsix.app.App.instance.filesDir, b.settings.avatarFile).exists()) b.settings.avatarFile else ""))
        return Result.Ok("Backup restored: ${b.sets.size} sets, ${b.entries.size} food entries, ${b.checkIns.size} check-ins.")
    }

    /** The HTML log's localStorage format (key hybrid-athx-v1). Weeks there are 0-based; everything lands in cycle 1. */
    /** Hevy / Strong CSV → sets under cycle 0 of the current plan, main lifts matched by name, the rest as custom exercises. */
    private suspend fun importCsv(text: String, dao: LogDao, store: SettingsStore): Result {
        val r = com.hybridsix.engine.LogImport.parse(text) ?: return Result.Err("That CSV isn't a Hevy or Strong export.")
        val s = store.current(); val plan = s.plan
        val dates = r.rows.map { it.date }.distinct().sorted(); if (dates.isEmpty()) return Result.Err("${r.source} file read, but no sets in it.")
        val first = java.time.LocalDate.parse(dates[0]); val firstMon = first.minusDays(first.dayOfWeek.ordinal.toLong())
        val customs = s.customExercises.toMutableMap(); var mapped = 0; var custom = 0
        val sets = ArrayList<SetLog>(); val sessions = HashMap<String, SessionLog>(); val seen = HashMap<String, Int>()
        r.rows.forEach { x ->
            if (x.exercise.isBlank()) return@forEach
            var id = com.hybridsix.engine.LogImport.mapLift(x.exercise, plan.lifts)
            if (id != null) mapped++ else {
                id = com.hybridsix.engine.LogImport.slug(x.exercise)
                if (id !in customs) { val lib = com.hybridsix.engine.Plans.library.firstOrNull { it.name.equals(x.exercise.replace(Regex("\\s*\\(.*?\\)"), "").trim(), true) }; customs[id] = CustomEx(id, x.exercise, 3, "10", 90, lib?.muscles ?: emptyList(), "", noLoad = x.kg == null, repLabel = if (x.seconds != null && x.reps == null) "s" else "reps", lib = lib?.id); custom++ }
            }
            val d = java.time.LocalDate.parse(x.date); val w = (java.time.temporal.ChronoUnit.DAYS.between(firstMon, d) / 7).toInt() + 1; val day = com.hybridsix.engine.Weekday.values()[d.dayOfWeek.ordinal].name
            val exId = if (x.warmup) "wu:$id" else id
            val base = "${plan.id}|0|$w|$day|$exId|${x.setIndex}"; val c = seen[base] ?: 0; seen[base] = c + 1
            val key = if (c == 0) base else "${plan.id}|0|$w|$day|$exId|${x.setIndex + 100 * c}"
            sets += SetLog(key, 0, w, day, exId, x.setIndex + 100 * c, kg = x.kg?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "", reps = x.reps?.toString() ?: x.seconds?.let { "$it s" } ?: "", done = true, ts = d.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), plan = plan.id)
            val sid = SessionLog.id(plan.id, 0, w, day); sessions[sid] = SessionLog(sid, 0, w, day, done = true, plan = plan.id)
        }
        dao.upsertSets(sets); dao.upsertSessions(sessions.values.toList()); store.update { it.copy(customExercises = customs) }
        return Result.Ok("${r.source}: ${sets.size} sets from ${r.workouts} workouts imported (${dates.first()} → ${dates.last()}). $mapped sets matched your main lifts; $custom other exercises added to your library.")
    }

    private suspend fun importHtml(root: JsonObject, dao: LogDao, store: SettingsStore): Result {
        fun str(o: JsonObject?, k: String) = o?.get(k)?.jsonPrimitive?.contentOrNull ?: ""
        val cfg = root["cfg"]?.jsonObject
        val cycle = 1; val plan = "athx"
        val sets = mutableListOf<SetLog>()
        root["logs"]?.jsonObject?.forEach { (key, arr) ->
            val p = key.split("|"); if (p.size != 3) return@forEach
            val w = p[0].toIntOrNull()?.plus(1) ?: return@forEach; val day = p[1].uppercase(); val ex = p[2]
            arr.jsonArray.forEachIndexed { i, el ->
                val o = el as? JsonObject ?: return@forEachIndexed
                val k = str(o, "k"); val r = str(o, "r"); val d = o["d"]?.jsonPrimitive?.booleanOrNull ?: false
                if (k.isNotEmpty() || r.isNotEmpty() || d) sets += SetLog(SetLog.id(plan, cycle, w, day, ex, i), cycle, w, day, ex, i, k, r, d, plan = plan)
            }
        }
        val sessions = mutableMapOf<String, SessionLog>()
        fun session(w: Int, day: String) = sessions.getOrPut(SessionLog.id(plan, cycle, w, day)) { SessionLog(SessionLog.id(plan, cycle, w, day), cycle, w, day, plan = plan) }
        root["done"]?.jsonObject?.forEach { (key, v) ->
            val p = key.split("|"); if (p.size != 2) return@forEach
            val w = p[0].toIntOrNull()?.plus(1) ?: return@forEach
            if (v.jsonPrimitive.booleanOrNull == true) sessions[SessionLog.id(plan, cycle, w, p[1].uppercase())] = session(w, p[1].uppercase()).copy(done = true)
        }
        root["run"]?.jsonObject?.forEach { (key, v) ->
            val p = key.split("|"); val o = v as? JsonObject ?: return@forEach
            val w = p[0].toIntOrNull()?.plus(1) ?: return@forEach; val day = p[1].uppercase()
            val cur = session(w, day)
            sessions[cur.id] = if (p.size == 3 && p[2] == "r") cur.copy(runA = str(o, "a"), runDistance = str(o, "b"), runHr = str(o, "c"), runNotes = str(o, "d"))
            else cur.copy(condTime = str(o, "a"), condRounds = str(o, "b"), condNotes = str(o, "d"))
        }
        val ticks = root["chk"]?.jsonObject?.mapNotNull { (key, v) ->
            val p = key.split("|"); if (p.size != 3) return@mapNotNull null
            val w = p[0].toIntOrNull()?.plus(1) ?: return@mapNotNull null; val i = p[2].toIntOrNull() ?: return@mapNotNull null
            RecoveryTick(RecoveryTick.id(plan, cycle, w, i), cycle, w, i, v.jsonPrimitive.booleanOrNull == true, plan)
        } ?: emptyList()
        val checkIns = root["ck"]?.jsonObject?.mapNotNull { (key, v) ->
            val w = key.toIntOrNull()?.plus(1) ?: return@mapNotNull null; val o = v as? JsonObject ?: return@mapNotNull null
            CheckInRow(CheckInRow.id(plan, cycle, w), cycle, w, str(o, "bw"), str(o, "sleep"), str(o, "energy"), str(o, "sore"), "", str(o, "best"), plan = plan)
        } ?: emptyList()
        val tt = root["tt"]?.jsonObject
        val lifts = cfg?.get("lifts")?.jsonObject?.mapNotNull { (id, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val def = Plans.get(plan).lifts.firstOrNull { it.id == id } ?: return@mapNotNull null
            id to LiftSetting(str(o, "s").toDoubleOrNull() ?: def.start, str(o, "i").toDoubleOrNull() ?: def.increment)
        }?.toMap() ?: emptyMap()
        val ath = cfg?.get("ath")?.jsonObject

        clearAll(dao)
        dao.upsertSets(sets); dao.upsertSessions(sessions.values.toList()); dao.upsertTicks(ticks); dao.upsertCheckIns(checkIns)
        if (tt != null) dao.upsertTimeTrials(listOf(TimeTrial("$plan|tt|$cycle", cycle, str(tt, "w1"), str(tt, "w6"), plan)))
        store.update { s ->
            s.copy(
                onboarded = true, cycle = cycle, planId = plan,
                bodyweight = str(cfg, "bw").toDoubleOrNull() ?: s.bodyweight,
                maxHr = str(cfg, "hr").toIntOrNull() ?: s.maxHr,
                current5k = str(cfg, "base").ifBlank { s.current5k }, goal5k = str(cfg, "goal").ifBlank { s.goal5k },
                startDate = str(cfg, "start").ifBlank { s.startDate },
                lifts = s.lifts + lifts,
                athxSpeed = str(ath, "spd"), athxSnatch = str(ath, "sn"), athxKb = str(ath, "kb"),
            )
        }
        return Result.Ok("Imported from the HTML log: ${sets.size} sets, ${sessions.size} sessions, ${checkIns.size} check-ins.")
    }
}
