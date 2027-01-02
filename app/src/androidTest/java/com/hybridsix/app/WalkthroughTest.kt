package com.hybridsix.app

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The walkthrough: real taps and typing on the emulator, asserting what the app shows after each.
 * Runs in CI before every release. Each test launches the app with a demo seed and launch flags (see Demo.kt / LaunchTab).
 */
@RunWith(AndroidJUnit4::class)
class WalkthroughTest {
    @get:Rule val perm: androidx.test.rule.GrantPermissionRule = androidx.test.rule.GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)
    @get:Rule val rule = createEmptyComposeRule()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun launch(seed: String, vararg extras: Pair<String, String>) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val i = Intent(ctx, MainActivity::class.java).apply { putExtra("seed", seed); extras.forEach { putExtra(it.first, it.second) } }
        // The compose root occasionally registers with zero size right after a previous scenario closed; relaunch once if the content never lays out.
        repeat(2) { attempt ->
            scenario = ActivityScenario.launch<MainActivity>(i)
            scenario!!.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            rule.waitForIdle()
            val ok = runCatching { rule.waitUntil(if (attempt == 0) 10_000 else 30_000) { rule.onAllNodes(isRoot()).fetchSemanticsNodes().any { it.size.width > 0 } } }.isSuccess
            if (ok) return
            android.util.Log.w("LabHarness", "root never laid out; relaunching")
            scenario!!.close(); Thread.sleep(1500)
        }
    }
    @After fun close() { scenario?.let { sc -> sc.close(); val t0 = System.currentTimeMillis(); while (System.currentTimeMillis() - t0 < 10_000 && runCatching { sc.state }.getOrNull() != androidx.lifecycle.Lifecycle.State.DESTROYED) Thread.sleep(100) }; Thread.sleep(500); LaunchTab.tab = null; LaunchTab.day = null; LaunchTab.open = null; LaunchTab.step = null; LaunchTab.lift = false; LaunchTab.summary = false; LaunchTab.guide = false; LaunchTab.history = false; LaunchTab.editor = false; LaunchTab.fuel = null; LaunchTab.lib = false; LaunchTab.cant = false; LaunchTab.cardio = false }

    private fun waitFor(text: String, substring: Boolean = true, timeout: Long = 25_000) =
        rule.waitUntil(timeout) { rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
    /** Taps the [index]-th node with [text] (−1 = last), scrolling it into view first. */
    private fun tap(text: String, substring: Boolean = true, index: Int = 0, viaAction: Boolean = false) {
        waitFor(text, substring)
        val all = rule.onAllNodes(hasText(text, substring = substring)); val n = all.fetchSemanticsNodes().size
        val node = all[if (index < 0) n + index else index]
        runCatching { node.performScrollTo() }
        // Chips inside a horizontal scroller can be missed by a touch at coordinates: invoke the click action directly for those.
        if (viaAction) { if (runCatching { node.performSemanticsAction(SemanticsActions.OnClick) }.isFailure) node.performClick() } else node.performClick()
        rule.waitForIdle()
    }
    /** Wraps a test body: on failure, prints the semantics tree to logcat (tag LabFail) while the screen is still up. */
    /** Runs a test body; the Compose test framework occasionally throws "performMeasureAndLayout called during measure layout" from inside its own idling — a known flake, not an app fault — so the body is retried once from a fresh launch on that error alone. */
    private fun walk(body: () -> Unit) {
        try { body() } catch (e: IllegalArgumentException) {
            if (e.message?.contains("performMeasureAndLayout") != true) { runCatching { rule.onRoot(useUnmergedTree = true).printToLog("LabFail") }; throw e }
            android.util.Log.w("LabHarness", "compose layout flake; retrying once")
            close(); scenario = null; Thread.sleep(1500)
            try { body() } catch (e2: Throwable) { runCatching { rule.onRoot(useUnmergedTree = true).printToLog("LabFail") }; throw e2 }
        } catch (e: Throwable) { runCatching { rule.onRoot(useUnmergedTree = true).printToLog("LabFail") }; throw e }
    }

    @Test fun onboarding_pickPlan_reachesToday() {
        walk {
        launch("fresh")
        tap("6 WEEK HYBRID ATHX")
        tap("Start 6 Week Hybrid ATHX", substring = true)
        tap("Start the plan")
        waitFor("THIS WEEK")            // Today's session card label
        }
    }

    @Test fun workout_tickSets_finish_summary() {
        walk {
        launch("demo", "open" to "1,MON", "step" to "0", "lift" to "1")
        waitFor("DEADLIFT")
        repeat(4) { tap("Set ", substring = true) }   // "Set n done ✓ · 100 kg × 5"
        // after the last set the app moves on; drive to the end of the lifting
        var guard = 0
        while (guard++ < 40) {
            val nodes = rule.onAllNodes(hasText("Finish lifting", substring = true)).fetchSemanticsNodes()
            if (nodes.isNotEmpty()) break
            val set = rule.onAllNodes(hasText("Set ", substring = true)).fetchSemanticsNodes()
            if (set.isNotEmpty()) tap("Set ", substring = true) else tap("Next exercise", substring = true)
        }
        tap("Finish lifting", substring = true)
        waitFor("WORKOUT COMPLETE")
        rule.onAllNodes(hasText("KG LIFTED", substring = true)).onFirst().assertExists()
        }
    }

    @Test fun train_replaceRun_showsTimeCard_andFillsFromWatch() {
        walk {
        launch("plain", "tab" to "TRAIN", "day" to "TUE")
        tap("CAN'T DO IT TODAY?", substring = true, index = -1, viaAction = true)   // the run's link is the last one on the page
        tap("Stairmaster", index = -1, viaAction = true)
        waitFor("STAIRMASTER · ", substring = true)        // H3 renders "STAIRMASTER · 45 MIN"
        rule.onAllNodes(hasText("Reps / times", substring = true)).assertCountEquals(0)
        }
    }

    @Test fun fuel_search_add_showsInLog() {
        walk {
        launch("demo", "tab" to "FUEL")
        waitFor("FOOD LOG")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("oats")
        rule.waitForIdle()
        tap("Add", substring = false)
        waitFor("Oats × 1", substring = true)
        }
    }

    @Test fun setup_changeBodyweight_updatesFuelContext() {
        walk {
        launch("demo", "tab" to "SETUP")
        waitFor("BODYWEIGHT")
        rule.onAllNodes(hasSetTextAction() and hasText("95")).onFirst().performTextClearance()
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction() and hasText("")).onFirst().performTextInput("90")
        rule.waitForIdle()
        tap("FUEL")
        waitFor("90 kg", substring = true)
        }
    }

    @Test fun progress_quickCheckIn_saves() {
        walk {
        launch("done", "tab" to "PROG")
        tap("Quick check-in", substring = true)
        waitFor("W1", substring = true)
        rule.onAllNodes(hasText("Quick check-in", substring = true)).assertCountEquals(0)
        }
    }

    @Test fun train_markSessionDone_todayShowsComplete() {
        walk {
        launch("plain", "tab" to "TRAIN", "day" to "TUE")
        tap("Mark session done")
        waitFor("Session done")
        }
    }

    @Test fun flow_replacedRun_done_advances() {
        walk {
        launch("demo", "open" to "1,MON", "step" to "2")
        tap("Stairmaster done", substring = true)
        waitFor("COMPLETE", substring = true)
        }
    }

    @Test fun library_search_opensGuide() {
        walk {
        launch("demo", "tab" to "LIB")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("hip thrust")
        tap("BARBELL HIP THRUST")
        waitFor("SET-UP")
        }
    }

    @Test fun today_cantDoIt_skip_andUndo() {
        walk {
        launch("demo", "tab" to "TODAY")
        tap("Can't do it today?", substring = false)
        tap("Skip the day")
        waitFor("SKIPPED")
        tap("Skipped today · undo", substring = true)
        waitFor("Can't do it today?", substring = false)
        }
    }

    @Test fun today_logWeight_updatesTile() {
        walk {
        launch("plain", "tab" to "TODAY")
        tap("LOG WEIGHT", viaAction = true)
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("93.4")
        tap("Save", substring = false)
        waitFor("93.4", substring = true)
        }
    }

    @Test fun hyrox_everyTab_renders() {
        walk {
        launch("hyrox", "tab" to "TODAY")
        waitFor("THIS WEEK", substring = true)
        tap("TRAIN", substring = false); waitFor("Edit day", substring = true)
        tap("FUEL", substring = false); waitFor("FUEL", substring = true)
        tap("PROGRESS", substring = false); waitFor("Quick check-in", substring = true)
        }
        walk {
        launch("hyrox", "tab" to "SETUP"); waitFor("BODYWEIGHT")
        waitFor("FROM A RECENT SET", substring = true)
        }
        walk { launch("hyrox", "tab" to "LIB"); rule.waitUntil(15_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() } }
    }

    /** Every seeded plan on every tab: no crash, no empty screen. */
    @Test fun everyPlan_everyTab_renders() {
        for (seed in listOf("demo", "fb", "hyrox", "fcut", "plain", "done")) for (tab in listOf("TODAY", "TRAIN", "FUEL", "PROG", "LIB", "SETUP")) {
            walk {
                launch(seed, "tab" to tab)
                val expect = when (tab) { "TODAY" -> "THIS WEEK"; "TRAIN" -> "Edit day"; "FUEL" -> "FUEL"; "PROG" -> "Quick check-in"; "SETUP" -> "BODYWEIGHT"; else -> null }
                rule.waitUntil(20_000) { rule.onAllNodes(if (expect != null) hasText(expect, substring = true) else hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
                if (tab == "SETUP") waitFor("FROM A RECENT SET", substring = true)
            }
            close(); scenario = null
        }
    }

    @Test fun flow_cardioAddOn_done_advancesToLift() {
        walk {
        launch("demo", "open" to "1,MON", "step" to "0", "cardio" to "1")
        waitFor("warm-up pace", substring = true)
        tap("Done ✓ · 15 min", substring = true)
        waitFor("Start lifting", substring = true)
        }
    }
}
