package com.hybridsix.engine

import kotlin.math.floor
import kotlin.math.round

/** Half-up rounding, as Excel's ROUND. */
fun roundHalfUp(x: Double): Int = floor(x + 0.5).toInt()

enum class Tier { VERY_HIGH, HIGH, MODERATE, REST }
enum class GoalMode { CUT, MAINTAIN }
enum class Weekday { MON, TUE, WED, THU, FRI, SAT, SUN }

data class TierValues(val carbsGkg: Double, val fatGkg: Double)

/** g/kg settings for one goal mode. Defaults are the plan's cut and maintain values. */
data class NutritionConfig(
    val proteinGkg: Double,
    val proteinFloorGkg: Double,
    val tiers: Map<Tier, TierValues>,
) {
    companion object {
        val CUT = NutritionConfig(
            proteinGkg = 2.2, proteinFloorGkg = 1.8,
            tiers = mapOf(
                Tier.VERY_HIGH to TierValues(5.5, 0.8),
                Tier.HIGH to TierValues(4.0, 0.8),
                Tier.MODERATE to TierValues(3.25, 0.85),
                Tier.REST to TierValues(2.5, 0.9),
            ),
        )
        val MAINTAIN = NutritionConfig(
            proteinGkg = 2.0, proteinFloorGkg = 1.6,
            tiers = mapOf(
                Tier.VERY_HIGH to TierValues(6.5, 0.9),
                Tier.HIGH to TierValues(5.5, 0.9),
                Tier.MODERATE to TierValues(4.5, 0.95),
                Tier.REST to TierValues(3.5, 1.0),
            ),
        )
        fun forMode(mode: GoalMode) = if (mode == GoalMode.CUT) CUT else MAINTAIN

        val DEFAULT_WEEK: Map<Weekday, Tier> = mapOf(
            Weekday.MON to Tier.HIGH, Weekday.TUE to Tier.VERY_HIGH, Weekday.WED to Tier.MODERATE,
            Weekday.THU to Tier.HIGH, Weekday.FRI to Tier.HIGH, Weekday.SAT to Tier.HIGH, Weekday.SUN to Tier.REST,
        )
    }
}

data class Macros(val protein: Int, val carbs: Int, val fat: Int) {
    val kcal: Int get() = 4 * (protein + carbs) + 9 * fat
    val fatShare: Double get() = if (kcal == 0) 0.0 else 9.0 * fat / kcal
    operator fun plus(o: Macros) = Macros(protein + o.protein, carbs + o.carbs, fat + o.fat)
}

/** Carb adjustments applied by the Sunday check-in, in grams per tier. */
data class CarbAdjust(val byTier: Map<Tier, Int> = emptyMap()) {
    fun of(t: Tier) = byTier[t] ?: 0
    fun plus(tiers: Collection<Tier>, grams: Int) =
        CarbAdjust(Tier.values().associateWith { of(it) + if (it in tiers) grams else 0 })
}

object Nutrition {
    fun protein(bw: Double, cfg: NutritionConfig) = roundHalfUp(bw * cfg.proteinGkg)
    fun proteinFloor(bw: Double, cfg: NutritionConfig) = roundHalfUp(bw * cfg.proteinFloorGkg)

    fun daily(bw: Double, tier: Tier, cfg: NutritionConfig, adjust: CarbAdjust = CarbAdjust()): Macros {
        val t = cfg.tiers.getValue(tier)
        return Macros(
            protein = protein(bw, cfg),
            carbs = roundHalfUp(bw * t.carbsGkg) + adjust.of(tier),
            fat = roundHalfUp(bw * t.fatGkg),
        )
    }

    /** One entry per weekday, Monday first. */
    fun week(bw: Double, cfg: NutritionConfig, map: Map<Weekday, Tier> = NutritionConfig.DEFAULT_WEEK, adjust: CarbAdjust = CarbAdjust()): List<Macros> =
        Weekday.values().map { daily(bw, map.getValue(it), cfg, adjust) }

    data class Average(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int, val fatShare: Double)

    fun weeklyAverage(days: List<Macros>): Average {
        val n = days.size.toDouble()
        val kcal = days.sumOf { it.kcal } / n
        val fat = days.sumOf { it.fat } / n
        return Average(
            kcal = roundHalfUp(kcal),
            protein = roundHalfUp(days.sumOf { it.protein } / n),
            carbs = roundHalfUp(days.sumOf { it.carbs } / n),
            fat = roundHalfUp(fat),
            fatShare = 9.0 * fat / kcal,
        )
    }

    /** Fat share outside 20–35% of calories. */
    fun fatShareWarning(share: Double) = share < 0.20 || share > 0.35

    /** Caffeine, mg: round(BW × 3). */
    fun caffeineMg(bw: Double) = roundHalfUp(bw * 3)

    /** Vitamin D shown October to March. */
    fun showVitaminD(month: Int) = month >= 10 || month <= 3

    /** Target range for pre-training carbs, g/kg. */
    const val PRE_CARBS_MIN_GKG = 1.0
    const val PRE_CARBS_MAX_GKG = 1.5
}

@kotlinx.serialization.Serializable
data class MealShare(val id: String, val name: String, val time: String, val protein: Double, val carbsTraining: Double, val carbsRest: Double, val fat: Double)
data class Meal(val id: String, val name: String, val time: String, val macros: Macros)

object Meals {
    /** The Meal Timing sheet, on the fixed 18:00 schedule. */
    val DEFAULT: List<MealShare> = listOf(
        MealShare("breakfast", "Breakfast", "07:00", .18, .20, .20, .25),
        MealShare("lunch", "Lunch", "12:30", .20, .22, .25, .25),
        MealShare("pre", "Pre-training", "15:30", .10, .20, .10, .05),
        MealShare("post", "Straight after: shake + banana", "19:15", .14, .13, .0, .0),
        MealShare("dinner", "Dinner", "20:00", .20, .20, .40, .30),
        MealShare("bed", "Pre-bed", "22:00", .18, .05, .05, .15),
    )
    const val BALANCE_MEAL = "dinner"

    /** Each meal rounded half-up; the rounding difference lands on dinner so meals sum to the day. */
    fun plan(day: Macros, rest: Boolean, shares: List<MealShare> = DEFAULT): List<Meal> {
        val raw = shares.map { s ->
            Macros(
                roundHalfUp(day.protein * s.protein),
                roundHalfUp(day.carbs * if (rest) s.carbsRest else s.carbsTraining),
                roundHalfUp(day.fat * s.fat),
            )
        }
        val sum = raw.reduce { a, b -> a + b }
        val diff = Macros(day.protein - sum.protein, day.carbs - sum.carbs, day.fat - sum.fat)
        return shares.mapIndexed { i, s ->
            val m = if (s.id == BALANCE_MEAL) raw[i] + diff else raw[i]
            Meal(s.id, s.name, s.time, m)
        }
    }

    /** Pre-training carbs in g/kg, one decimal. */
    fun preCarbsGkg(meals: List<Meal>, bw: Double): Double {
        val pre = meals.first { it.id == "pre" }.macros.carbs
        return round(pre / bw * 10) / 10
    }
}
