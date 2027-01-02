package com.hybridsix.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Required tests: the worked examples in docs/BUILD_PLAN.md. */
class NutritionTest {
    private val bw = 95.0
    private val cut = NutritionConfig.CUT

    @Test fun cutTiersAt95kg() {
        assertEquals(Macros(209, 523, 76), Nutrition.daily(bw, Tier.VERY_HIGH, cut)); assertEquals(3612, Nutrition.daily(bw, Tier.VERY_HIGH, cut).kcal)
        assertEquals(3040, Nutrition.daily(bw, Tier.HIGH, cut).kcal)
        assertEquals(2801, Nutrition.daily(bw, Tier.MODERATE, cut).kcal)
        assertEquals(2562, Nutrition.daily(bw, Tier.REST, cut).kcal)
        assertEquals(209, Nutrition.protein(bw, cut))
        assertEquals(171, Nutrition.proteinFloor(bw, cut))
    }

    @Test fun weeklyAverageOnDefaultMapping() {
        val avg = Nutrition.weeklyAverage(Nutrition.week(bw, cut))
        assertEquals(3019, avg.kcal); assertEquals(209, avg.protein); assertEquals(370, avg.carbs); assertEquals(78, avg.fat)
        assertEquals(23, Math.round(avg.fatShare * 100).toInt())
        assertTrue(!Nutrition.fatShareWarning(avg.fatShare))
    }

    @Test fun veryHighCutDayMeals() {
        val meals = Meals.plan(Nutrition.daily(bw, Tier.VERY_HIGH, cut), rest = false)
        val m = meals.associate { it.id to it.macros }
        assertEquals(Macros(38, 105, 19), m["breakfast"])
        assertEquals(Macros(42, 115, 19), m["lunch"])
        assertEquals(Macros(21, 105, 4), m["pre"])
        assertEquals(Macros(29, 68, 0), m["post"])
        assertEquals(Macros(41, 104, 23), m["dinner"])
        assertEquals(Macros(38, 26, 11), m["bed"])
        assertEquals(Macros(209, 523, 76), meals.map { it.macros }.reduce { a, b -> a + b })
        assertEquals(1.1, Meals.preCarbsGkg(meals, bw))
    }

    @Test fun restDayMealsSumToDay() {
        val day = Nutrition.daily(bw, Tier.REST, cut)
        val meals = Meals.plan(day, rest = true)
        assertEquals(day, meals.map { it.macros }.reduce { a, b -> a + b })
        assertEquals(0, meals.first { it.id == "post" }.macros.carbs)
    }

    @Test fun maintainAt87kg() {
        val m = NutritionConfig.MAINTAIN
        assertEquals(174, Nutrition.protein(87.0, m))
        val vh = Nutrition.daily(87.0, Tier.VERY_HIGH, m)
        assertEquals(Macros(174, 566, 78), vh); assertEquals(3662, vh.kcal)
    }

    @Test fun carbAdjustmentAppliesToChosenTiersOnly() {
        val adj = CarbAdjust().plus(CheckIn.EASY_DAYS, -50)
        assertEquals(523, Nutrition.daily(bw, Tier.VERY_HIGH, cut, adj).carbs)
        assertEquals(259, Nutrition.daily(bw, Tier.MODERATE, cut, adj).carbs)
        assertEquals(188, Nutrition.daily(bw, Tier.REST, cut, adj).carbs)
    }

    @Test fun supplements() {
        assertEquals(285, Nutrition.caffeineMg(bw))
        assertTrue(Nutrition.showVitaminD(12) && Nutrition.showVitaminD(3) && !Nutrition.showVitaminD(6))
    }
}

class LiftingTest {
    @Test fun weeklyTargetsMatchHtmlLogSetupTable() {
        val sq = LiftConfig("sq", 80.0, 2.5)
        assertEquals(listOf(80.0, 82.5, 85.0, 87.5, 90.0, 92.5), (1..6).map { Lifting.target(sq, it) })
        val pu = LiftConfig("pu", 10.0, 1.25, 1.25)
        assertEquals(listOf(10.0, 11.25, 12.5, 13.75, 15.0, 16.25), (1..6).map { Lifting.target(pu, it) })
        val dl = LiftConfig("dl", 100.0, 2.5)
        assertEquals(112.5, Lifting.target(dl, 6))
    }

    @Test fun speedBenchRoundsTo2point5() {
        val bp = LiftConfig("bp", 80.0, 2.5)
        assertEquals(50.0, Lifting.speedLoad(bp, 1, 0.625))   // 50.0
        assertEquals(52.5, Lifting.speedLoad(bp, 2, 0.625))   // 51.5625 → 52.5
        assertEquals(52.5, Lifting.speedLoad(bp, 3, 0.625))   // 53.125 → 52.5
    }

    @Test fun deloadWeekGives90Percent() {
        val sq = LiftConfig("sq", 80.0, 2.5)
        assertEquals(80.0, Lifting.target(sq, 4, deloadWeek = 4))  // 87.5 × 0.9 = 78.75 → 80 on a 2.5 kg step
        assertEquals(87.5, Lifting.target(sq, 4, deloadWeek = 5))
    }

    @Test fun epley() {
        assertEquals(116.7, Math.round(Lifting.epley(100.0, 5) * 10) / 10.0)
        val pullUp = Lifting.estimated1RM(listOf(LoggedSet(20.0, 5, true)), bodyweightForPullUp = 95.0)!!
        assertEquals(134.2, Math.round(pullUp * 10) / 10.0)
        assertNull(Lifting.estimated1RM(listOf(LoggedSet(100.0, 5, false))))
    }

    @Test fun startLoadHelper() {
        assertEquals(87.5, Lifting.suggestedStart(100.0, 5, 2.5))  // 116.67 × 0.75 = 87.5
    }

    @Test fun missedRepHint() {
        val last = listOf(LoggedSet(80.0, 5, true), LoggedSet(80.0, 4, true))
        assertEquals(80.0, Lifting.missedLastWeek(last, 5)!!.kg)
        assertNull(Lifting.missedLastWeek(last, 4))
    }
}

class RunningTest {
    @Test fun pacesFrom28to25() {
        val c = Running.parseTime("28:00")!!; val g = Running.parseTime("25:00")!!
        val paces = (1..6).map { Running.formatTime(Running.weekPace(c, g, it)) }
        assertEquals(listOf("5:36", "5:29", "5:22", "5:14", "5:07", "5:00"), paces)
    }

    @Test fun heartRateBands() {
        assertEquals(130..150, Running.zone2(190))
        assertEquals(171..181, Running.hardReps(190))
        assertEquals(187, Running.estimateMaxHr(30))
    }

    @Test fun progressionAndTimeTrial() {
        assertEquals(listOf(0, 0, 1, 1, 2, 2), (1..6).map { Running.progressionGroup(it) })
        val tt = Running.timeTrial(28 * 60, 25 * 60)
        assertEquals(180, tt.savedSeconds); assertEquals(10.7, Math.round(tt.improvementPct * 10) / 10.0)
        assertNull(Running.parseTime("abc")); assertEquals("1:02:03", Running.formatTime(3723))
    }
}

class CheckInTest {
    private fun entries(vararg w: Pair<Int, Double>) = w.map { CheckInEntry(it.first, it.second) }
    private fun carbs(s: List<Suggestion>) = s.filterIsInstance<Suggestion.AdjustCarbs>().firstOrNull()

    @Test fun cutBandAt95kg() {
        val slow = CheckIn.suggest(entries(1 to 95.0, 2 to 94.8, 3 to 94.4), GoalMode.CUT, 87.0, null)
        assertEquals(-50, carbs(slow)!!.grams); assertEquals(CheckIn.EASY_DAYS, carbs(slow)!!.tiers)
        val fast = CheckIn.suggest(entries(1 to 95.0, 2 to 93.8, 3 to 92.6), GoalMode.CUT, 87.0, null)
        assertEquals(50, carbs(fast)!!.grams); assertEquals(CheckIn.HARD_DAYS, carbs(fast)!!.tiers)
        val ok = CheckIn.suggest(entries(1 to 95.0, 2 to 94.3, 3 to 93.6), GoalMode.CUT, 87.0, null)
        assertNull(carbs(ok)); assertEquals(listOf(Suggestion.Keep), ok)
    }

    @Test fun noSuggestionBeforeTwoWeeks() {
        assertEquals(listOf(Suggestion.NotYet), CheckIn.suggest(entries(1 to 95.0, 2 to 94.0), GoalMode.CUT, 87.0, null))
    }

    @Test fun switchToMaintainAtTarget() {
        val s = CheckIn.suggest(entries(9 to 88.0, 10 to 87.4, 11 to 86.9), GoalMode.CUT, 87.0, null)
        assertEquals(Suggestion.SwitchToMaintain, s.first())
    }

    @Test fun maintainBand() {
        val up = CheckIn.suggest(entries(1 to 87.0, 2 to 87.3, 3 to 87.6), GoalMode.MAINTAIN, 87.0, null)
        assertEquals(-50, carbs(up)!!.grams)
        val down = CheckIn.suggest(entries(1 to 87.0, 2 to 86.7, 3 to 86.4), GoalMode.MAINTAIN, 87.0, null)
        assertEquals(50, carbs(down)!!.grams)
        val hold = CheckIn.suggest(entries(1 to 87.0, 2 to 87.2, 3 to 87.1), GoalMode.MAINTAIN, 87.0, null)
        assertEquals(listOf(Suggestion.Keep), hold)
    }

    @Test fun proteinFloorComesFirst() {
        val e = listOf(CheckInEntry(1, 95.0), CheckInEntry(2, 94.3), CheckInEntry(3, 93.6, avgProtein = 150))
        assertEquals(Suggestion.FixProtein, CheckIn.suggest(e, GoalMode.CUT, 87.0, 171).first())
    }

    @Test fun fatigueRuleAndOrdering() {
        val e = listOf(CheckInEntry(1, 95.0), CheckInEntry(2, 93.8, energy = 2), CheckInEntry(3, 92.6, energy = 2))
        val s = CheckIn.suggest(e, GoalMode.CUT, 87.0, null)
        assertTrue(s[0] is Suggestion.AdjustCarbs && (s[0] as Suggestion.AdjustCarbs).grams == 50)
        assertTrue(s[1] is Suggestion.Fatigue)
    }

    @Test fun projection() {
        val w = CheckIn.weeksToTarget(entries(1 to 95.0, 2 to 94.3, 3 to 93.6, 4 to 92.9), 87.0)!!
        assertEquals(8.4, Math.round(w * 10) / 10.0)
        assertNull(CheckIn.weeksToTarget(entries(1 to 95.0, 2 to 95.0), 87.0))
    }
}

class PlanTest {
    @Test fun programmeLoads() {
        val p = Plan.programme
        assertEquals(6, p.weeks); assertEquals(9, p.lifts.size); assertEquals(7, p.days.size)
        assertEquals(Tier.VERY_HIGH, Plan.day(Weekday.TUE).tier)
        assertEquals(5, Plan.day(Weekday.SUN).recovery.size)
    }

    @Test fun resolvesSpeedBenchAndPullUp() {
        val thu = Plan.day(Weekday.THU)
        val sb = Plan.resolve(thu.exercises.first { it.id == "sb" }, 2, emptyMap())
        assertEquals("Speed bench", sb.name); assertEquals(8, sb.sets); assertEquals(52.5, sb.targetKg)
        val pu = Plan.resolve(thu.exercises.first { it.id == "pu2" }, 1, emptyMap())
        assertEquals(4, pu.sets); assertEquals(6, pu.targetReps); assertEquals(10.0, pu.targetKg)
        val sq = Plan.resolve(Plan.day(Weekday.WED).exercises.first { it.id == "sq" }, 4, mapOf("sq" to LiftConfig("sq", 100.0, 2.5)))
        assertEquals(5, sq.sets); assertEquals(3, sq.targetReps); assertEquals(107.5, sq.targetKg)
    }

    @Test fun bothPlansLoadWithTiers() {
        assertEquals(listOf("athx", "fullbody", "hyrox", "fcut"), Plans.all.map { it.id })
        val fb = Plans.get("fullbody")
        assertEquals(7, fb.days.size); assertEquals(2, fb.runsPerWeek); assertEquals(3, fb.liftDays)
        assertEquals(Tier.VERY_HIGH, fb.weekTiers.getValue(Weekday.MON)); assertEquals(Tier.MODERATE, fb.weekTiers.getValue(Weekday.WED))
        assertEquals(NutritionConfig.DEFAULT_WEEK, Plans.get("athx").weekTiers)
        Plans.all.forEach { p -> p.days.forEach { d -> d.exercises.forEach { e -> assertTrue(e.rest >= 0); if (e.lift != null) p.lift(e.lift!!); e.schedule?.let { assertEquals(6, it.size) } } } }
    }

    @Test fun hyroxPlanBuildsUp() {
        val h = Plans.get("hyrox")
        assertEquals(6, h.weeks); assertEquals(2, h.runsPerWeek); assertEquals(1, h.liftDays)
        val tue = h.day(Weekday.TUE); assertTrue(tue.runByWeek[0].startsWith("6 × 600 m")); assertTrue(tue.runByWeek[4].startsWith("4 × 1000 m"))
        val wed = h.day(Weekday.WED); assertTrue(wed.conditioningByWeek[0].contains("600 m")); assertTrue(wed.conditioningByWeek[4].contains("1000 m"))
        h.days.forEach { d -> d.exercises.forEach { e -> e.id.let { id -> assertTrue(Plans.guide.containsKey(id) || e.lift != null, "guide for $id") } } }
        val t = Hyrox.targets(90); assertEquals(337, t.runPaceSec); assertEquals(283, t.stationSec)
        assertEquals(337 * 8 + 283 * 8 + 432, Hyrox.predict(90, List(8) { null }, List(8) { null }, null))
    }

    /** Plan v5 Progression sheet: W4 = ROUND(W3 × 0.9 / 1.25) × 1.25, W5 = start + 3 × inc, W6 = W5 (or TEST). */
    @Test fun planV5Progression() {
        val fb = Plans.get("fullbody")
        val sq = fb.lift("sq").config()
        assertEquals(listOf(102.5, 105.0, 107.5, 96.25, 110.0, 110.0), (1..6).map { fb.target(sq, it) })
        val dl = fb.lift("dl").config()
        assertEquals(listOf(145.0, 150.0, 155.0, 140.0, 160.0, 160.0), (1..6).map { fb.target(dl, it) })
        val cp = fb.lift("cp").config()
        assertEquals(73.75, fb.target(cp, 4))  // W3 82.5 × 0.9 = 74.25 → 59.4 steps of 1.25 → 59 → 73.75
    }

    @Test fun planV5SchedulesAndTest() {
        val fb = Plans.get("fullbody")
        val thu = fb.day(Weekday.THU)
        val cp6 = Plans.resolve(fb, thu.exercises.first { it.id == "cp" }, 6, emptyMap())
        assertTrue(cp6.test); assertEquals(1, cp6.sets); assertEquals(85.0, cp6.targetKg)
        val bp4 = Plans.resolve(fb, thu.exercises.first { it.id == "bp" }, 4, emptyMap())
        assertEquals(2, bp4.sets); assertEquals("4", bp4.reps); assertEquals(95.0, bp4.targetKg)  // W3 105 × 0.9 = 94.5 → 95
        val chin = Plans.resolve(fb, fb.day(Weekday.TUE).exercises.first { it.id == "chin" }, 1, emptyMap())
        assertEquals("6–8", chin.reps); assertEquals(6, chin.targetReps); assertEquals(25.0, chin.targetKg)
        val pb6 = Plans.resolve(fb, fb.day(Weekday.SAT).exercises.first { it.id == "pb" }, 6, emptyMap())
        assertTrue(pb6.skipped)
        val lat4 = Plans.resolve(fb, fb.day(Weekday.MON).exercises.first { it.id == "lat" }, 4, emptyMap())
        assertEquals(2, lat4.sets)
        assertEquals("12 min", fb.day(Weekday.TUE).finisherFor(3))
        assertEquals(6, fb.day(Weekday.MON).runByWeek.size)
    }

    @Test fun paceBandsFromFiveK() {
        val b = Running.bands(23 * 60, 195)
        assertEquals("5:56–6:26/km", Running.paceRange(b.easyPace)); assertEquals(150, b.easyHrMax)
        assertEquals("4:51–4:58/km", Running.paceRange(b.thresholdPace)); assertEquals(166..177, b.thresholdHr)
        assertEquals("4:26–4:31/km", Running.paceRange(b.intervalPace)); assertEquals(176..185, b.intervalHr)
        assertEquals("4:36", Running.formatTime(b.racePace))
    }

    @Test fun foodsAndMeals() {
        val f = Plan.foods
        assertEquals(18, f.foods.size)
        val skyr = f.foods.first { it.name.startsWith("Skyr") }
        assertEquals(22.0, skyr.protein); assertEquals(125, skyr.kcal)
        assertEquals(4, f.supplements.size)
        assertEquals("18:00", Plan.meals.trainingTime); assertEquals(Meals.DEFAULT, Plan.meals.meals)
    }
}

class GarminTest {
    @org.junit.jupiter.api.Test fun tcxAndGpxAndCsv() {
        val tcx = """<TrainingCenterDatabase><Activities><Activity Sport="Running"><Id>2026-12-21T07:05:00.000Z</Id><Lap><TotalTimeSeconds>1500.0</TotalTimeSeconds><DistanceMeters>5000.0</DistanceMeters><Calories>300</Calories><AverageHeartRateBpm><Value>150</Value></AverageHeartRateBpm></Lap></Activity></Activities></TrainingCenterDatabase>"""
        val a = Garmin.tcx(tcx).single()
        org.junit.jupiter.api.Assertions.assertEquals(5.0, a.distanceKm, 1e-9); org.junit.jupiter.api.Assertions.assertEquals(1500, a.seconds); org.junit.jupiter.api.Assertions.assertEquals(150, a.avgHr); org.junit.jupiter.api.Assertions.assertEquals(300, a.paceSecPerKm)
        val gpx = """<gpx><trk><type>running</type><trkseg><trkpt lat="51.5" lon="-0.1"><time>2026-12-21T07:00:00Z</time><extensions><ns3:hr>140</ns3:hr></extensions></trkpt><trkpt lat="51.509" lon="-0.1"><time>2026-12-21T07:05:00Z</time><extensions><ns3:hr>160</ns3:hr></extensions></trkpt></trkseg></trk></gpx>"""
        val g = Garmin.gpx(gpx).single()
        org.junit.jupiter.api.Assertions.assertEquals(1.0, g.distanceKm, 0.01); org.junit.jupiter.api.Assertions.assertEquals(300, g.seconds); org.junit.jupiter.api.Assertions.assertEquals(150, g.avgHr)
        val csv = "Activity Type,Date,Favorite,Title,Distance,Calories,Time,Avg HR\nRunning,2026-12-21 07:05:00,false,\"London Running\",5.02,310,00:25:10,151\nStrength Training,2026-12-20 18:00:00,false,Gym,0,200,00:50:00,110\n"
        val c = Garmin.csv(csv); org.junit.jupiter.api.Assertions.assertEquals(2, c.size); org.junit.jupiter.api.Assertions.assertTrue(c[0].isRun); org.junit.jupiter.api.Assertions.assertEquals(1510, c[0].seconds); org.junit.jupiter.api.Assertions.assertEquals("25:10", Garmin.runA(c[0], false)); org.junit.jupiter.api.Assertions.assertEquals("25.2", Garmin.runA(c[0], true))
    }
    @org.junit.jupiter.api.Test fun fitSession() {
        // Hand-built FIT: header, one definition for session (global 18) with timestamp, total_timer_time, total_distance, avg_hr, sport; one data record.
        val body = java.io.ByteArrayOutputStream()
        body.write(byteArrayOf(0x40, 0, 0, 18, 0, 5, 253.toByte(), 4, 0x86.toByte(), 7, 4, 0x86.toByte(), 9, 4, 0x86.toByte(), 16, 1, 2, 5, 1, 0))
        fun le(v: Long) = byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(), ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte())
        body.write(byteArrayOf(0)); body.write(le(1_000_000)); body.write(le(1500_000)); body.write(le(500_000)); body.write(byteArrayOf(152.toByte(), 1))
        val data = body.toByteArray()
        val header = byteArrayOf(12, 0x10, 0, 0) + le(data.size.toLong()) + ".FIT".toByteArray()
        val a = Garmin.fit(header + data + byteArrayOf(0, 0)).single()
        org.junit.jupiter.api.Assertions.assertEquals(5.0, a.distanceKm, 1e-9); org.junit.jupiter.api.Assertions.assertEquals(1500, a.seconds); org.junit.jupiter.api.Assertions.assertEquals(152, a.avgHr); org.junit.jupiter.api.Assertions.assertTrue(a.isRun)
        org.junit.jupiter.api.Assertions.assertEquals(631065600L + 1_000_000 - 1500, a.startUtc)
    }
}

class AdaptTest {
    @org.junit.jupiter.api.Test fun nextSet() {
        org.junit.jupiter.api.Assertions.assertNull(Adapt.nextSetLoad(100.0, 0))
        org.junit.jupiter.api.Assertions.assertEquals(95.0, Adapt.nextSetLoad(100.0, 1))
        org.junit.jupiter.api.Assertions.assertEquals(90.0, Adapt.nextSetLoad(100.0, 3))
        org.junit.jupiter.api.Assertions.assertEquals(77.5, Adapt.nextSetLoad(82.5, 2))
    }
    @org.junit.jupiter.api.Test fun tdeeAndIntake() {
        // Eating 2800/day and losing 0.5 kg/week → expenditure ≈ 2800 + 550 = 3350.
        val weeks = listOf(Adapt.WeekLog(1, 95.0, 2800.0, 7), Adapt.WeekLog(2, 94.5, 2800.0, 7), Adapt.WeekLog(3, 94.0, 2800.0, 6))
        val t = Adapt.tdee(weeks)!!
        org.junit.jupiter.api.Assertions.assertEquals(3350, t.kcal); org.junit.jupiter.api.Assertions.assertEquals(2, t.weeksUsed)
        org.junit.jupiter.api.Assertions.assertEquals(2575, Adapt.intakeFor(3350, 94.0, 0.75))   // 94 × 0.75% × 7700 / 7 = 775.5
        org.junit.jupiter.api.Assertions.assertEquals(-56, Adapt.carbDelta(2800, 2575))
        org.junit.jupiter.api.Assertions.assertNull(Adapt.tdee(listOf(Adapt.WeekLog(1, 95.0, 2800.0, 3), Adapt.WeekLog(2, 94.5, 2800.0, 7))))
    }
    @org.junit.jupiter.api.Test fun loadAndSmoothing() {
        org.junit.jupiter.api.Assertions.assertEquals(60.0, Adapt.runLoad(30.0, "INTERVALS")); org.junit.jupiter.api.Assertions.assertEquals(40.0, Adapt.runLoad(40.0, "ZONE2"))
        org.junit.jupiter.api.Assertions.assertEquals(1.25, Adapt.acwr(listOf(100.0, 100.0, 125.0))!!, 1e-9); org.junit.jupiter.api.Assertions.assertEquals("sweet spot", Adapt.acwrLabel(1.25)); org.junit.jupiter.api.Assertions.assertEquals("spike", Adapt.acwrLabel(1.6))
        org.junit.jupiter.api.Assertions.assertEquals(listOf(95.0, 94.4, 93.96), Adapt.smooth(listOf(95.0, 94.0, 93.666666)).map { Math.round(it * 100) / 100.0 })
    }
}

class ReadinessTest {
    @org.junit.jupiter.api.Test fun scores() {
        val good = Readiness.score(8.0, 60.0, 55.0, 50, 52, 1); org.junit.jupiter.api.Assertions.assertTrue(good.score >= 85, "${good.score}"); org.junit.jupiter.api.Assertions.assertEquals("ready", good.label)
        val bad = Readiness.score(5.0, 40.0, 55.0, 60, 52, 4); org.junit.jupiter.api.Assertions.assertTrue(bad.score < 55, "${bad.score}"); org.junit.jupiter.api.Assertions.assertEquals("ease off", bad.label)
        org.junit.jupiter.api.Assertions.assertEquals(70, Readiness.score(null, null, null, null, null, null).score)
    }
}


class IntervalsTest {
    @org.junit.jupiter.api.Test fun scoring() {
        // 5 × 1 km at a 265–270 s/km band with 400 m jogs between; rep 1 fast, rep 4 slow.
        val laps = listOf(Lap(1.0, 258, 170), Lap(0.4, 180, 140), Lap(1.0, 267, 174), Lap(0.4, 182, 141), Lap(1.0, 269, 176), Lap(0.4, 185, 142), Lap(1.0, 281, 177), Lap(0.4, 180, 141), Lap(1.0, 268, 178))
        val r = Intervals.score(laps, 1.0, 265..270)!!
        org.junit.jupiter.api.Assertions.assertEquals(5, r.reps.size); org.junit.jupiter.api.Assertions.assertEquals(listOf("fast", "on", "on", "slow", "on"), r.reps.map { it.verdict }); org.junit.jupiter.api.Assertions.assertEquals(3, r.on)
        org.junit.jupiter.api.Assertions.assertNull(Intervals.score(listOf(Lap(5.0, 1500, 150)), 1.0, 265..270))
    }
    @org.junit.jupiter.api.Test fun predictAndSleep() {
        val r = Predict.races(25 * 60); org.junit.jupiter.api.Assertions.assertEquals(1500, r[0].seconds); org.junit.jupiter.api.Assertions.assertEquals(3127, r[1].seconds)   // 25:00 → 52:07
        org.junit.jupiter.api.Assertions.assertEquals(3.5, Predict.sleepDebt(7.0, 7), 1e-9)
    }
    @org.junit.jupiter.api.Test fun tcxLaps() {
        val tcx = """<TrainingCenterDatabase><Activities><Activity Sport="Running"><Id>2026-12-21T07:05:00.000Z</Id><Lap StartTime="x"><TotalTimeSeconds>268.0</TotalTimeSeconds><DistanceMeters>1000.0</DistanceMeters><Calories>60</Calories></Lap><Lap StartTime="y"><TotalTimeSeconds>180.0</TotalTimeSeconds><DistanceMeters>400.0</DistanceMeters><Calories>20</Calories></Lap></Activity></Activities></TrainingCenterDatabase>"""
        val a = Garmin.tcx(tcx).single(); org.junit.jupiter.api.Assertions.assertEquals(2, a.laps.size); org.junit.jupiter.api.Assertions.assertEquals(268, a.laps[0].paceSecPerKm)
    }

    /** Every plan: every exercise's lift id exists in that plan, every exercise resolves for weeks 1–6 with the plan's own starts, and an id from another plan never throws. */
    @Test fun everyPlan_everyLiftReference_resolves() {
        val allIds = Plans.all.flatMap { p -> p.lifts.map { it.id } }.toSet()
        for (p in Plans.all) {
            val ids = p.lifts.map { it.id }.toSet()
            val cfgs = p.lifts.associate { it.id to LiftConfig(it.id, it.start, it.increment, it.step) }
            for (d in p.days) for (e in d.exercises) {
                e.lift?.let { assertTrue(it in ids, "${p.id}/${d.day}/${e.id}: lift '$it' is not in the plan") }
                for (w in 1..6) Plans.resolve(p, e, w, cfgs, null)
            }
            for (id in allIds + "nope") p.lift(id) // never throws
            for (l in p.lifts) for (w in 1..6) p.target(cfgs.getValue(l.id), w, null)
        }
    }
}
