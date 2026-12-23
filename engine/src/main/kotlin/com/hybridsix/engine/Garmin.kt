package com.hybridsix.engine

import kotlin.math.*

/** One recorded activity from a Garmin export. Distance in km, duration in seconds, times in UTC epoch seconds. */
data class Lap(val distanceKm: Double, val seconds: Int, val avgHr: Int?) { val paceSecPerKm: Int? get() = if (distanceKm > 0.05) (seconds / distanceKm).roundToInt() else null }

data class Activity(val startUtc: Long, val sport: String, val distanceKm: Double, val seconds: Int, val avgHr: Int?, val title: String = "", val laps: List<Lap> = emptyList(), val calories: Int? = null, val maxHr: Int? = null) {
    val paceSecPerKm: Int? get() = if (distanceKm > 0.3) (seconds / distanceKm).roundToInt() else null
    val isRun get() = sport.lowercase().contains("run")
    /** What the watch recorded, in the shape the session keeps and the share card shows. */
    fun watch() = Watch(seconds, avgHr, maxHr, calories, sport, distanceKm)
}

/** The watch's record of a session — duration, heart rate, calories — stored on the day as "sec|hr|maxHr|kcal|sport|km". */
data class Watch(val sec: Int, val hr: Int?, val maxHr: Int?, val kcal: Int?, val sport: String, val km: Double) {
    val minutes get() = (sec / 60.0).roundToInt()
    fun encode() = listOf(sec, hr ?: "", maxHr ?: "", kcal ?: "", sport.replace("|", "/"), if (km > 0.05) "%.2f".format(java.util.Locale.US, km) else "").joinToString("|")
    companion object {
        fun parse(s: String): Watch? { if (s.isBlank()) return null; val p = s.split("|"); val sec = p.getOrNull(0)?.toIntOrNull() ?: return null
            return Watch(sec, p.getOrNull(1)?.toIntOrNull(), p.getOrNull(2)?.toIntOrNull(), p.getOrNull(3)?.toIntOrNull(), p.getOrNull(4) ?: "", p.getOrNull(5)?.toDoubleOrNull() ?: 0.0) }
    }
}

/** FIT sport (and strength sub-sport) codes as words. */
fun fitSportName(sport: Int, sub: Int): String = when {
    sport == 10 && sub == 20 -> "strength"
    sport == 10 && sub == 26 -> "cardio"
    sport == 10 -> "training"
    else -> when (sport) { 1 -> "running"; 2 -> "cycling"; 4 -> "gym cardio"; 5 -> "swimming"; 11 -> "walking"; 15 -> "rowing"; 17 -> "hiking"; 62 -> "hiit"; else -> "sport $sport" }
}

/**
 * Reads Garmin exports: .FIT (the watch's own file, also what Garmin Connect's "Export original" gives), .TCX, .GPX,
 * and the Activities.csv list from Garmin Connect. Returns every activity found, runs or not; callers filter.
 */
object Garmin {
    private const val FIT_EPOCH = 631065600L  // 1989-12-31T00:00:00Z

    fun parse(name: String, bytes: ByteArray): List<Activity> {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".fit") || isFit(bytes) -> fit(bytes)
            lower.endsWith(".tcx") -> tcx(String(bytes))
            lower.endsWith(".gpx") -> gpx(String(bytes))
            lower.endsWith(".csv") -> csv(String(bytes))
            else -> { val s = String(bytes); if (s.contains("<TrainingCenterDatabase")) tcx(s) else if (s.contains("<gpx")) gpx(s) else if (s.contains("Activity Type")) csv(s) else emptyList() }
        }
    }

    fun isFit(b: ByteArray) = b.size > 12 && String(b, 8, 4) == ".FIT"

    /** Minimal FIT decoder: walks definition/data records and keeps session messages (global 18). */
    fun fit(b: ByteArray): List<Activity> {
        if (!isFit(b)) return emptyList()
        val headerSize = b[0].toInt() and 0xFF
        val dataSize = u32(b, 4, true).toInt()
        var p = headerSize; val end = min(b.size, headerSize + dataSize)
        data class Field(val num: Int, val size: Int, val base: Int)
        data class Def(val little: Boolean, val global: Int, val fields: List<Field>, val devBytes: Int)
        val defs = HashMap<Int, Def>(); val out = ArrayList<Activity>(); val laps = ArrayList<Lap>()
        while (p < end) {
            val h = b[p].toInt() and 0xFF; p++
            val compressed = h and 0x80 != 0
            val local = if (compressed) (h shr 5) and 0x3 else h and 0xF
            if (!compressed && h and 0x40 != 0) {
                val little = b[p + 1].toInt() == 0; val global = u16(b, p + 2, little); val n = b[p + 4].toInt() and 0xFF; p += 5
                val fields = (0 until n).map { val f = Field(b[p].toInt() and 0xFF, b[p + 1].toInt() and 0xFF, b[p + 2].toInt() and 0xFF); p += 3; f }
                var dev = 0
                if (h and 0x20 != 0) { val dn = b[p].toInt() and 0xFF; p++; repeat(dn) { dev += b[p + 1].toInt() and 0xFF; p += 3 } }
                defs[local] = Def(little, global, fields, dev)
            } else {
                val d = defs[local] ?: return out
                var ts: Long? = null; var dist: Double? = null; var secs: Int? = null; var hr: Int? = null; var sport = 0; var sub = 0; var kcal: Int? = null; var maxHr: Int? = null
                for (f in d.fields) {
                    if (d.global == 18 || d.global == 19) when (f.num) {
                        253 -> ts = u32(b, p, d.little)
                        7 -> secs = (u32(b, p, d.little) / 1000.0).roundToInt()
                        9 -> dist = u32(b, p, d.little) / 100000.0
                        16 -> hr = (b[p].toInt() and 0xFF).takeIf { it in 1..254 }
                        5 -> sport = b[p].toInt() and 0xFF
                        6 -> sub = b[p].toInt() and 0xFF
                        11 -> kcal = u16(b, p, d.little).takeIf { it in 1..65534 }
                        17 -> maxHr = (b[p].toInt() and 0xFF).takeIf { it in 1..254 }
                    }
                    p += f.size
                }
                p += d.devBytes
                if (d.global == 19 && dist != null && secs != null) laps += Lap(dist, secs, hr)
                if (d.global == 18 && dist != null && secs != null) { out += Activity((ts ?: 0L) + FIT_EPOCH - secs, fitSportName(sport, sub), dist, secs, hr, laps = laps.toList(), calories = kcal, maxHr = maxHr); laps.clear() }
            }
        }
        return out
    }
    private fun u16(b: ByteArray, p: Int, little: Boolean): Int { val a = b[p].toInt() and 0xFF; val c = b[p + 1].toInt() and 0xFF; return if (little) a or (c shl 8) else (a shl 8) or c }
    private fun u32(b: ByteArray, p: Int, little: Boolean): Long { var v = 0L; for (i in 0 until 4) { val x = (b[p + (if (little) i else 3 - i)].toLong() and 0xFF); v = v or (x shl (8 * i)) }; return v }

    fun tcx(s: String): List<Activity> = Regex("<Activity Sport=\"([^\"]*)\">(.*?)</Activity>", RegexOption.DOT_MATCHES_ALL).findAll(s).map { m ->
        val body = m.groupValues[2]
        val start = Regex("<Id>([^<]+)</Id>").find(body)?.groupValues?.get(1)?.let { isoToEpoch(it) } ?: 0L
        val secs = Regex("<TotalTimeSeconds>([\\d.]+)").findAll(body).sumOf { it.groupValues[1].toDouble() }.roundToInt()
        val dist = Regex("<DistanceMeters>([\\d.]+)</DistanceMeters>\\s*(?:<MaximumSpeed>|<Calories>)").findAll(body).sumOf { it.groupValues[1].toDouble() } / 1000.0
        val hrs = Regex("<AverageHeartRateBpm>\\s*<Value>(\\d+)").findAll(body).map { it.groupValues[1].toInt() }.toList()
        val laps = Regex("<Lap [^>]*>(.*?)</Lap>", RegexOption.DOT_MATCHES_ALL).findAll(body).map { l -> val lb = l.groupValues[1]; Lap((Regex("<DistanceMeters>([\\d.]+)").find(lb)?.groupValues?.get(1)?.toDouble() ?: 0.0) / 1000.0, (Regex("<TotalTimeSeconds>([\\d.]+)").find(lb)?.groupValues?.get(1)?.toDouble() ?: 0.0).roundToInt(), Regex("<AverageHeartRateBpm>\\s*<Value>(\\d+)").find(lb)?.groupValues?.get(1)?.toInt()) }.toList()
        val kcal = Regex("<Calories>(\\d+)").findAll(body).sumOf { it.groupValues[1].toInt() }.takeIf { it > 0 }
        val maxHr = Regex("<MaximumHeartRateBpm>\\s*<Value>(\\d+)").findAll(body).map { it.groupValues[1].toInt() }.maxOrNull()
        Activity(start, m.groupValues[1], dist, secs, hrs.takeIf { it.isNotEmpty() }?.average()?.roundToInt(), laps = laps, calories = kcal, maxHr = maxHr)
    }.toList()

    fun gpx(s: String): List<Activity> {
        val pts = Regex("<trkpt lat=\"([-\\d.]+)\" lon=\"([-\\d.]+)\">(.*?)</trkpt>", RegexOption.DOT_MATCHES_ALL).findAll(s).map { m ->
            val t = Regex("<time>([^<]+)</time>").find(m.groupValues[3])?.groupValues?.get(1)?.let { isoToEpoch(it) } ?: 0L
            val hr = Regex("<(?:\\w+:)?hr>(\\d+)").find(m.groupValues[3])?.groupValues?.get(1)?.toInt()
            Triple(m.groupValues[1].toDouble() to m.groupValues[2].toDouble(), t, hr)
        }.toList()
        if (pts.size < 2) return emptyList()
        var dist = 0.0
        for (i in 1 until pts.size) dist += haversine(pts[i - 1].first.first, pts[i - 1].first.second, pts[i].first.first, pts[i].first.second)
        val hrs = pts.mapNotNull { it.third }
        val sport = Regex("<type>([^<]+)</type>").find(s)?.groupValues?.get(1) ?: "running"
        return listOf(Activity(pts.first().second, sport, dist, (pts.last().second - pts.first().second).toInt(), hrs.takeIf { it.isNotEmpty() }?.average()?.roundToInt()))
    }

    /** Garmin Connect → Activities → Export CSV. Header names vary by locale; we match the English ones. */
    fun csv(s: String): List<Activity> {
        val lines = s.lines().filter { it.isNotBlank() }; if (lines.size < 2) return emptyList()
        val head = splitCsv(lines[0]).map { it.trim().lowercase() }
        fun col(vararg names: String) = names.map { head.indexOf(it) }.firstOrNull { it >= 0 } ?: -1
        val cType = col("activity type"); val cDate = col("date"); val cTitle = col("title"); val cDist = col("distance"); val cTime = col("time", "elapsed time", "moving time"); val cHr = col("avg hr"); val cMax = col("max hr"); val cCal = col("calories")
        if (cType < 0 || cDate < 0) return emptyList()
        return lines.drop(1).mapNotNull { l ->
            val c = splitCsv(l); if (c.size <= max(cType, cDate)) return@mapNotNull null
            val dist = c.getOrNull(cDist)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
            val secs = c.getOrNull(cTime)?.let { Running.parseTime(it) } ?: 0
            val hr = c.getOrNull(cHr)?.trim()?.toIntOrNull()?.takeIf { it > 0 }
            Activity(localToEpoch(c[cDate]), c[cType], dist, secs, hr, c.getOrNull(cTitle) ?: "", calories = c.getOrNull(cCal)?.replace(",", "")?.trim()?.toDoubleOrNull()?.roundToInt()?.takeIf { it > 0 }, maxHr = c.getOrNull(cMax)?.trim()?.toIntOrNull()?.takeIf { it > 0 })
        }
    }
    private fun splitCsv(l: String): List<String> { val out = ArrayList<String>(); val sb = StringBuilder(); var q = false; for (ch in l) { when { ch == '"' -> q = !q; ch == ',' && !q -> { out += sb.toString(); sb.clear() }; else -> sb.append(ch) } }; out += sb.toString(); return out }

    private fun haversine(a1: Double, o1: Double, a2: Double, o2: Double): Double { val r = 6371.0; val dA = Math.toRadians(a2 - a1); val dO = Math.toRadians(o2 - o1); val h = sin(dA / 2).pow(2) + cos(Math.toRadians(a1)) * cos(Math.toRadians(a2)) * sin(dO / 2).pow(2); return 2 * r * asin(sqrt(h)) }
    /** "2026-12-21T07:05:00.000Z" or with an offset → epoch seconds. */
    fun isoToEpoch(s: String): Long = try { java.time.OffsetDateTime.parse(s.trim()).toEpochSecond() } catch (e: Exception) { try { java.time.LocalDateTime.parse(s.trim().removeSuffix("Z")).toEpochSecond(java.time.ZoneOffset.UTC) } catch (e: Exception) { 0L } }
    /** "2026-12-21 07:05:00" (local, as Garmin's CSV writes it) → epoch seconds treated as UTC; only the date matters to us. */
    fun localToEpoch(s: String): Long = try { java.time.LocalDateTime.parse(s.trim().replace(' ', 'T')).toEpochSecond(java.time.ZoneOffset.UTC) } catch (e: Exception) { isoToEpoch(s) }

    /** How a run is written into the session log: minutes for easy runs, m:ss total for the rest. */
    fun runA(a: Activity, timed: Boolean): String = if (timed) (a.seconds / 60.0).let { if (it % 1.0 < 0.05) "%.0f".format(it) else "%.1f".format(it) } else Running.formatTime(a.seconds)

    /** A calendar (.ics) of the week's planned runs at the training time, with the targets in the description. */
    fun ics(events: List<IcsEvent>): String {
        val sb = StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//The Lab//EN\r\n")
        events.forEach { e ->
            sb.append("BEGIN:VEVENT\r\nUID:${e.uid}@thewolf\r\nDTSTART:${e.startLocal}\r\nDURATION:PT${e.minutes}M\r\nSUMMARY:${esc(e.title)}\r\nDESCRIPTION:${esc(e.description)}\r\nEND:VEVENT\r\n")
        }
        return sb.append("END:VCALENDAR\r\n").toString()
    }
    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")
}
/** startLocal as yyyyMMdd'T'HHmmss (floating local time). */
data class IcsEvent(val uid: String, val startLocal: String, val minutes: Int, val title: String, val description: String)


/** Scores an interval session rep by rep against a pace band, from the watch's laps. */
object Intervals {
    data class Rep(val n: Int, val distanceKm: Double, val seconds: Int, val paceSecPerKm: Int, val verdict: String)   // "on", "fast", "slow"
    data class Report(val reps: List<Rep>, val on: Int, val summary: String)

    /**
     * Work reps are laps between 0.6× and 1.4× the rep distance (recovery jogs and warm-up are shorter or slower). A rep is
     * "on" inside the band ±3 s, "fast" below it, "slow" above. Null when the file has no usable laps.
     */
    fun score(laps: List<Lap>, repKm: Double?, band: IntRange, repSec: Int? = null): Report? {
        val work = laps.filter { l -> (if (repKm != null) l.distanceKm in repKm * 0.6..repKm * 1.4 else if (repSec != null) l.seconds in (repSec * 0.6).toInt()..(repSec * 1.4).toInt() else l.distanceKm in 0.3..2.5) && l.paceSecPerKm != null && l.paceSecPerKm!! < band.last + 90 }
        if (work.size < 2) return null
        val reps = work.mapIndexed { i, l -> val p = l.paceSecPerKm!!; Rep(i + 1, l.distanceKm, l.seconds, p, if (p < band.first - 3) "fast" else if (p > band.last + 3) "slow" else "on") }
        val on = reps.count { it.verdict == "on" }
        val fast = reps.count { it.verdict == "fast" }; val slow = reps.count { it.verdict == "slow" }
        val summary = when {
            on == reps.size -> "All ${reps.size} reps on target."
            fast > 0 && slow > 0 && reps.first().verdict == "fast" -> "Rep 1 too fast, then faded — start on the slow side of the band."
            slow >= reps.size / 2 -> "$slow of ${reps.size} reps slow — the target may be a touch ambitious this week, or fatigue."
            fast >= reps.size / 2 -> "$fast of ${reps.size} reps fast and held — the 5 k time is probably out of date; retest."
            else -> "$on of ${reps.size} on target."
        }
        return Report(reps, on, summary)
    }
}

/** Race predictions from a recent time (Riegel, exponent 1.06) and sleep debt. */
object Predict {
    data class Race(val name: String, val km: Double, val seconds: Int)
    fun riegel(seconds: Int, fromKm: Double, toKm: Double): Int = (seconds * Math.pow(toKm / fromKm, 1.06)).roundToInt()
    fun races(fiveKSeconds: Int): List<Race> = listOf("5 km" to 5.0, "10 km" to 10.0, "Half" to 21.0975, "Marathon" to 42.195).map { (n, km) -> Race(n, km, riegel(fiveKSeconds, 5.0, km)) }
    /** Hours short of the target over the window, e.g. 7 nights × 7.5 h. Positive = in debt. */
    fun sleepDebt(avgHours: Double, nights: Int, targetHours: Double = 7.5): Double = (targetHours - avgHours) * nights
}
