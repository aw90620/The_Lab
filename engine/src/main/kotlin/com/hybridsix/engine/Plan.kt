package com.hybridsix.engine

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
    val lifts: List<LiftDef>,
    val days: List<DayDef>,
    val runs: RunDefs,
) {
    fun lift(id: String): LiftDef = lifts.first { it.id == id }
    fun day(d: Weekday): DayDef = days.first { it.day == d }
    /** Default macro tier for each weekday, from the plan. */
    val weekTiers: Map<Weekday, Tier> get() = days.associate { it.day to it.tier }
    val runsPerWeek: Int get() = days.count { it.run != null }
    val liftDays: Int get() = days.count { it.exercises.any { e -> e.lift != null } }
}

@Serializable
data class LiftDef(val id: String, val name: String, val start: Double, val increment: Double, val step: Double, val setsReps: List<List<Int>>) {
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
) {
    val isMainLift get() = lift != null
}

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
)

@Serializable
data class RunDefs(val zone2: List<String>, val vo2max: List<String>, val intervals: List<String>)

@Serializable
data class FoodDef(val id: String, val name: String, val serving: String, val protein: Double, val carbs: Double, val fat: Double, val note: String) {
    val kcal: Int get() = roundHalfUp(4 * (protein + carbs) + 9 * fat)
}

@Serializable data class Tips(val proteinRescue: String, val carbAddOns: String)
@Serializable data class SupplementDef(val name: String, val dose: String, val `when`: String, val evidence: String)
@Serializable data class FoodsFile(val foods: List<FoodDef>, val tips: Tips, val supplements: List<SupplementDef>)
@Serializable data class MealsFile(val trainingTime: String, val meals: List<MealShare>)

object Plans {
    private val json = Json { ignoreUnknownKeys = true }
    private fun res(name: String) = Plans::class.java.getResourceAsStream(name)!!.bufferedReader().readText()

    val ids = listOf("athx", "fullbody")
    val all: List<Programme> by lazy { ids.map { json.decodeFromString(Programme.serializer(), res("/plans/$it.json")) } }
    fun get(id: String): Programme = all.firstOrNull { it.id == id } ?: all.first()

    val foods: FoodsFile by lazy { json.decodeFromString(FoodsFile.serializer(), res("/plan/foods.json")) }
    val meals: MealsFile by lazy { json.decodeFromString(MealsFile.serializer(), res("/plan/meals.json")) }

    /** Resolve an exercise's name, sets, target reps and kg target for a week. */
    data class Resolved(val name: String, val sets: Int, val reps: String, val targetReps: Int?, val targetKg: Double?, val pctLabel: String?, val rest: Int)

    fun resolve(p: Programme, e: ExerciseDef, week: Int, configs: Map<String, LiftConfig>, deloadWeek: Int? = null): Resolved {
        if (e.lift == null) return Resolved(e.name!!, e.sets!!, e.reps!!, null, null, null, e.rest)
        val def = p.lift(e.lift)
        val cfg = configs[e.lift] ?: def.config()
        val sets = e.setsReps?.get(0) ?: def.sets(week)
        val reps = e.setsReps?.get(1) ?: def.reps(week)
        val kg = if (e.pct != null) Lifting.speedLoad(cfg, week, e.pct, deloadWeek) else Lifting.target(cfg, week, deloadWeek)
        return Resolved(e.name ?: def.name, sets, reps.toString(), reps, kg, if (e.pct != null) "60–65% BENCH" else null, e.rest)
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
