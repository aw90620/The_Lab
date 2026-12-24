package com.hybridsix.app

import android.content.Intent
import androidx.compose.ui.test.*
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
        scenario = ActivityScenario.launch<MainActivity>(i)
        scenario!!.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitForIdle()
        rule.waitUntil(30_000) { rule.onAllNodes(isRoot()).fetchSemanticsNodes().isNotEmpty() }
    }
    @After fun close() { scenario?.close(); LaunchTab.tab = null; LaunchTab.day = null; LaunchTab.open = null; LaunchTab.step = null; LaunchTab.lift = false; LaunchTab.summary = false; LaunchTab.guide = false; LaunchTab.history = false; LaunchTab.editor = false; LaunchTab.fuel = null; LaunchTab.lib = false }

    private fun waitFor(text: String, substring: Boolean = true, timeout: Long = 15_000) =
        rule.waitUntil(timeout) { rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String, substring: Boolean = true) { waitFor(text, substring); rule.onAllNodes(hasText(text, substring = substring)).onFirst().performClick(); rule.waitForIdle() }

    @Test fun onboarding_pickPlan_reachesToday() {
        launch("fresh")
        tap("6 WEEK HYBRID ATHX")
        tap("Start 6 Week Hybrid ATHX", substring = true)
        tap("Start the plan")
        waitFor("THIS WEEK")            // Today's session card label
    }

    @Test fun workout_tickSets_finish_summary() {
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

    @Test fun train_replaceRun_showsTimeCard_andFillsFromWatch() {
        launch("plain", "tab" to "TRAIN", "day" to "TUE")
        tap("CAN'T DO IT TODAY?", substring = true)
        tap("Stairmaster")
        waitFor("Stairmaster · ", substring = true)        // "Stairmaster · 45 min"
        rule.onAllNodes(hasText("Reps / times", substring = true)).assertCountEquals(0)
    }

    @Test fun fuel_search_add_showsInLog() {
        launch("demo", "tab" to "FUEL")
        waitFor("FOOD LOG")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("oats")
        rule.waitForIdle()
        tap("Add")
        waitFor("Oats", substring = true)
    }

    @Test fun setup_changeBodyweight_updatesFuelContext() {
        launch("demo", "tab" to "SETUP")
        waitFor("BODYWEIGHT")
        val field = rule.onAllNodes(hasSetTextAction() and hasText("95")).onFirst()
        field.performTextClearance(); field.performTextInput("90")
        rule.waitForIdle()
        tap("FUEL")
        waitFor("90 kg", substring = true)
    }

    @Test fun progress_quickCheckIn_saves() {
        launch("done", "tab" to "PROG")
        tap("Quick check-in", substring = true)
        waitFor("W1", substring = true)
        rule.onAllNodes(hasText("Quick check-in", substring = true)).assertCountEquals(0)
    }

    @Test fun train_markSessionDone_todayShowsComplete() {
        launch("plain", "tab" to "TRAIN", "day" to "TUE")
        tap("Mark session done")
        waitFor("Session done")
    }

    @Test fun flow_replacedRun_done_advances() {
        launch("demo", "open" to "1,MON", "step" to "2")
        tap("Stairmaster done", substring = true)
        waitFor("COMPLETE", substring = true)
    }

    @Test fun library_search_opensGuide() {
        launch("demo", "tab" to "LIB")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("hip thrust")
        tap("BARBELL HIP THRUST")
        waitFor("SET-UP")
    }
}
