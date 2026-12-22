package com.hybridsix.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hybridsix.engine.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Serializable
data class LiftSetting(val start: Double, val increment: Double)

@Serializable
data class TierSetting(val carbs: Double, val fat: Double)

@Serializable
data class ModeSetting(
    val proteinGkg: Double,
    val floorGkg: Double,
    val tiers: Map<Tier, TierSetting>,
) {
    fun toConfig() = NutritionConfig(proteinGkg, floorGkg, tiers.mapValues { TierValues(it.value.carbs, it.value.fat) })
    companion object {
        fun from(c: NutritionConfig) = ModeSetting(c.proteinGkg, c.proteinFloorGkg, c.tiers.mapValues { TierSetting(it.value.carbsGkg, it.value.fatGkg) })
    }
}

/** Everything on the Setup screen, stored as one JSON document in DataStore. */
@Serializable
data class Settings(
    val onboarded: Boolean = false,
    val planId: String = "athx",
    /** Profile shown top-right. Avatar is a file name in the app's files dir, or "" for the wolf. */
    val profileName: String = "The Wolf",
    val avatarFile: String = "",
    /** "dark" (wolf), "light", or "system". */
    val theme: String = "dark",
    val bodyweight: Double = 95.0,
    val targetWeight: Double = 87.0,
    val goalMode: GoalMode = GoalMode.CUT,
    val age: Int? = null,
    val maxHr: Int? = 190,
    val current5k: String = "28:00",
    val goal5k: String = "25:00",
    val startDate: String = nextMonday().toString(),
    val cycle: Int = 1,
    val cut: ModeSetting = ModeSetting.from(NutritionConfig.CUT),
    val maintain: ModeSetting = ModeSetting.from(NutritionConfig.MAINTAIN),
    /** Per-weekday tier overrides; null means the plan's own tiers. */
    val tierOverride: Map<Weekday, Tier>? = null,
    val carbAdjust: Map<Tier, Int> = emptyMap(),
    val lifts: Map<String, LiftSetting> = Plans.get("athx").lifts.associate { it.id to LiftSetting(it.start, it.increment) },
    val athxSpeed: String = "",
    val athxSnatch: String = "",
    val athxKb: String = "",
    val deloadWeek: Int? = null,
    val restMainSec: Int = 120,
    val restAccessorySec: Int = 60,
    val restTimerOn: Boolean = true,
    val autoAdvance: Boolean = true,
    val keepScreenOn: Boolean = true,
    val restBeeps: Boolean = true,
    /** Vibration patterns for set done / PR / rest over. */
    val haptics: Boolean = true,
    val remindCheckIn: Boolean = false,
    val remindSupplements: Boolean = false,
    /** Exercise id → chosen alternative name (shown in place of the plan's exercise; logs stay under the same id). */
    val swaps: Map<String, String> = emptyMap(),
    /** Exercise id → the user's own note (seat height, grip, what worked), shown every time. */
    val exNotes: Map<String, String> = emptyMap(),
    /** Cloud sync: the relay URL and the passphrase that encrypts everything (never sent). */
    val syncUrl: String = "",
    val syncPass: String = "",
    val syncAt: Long = 0,
    /** Health Connect snapshot: last night's sleep, latest HRV / resting HR and their 28-day baselines. */
    val healthOn: Boolean = false,
    val healthSleepH: Double? = null,
    val healthHrv: Double? = null,
    val healthHrvBase: Double? = null,
    val healthRhr: Int? = null,
    val healthRhrBase: Int? = null,
    val healthAt: Long = 0,
    /** Latest weight and the week's average sleep from Health Connect, for the check-in. */
    val healthWeight: Double? = null,
    val healthSleepAvg: Double? = null,
) {
    val plan: Programme get() = Plans.get(planId)
    val weekTiers: Map<Weekday, Tier> get() = tierOverride ?: plan.weekTiers
    val mode: ModeSetting get() = if (goalMode == GoalMode.CUT) cut else maintain
    val nutrition: NutritionConfig get() = mode.toConfig()
    val adjust: CarbAdjust get() = CarbAdjust(carbAdjust)
    fun liftConfig(id: String): LiftConfig {
        val def = plan.lift(id); val s = lifts[id] ?: LiftSetting(def.start, def.increment)
        return LiftConfig(id, s.start, s.increment, def.step)
    }
    val liftConfigs: Map<String, LiftConfig> get() = plan.lifts.associate { it.id to liftConfig(it.id) }
    val effectiveMaxHr: Int get() = maxHr ?: age?.let { Running.estimateMaxHr(it) } ?: 190
    val start: LocalDate get() = runCatching { LocalDate.parse(startDate) }.getOrDefault(nextMonday())

    companion object {
        fun nextMonday(): LocalDate = LocalDate.now().with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
    }
}

/** Where today falls in the plan. week and day are 1-based; week clamps to 1..6. */
data class Today(val diffDays: Long, val week: Int, val day: Weekday, val started: Boolean, val complete: Boolean)

fun Settings.today(now: LocalDate = LocalDate.now()): Today {
    val diff = java.time.temporal.ChronoUnit.DAYS.between(start, now)
    val week = (diff / 7).toInt().coerceIn(0, 5) + 1
    val day = Weekday.values()[now.dayOfWeek.value - 1]
    return Today(diff, week, day, diff >= 0, diff >= 42)
}

private val Context.store: DataStore<Preferences> by preferencesDataStore("settings")
private val KEY = stringPreferencesKey("settings_json")
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

class SettingsStore(private val context: Context) {
    val flow: Flow<Settings> = context.store.data.map { p ->
        p[KEY]?.let { runCatching { json.decodeFromString(Settings.serializer(), it) }.getOrNull() } ?: Settings()
    }
    suspend fun update(f: (Settings) -> Settings) {
        context.store.edit { p ->
            val cur = p[KEY]?.let { runCatching { json.decodeFromString(Settings.serializer(), it) }.getOrNull() } ?: Settings()
            p[KEY] = json.encodeToString(Settings.serializer(), f(cur))
        }
    }
    suspend fun replace(s: Settings) = update { s }
    suspend fun current(): Settings = flow.first()
}
