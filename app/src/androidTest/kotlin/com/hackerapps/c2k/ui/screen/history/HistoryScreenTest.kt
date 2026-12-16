package com.hackerapps.c2k.ui.screen.history

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import android.app.Application
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.hasTestTag
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.data.prefs.WeightUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PROGRAM_ID = "C25K"

// Same rationale as SettingsScreenTest: state changes route through a real Room-backed
// repository, so assertions right after seeding data can race the resulting recomposition.
private fun ComposeTestRule.waitUntilAssertion(timeoutMillis: Long = 10_000, assertion: () -> Unit) {
    waitUntil(timeoutMillis) {
        try {
            assertion()
            true
        } catch (e: AssertionError) {
            false
        }
    }
}

// Covers rendering (empty state, aggregate stats, session list content) and deleting through the
// session's accessibility action, which opens the same confirmation as a swipe. The swipe gesture
// itself isn't simulated: performTouchInput { swipeLeft() } on SwipeToDismissBox is fiddly to make
// reliable, and the action exercises everything after it.
@RunWith(AndroidJUnit4::class)
class HistoryScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // Sessions come after the summary cards, so on a small screen they start below the fold and
    // the lazy list hasn't composed them yet.
    private fun scrollTo(matcher: SemanticsMatcher) {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        composeRule.onNode(matcher).assertExists()
    }

    private fun repo() =
        (ApplicationProvider.getApplicationContext<Application>() as C2KApp).sessionRepository

    // HistoryScreen shows sessions across every program unfiltered, and this is the real
    // on-disk database (no in-memory DI seam), so clear everything it would display rather
    // than just this test's own program — other test classes touching the same DB shouldn't
    // be able to make these assertions flaky.
    private fun clearAllSessions() {
        runBlocking {
            repo().observeAllSessions().first().forEach { repo().deleteSession(it.id) }
        }
    }

    // weightKg is a real persisted DataStore value (same store SettingsScreenTest and this
    // class both touch), so a test that sets it would otherwise leak into every test that runs
    // after it within the same instrumentation invocation — clear it every time, not just
    // when a test happens to need it unset.
    private fun clearWeight() {
        runBlocking {
            UserPreferences(ApplicationProvider.getApplicationContext()).clearWeightKg()
        }
    }

    @Before
    fun clearBefore() {
        clearAllSessions()
        clearWeight()
    }

    @After
    fun clearAfter() {
        clearAllSessions()
        clearWeight()
    }

    private fun setContent(onBack: () -> Unit = {}) {
        composeRule.setContent {
            val app = ApplicationProvider.getApplicationContext<Application>()
            HistoryScreen(onBack = onBack, vm = HistoryViewModel(app))
        }
    }

    private fun string(resId: Int, vararg args: Any) = composeRule.activity.getString(resId, *args)

    @Test
    fun shows_empty_message_when_no_sessions_exist() {
        setContent()
        composeRule.onNodeWithText(string(R.string.history_empty)).assertExists()
    }

    @Test
    fun a_custom_workout_is_listed_by_its_pattern_without_a_week_and_day() {
        runBlocking {
            val id = repo().startSession("CUSTOM_180_60_8_11", week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()
        val name = string(R.string.custom_workout_name, "3:00", "1:00", 8)
        composeRule.waitUntilAssertion { scrollTo(hasText(name)) }
        composeRule.onNode(hasText(string(R.string.history_week_day, 1, 1), substring = true)).assertDoesNotExist()
    }

    @Test
    fun completed_session_appears_in_the_list() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 2, day = 3)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()

        composeRule.waitUntilAssertion {
            scrollTo(hasText(string(R.string.history_week_day, 2, 3), substring = true))
        }
    }

    @Test
    fun a_session_can_be_deleted_without_swiping_through_its_accessibility_action() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 2, day = 3)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()
        val label = string(R.string.history_week_day, 2, 3)
        composeRule.waitUntilAssertion { scrollTo(hasText(label, substring = true)) }

        // What TalkBack's actions menu offers: the "Delete" action on the session.
        val session = composeRule.onNode(
            SemanticsMatcher("has a Delete action") { node ->
                node.config.getOrNull(SemanticsActions.CustomActions)
                    ?.any { it.label == string(R.string.history_delete_confirm) } == true
            }
        )
        val delete = session.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .single { it.label == string(R.string.history_delete_confirm) }
        composeRule.runOnUiThread { delete.action() }

        // The same confirmation as a swipe, then gone.
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_delete_title)).assertExists()
        }
        composeRule.onNodeWithText(string(R.string.history_delete_confirm)).performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(label, substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun a_completed_session_is_announced_as_completed() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 2, day = 3)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()
        composeRule.waitUntilAssertion { scrollTo(hasContentDescription(string(R.string.cd_completed))) }
    }

    @Test
    fun stats_card_reflects_seeded_sessions() {
        runBlocking {
            val id1 = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id1, durationSeconds = 600, distanceMeters = 1000f, completed = true)
            val id2 = repo().startSession(PROGRAM_ID, week = 1, day = 2)
            repo().finishSession(id2, durationSeconds = 300, distanceMeters = 500f, completed = true)
        }
        setContent()

        // 2 completed sessions, 1.5 km total — matches HistoryViewModel.computeStats, already
        // unit-tested directly; this just checks the screen actually renders those numbers.
        // The sessions start "now", so the This week and This month cards repeat the same
        // figures as Totals: three cards, one match each.
        composeRule.waitUntilAssertion {
            composeRule.onAllNodesWithText("2").assertCountEquals(3)
        }
        composeRule.onAllNodesWithText("1.5").assertCountEquals(3)
    }

    @Test
    fun this_week_card_shows_current_week_totals_and_omits_last_week_when_empty() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_week_section_this_week)).assertExists()
        }
        composeRule.onNodeWithText(string(R.string.history_week_last_week, "0.0", "0:00"), substring = true)
            .assertDoesNotExist()
    }

    @Test
    fun this_month_card_shows_current_month_totals_and_omits_last_month_when_empty() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_month_section_this_month)).assertExists()
        }
        composeRule.onNodeWithText(string(R.string.history_month_last_month, "0.0", "0:00"), substring = true)
            .assertDoesNotExist()
    }

    @Test
    fun streak_is_shown_once_a_workout_is_completed() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()

        // The streak itself is computed by StreakCalculator, unit-tested directly.
        val oneWeek = composeRule.activity.resources.getQuantityString(R.plurals.home_streak, 1, 1)
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("history_streak").assertTextEquals(oneWeek)
        }
    }

    @Test
    fun streak_is_hidden_without_a_completed_workout() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = false)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_stats_section_totals)).assertExists()
        }
        composeRule.onNodeWithTag("history_streak").assertDoesNotExist()
    }

    @Test
    fun empty_message_is_gone_once_a_session_exists() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_empty)).assertDoesNotExist()
        }
    }

    @Test
    fun totals_section_label_always_shown_but_bests_hidden_without_distance() {
        runBlocking {
            // Treadmill-style session: completed but no distance, so it can't feed a pace/longest-run best.
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 1800, distanceMeters = 0f, completed = true)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_stats_section_totals)).assertExists()
        }
        composeRule.onNodeWithText(string(R.string.history_stats_section_bests)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.history_stats_pace)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.history_stats_longest)).assertDoesNotExist()
    }

    @Test
    fun pace_and_longest_tiles_ignore_incomplete_sessions() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 3000f, completed = false)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_stats_section_totals)).assertExists()
        }
        composeRule.onNodeWithText(string(R.string.history_stats_pace)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.history_stats_longest)).assertDoesNotExist()
    }

    @Test
    fun pace_and_longest_tiles_show_correct_values() {
        runBlocking {
            // 1200s / 4.5km = 266.67 s/km = 4:26 pace; 4.5km is also the longest of the two.
            val id1 = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id1, durationSeconds = 1200, distanceMeters = 4500f, completed = true)
            val id2 = repo().startSession(PROGRAM_ID, week = 1, day = 2)
            repo().finishSession(id2, durationSeconds = 1500, distanceMeters = 3000f, completed = true)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_stats_section_bests)).assertExists()
        }
        composeRule.onNodeWithText(string(R.string.history_stats_pace)).assertExists()
        composeRule.onNodeWithText(string(R.string.workout_pace, "4:26")).assertExists()
        composeRule.onNodeWithText(string(R.string.history_stats_longest)).assertExists()
        composeRule.onNodeWithText("4.50 ${string(R.string.history_stats_km)}").assertExists()
    }

    @Test
    fun calories_tile_appears_alongside_pace_and_longest_when_weight_is_set() {
        runBlocking {
            val prefs = UserPreferences(ApplicationProvider.getApplicationContext())
            prefs.setWeightKg(70f)
            prefs.setWeightUnit(WeightUnit.KG)
            val id = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 1500, distanceMeters = 3000f, completed = true)
        }
        setContent()

        // One kcal tile each in This week, This month, and Totals.
        composeRule.waitUntilAssertion {
            composeRule.onAllNodesWithText(string(R.string.history_stats_calories)).assertCountEquals(3)
        }
        composeRule.onNodeWithText(string(R.string.history_stats_pace)).assertExists()
        composeRule.onNodeWithText(string(R.string.history_stats_longest)).assertExists()
    }

    @Test
    fun a_session_can_be_deleted_from_its_menu() {
        runBlocking {
            val id = repo().startSession(PROGRAM_ID, week = 2, day = 3)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 0f, completed = true)
        }
        setContent()
        val label = string(R.string.history_week_day, 2, 3)
        composeRule.waitUntilAssertion { scrollTo(hasTestTag("session_menu")) }

        composeRule.onNodeWithTag("session_menu").performClick()
        composeRule.onNodeWithTag("session_share").assertExists()
        // No GPS, so no route to export.
        composeRule.onNodeWithTag("session_export_gpx").assertDoesNotExist()
        composeRule.onNodeWithTag("session_delete").performClick()
        composeRule.onNodeWithText(string(R.string.history_delete_confirm)).performClick()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(label, substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun deleting_the_only_run_in_the_last_program_clears_continue_but_not_while_runs_remain() {
        val prefs = UserPreferences(ApplicationProvider.getApplicationContext())
        val vm = HistoryViewModel(ApplicationProvider.getApplicationContext())
        val (first, second) = runBlocking {
            prefs.setLastProgramId(PROGRAM_ID)
            val a = repo().startSession(PROGRAM_ID, week = 1, day = 1)
            repo().finishSession(a, durationSeconds = 600, distanceMeters = 0f, completed = false)
            val b = repo().startSession(PROGRAM_ID, week = 1, day = 2)
            repo().finishSession(b, durationSeconds = 600, distanceMeters = 0f, completed = false)
            repo().observeAllSessions().first().let { all -> all.single { it.id == a } to all.single { it.id == b } }
        }

        vm.deleteSession(first)
        composeRule.waitUntil(5_000) { runBlocking { repo().getSessions(PROGRAM_ID).size == 1 } }
        assertEquals(PROGRAM_ID, runBlocking { prefs.lastProgramId.first() })

        vm.deleteSession(second)
        composeRule.waitUntil(5_000) { runBlocking { prefs.lastProgramId.first() == null } }
    }
}
