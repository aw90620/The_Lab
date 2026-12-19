package com.hybridsix.engine

import kotlin.math.floor

/** Pure calculation module. Phase 0 holds only the shared rounding rule; Phase 1 adds every rule in BUILD_PLAN.md. */
object Engine {
    /** Half-up rounding, as Excel's ROUND. */
    fun roundHalfUp(x: Double): Int = floor(x + 0.5).toInt()

    /** kcal = 4 × (protein + carbs) + 9 × fat */
    fun kcal(protein: Int, carbs: Int, fat: Int): Int = 4 * (protein + carbs) + 9 * fat
}
