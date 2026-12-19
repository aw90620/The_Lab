package com.hybridsix.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class EngineTest {
    @Test fun roundsHalfUpLikeExcel() {
        assertEquals(209, Engine.roundHalfUp(95 * 2.2))   // 209.0
        assertEquals(76, Engine.roundHalfUp(95 * 0.8))    // 76.0
        assertEquals(3, Engine.roundHalfUp(2.5))
    }
    @Test fun kcalFormula() {
        assertEquals(3612, Engine.kcal(209, 523, 76))
    }
}
