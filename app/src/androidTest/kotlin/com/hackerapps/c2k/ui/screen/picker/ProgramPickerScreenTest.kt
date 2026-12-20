package com.hackerapps.c2k.ui.screen.picker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.ui.navigation.shouldOfferProgramPicker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgramPickerScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var chosen: String? = null
    private var skipped = false
    private var wentBack = false

    private fun setContent(canGoBack: Boolean = false) {
        composeRule.setContent {
            ProgramPickerScreen(
                onChooseProgram = { chosen = it },
                onSkip = { skipped = true },
                onBack = if (canGoBack) ({ wentBack = true }) else null
            )
        }
    }

    private fun string(id: Int) = composeRule.activity.getString(id)
    private fun tap(tag: String) = composeRule.onNodeWithTag(tag).performClick()

    @Test
    fun a_new_runner_is_pointed_at_the_5k_starter() {
        setContent()
        tap("picker_level_none")
        composeRule.onNodeWithTag("picker_result_${Programs.ID_PRE_C25K}").assertExists()
        composeRule.onNodeWithText(string(R.string.program_pre_c25k)).assertExists()

        tap("picker_choose")

        assertEquals(Programs.ID_PRE_C25K, chosen)
    }

    @Test
    fun a_runner_managing_a_minute_or_two_gets_beginner_to_5k_without_a_second_question() {
        setContent()
        tap("picker_level_minutes")
        composeRule.onNodeWithText(string(R.string.picker_goal_question)).assertDoesNotExist()
        composeRule.onNodeWithTag("picker_result_${Programs.ID_C25K}").assertExists()
    }

    @Test
    fun a_5k_runner_is_asked_what_next_and_gets_the_matching_program() {
        setContent()
        tap("picker_level_half_hour")
        composeRule.onNodeWithText(string(R.string.picker_goal_question)).assertExists()

        tap("picker_goal_faster")
        tap("picker_choose")

        assertEquals(Programs.ID_5KI, chosen)
    }

    @Test
    fun an_hour_runner_gets_the_half_marathon_bridge() {
        setContent()
        tap("picker_level_hour")
        composeRule.onNodeWithTag("picker_result_${Programs.ID_BHM}").assertExists()
    }

    @Test
    fun the_back_arrow_steps_back_through_the_questions() {
        setContent()
        tap("picker_level_half_hour")
        tap("picker_goal_longer")
        composeRule.onNodeWithTag("picker_result_${Programs.ID_OHR}").assertExists()

        val back = string(R.string.nav_back)
        composeRule.onNodeWithContentDescription(back).performClick()
        composeRule.onNodeWithText(string(R.string.picker_goal_question)).assertExists()
        composeRule.onNodeWithContentDescription(back).performClick()
        composeRule.onNodeWithText(string(R.string.picker_level_question)).assertExists()
    }

    @Test
    fun on_first_launch_there_is_no_back_arrow_on_the_first_question() {
        setContent(canGoBack = false)
        composeRule.onNodeWithContentDescription(string(R.string.nav_back)).assertDoesNotExist()
    }

    @Test
    fun from_home_the_back_arrow_leaves_the_picker() {
        setContent(canGoBack = true)
        composeRule.onNodeWithContentDescription(string(R.string.nav_back)).performClick()
        assertTrue(wentBack)
    }

    @Test
    fun see_all_programs_skips_the_picker_at_any_step() {
        setContent()
        tap("picker_level_half_hour")
        tap("picker_skip")
        assertTrue(skipped)
        assertNull(chosen)
    }

    @Test
    fun the_picker_is_offered_only_until_it_is_answered_or_the_runner_has_history() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = UserPreferences(app)
        val repo = (app as C2KApp).sessionRepository
        val savedDone = prefs.programPickerDone.first()
        val savedProgram = prefs.lastProgramId.first()
        try {
            repo.observeAllSessions().first().forEach { repo.deleteSession(it.id) }
            prefs.clearLastProgramId()
            prefs.setProgramPickerDone(false)
            assertTrue(shouldOfferProgramPicker(app))

            prefs.setLastProgramId(Programs.ID_C25K)
            assertFalse(shouldOfferProgramPicker(app))
            prefs.clearLastProgramId()

            val id = repo.startSession(Programs.ID_C25K, 1, 1)
            assertFalse(shouldOfferProgramPicker(app))
            repo.deleteSession(id)

            prefs.setProgramPickerDone()
            assertFalse(shouldOfferProgramPicker(app))
        } finally {
            prefs.setProgramPickerDone(savedDone)
            savedProgram?.let { prefs.setLastProgramId(it) }
        }
    }
}
