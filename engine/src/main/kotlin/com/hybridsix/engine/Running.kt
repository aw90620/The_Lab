package com.hybridsix.engine

object Running {
    /** "m:ss" or "h:mm:ss" → seconds, or null. */
    fun parseTime(s: String): Int? {
        val parts = s.trim().split(":")
        if (parts.isEmpty() || parts.any { it.isBlank() }) return null
        var t = 0
        for (p in parts) { val n = p.toIntOrNull() ?: return null; t = t * 60 + n }
        return t
    }

    fun formatTime(sec: Int): String {
        val h = sec / 3600; val m = sec % 3600 / 60; val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun pacePerKm(fiveKmSeconds: Int): Int = fiveKmSeconds / 5

    /** Suggested hard-rep pace, s/km, moving in equal steps from current (week 1) to goal (week 6). Week is 1-based. */
    fun weekPace(currentFiveKm: Int, goalFiveKm: Int, week: Int): Int {
        val base = currentFiveKm / 5.0; val goal = goalFiveKm / 5.0
        val f = (week - 1) / 5.0
        return roundHalfUp(base - (base - goal) * f)
    }

    /** Zone 2 = 68.5–79% of max HR. */
    /** How long a cardio replacement (Stairmaster, bike…) should take to stand in for a run session: the session's own time, or reps × work + rests plus warm-up/cool-down. 30–60 min, to the nearest 5. */
    fun swapMinutes(session: String): Int {
        val m = Regex("(\\d+)\\s*[×x]\\s*(\\d+(?:\\.\\d+)?)\\s*(km|m|min|s)\\b").find(session)
        val total = if (m != null) {
            val reps = m.groupValues[1].toInt(); val n = m.groupValues[2].toDouble()
            val work = when (m.groupValues[3]) { "km" -> n * 5.5 * 60; "m" -> n / 1000 * 5.5 * 60; "min" -> n * 60; else -> n }
            val rest = Regex("(\\d+)\\s*(min|s)\\s*(rest|jog|walk|easy)").find(session)?.let { r -> r.groupValues[1].toDouble() * (if (r.groupValues[2] == "min") 60 else 1) } ?: 90.0
            15 * 60 + reps * (work + rest)
        } else Regex("(\\d+)\\s*(?:–\\s*(\\d+)\\s*)?min").find(session)?.let { r -> r.groupValues[1].toDouble() * 60 } ?: (35 * 60.0)
        return (kotlin.math.round(total / 60 / 5).toInt() * 5).coerceIn(30, 60)
    }

    fun zone2(maxHr: Int): IntRange = roundHalfUp(maxHr * 0.685)..roundHalfUp(maxHr * 0.79)

    /** Hard reps = 90–95% of max HR. */
    fun hardReps(maxHr: Int): IntRange = roundHalfUp(maxHr * 0.90)..roundHalfUp(maxHr * 0.95)

    /** Tanaka: 208 − 0.7 × age, used only when max HR is blank. */
    fun estimateMaxHr(age: Int): Int = roundHalfUp(208 - 0.7 * age)

    /** Weeks 1–2 → 0, 3–4 → 1, 5–6 → 2. */
    fun progressionGroup(week: Int): Int = (week - 1) / 2

    val ZONE2 = listOf("45–60 min", "50–60 min", "60 min")
    val VO2MAX = listOf("6 × 3 min hard, 2 min jog", "7 × 3 min hard, 90 s jog", "5 × 4 min hard, 2 min jog")
    val INTERVALS = listOf("10 × 400 m, 90 s rest", "12 × 400 m, 75 s rest", "8 × 800 m, 2 min rest")

    /** Pace bands from the latest 5 km time (s/km) and max HR, as in Plan v5's Running sheet. */
    data class Bands(val easyPace: IntRange, val easyHrMax: Int, val thresholdPace: IntRange, val thresholdHr: IntRange, val racePace: Int, val intervalPace: IntRange, val intervalHr: IntRange)
    fun bands(fiveKmSeconds: Int, maxHr: Int): Bands {
        val p = fiveKmSeconds / 5
        return Bands(
            easyPace = (p + 80)..(p + 110), easyHrMax = roundHalfUp(maxHr * 0.77),
            thresholdPace = (p + 15)..(p + 22), thresholdHr = roundHalfUp(maxHr * 0.85)..roundHalfUp(maxHr * 0.91),
            racePace = p, intervalPace = (p - 10)..(p - 5), intervalHr = roundHalfUp(maxHr * 0.90)..roundHalfUp(maxHr * 0.95),
        )
    }
    fun paceRange(r: IntRange) = formatTime(r.first) + "–" + formatTime(r.last) + "/km"

    data class TimeTrial(val savedSeconds: Int, val improvementPct: Double)
    fun timeTrial(week1: Int, week6: Int) = TimeTrial(week1 - week6, (week1 - week6).toDouble() / week1 * 100)
}
