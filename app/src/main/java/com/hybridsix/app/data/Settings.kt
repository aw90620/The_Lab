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
data class CustomEx(val id: String, val name: String, val sets: Int = 3, val reps: String = "10", val rest: Int = 90, val muscles: List<String> = emptyList(), val pattern: String = "", val noLoad: Boolean = false, val repLabel: String = "reps", val lib: String? = null) {
    fun toDef() = com.hybridsix.engine.ExerciseDef(id = id, name = name, sets = sets, reps = reps, rest = rest, noLoad = noLoad, repLabel = repLabel)
}
/** One day's vitals as the dashboard keeps them: readiness score, sleep, burn and steps. Written by refreshHealth and the morning check. */
@Serializable
data class DayVitals(val readiness: Int? = null, val sleepH: Double? = null, val kcal: Int? = null, val steps: Int? = null)

@Serializable
data class Morning(val sleepH: Double? = null, val rhr: Int? = null, val hrv: Double? = null, val sore: Int? = null)

@Serializable
data class DayEdit(val removed: List<String> = emptyList(), val added: List<String> = emptyList(), val order: List<String> = emptyList(), val over: Map<String, Over> = emptyMap())
@Serializable
data class Over(val sets: Int? = null, val reps: String? = null, val rest: Int? = null)

@Serializable
data class Settings(
    val onboarded: Boolean = false,
    /** The four-card tour on first open after setup. */
    val tourSeen: Boolean = false,
    val healthPromptSeen: Boolean = false,
    val whatsNewSeen: String = "",
    /** Daily vitals history, date → values (last 60 days kept). */
    val daily: Map<String, DayVitals> = emptyMap(),
    /** Weight log, date → kg: Log weight on Today, later the scale. Feeds the kg tile and Progress. */
    val weights: Map<String, Double> = emptyMap(),
    /** Body fat % by date, from the Garmin Index scale via Health Connect (or the Garmin weight CSV on the web). */
    val bodyFat: Map<String, Double> = emptyMap(),
    /** Dates whose weight came from the scale, so a manual Log weight never overwrites a reading. */
    val scaleDays: Set<String> = emptySet(),
    /** Optional date for the target weight ("2027-02-08"); the goal card compares the required rate with the trend. */
    val targetDate: String = "",
    /** Cardio add-on around lifting days: minutes of easy (Zone 2) cardio before and after, and the machine. 0 = off. */
    val cardioBefore: Int = 0,
    val cardioAfter: Int = 0,
    val cardioMode: String = "Bike",
    /** "date|pre" / "date|post" ticks for the cardio add-on. */
    val cardioDone: Set<String> = emptySet(),
    /** When training starts, for the session card's clock times. */
    val trainStart: String = "18:00",
    /** The one-time hint above Share on the finish screen has been shown. */
    val shareHint: Boolean = false,
    val planId: String = "athx",
    /** Profile shown top-right. Avatar is a file name in the app's files dir, or "" for the wolf. */
    val profileName: String = "The Lab",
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
    /** Section headers the user has folded away, by key. */
    val collapsed: Set<String> = emptySet(),
    /** Section keys the user has folded or unfolded by hand (so defaults no longer apply to them). */
    val foldsTouched: Set<String> = emptySet(),
    /** Hyrox goal finish time, minutes. Drives race pace and station budgets. */
    val hyroxGoal: Int = 90,
    /** "kg" or "lb" for display and entry; storage is always kg. */
    val units: String = "kg",
    /** Your own exercises, by id ("c:..."). */
    val customExercises: Map<String, CustomEx> = emptyMap(),
    /** Per plan day ("planId|MON"): removed ids, added ids, and the order. */
    val dayEdits: Map<String, DayEdit> = emptyMap(),
    /** Dates (yyyy-mm-dd) on which you chose to ease off: one set fewer per accessory, hard run becomes easy. */
    val easeDays: List<String> = emptyList(),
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
    /** Morning check typed by hand, by date: sleep h, resting HR, HRV, soreness 1–5. Used for readiness when there's no watch data. */
    val morning: Map<String, Morning> = emptyMap(),
    val healthSleepH: Double? = null,
    val healthHrv: Double? = null,
    val healthHrvBase: Double? = null,
    val healthRhr: Int? = null,
    val healthRhrBase: Int? = null,
    val healthAt: Long = 0,
    /** Latest weight and the week's average sleep from Health Connect, for the check-in. */
    val healthWeight: Double? = null,
    val healthSleepAvg: Double? = null,
    /** Today's burn from Health Connect (phone steps + watch): total kcal so far, the active part, steps, and the day it belongs to. */
    val healthKcal: Int? = null,
    val healthActiveKcal: Int? = null,
    val healthSteps: Int? = null,
    val healthBurnDay: String = "",
) {
    val plan: Programme get() = Plans.get(planId)
    val weekTiers: Map<Weekday, Tier> get() = tierOverride ?: plan.weekTiers
    val mode: ModeSetting get() = if (goalMode == GoalMode.CUT) cut else maintain
    val nutrition: NutritionConfig get() = mode.toConfig()
    /** Switching plan: take the plan's nutrition defaults (or the engine's) so a plan built for a different person starts with the right targets. */
    fun withPlan(id: String): Settings {
        val p = Plans.get(id); val n = p.nutrition
        return copy(planId = id, tierOverride = null,
            cut = ModeSetting.from(n?.cut?.toConfig() ?: NutritionConfig.CUT),
            maintain = ModeSetting.from(n?.maintain?.toConfig() ?: NutritionConfig.MAINTAIN))
    }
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


/** The day's exercises after your edits: removed ones gone, your additions appended, then your order. */
fun Settings.exercises(def: com.hybridsix.engine.DayDef): List<com.hybridsix.engine.ExerciseDef> {
    val e = dayEdits[plan.id + "|" + def.day.name] ?: return def.exercises
    val base0 = def.exercises.filter { it.id !in e.removed } + e.added.mapNotNull { customExercises[it]?.toDef() }
    val base = base0.map { x -> val o = e.over[x.id] ?: return@map x
        val lift = x.lift?.let { plan.lift(it) }
        val sets = o.sets ?: x.sets ?: x.schedule?.firstOrNull()?.sets ?: x.setsReps?.getOrNull(0) ?: lift?.setsReps?.get(0)?.get(0) ?: 3
        val reps = o.reps ?: x.reps ?: x.schedule?.firstOrNull()?.reps ?: x.setsReps?.getOrNull(1)?.toString() ?: lift?.setsReps?.get(0)?.get(1)?.toString() ?: "5"
        x.copy(sets = sets, reps = reps, rest = o.rest ?: x.rest, schedule = if (o.sets != null || o.reps != null) null else x.schedule, setsReps = if (x.lift != null && (o.sets != null || o.reps != null)) listOf(sets, reps.filter { it.isDigit() }.toIntOrNull() ?: 5) else x.setsReps) }
    if (e.order.isEmpty()) return base
    val byId = base.associateBy { it.id }
    return e.order.mapNotNull { byId[it] } + base.filter { it.id !in e.order }
}
fun Settings.isEased(date: java.time.LocalDate = java.time.LocalDate.now()) = date.toString() in easeDays
fun Settings.toDisplay(kg: Double) = if (units == "lb") kg * 2.2046226 else kg
fun Settings.fromDisplay(v: Double) = if (units == "lb") v / 2.2046226 else v
