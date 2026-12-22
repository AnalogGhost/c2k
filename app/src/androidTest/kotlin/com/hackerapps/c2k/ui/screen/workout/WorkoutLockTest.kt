package com.hackerapps.c2k.ui.screen.workout

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.Interval
import com.hackerapps.c2k.data.model.IntervalType
import com.hackerapps.c2k.engine.WorkoutState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The workout screen's lock: held for three seconds it locks the controls, and unlocks them. */
@RunWith(AndroidJUnit4::class)
class WorkoutLockTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private val running = WorkoutState.Active(
        currentInterval = Interval(IntervalType.RUN, 90),
        nextInterval = Interval(IntervalType.WALK, 120),
        intervalIndex = 1,
        totalIntervals = 13,
        remainingRunIntervals = 5,
        secondsRemainingInInterval = 60,
        elapsedSessionSeconds = 330,
        sessionId = 1
    )

    private var pauses = 0
    private var resumes = 0
    private var stops = 0
    private var skips = 0

    /** The running (or paused) screen, holding the lock and its hint as WorkoutScreen does. */
    private fun show(paused: Boolean = false, distanceMeters: Float = 0f, pace: String? = null) =
        composeRule.setContent {
            var locked by remember { mutableStateOf(false) }
            var hint by remember { mutableStateOf<Int?>(null) }
            val onLockedChange = { value: Boolean -> locked = value; hint = null }
            val onTooShort = { hint = if (locked) R.string.workout_hold_to_unlock else R.string.workout_hold_to_lock }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (paused) PausedWorkoutContent(
                    state = running, isLandscape = false,
                    locked = locked, lockHint = hint, onLockedChange = onLockedChange, onLockTooShort = onTooShort,
                    onResume = { resumes++ }, onStop = { stops++ }
                ) else ActiveWorkoutContent(
                    state = running, distanceMeters = distanceMeters, pace = pace,
                    gpsActive = distanceMeters > 0f, hasGpsLock = distanceMeters > 0f, treadmillMode = false,
                    isLandscape = false,
                    locked = locked, lockHint = hint, onLockedChange = onLockedChange, onLockTooShort = onTooShort,
                    onPause = { pauses++ }, onPreviousInterval = { skips++ }, onNextInterval = { skips++ },
                    onStop = { stops++ }
                )
            }
        }

    /** Holds the lock button down for [millis], on the test's own clock, then lets go. */
    private fun holdLock(millis: Long) {
        val button = composeRule.onNodeWithTag("workout_lock_button").performScrollTo()
        composeRule.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(millis)
        button.performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    private fun lockHint() = composeRule.onNodeWithTag("workout_lock_hint")

    @Test
    fun holding_three_seconds_locks_the_controls_and_taps_do_nothing() {
        show()
        holdLock(LOCK_HOLD_MILLIS + 200L)

        for (tag in listOf("workout_pause_button", "workout_stop_button", "workout_skip_next_button",
                           "workout_skip_previous_button")) {
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsNotEnabled().performClick()
        }
        assertEquals(0, pauses)
        assertEquals(0, stops)
        assertEquals(0, skips)
    }

    @Test
    fun a_short_tap_says_to_hold_and_leaves_the_controls_alone() {
        show()
        holdLock(500)
        composeRule.onNodeWithText(string(R.string.workout_hold_to_lock)).assertExists()
        composeRule.onNodeWithTag("workout_pause_button").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, pauses)
    }

    @Test
    fun holding_again_unlocks() {
        show()
        holdLock(LOCK_HOLD_MILLIS + 200L)
        // A short tap while locked says how to unlock, and stays locked.
        holdLock(500)
        composeRule.onNodeWithText(string(R.string.workout_hold_to_unlock)).assertExists()
        composeRule.onNodeWithTag("workout_pause_button").assertIsNotEnabled()

        holdLock(LOCK_HOLD_MILLIS + 200L)
        composeRule.onNodeWithTag("workout_pause_button").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, pauses)
        lockHint().assertExists()
    }

    @Test
    fun a_screen_reader_toggles_it_directly() {
        show()
        composeRule.onNodeWithTag("workout_lock_button").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("workout_pause_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("workout_lock_button").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("workout_pause_button").assertIsEnabled()
    }

    @Test
    fun the_paused_screen_locks_too() {
        show(paused = true)
        holdLock(LOCK_HOLD_MILLIS + 200L)
        composeRule.onNodeWithTag("workout_resume_button").performScrollTo().assertIsNotEnabled().performClick()
        composeRule.onNodeWithTag("workout_stop_button").performScrollTo().assertIsNotEnabled().performClick()
        assertEquals(0, resumes)
        assertEquals(0, stops)
    }

    @Test
    fun the_current_pace_is_shown_large_on_a_gps_workout() {
        show(distanceMeters = 1250f, pace = "6:05")
        composeRule.onNodeWithTag("workout_current_pace").assertExists()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.workout_pace, "6:05")).assertExists()
        composeRule.onNodeWithText(string(R.string.workout_current_pace)).assertExists()
    }
}
