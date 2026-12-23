package com.hybridsix.engine

/** Race budget from a goal finish time. Runs ~50% of the clock, stations ~42%, roxzone ~8% — typical splits for 1:15–1:45 finishers. */
object Hyrox {
    data class Targets(val goalMin: Int, val runPaceSec: Int, val stationSec: Int, val roxzoneSec: Int, val ergSplit500: Int)
    val STATIONS = listOf("SkiErg 1000 m", "Sled push 50 m", "Sled pull 50 m", "Burpee broad jump 80 m", "Row 1000 m", "Farmers carry 200 m", "Sandbag lunge 100 m", "Wall balls 100")
    val OPEN_LOADS = listOf("—", "152 kg", "103 kg", "—", "—", "2 × 24 kg", "20 kg", "6 kg · 3 m")
    fun targets(goalMin: Int): Targets {
        val g = goalMin * 60.0
        val run = g * 0.50 / 8; val st = g * 0.42 / 8
        return Targets(goalMin, run.toInt(), st.toInt(), (g * 0.08).toInt(), (st / 2).toInt())
    }
    /** Projected finish from logged splits (seconds), missing ones filled from the budget. */
    fun predict(goalMin: Int, runs: List<Int?>, stations: List<Int?>, roxzone: Int?): Int {
        val t = targets(goalMin)
        return runs.sumOf { it ?: t.runPaceSec } + stations.sumOf { it ?: t.stationSec } + (roxzone ?: t.roxzoneSec)
    }
}
