package com.hybridsix.engine

import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Bundled programme, foods and meal split (engine/src/main/resources/plan). */
@Serializable
data class Programme(
    val id: String = "athx",
    val name: String,
    val tagline: String = "",
    val description: String = "",
    val summary: List<String> = emptyList(),
    val weeks: Int,
    /** Increment multiplier per week; null = deload at 90% of the previous week's load. Default is linear. */
    val loadSteps: List<Int?> = listOf(0, 1, 2, 3, 4, 5),
    val deloadWeek: Int? = null,
    val testWeek: Int? = null,
    val rules: List<String> = emptyList(),
    /** True when run guidance uses pace bands from the 5 km time (easy / threshold / interval) rather than a linear pace. */
    val paces: Boolean = false,
    val lifts: List<LiftDef>,
    val days: List<DayDef>,
    val runs: RunDefs,
    /** Optional nutrition defaults for this plan (g/kg), applied when the plan is picked. */
    val nutrition: PlanNutrition? = null,
) {
    /** Target load for a lift in a week. A Setup deload week (ATHX) applies only to plans without a built-in deload. */
    fun target(cfg: LiftConfig, week: Int, settingsDeload: Int? = null): Double {
        val step: Int? = if (week - 1 in loadSteps.indices) loadSteps[week - 1] else week - 1
        if (step == null) {
            val prev = loadSteps.take(week - 1).filterNotNull().maxOrNull() ?: 0
            return Lifting.roundToStep((cfg.start + prev * cfg.increment) * 0.9, 1.25)
        }
        val t = cfg.start + step * cfg.increment
        return if (deloadWeek == null && settingsDeload == week) Lifting.roundToStep(t * 0.9, cfg.step) else t
    }
    /** Never throws: an id from another plan (settings, old logs) resolves to a placeholder named after it. */
    fun lift(id: String): LiftDef = lifts.firstOrNull { it.id == id } ?: LiftDef(id, id.uppercase(), 0.0, 0.0, 2.5, listOf(listOf(3, 5)))
    fun day(d: Weekday): DayDef = days.first { it.day == d }
    /** Default macro tier for each weekday, from the plan. */
    val weekTiers: Map<Weekday, Tier> get() = days.associate { it.day to it.tier }
    val runsPerWeek: Int get() = days.count { it.run != null }
    val liftDays: Int get() = days.count { it.exercises.any { e -> e.lift != null } }
}

@Serializable
data class LiftDef(val id: String, val name: String, val start: Double, val increment: Double, val step: Double, val setsReps: List<List<Int>>, val test: Boolean = false, val source: String = "") {
    fun config() = LiftConfig(id, start, increment, step)
    fun sets(week: Int) = setsReps[week - 1][0]
    fun reps(week: Int) = setsReps[week - 1][1]
}

@Serializable
data class ExerciseDef(
    val id: String,
    val lift: String? = null,
    val name: String? = null,
    val note: String = "",
    val setsReps: List<Int>? = null,
    val pct: Double? = null,
    val sets: Int? = null,
    val reps: String? = null,
    val repLabel: String = "reps",
    val noLoad: Boolean = false,
    /** Rest after each set, seconds. */
    val rest: Int = 90,
    val effort: String = "",
    /** Per-week sets and reps (6 entries); overrides setsReps / the lift's scheme. sets 0 = skipped that week. */
    val schedule: List<Scheme>? = null,
) {
    val isMainLift get() = lift != null
}

@Serializable
data class Scheme(val sets: Int, val reps: String, val note: String = "")

@Serializable
data class DayDef(
    val day: Weekday,
    val title: String,
    val subtitle: String,
    val load: String,
    val tag: String,
    val tier: Tier,
    val exercises: List<ExerciseDef>,
    val conditioning: String,
    val conditioningLog: Boolean = true,
    val run: String? = null,
    val athx: Boolean = false,
    val recovery: List<List<String>> = emptyList(),
    val duration: String = "",
    val why: String = "",
    val runWarmup: String = "",
    val runByWeek: List<String> = emptyList(),
    val conditioningByWeek: List<String> = emptyList(),
    val finisher: String = "",
    val finisherNote: String = "",
    val finisherByWeek: List<String> = emptyList(),
    /** The day's blocks in the order to do them: run, lift, conditioning, finisher, recovery. */
    val order: List<String> = emptyList(),
) {
    fun conditioningFor(week: Int) = conditioningByWeek.getOrNull(week - 1)?.let { if (conditioning.isBlank()) it else "$it. $conditioning" } ?: conditioning
    fun finisherFor(week: Int) = finisherByWeek.getOrNull(week - 1)
}

@Serializable data class ModeValues(val proteinGkg: Double, val floorGkg: Double, val tiers: Map<Tier, List<Double>>) {
    fun toConfig() = NutritionConfig(proteinGkg, floorGkg, tiers.mapValues { TierValues(it.value[0], it.value[1]) })
}
@Serializable data class PlanNutrition(val cut: ModeValues? = null, val maintain: ModeValues? = null)

@Serializable
data class RunDefs(val zone2: List<String>, val vo2max: List<String>, val intervals: List<String>)

@Serializable
data class FoodDef(val id: String, val name: String, val serving: String, val protein: Double, val carbs: Double, val fat: Double, val note: String) {
    val kcal: Int get() = roundHalfUp(4 * (protein + carbs) + 9 * fat)
}

@Serializable data class Tips(val proteinRescue: String, val carbAddOns: String)
@Serializable data class ExerciseGuide(val name: String, val muscles: List<String>, val pattern: String, val setup: String, val cues: List<String>, val mistake: String, val alts: List<String> = emptyList(), val q: String = "")
@Serializable data class LibEx(val id: String, val name: String, val pm: List<String> = emptyList(), val sm: List<String> = emptyList(), val eq: String = "other", val lvl: String = "", val cat: String = "", val mech: String = "", val force: String = "", val steps: List<String> = emptyList(), val img: Int = 0) {
    val muscles get() = (pm + sm).map { LIB_MUSCLE[it] ?: it }
    fun imageUrl(i: Int) = "$WEB_BASE/lib/img/${id}_$i.jpg"
    fun imageUrlOld(i: Int) = "$WEB_BASE_OLD/lib/img/${id}_$i.jpg"
    companion object {
        const val WEB_BASE = "https://aw90620.github.io/The_Lab"
        const val WEB_BASE_OLD = "https://aw90620.github.io/hybrid-six-android"
        val LIB_MUSCLE = mapOf("abdominals" to "core", "abductors" to "glutes", "middle back" to "upper back", "quadriceps" to "quads") }
}
@Serializable data class BodyMap(val body: List<List<Double>> = emptyList(), val front: Map<String, List<List<Double>>> = emptyMap(), val back: Map<String, List<List<Double>>> = emptyMap(), val alias: Map<String, String> = emptyMap()) { fun key(m: String) = alias[m] ?: m }
@Serializable data class DiagramFrame(val lines: List<List<Double>> = emptyList(), val circles: List<List<Double>> = emptyList(), val rects: List<List<Double>> = emptyList())
@Serializable data class SupplementDef(val name: String, val dose: String, val `when`: String, val evidence: String)
@Serializable data class FoodsFile(val foods: List<FoodDef>, val tips: Tips, val supplements: List<SupplementDef>)
@Serializable data class MealsFile(val trainingTime: String, val meals: List<MealShare>)

object Plans {
    private val json = Json { ignoreUnknownKeys = true }
    private fun res(name: String) = Plans::class.java.getResourceAsStream(name)!!.bufferedReader().readText()

    val ids = listOf("athx", "fullbody", "hyrox", "fcut")
    val all: List<Programme> by lazy { ids.map { json.decodeFromString(Programme.serializer(), res("/plans/$it.json")) } }
    fun get(id: String): Programme = all.firstOrNull { it.id == id } ?: all.first()

    val foods: FoodsFile by lazy { json.decodeFromString(FoodsFile.serializer(), res("/plan/foods.json")) }
    val meals: MealsFile by lazy { json.decodeFromString(MealsFile.serializer(), res("/plan/meals.json")) }
    /** How-to guide per exercise id (muscles, set-up, cues, common mistake, alternatives, a search phrase for a demo video). */
    /** The big library: 897 public-domain exercises (free-exercise-db) with photos served from the web app. */
    val library: List<LibEx> by lazy { json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(LibEx.serializer()), res("/plan/library.json")) }
    val libraryById: Map<String, LibEx> by lazy { library.associateBy { it.id } }
    val guide: Map<String, ExerciseGuide> by lazy { json.decodeFromString(kotlinx.serialization.builtins.MapSerializer(String.serializer(), ExerciseGuide.serializer()), res("/plan/exercises.json")) }
    /** Two-frame stick figures per movement pattern, as lines / circles / rects in a 100×100 box. */
    val bodyMap: BodyMap by lazy { json.decodeFromString(BodyMap.serializer(), res("/plan/bodymap.json")) }
    val diagrams: Map<String, List<DiagramFrame>> by lazy { json.decodeFromString(kotlinx.serialization.builtins.MapSerializer(String.serializer(), kotlinx.serialization.builtins.ListSerializer(DiagramFrame.serializer())), res("/plan/diagrams.json")) }

    /** Resolve an exercise's name, sets, target reps and kg target for a week. */
    data class Resolved(val name: String, val sets: Int, val reps: String, val targetReps: Int?, val targetKg: Double?, val pctLabel: String?, val rest: Int, val effort: String = "", val skipped: Boolean = false, val test: Boolean = false)

    private fun firstInt(s: String): Int? = Regex("\\d+").find(s)?.value?.toIntOrNull()

    fun resolve(p: Programme, e: ExerciseDef, week: Int, configs: Map<String, LiftConfig>, deloadWeek: Int? = null): Resolved {
        val sch = e.schedule?.getOrNull(week - 1)
        if (e.lift == null) {
            val sets = sch?.sets ?: e.sets!!; val reps = sch?.reps ?: e.reps!!
            return Resolved(e.name!!, sets, reps, null, null, null, e.rest, e.effort, skipped = sets == 0)
        }
        val def = p.lift(e.lift)
        val cfg = configs[e.lift] ?: def.config()
        val sets = sch?.sets ?: e.setsReps?.get(0) ?: def.sets(week)
        val repsStr = sch?.reps ?: (e.setsReps?.get(1) ?: def.reps(week)).toString()
        val test = def.test && p.testWeek == week
        val kg = if (e.pct != null) Lifting.roundToStep(p.target(cfg, week, deloadWeek) * e.pct, 2.5) else p.target(cfg, week, deloadWeek)
        val label = when { e.pct != null -> "60–65% BENCH"; test -> "TEST SINGLE · W5 LOAD"; else -> null }
        return Resolved(e.name ?: def.name, sets, repsStr, firstInt(repsStr), kg, label, e.rest, e.effort, skipped = sets == 0, test = test)
    }
}

/** The ATHX programme, kept for callers that predate multiple plans. */
object Plan {
    val programme: Programme get() = Plans.get("athx")
    val foods: FoodsFile get() = Plans.foods
    val meals: MealsFile get() = Plans.meals
    fun lift(id: String) = programme.lift(id)
    fun day(d: Weekday) = programme.day(d)
    fun resolve(e: ExerciseDef, week: Int, configs: Map<String, LiftConfig>, deloadWeek: Int? = null) = Plans.resolve(programme, e, week, configs, deloadWeek)
}
