package com.hackerapps.c2k.ui.screen.custom

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.CustomWorkout
import com.hackerapps.c2k.data.prefs.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomWorkoutScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val prefs get() = UserPreferences(app)

    private fun clearSaved() = runBlocking {
        prefs.customWorkouts.first().forEach { prefs.deleteCustomWorkout(it) }
    }

    @Before fun before() = clearSaved()
    @After fun after() = clearSaved()

    private var started: String? = null

    private fun setContent() {
        composeRule.setContent {
            CustomWorkoutScreen(onStartWorkout = { started = it }, onBack = {}, vm = CustomWorkoutViewModel(app))
        }
    }

    private fun string(resId: Int, vararg args: Any) = composeRule.activity.getString(resId, *args)
    private fun value(tag: String) = composeRule.onNodeWithTag("custom_${tag}_value")

    @Test
    fun the_editor_starts_on_beginner_week_one_and_steps_through_values() {
        setContent()
        value("run").assertTextEquals("1:00")
        value("walk").assertTextEquals("1:30")
        value("repeats").assertTextEquals("× 8")

        composeRule.onNodeWithTag("custom_run_more").performClick()
        composeRule.onNodeWithTag("custom_repeats_less").performClick()
        value("run").assertTextEquals("1:30")
        value("repeats").assertTextEquals("× 7")
        composeRule.onNodeWithText(string(R.string.custom_workout_name, "1:30", "1:30", 7)).assertExists()
    }

    @Test
    fun with_no_walk_there_is_nothing_to_repeat() {
        setContent()
        repeat(CustomWorkout.WALK_STEPS.size) { composeRule.onNodeWithTag("custom_walk_less").performClick() }
        value("walk").assertTextEquals(string(R.string.custom_workout_walk_none))
        value("repeats").assertTextEquals("× 1")
        composeRule.onNodeWithTag("custom_repeats_more").assertIsNotEnabled()
        composeRule.onNodeWithTag("custom_walk_less").assertIsNotEnabled()
        composeRule.onNodeWithText(string(R.string.custom_workout_name_continuous, "1:00")).assertExists()
    }

    @Test
    fun start_runs_the_pattern_and_saves_it_for_next_time() {
        setContent()
        composeRule.onNodeWithTag("custom_warmup_switch").performClick()
        composeRule.onNodeWithTag("custom_warmup_switch").assertIsOff()
        composeRule.onNodeWithTag("custom_workout_start").performClick()

        val expected = CustomWorkout(runSeconds = 60, walkSeconds = 90, repeats = 8, warmup = false)
        composeRule.runOnIdle { assertEquals(expected.id, started) }
        composeRule.waitUntil(5_000) { runBlocking { prefs.customWorkouts.first() } == listOf(expected) }
        composeRule.onNodeWithTag("custom_workout_list")
            .performScrollToNode(hasText(string(R.string.custom_workout_saved)))
    }

    @Test
    fun a_saved_workout_can_be_loaded_started_and_deleted() {
        val saved = CustomWorkout(runSeconds = 300, walkSeconds = 60, repeats = 4)
        runBlocking { prefs.saveCustomWorkout(saved) }
        setContent()
        val name = string(R.string.custom_workout_name, "5:00", "1:00", 4)
        composeRule.onNodeWithTag("custom_workout_list").performScrollToNode(hasText(name))

        composeRule.onNodeWithText(name).performClick()
        value("run").assertTextEquals("5:00")
        value("repeats").assertTextEquals("× 4")

        composeRule.onNodeWithContentDescription(string(R.string.custom_workout_delete)).performClick()
        composeRule.waitUntil(5_000) { runBlocking { prefs.customWorkouts.first() }.isEmpty() }
        composeRule.onNodeWithText(string(R.string.custom_workout_saved)).assertDoesNotExist()
    }
}
