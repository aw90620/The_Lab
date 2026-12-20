package com.hybridsix.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Bundled programme, foods and meal split (engine/src/main/resources/plan). */
@Serializable
data class Programme(val name: String, val weeks: Int, val lifts: List<LiftDef>, val days: List<DayDef>, val runs: RunDefs)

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

object Plan {
    private val json = Json { ignoreUnknownKeys = true }
    private fun res(name: String) = Plan::class.java.getResourceAsStream("/plan/$name")!!.bufferedReader().readText()

    val programme: Programme by lazy { json.decodeFromString(Programme.serializer(), res("programme.json")) }
    val foods: FoodsFile by lazy { json.decodeFromString(FoodsFile.serializer(), res("foods.json")) }
    val meals: MealsFile by lazy { json.decodeFromString(MealsFile.serializer(), res("meals.json")) }

    fun lift(id: String): LiftDef = programme.lifts.first { it.id == id }
    fun day(d: Weekday): DayDef = programme.days.first { it.day == d }

    /** Resolve an exercise's name, sets, target reps and kg target for a week. */
    data class Resolved(val name: String, val sets: Int, val reps: String, val targetReps: Int?, val targetKg: Double?, val pctLabel: String?)

    fun resolve(e: ExerciseDef, week: Int, configs: Map<String, LiftConfig>, deloadWeek: Int? = null): Resolved {
        if (e.lift == null) return Resolved(e.name!!, e.sets!!, e.reps!!, null, null, null)
        val def = lift(e.lift)
        val cfg = configs[e.lift] ?: def.config()
        val sets = e.setsReps?.get(0) ?: def.sets(week)
        val reps = e.setsReps?.get(1) ?: def.reps(week)
        val kg = if (e.pct != null) Lifting.speedLoad(cfg, week, e.pct, deloadWeek) else Lifting.target(cfg, week, deloadWeek)
        return Resolved(e.name ?: def.name, sets, reps.toString(), reps, kg, if (e.pct != null) "60–65% BENCH" else null)
    }
}
