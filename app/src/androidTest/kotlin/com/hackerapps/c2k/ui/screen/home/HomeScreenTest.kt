package com.hackerapps.c2k.ui.screen.home

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.prefs.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// HomeScreen shows sessions across every program unfiltered, same as HistoryScreen — clear
// everything it would display rather than assuming other test classes clean up after themselves.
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

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun repo() =
        (ApplicationProvider.getApplicationContext<Application>() as C2KApp).sessionRepository

    private fun prefs() = UserPreferences(ApplicationProvider.getApplicationContext<Application>())

    private fun clearAllSessions() {
        runBlocking {
            repo().observeAllSessions().first().forEach { repo().deleteSession(it.id) }
            // A repeated week or dismissal left by one test would change another's next workout.
            prefs().clearProgression()
            prefs().clearLastProgramId()
        }
    }

    @Before
    fun clearBefore() {
        clearAllSessions()
    }

    @After
    fun clearAfter() {
        clearAllSessions()
    }

    private fun setContent(
        onSelectProgram: (String) -> Unit = {},
        onContinueWorkout: (String, Int, Int) -> Unit = { _, _, _ -> },
        onOpenHistory: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onOpenGuide: () -> Unit = {},
        onOpenContributors: () -> Unit = {},
        onOpenCustomWorkout: () -> Unit = {},
        onOpenProgramPicker: () -> Unit = {}
    ) {
        composeRule.setContent {
            val app = ApplicationProvider.getApplicationContext<Application>()
            HomeScreen(
                onSelectProgram = onSelectProgram,
                onContinueWorkout = onContinueWorkout,
                onOpenHistory = onOpenHistory,
                onOpenSettings = onOpenSettings,
                onOpenGuide = onOpenGuide,
                onOpenContributors = onOpenContributors,
                onOpenCustomWorkout = onOpenCustomWorkout,
                onOpenProgramPicker = onOpenProgramPicker,
                vm = HomeViewModel(app)
            )
        }
    }

    private fun string(resId: Int, vararg args: Any) = composeRule.activity.getString(resId, *args)

    private fun quantityString(resId: Int, quantity: Int, vararg args: Any) =
        composeRule.activity.resources.getQuantityString(resId, quantity, *args)

    @Test
    fun program_list_is_displayed() {
        setContent()
        composeRule.onNodeWithText(string(R.string.program_c25k)).assertExists()
    }

    private fun finishProgram(programId: String) = runBlocking {
        for (day in com.hackerapps.c2k.data.model.Programs.byId(programId).weeks.flatten()) {
            val id = repo().startSession(programId, week = day.week, day = day.day)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 0f, completed = true)
        }
        prefs().setLastProgramId(programId)
    }

    @Test
    fun a_finished_program_suggests_what_to_run_next() {
        finishProgram(com.hackerapps.c2k.data.model.Programs.ID_PRE_C25K)
        var selected: String? = null
        setContent(onSelectProgram = { selected = it })

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("home_finished_program").assertExists()
        }
        composeRule.onNodeWithText(string(R.string.celebration_title, string(R.string.program_pre_c25k))).assertExists()
        composeRule.onNodeWithTag("home_continue_dismiss").assertDoesNotExist()

        composeRule.onNodeWithTag("home_finished_next_C25K").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals("C25K", selected) }
    }

    @Test
    fun a_program_with_no_follow_up_suggests_running_any_again() {
        finishProgram(com.hackerapps.c2k.data.model.Programs.ID_BHM)
        setContent()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.home_finished_no_next)).assertExists()
        }
    }

    @Test
    fun hiding_the_finished_card_clears_the_program() {
        finishProgram(com.hackerapps.c2k.data.model.Programs.ID_PRE_C25K)
        setContent()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("home_finished_dismiss").assertExists()
        }
        composeRule.onNodeWithTag("home_finished_dismiss").performSemanticsAction(SemanticsActions.OnClick)

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("home_finished_program").assertDoesNotExist()
        }
        composeRule.waitUntil(10_000) { runBlocking { prefs().lastProgramId.first() == null } }
    }

    @Test
    fun help_me_choose_opens_the_program_picker() {
        var opened = false
        setContent(onOpenProgramPicker = { opened = true })

        composeRule.onNodeWithTag("home_help_me_choose").performSemanticsAction(SemanticsActions.OnClick)

        composeRule.runOnIdle { assertEquals(true, opened) }
    }

    @Test
    fun clicking_a_program_card_triggers_onSelectProgram() {
        var selected: String? = null
        setContent(onSelectProgram = { selected = it })

        // Invoke the card's click action directly instead of tapping its on-screen position: the
        // streak and continue items load asynchronously above the program list, and when they
        // arrive between locating the card and the tap, the tap lands on the neighbouring card.
        composeRule.onNodeWithText(string(R.string.program_c25k))
            .performSemanticsAction(SemanticsActions.OnClick)

        composeRule.runOnIdle {
            assertEquals("C25K", selected)
        }
    }

    @Test
    fun recent_workout_appears_after_a_completed_session() {
        runBlocking {
            val id = repo().startSession("C25K", week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()

        // "Recent workouts" renders after all 6 program cards in the LazyColumn — off-screen
        // without scrolling (same class of issue as "Day 1" and "Glossary" elsewhere this
        // session, just surfacing as a timeout instead of an immediate failure). Scroll first.
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("home_screen_list")
                .performScrollToNode(hasText(string(R.string.home_recent_workouts)))
        }
        composeRule.onNodeWithText(string(R.string.home_recent_workouts)).assertExists()
    }

    @Test
    fun the_custom_workout_card_opens_the_builder() {
        var opened = false
        setContent(onOpenCustomWorkout = { opened = true })
        composeRule.onNodeWithTag("home_screen_list")
            .performScrollToNode(hasText(string(R.string.custom_workout_desc)))
        composeRule.onNodeWithTag("home_custom_workout").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle { assertEquals(true, opened) }
    }

    @Test
    fun a_recent_custom_workout_shows_its_pattern_without_a_week_and_day() {
        runBlocking {
            val id = repo().startSession("CUSTOM_180_60_8_11", week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()
        val name = string(R.string.custom_workout_name, "3:00", "1:00", 8)
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("home_screen_list").performScrollToNode(hasText(name))
        }
        composeRule.onNodeWithText(name).assertExists()
        composeRule.onNodeWithText(string(R.string.history_week_day, 1, 1), substring = true).assertDoesNotExist()
    }

    @Test
    fun streak_shows_after_completing_a_session_today() {
        runBlocking {
            val id = repo().startSession("C25K", week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(quantityString(R.plurals.home_streak, 1, 1), substring = true).assertExists()
        }
    }

    @Test
    fun top_bar_icons_trigger_their_callbacks() {
        var history = false
        var settings = false
        var guide = false
        var contributors = false
        setContent(
            onOpenHistory = { history = true },
            onOpenSettings = { settings = true },
            onOpenGuide = { guide = true },
            onOpenContributors = { contributors = true }
        )

        composeRule.onNodeWithContentDescription(string(R.string.history_title)).performClick()
        composeRule.onNodeWithContentDescription(string(R.string.settings_title)).performClick()
        composeRule.onNodeWithContentDescription(string(R.string.guide_title)).performClick()
        composeRule.onNodeWithContentDescription(string(R.string.contributors_title)).performClick()

        composeRule.runOnIdle {
            assertEquals(listOf(true, true, true, true), listOf(history, settings, guide, contributors))
        }
    }

    // Finishes C25K week 3 day 1, then stops week 3 day 2 early twice, so Continue points at
    // week 3 day 2 and the runner qualifies for a suggestion to repeat week 2.
    private fun struggleWithC25KWeek3Day2() = runBlocking {
        prefs().setLastProgramId("C25K")
        val done = repo().startSession("C25K", week = 3, day = 1)
        repo().finishSession(done, durationSeconds = 1200, distanceMeters = 2000f, completed = true)
        repeat(2) {
            // startedAt has millisecond resolution; keep each attempt strictly after the last.
            Thread.sleep(5)
            val id = repo().startSession("C25K", week = 3, day = 2)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = false)
        }
    }

    private fun continueText(week: Int, day: Int) =
        string(R.string.home_continue_workout, string(R.string.program_c25k), week, day)

    @Test
    fun repeated_early_stops_suggest_repeating_the_previous_week() {
        struggleWithC25KWeek3Day2()
        setContent()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("progression_suggestion").assertIsDisplayed()
        }
        composeRule.onNodeWithText(
            quantityString(R.plurals.progression_body_repeat_week, 2, 2, 2)
        ).assertExists()
        composeRule.onNodeWithText(continueText(3, 2)).assertExists()
    }

    @Test
    fun accepting_the_suggestion_moves_continue_back_to_the_previous_week() {
        struggleWithC25KWeek3Day2()
        setContent()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("button_progression_accept").assertIsDisplayed()
        }

        composeRule.onNodeWithTag("button_progression_accept").performClick()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(continueText(2, 1)).assertExists()
        }
        composeRule.onNodeWithTag("progression_suggestion").assertDoesNotExist()
    }

    @Test
    fun dismissing_the_suggestion_hides_it_and_keeps_the_next_workout() {
        struggleWithC25KWeek3Day2()
        setContent()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("button_progression_dismiss").assertIsDisplayed()
        }

        composeRule.onNodeWithTag("button_progression_dismiss").performClick()

        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("progression_suggestion").assertDoesNotExist()
        }
        composeRule.onNodeWithText(continueText(3, 2)).assertExists()
    }

    @Test
    fun the_continue_card_can_be_dismissed() {
        runBlocking {
            prefs().setLastProgramId("C25K")
            val id = repo().startSession("C25K", week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()
        composeRule.waitUntilAssertion { composeRule.onNodeWithText(continueText(1, 2)).assertExists() }

        composeRule.onNodeWithTag("home_continue_dismiss").performClick()

        composeRule.waitUntilAssertion { composeRule.onNodeWithText(continueText(1, 2)).assertDoesNotExist() }
        assertEquals(null, runBlocking { prefs().lastProgramId.first() })
    }

    @Test
    fun tapping_a_recent_run_offers_share_and_delete() {
        runBlocking {
            val id = repo().startSession("C25K", week = 1, day = 1)
            repo().finishSession(id, durationSeconds = 600, distanceMeters = 1000f, completed = true)
        }
        setContent()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("home_screen_list").performScrollToNode(hasTestTag("home_recent_session"))
        }

        composeRule.onNodeWithTag("home_recent_session").performClick()
        composeRule.onNodeWithTag("session_share").assertExists()
        composeRule.onNodeWithTag("session_export_gpx").assertExists()
        composeRule.onNodeWithTag("session_delete").performClick()
        composeRule.onNodeWithText(string(R.string.history_delete_confirm)).performClick()

        composeRule.waitUntilAssertion { composeRule.onNodeWithTag("home_recent_session").assertDoesNotExist() }
    }
}
