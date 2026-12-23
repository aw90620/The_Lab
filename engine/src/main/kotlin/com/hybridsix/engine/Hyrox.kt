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
    /** Simulation splits as logged: 8 runs, 8 stations, roxzone; null = not logged. [n] is how many of each the sim has (4 for a half). */
    @kotlinx.serialization.Serializable
    data class Sim(val runs: List<Int?> = List(8) { null }, val st: List<Int?> = List(8) { null }, val rox: Int? = null, val brick: List<List<Int>> = emptyList()) {
        fun total(n: Int = 8) = runs.take(n).sumOf { it ?: 0 } + st.take(n).sumOf { it ?: 0 } + (rox ?: 0)
        fun logged(n: Int = 8) = runs.take(n).count { it != null } + st.take(n).count { it != null }
        companion object {
            private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
            fun parse(s: String): Sim = if (s.isBlank()) Sim() else runCatching { json.decodeFromString(serializer(), s) }.getOrDefault(Sim())
        }
        fun encode(): String = json.encodeToString(serializer(), this)
    }
    /** True when this day's run text is a race simulation; n = stations in it (4 for a half, 8 for the full). */
    fun simCount(runText: String): Int? = when { runText.startsWith("HALF SIM") -> 4; runText.startsWith("FULL SIM") -> 8; else -> null }
    /** Brick day text: "5 rounds × (station + 800 m)" → rounds and metres. */
    fun brick(condText: String): Pair<Int, Int>? = Regex("""(\d+) rounds × \(station \+ (\d+) m\)""").find(condText)?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
    /** Where the time goes vs the budget: (label, seconds over budget), worst first. Only logged splits count. */
    fun gains(goalMin: Int, sim: Sim, n: Int = 8): List<Pair<String, Int>> {
        val t = targets(goalMin)
        val out = ArrayList<Pair<String, Int>>()
        sim.runs.take(n).forEachIndexed { i, v -> if (v != null) out += "Run ${i + 1}" to (v - t.runPaceSec) }
        sim.st.take(n).forEachIndexed { i, v -> if (v != null) out += STATIONS[i] to (v - t.stationSec) }
        sim.rox?.let { out += "Roxzone" to (it - t.roxzoneSec) }
        return out.sortedByDescending { it.second }
    }
    /** Run splits from watch laps: the laps that are about a kilometre, in order. */
    fun runsFromLaps(laps: List<Lap>, n: Int = 8): List<Int?> {
        val km = laps.filter { it.distanceKm in 0.85..1.15 }.map { it.seconds }.take(n)
        return List(8) { i -> if (i < km.size) km[i] else null }
    }
    /** Projected finish from logged splits (seconds), missing ones filled from the budget. */
    fun predict(goalMin: Int, runs: List<Int?>, stations: List<Int?>, roxzone: Int?, n: Int = 8): Int {
        val t = targets(goalMin)
        return runs.take(n).sumOf { it ?: t.runPaceSec } + stations.take(n).sumOf { it ?: t.stationSec } + (roxzone ?: t.roxzoneSec)
    }
    /** A half sim projected to the full race: double what's there, roxzone included. */
    fun predictSim(goalMin: Int, sim: Sim, n: Int): Int = if (n >= 8) predict(goalMin, sim.runs, sim.st, sim.rox) else predict(goalMin, sim.runs, sim.st, sim.rox?.let { it / 2 }, n) * 2
}
