package com.hybridsix.engine

/**
 * Imports lifting history from other apps' CSV exports (Hevy, Strong). Sets are grouped by workout date and mapped
 * onto the current plan's lift ids by name, so PRs and relative strength carry over; everything else becomes a
 * custom exercise. Imported sessions are stored under cycle 0 so they sort before the plan's own weeks.
 */
object LogImport {
    data class Row(val date: String, val exercise: String, val setIndex: Int, val kg: Double?, val reps: Int?, val seconds: Int?, val warmup: Boolean)
    data class Result(val source: String, val rows: List<Row>, val workouts: Int)

    private fun csv(text: String): List<List<String>> {
        val out = ArrayList<List<String>>(); var row = ArrayList<String>(); val cell = StringBuilder(); var q = false; var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                q && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> q = !q
                !q && c == ',' -> { row.add(cell.toString()); cell.setLength(0) }
                !q && (c == '\n' || c == '\r') -> { if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++; row.add(cell.toString()); cell.setLength(0); if (row.any { it.isNotBlank() }) out.add(row); row = ArrayList() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); if (row.any { it.isNotBlank() }) out.add(row) }
        return out
    }

    /** Hevy: title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe
     *  Strong: Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE (weight in the app's unit; "Weight Unit" column in newer exports). */
    fun parse(text: String): Result? {
        val rows = csv(text); if (rows.size < 2) return null
        val head = rows[0].map { it.trim().lowercase().replace("\"", "") }
        fun col(vararg names: String) = names.map { head.indexOf(it) }.firstOrNull { it >= 0 }
        val out = ArrayList<Row>()
        if (col("exercise_title") != null && col("start_time") != null) {
            val cDate = col("start_time")!!; val cEx = col("exercise_title")!!; val cIdx = col("set_index"); val cType = col("set_type"); val cKg = col("weight_kg"); val cReps = col("reps"); val cSec = col("duration_seconds")
            rows.drop(1).forEach { r ->
                fun g(c: Int?) = c?.let { r.getOrNull(it)?.trim() } ?: ""
                val date = hevyDate(g(cDate)) ?: return@forEach
                out += Row(date, g(cEx), g(cIdx).toIntOrNull() ?: 0, g(cKg).toDoubleOrNull(), g(cReps).toDoubleOrNull()?.toInt(), g(cSec).toDoubleOrNull()?.toInt(), g(cType).equals("warmup", true))
            }
            return Result("Hevy", out, out.map { it.date }.distinct().size)
        }
        if (col("exercise name") != null && col("date") != null) {
            val cDate = col("date")!!; val cEx = col("exercise name")!!; val cIdx = col("set order"); val cW = col("weight"); val cUnit = col("weight unit"); val cReps = col("reps"); val cSec = col("seconds")
            rows.drop(1).forEach { r ->
                fun g(c: Int?) = c?.let { r.getOrNull(it)?.trim() } ?: ""
                val date = g(cDate).take(10).replace('/', '-').let { if (Regex("""\d{4}-\d{2}-\d{2}""").matches(it)) it else null } ?: return@forEach
                val idx = g(cIdx); if (idx.equals("Rest Timer", true) || idx.equals("Note", true)) return@forEach
                var w = g(cW).toDoubleOrNull(); if (w != null && g(cUnit).equals("lbs", true)) w = Math.round(w / 2.2046 * 4) / 4.0
                out += Row(date, g(cEx), (idx.toIntOrNull() ?: 1) - 1, w, g(cReps).toDoubleOrNull()?.toInt(), g(cSec).toDoubleOrNull()?.toInt(), idx.startsWith("W", true))
            }
            return Result("Strong", out, out.map { it.date }.distinct().size)
        }
        return null
    }
    private fun hevyDate(s: String): String? {
        Regex("""^(\d{4})-(\d{2})-(\d{2})""").find(s)?.let { return it.value }
        // "12 Dec 2026, 18:02"
        val m = Regex("""^(\d{1,2}) (\w{3}) (\d{4})""").find(s) ?: return null
        val mon = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec").indexOf(m.groupValues[2].lowercase()) + 1
        if (mon == 0) return null
        return "%s-%02d-%02d".format(m.groupValues[3], mon, m.groupValues[1].toInt())
    }

    /** The plan lift id a foreign exercise name belongs to, or null. */
    fun mapLift(name: String, lifts: List<LiftDef>): String? {
        val n = name.lowercase().replace(Regex("""\(.*?\)"""), "").replace(Regex("[^a-z ]"), " ").trim()
        val has = { vararg w: String -> w.all { n.contains(it) } }
        val none = { vararg w: String -> w.none { n.contains(it) } }
        val id = when {
            has("squat") && none("front", "goblet", "split", "bulgarian", "hack", "box", "sumo", "pistol", "overhead", "zercher", "jump", "wall") -> "sq"
            has("front", "squat") -> "fsq"
            has("bench") && none("incline", "decline", "close", "dumbbell", "pause", "paused", "fly", "row") -> "bp"
            has("deadlift") && none("romanian", "stiff", "rdl", "sumo", "trap", "hex", "single", "deficit") -> "dl"
            has("trap", "deadlift") || has("hex", "deadlift") -> "tbdl"
            (has("overhead", "press") || has("shoulder", "press") || has("military") || has("strict", "press")) && none("dumbbell", "push", "arnold", "seated", "machine") -> "ohp"
            has("push", "press") -> "pp"
            has("power", "clean") || has("hang", "clean") -> "pc"
            has("clean") && has("press") -> "cp"
            (has("pull", "up") || has("chin", "up")) && none("assisted", "lat") -> "pu"
            else -> null
        }
        return id?.takeIf { lid -> lifts.any { it.id == lid } }
    }
    fun slug(name: String) = "imp:" + name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
}
