package com.hybridsix.app.data

import com.hybridsix.engine.Plans
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class BackupFile(
    val app: String = "The Wolf",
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
        val root = runCatching { json.parseToJsonElement(text.trim()).jsonObject }.getOrNull()
            ?: return Result.Err("That does not look like a backup. Copy the whole text again and retry.")
        return when {
            root["app"]?.jsonPrimitive?.contentOrNull in setOf("The Wolf", "Hybrid Six") -> restore(root, dao, store)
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
