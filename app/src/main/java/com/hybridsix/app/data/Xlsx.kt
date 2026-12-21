package com.hybridsix.app.data

import com.hybridsix.app.ui.absWeek
import com.hybridsix.app.ui.d
import com.hybridsix.app.ui.i
import com.hybridsix.app.ui.total
import com.hybridsix.engine.*
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Minimal .xlsx writer: inline strings and numbers, bold grey header row, frozen first row. Same sheets as the HTML log's export. */
object Xlsx {
    class Sheet(val name: String, val rows: List<List<Any?>>, val widths: List<Int>)

    private fun esc(s: String) = buildString {
        s.forEach { c ->
            when (c) {
                '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;")
                else -> if (c.code >= 0x20 || c == '\n' || c == '\t') append(c)
            }
        }
    }
    private fun col(i: Int): String { var n = i + 1; val sb = StringBuilder(); while (n > 0) { val m = (n - 1) % 26; sb.insert(0, ('A' + m)); n = (n - 1) / 26 }; return sb.toString() }

    private fun sheetXml(s: Sheet): String {
        val x = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols>")
        s.widths.forEachIndexed { i, w -> x.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>") }
        x.append("</cols><sheetData>")
        s.rows.forEachIndexed { ri, r ->
            x.append("<row r=\"${ri + 1}\">")
            r.forEachIndexed { ci, v ->
                if (v == null || v == "") return@forEachIndexed
                val ref = col(ci) + (ri + 1); val st = if (ri == 0) " s=\"1\"" else ""
                if (v is Number) x.append("<c r=\"$ref\"$st><v>$v</v></c>")
                else x.append("<c r=\"$ref\"$st t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(v.toString())}</t></is></c>")
            }
            x.append("</row>")
        }
        return x.append("</sheetData></worksheet>").toString()
    }

    fun write(sheets: List<Sheet>, out: OutputStream) {
        val ns = "xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
        ZipOutputStream(out).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray()); z.closeEntry() }
            val ct = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
            sheets.indices.forEach { ct.append("<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>") }
            put("[Content_Types].xml", ct.append("</Types>").toString())
            put("_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            val wb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><workbook $ns xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>")
            val rl = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
            sheets.forEachIndexed { i, s ->
                wb.append("<sheet name=\"${esc(s.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>")
                rl.append("<Relationship Id=\"rId${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${i + 1}.xml\"/>")
            }
            rl.append("<Relationship Id=\"rId${sheets.size + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            put("xl/workbook.xml", wb.append("</sheets></workbook>").toString())
            put("xl/_rels/workbook.xml.rels", rl.toString())
            put("xl/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><styleSheet $ns><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE3E6E2\"/></patternFill></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/></cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s)) }
        }
    }

    private fun num(s: String): Any = s.trim().replace(',', '.').toDoubleOrNull()?.let { if (it % 1.0 == 0.0) it.toInt() else it } ?: s
    private fun join(vararg a: String) = a.filter { it.isNotBlank() }.joinToString(" | ")

    /** Build every sheet from the current cycle's logs. */
    suspend fun build(dao: LogDao, s: Settings): List<Sheet> {
        val c = s.cycle; val plan = s.plan; val pid = plan.id
        val sets = dao.allSetsOnce().filter { it.cycle == c && it.plan == pid && !it.isWarmup }; val sessions = dao.allSessionsOnce().filter { it.cycle == c && it.plan == pid }
        val ticks = dao.allRecoveryOnce().filter { it.cycle == c && it.plan == pid }; val checks = dao.allCheckInsOnce().filter { it.plan == pid }
        val tt = dao.allTimeTrialsOnce().firstOrNull { it.cycle == c && it.plan == pid }; val entries = dao.allEntriesOnce()
        val cfgs = s.liftConfigs; val out = mutableListOf<Sheet>()
        val names = Weekday.values().take(6).associateWith { d -> val dd = plan.day(d); d.name.lowercase().replaceFirstChar { it.uppercase() } + "_" + dd.title.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_') }
        names.forEach { (day, sheetName) ->
            val def = plan.day(day)
            val hd = mutableListOf<Any?>("Exercise", "Sets x Reps", "Notes"); (1..6).forEach { hd += "W$it Weight (kg)"; hd += "W$it Reps" }
            val rows = mutableListOf<List<Any?>>(hd)
            def.exercises.forEach { e ->
                val r0 = Plans.resolve(plan, e, 1, cfgs)
                val scheme = if (e.lift == null) "${e.sets}x${e.reps}" else if (e.setsReps != null) "${e.setsReps!![0]}x${e.setsReps!![1]}" else schemeStr(plan.lift(e.lift!!))
                val r = mutableListOf<Any?>(r0.name, scheme, e.note)
                (1..6).forEach { w ->
                    val ss = sets.filter { it.week == w && it.day == day.name && it.exerciseId == e.id && (it.done || it.kg.isNotBlank() || it.reps.isNotBlank()) }.sortedBy { it.setIndex }
                    val ks = ss.map { it.kg }.filter { it.isNotBlank() }
                    r += if (ks.isEmpty()) "" else if (ks.all { it == ks[0] }) num(ks[0]) else ks.joinToString("/")
                    r += ss.joinToString(",") { it.reps.ifBlank { "-" } }
                }
                rows += r
            }
            val cr = mutableListOf<Any?>("Conditioning", def.conditioning, "")
            (1..6).forEach { w -> val q = sessions.firstOrNull { it.week == w && it.day == day.name }; cr += ""; cr += if (q == null) "" else if (def.athx) join(q.condTime.takeIf { it.isNotBlank() }?.let { "time $it" } ?: "", q.condRounds.takeIf { it.isNotBlank() }?.let { "$it rounds" } ?: "", q.condNotes) else q.condNotes }
            rows += cr
            if (def.run != null) {
                val rr = mutableListOf<Any?>("PM Run", mapOf("ZONE2" to "Zone 2", "VO2MAX" to "VO2 max intervals", "INTERVALS" to "Intervals")[def.run], "See Run_Progression")
                (1..6).forEach { w -> val q = sessions.firstOrNull { it.week == w && it.day == day.name }; rr += ""; rr += if (q == null) "" else join(q.runA, q.runDistance.takeIf { it.isNotBlank() }?.let { "$it km" } ?: "", q.runHr.takeIf { it.isNotBlank() }?.let { "HR $it" } ?: "", q.runNotes) }
                rows += rr
            }
            val dn = mutableListOf<Any?>("Session done", "", ""); (1..6).forEach { w -> dn += ""; dn += if (sessions.any { it.week == w && it.day == day.name && it.done }) "Yes" else "" }
            rows += dn
            val wd = mutableListOf(28, 22, 34); repeat(6) { wd += 13; wd += 20 }
            out += Sheet(sheetName, rows, wd)
        }
        val sun = mutableListOf<List<Any?>>(listOf("Recovery", "Details", "W1", "W2", "W3", "W4", "W5", "W6"))
        plan.day(Weekday.SUN).recovery.forEachIndexed { i, it -> val r = mutableListOf<Any?>(it[0], it[1]); (1..6).forEach { w -> r += if (ticks.any { t -> t.week == w && t.item == i && t.done }) "Yes" else "" }; sun += r }
        out += Sheet("Sunday_Rest", sun, listOf(18, 28, 8, 8, 8, 8, 8, 8))
        out += Sheet("Run_Progression", listOf(
            listOf("Run Type", "Weeks 1-2", "Weeks 3-4", "Weeks 5-6"), listOf("VO2 Max") + Running.VO2MAX, listOf("Intervals") + Running.INTERVALS, listOf("Zone 2") + Running.ZONE2,
            listOf("", ""), listOf("5 km test", "Time"), listOf("Week 1", tt?.week1 ?: ""), listOf("Week 6", tt?.week6 ?: ""), listOf("Goal", s.goal5k),
        ), listOf(18, 28, 28, 28))
        // Nutrition: targets by tier and daily intake vs target
        val bw = checks.filter { it.avgWeight.d() != null }.maxByOrNull { absWeek(it.cycle, it.week) }?.avgWeight?.d() ?: s.bodyweight
        val nut = mutableListOf<List<Any?>>(listOf("Tier", "Protein (g)", "Carbs (g)", "Fat (g)", "kcal"))
        Tier.values().forEach { t -> val m = Nutrition.daily(bw, t, s.nutrition, s.adjust); nut += listOf(t.label(), m.protein, m.carbs, m.fat, m.kcal) }
        nut += listOf("", ""); nut += listOf("Date", "Day", "Tier", "Target kcal", "Eaten kcal", "Protein eaten", "Protein target", "Carbs eaten", "Carbs target", "Fat eaten", "Fat target")
        entries.groupBy { it.date }.toSortedMap().forEach { (date, es) ->
            val d = runCatching { java.time.LocalDate.parse(date) }.getOrNull() ?: return@forEach
            val wd = Weekday.values()[d.dayOfWeek.value - 1]; val t = s.weekTiers[wd] ?: Tier.HIGH
            val tgt = Nutrition.daily(bw, t, s.nutrition, s.adjust); val ate = es.total()
            nut += listOf(date, wd.name, t.label(), tgt.kcal, ate.kcal, ate.protein, tgt.protein, ate.carbs, tgt.carbs, ate.fat, tgt.fat)
        }
        out += Sheet("Nutrition", nut, listOf(12, 10, 10, 12, 12, 14, 14, 12, 12, 10, 10))
        val tg = mutableListOf<List<Any?>>(listOf("Lift", "Start (kg)", "Increment (kg/wk)", "W1", "W2", "W3", "W4", "W5", "W6", "Sets x Reps"))
        plan.lifts.forEach { l -> val cfg = cfgs.getValue(l.id); val r = mutableListOf<Any?>(l.name, cfg.start, cfg.increment); (1..6).forEach { r += plan.target(cfg, it, s.deloadWeek) }; r += schemeStr(l); tg += r }
        out += Sheet("Targets", tg, listOf(30, 11, 17, 8, 8, 8, 8, 8, 8, 28))
        val ck = mutableListOf<List<Any?>>(listOf("Cycle", "Week", "Avg bodyweight (kg)", "Avg sleep (h)", "Energy 1-5", "Soreness 1-5", "Avg protein (g)", "Sessions done /6", "Best performance", "Applied"))
        checks.sortedWith(compareBy({ it.cycle }, { it.week })).forEach { r -> val n = if (r.cycle == c) Weekday.values().take(6).count { d -> sessions.any { it.week == r.week && it.day == d.name && it.done } } else ""; ck += listOf(r.cycle, r.week, num(r.avgWeight), num(r.avgSleep), num(r.energy), num(r.soreness), num(r.avgProtein), n, r.best, r.applied) }
        out += Sheet("Check_In", ck, listOf(7, 7, 20, 14, 12, 14, 16, 18, 40, 30))
        val em = mutableListOf<List<Any?>>(listOf("Lift (best set, Epley)", "W1", "W2", "W3", "W4", "W5", "W6"))
        listOf("sq" to listOf("sq"), "bp" to listOf("bp"), "dl" to listOf("dl", "dl2"), "pu" to listOf("pu"), "ohp" to listOf("ohp")).forEach { (k, ids) ->
            val r = mutableListOf<Any?>(if (k == "pu") "Pull-up (bodyweight + added)" else plan.lift(k).name)
            (1..6).forEach { w -> val v = Lifting.estimated1RM(sets.filter { it.week == w && it.exerciseId in ids }.map { LoggedSet(it.kg.d(), it.reps.i() ?: 0, it.done) }, if (k == "pu") bw else null); r += v?.let { Math.round(it * 10) / 10.0 } ?: "" }
            em += r
        }
        out += Sheet("Est_1RM", em, listOf(32, 9, 9, 9, 9, 9, 9))
        return out
    }

    private fun schemeStr(l: LiftDef): String {
        val out = mutableListOf<String>(); var i = 0
        while (i < 6) { var j = i; while (j + 1 < 6 && l.setsReps[j + 1] == l.setsReps[i]) j++; val a = l.setsReps[i]; out += "${a[0]}x${a[1]}" + if (i == 0 && j == 5) "" else " W${i + 1}" + (if (j > i) "-${j + 1}" else ""); i = j + 1 }
        return out.joinToString(" / ")
    }

    suspend fun bytes(dao: LogDao, s: Settings): ByteArray = ByteArrayOutputStream().also { write(build(dao, s), it) }.toByteArray()
}
