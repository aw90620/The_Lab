package com.hybridsix.app.data

import android.util.Base64
import com.hybridsix.engine.Tier
import com.hybridsix.engine.Weekday
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cloud sync through the relay in /sync-worker. Everything is encrypted here with the passphrase (AES-256-GCM, PBKDF2 key);
 * the relay stores ciphertext under an id derived from the passphrase. Same scheme in web/sync.js.
 */
object Sync {
    private const val SALT = "wolf-sync-v1"
    private const val ITER = 100_000

    fun id(pass: String): String = MessageDigest.getInstance("SHA-256").digest(("id:$SALT:" + pass.trim()).toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
    private fun key(pass: String): SecretKeySpec = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pass.trim().toCharArray(), SALT.toByteArray(), ITER, 256)).encoded, "AES")

    fun encrypt(pass: String, plain: String): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(pass), GCMParameterSpec(128, iv))
        return Base64.encodeToString(iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }
    fun decrypt(pass: String, data: String): String {
        val raw = Base64.decode(data, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(pass), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        return String(c.doFinal(raw.copyOfRange(12, raw.size)))
    }

    private fun endpoint(url: String, pass: String) = URL(url.trim().trimEnd('/') + "/v1/" + id(pass))

    /** Uploads this phone's backup. Returns the server's updatedAt. */
    fun push(url: String, pass: String, backupJson: String): Long {
        val c = endpoint(url, pass).openConnection() as HttpURLConnection
        c.requestMethod = "PUT"; c.doOutput = true; c.connectTimeout = 15000; c.readTimeout = 30000; c.setRequestProperty("Content-Type", "text/plain")
        c.outputStream.use { it.write(encrypt(pass, backupJson).toByteArray()) }
        if (c.responseCode != 200) throw IllegalStateException("Relay said ${c.responseCode}")
        val j = Json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
        return j["updatedAt"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
    }

    data class Pulled(val updatedAt: Long, val text: String)
    /** Downloads and decrypts the stored backup, or null when nothing is stored yet. */
    fun pull(url: String, pass: String): Pulled? {
        val c = endpoint(url, pass).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        if (c.responseCode == 404) return null
        if (c.responseCode != 200) throw IllegalStateException("Relay said ${c.responseCode}")
        val j = Json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
        return Pulled(j["updatedAt"]?.jsonPrimitive?.longOrNull ?: 0L, decrypt(pass, j["data"]!!.jsonPrimitive.content))
    }

    /** The web app's localStorage format (key wolf-v1) → this phone's tables. Mirrors importText() in web/app.js. */
    suspend fun importWeb(root: JsonObject, dao: LogDao, store: SettingsStore, current: Settings): Backup.Result {
        fun JsonObject?.s(k: String) = this?.get(k)?.jsonPrimitive?.contentOrNull ?: ""
        fun JsonObject?.d(k: String) = this?.get(k)?.jsonPrimitive?.doubleOrNull
        fun JsonObject?.b(k: String) = this?.get(k)?.jsonPrimitive?.booleanOrNull ?: false
        val cfg = root["cfg"]?.jsonObject ?: return Backup.Result.Err("No settings in that backup.")
        val sets = root["sets"]?.jsonObject?.mapNotNull { (k, v) -> val p = k.split("|"); val o = v as? JsonObject ?: return@mapNotNull null; if (p.size != 6) null else SetLog(k, p[1].toInt(), p[2].toInt(), p[3], p[4], p[5].toInt(), o.s("kg"), o.s("reps"), o.b("done"), ts = o["ts"]?.jsonPrimitive?.longOrNull ?: 0L, plan = p[0]) } ?: emptyList()
        val sessions = root["sessions"]?.jsonObject?.mapNotNull { (k, v) -> val p = k.split("|"); val o = v as? JsonObject ?: return@mapNotNull null; if (p.size != 4) null else SessionLog(k, p[1].toInt(), p[2].toInt(), p[3], o.b("done"), o.s("condTime"), o.s("condRounds"), o.s("condNotes"), o.s("runA"), o.s("runDistance"), o.s("runHr"), o.s("runNotes"), plan = p[0]) } ?: emptyList()
        val ticks = root["recovery"]?.jsonObject?.mapNotNull { (k, v) -> val p = k.split("|"); if (p.size != 4) null else RecoveryTick(k, p[1].toInt(), p[2].toInt(), p[3].toInt(), v.jsonPrimitive.booleanOrNull == true, p[0]) } ?: emptyList()
        val foods = root["foods"]?.jsonArray?.mapNotNull { v -> val o = v as? JsonObject ?: return@mapNotNull null; Food(o.s("id"), o.s("name"), o.s("serving"), o.d("protein") ?: 0.0, o.d("carbs") ?: 0.0, o.d("fat") ?: 0.0) } ?: emptyList()
        val entries = root["entries"]?.jsonArray?.mapNotNull { v -> val o = v as? JsonObject ?: return@mapNotNull null; FoodEntry(date = o.s("date"), foodId = o.s("foodId"), name = o.s("name"), servings = o.d("n") ?: 1.0, protein = o.d("p") ?: 0.0, carbs = o.d("c") ?: 0.0, fat = o.d("f") ?: 0.0, ts = o["ts"]?.jsonPrimitive?.longOrNull ?: 0L) } ?: emptyList()
        val checkIns = root["checkIns"]?.jsonObject?.mapNotNull { (k, v) -> val p = k.split("|"); val o = v as? JsonObject ?: return@mapNotNull null; if (p.size != 3) null else CheckInRow(k, p[1].toInt(), p[2].toInt(), o.s("bw"), o.s("sleep"), o.s("energy"), o.s("sore"), o.s("protein"), o.s("best"), o.s("applied"), plan = p[0]) } ?: emptyList()
        val tts = root["tt"]?.jsonObject?.mapNotNull { (k, v) -> val p = k.split("|"); val o = v as? JsonObject ?: return@mapNotNull null; if (p.size != 2) null else TimeTrial(k + "|tt", p[1].toInt(), o.s("w1"), o.s("w6"), p[0]) } ?: emptyList()
        fun mode(o: JsonObject?): ModeSetting? { o ?: return null; val tiers = o["tiers"]?.jsonObject ?: return null; return ModeSetting(o.d("proteinGkg") ?: return null, o.d("floorGkg") ?: return null, Tier.values().associateWith { t -> val a = tiers[t.name]?.jsonArray; TierSetting(a?.get(0)?.jsonPrimitive?.doubleOrNull ?: 0.0, a?.get(1)?.jsonPrimitive?.doubleOrNull ?: 0.0) }) }
        val lifts = cfg["lifts"]?.jsonObject?.mapNotNull { (id, v) -> val o = v as? JsonObject ?: return@mapNotNull null; val st = o.d("start") ?: return@mapNotNull null; id to LiftSetting(st, o.d("inc") ?: o.d("increment") ?: 2.5) }?.toMap() ?: emptyMap()
        val tierOverride = cfg["tierOverride"]?.takeIf { it !is JsonNull }?.jsonObject?.mapNotNull { (d, v) -> runCatching { Weekday.valueOf(d) to Tier.valueOf(v.jsonPrimitive.content) }.getOrNull() }?.toMap()
        val carbAdjust = cfg["carbAdjust"]?.jsonObject?.mapNotNull { (t, v) -> runCatching { Tier.valueOf(t) to v.jsonPrimitive.int }.getOrNull() }?.toMap() ?: emptyMap()
        val s = current.copy(
            onboarded = true, planId = cfg.s("planId").ifBlank { "athx" }, theme = cfg.s("theme").ifBlank { "dark" }, profileName = cfg.s("name").ifBlank { current.profileName },
            bodyweight = cfg.d("bw") ?: current.bodyweight, targetWeight = cfg.d("target") ?: current.targetWeight, goalMode = runCatching { com.hybridsix.engine.GoalMode.valueOf(cfg.s("mode")) }.getOrDefault(current.goalMode),
            age = cfg.s("age").toIntOrNull(), maxHr = cfg.d("hr")?.toInt(), current5k = cfg.s("base").ifBlank { current.current5k }, goal5k = cfg.s("goal").ifBlank { current.goal5k }, startDate = cfg.s("start").ifBlank { current.startDate }, cycle = cfg.d("cycle")?.toInt() ?: 1,
            cut = mode(cfg["cut"]?.jsonObject) ?: current.cut, maintain = mode(cfg["maintain"]?.jsonObject) ?: current.maintain, tierOverride = tierOverride, carbAdjust = carbAdjust, lifts = current.lifts + lifts,
            athxSpeed = cfg["athx"]?.jsonObject.s("spd"), athxSnatch = cfg["athx"]?.jsonObject.s("sn"), athxKb = cfg["athx"]?.jsonObject.s("kb"), deloadWeek = cfg.s("deload").toIntOrNull(),
            restTimerOn = cfg["restOn"]?.jsonPrimitive?.booleanOrNull ?: true, autoAdvance = cfg["autoAdvance"]?.jsonPrimitive?.booleanOrNull ?: true, keepScreenOn = cfg["keepOn"]?.jsonPrimitive?.booleanOrNull ?: true, restBeeps = cfg["beeps"]?.jsonPrimitive?.booleanOrNull ?: true,
            swaps = cfg["swaps"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content } ?: emptyMap(), exNotes = cfg["exNotes"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content } ?: emptyMap(),
        )
        dao.clearSets(); dao.clearSessions(); dao.clearRecovery(); dao.clearEntries(); dao.clearCheckIns(); dao.clearTimeTrials()
        dao.upsertSets(sets); dao.upsertSessions(sessions); dao.upsertTicks(ticks); if (foods.isNotEmpty()) dao.upsertFoods(foods); dao.insertEntries(entries); dao.upsertCheckIns(checkIns); dao.upsertTimeTrials(tts)
        store.replace(s)
        return Backup.Result.Ok("Web backup restored: ${sets.size} sets, ${entries.size} food entries, ${checkIns.size} check-ins.")
    }
}
