package com.hackerapps.c2k.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.engine.NextWorkoutResolver
import com.hackerapps.c2k.service.WorkoutService
import com.hackerapps.c2k.testing.SkipProgramPickerRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickStartTest {

    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.ACTIVITY_RECOGNITION
    )

    @get:Rule(order = 1)
    val skipProgramPicker = SkipProgramPickerRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = UserPreferences(app)
    private val repo = (app as C2KApp).sessionRepository
    private var savedGps = true

    private fun clear() = runBlocking {
        repo.observeAllSessions().first().forEach { repo.deleteSession(it.id) }
        prefs.clearLastProgramId()
        prefs.clearProgression()
    }

    @Before
    fun before() {
        clear()
        // No location prompt in the way of the workout starting.
        savedGps = runBlocking { prefs.gpsEnabled.first() }
        runBlocking { prefs.setGpsEnabled(false) }
    }

    @After
    fun after() {
        if (WorkoutService.isRunning.value) {
            app.startService(Intent(app, WorkoutService::class.java).setAction(WorkoutService.ACTION_STOP))
            waitUntil { !WorkoutService.isRunning.value }
        }
        clear()
        runBlocking { prefs.setGpsEnabled(savedGps) }
        ShortcutManagerCompat.removeAllDynamicShortcuts(app)
    }

    private fun waitUntil(timeoutMs: Long = 10_000, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(100)
        }
        return condition()
    }

    @Test
    fun the_target_is_the_runners_next_workout() = runBlocking {
        prefs.setLastProgramId(Programs.ID_C25K)
        val id = repo.startSession(Programs.ID_C25K, 1, 1)
        repo.finishSession(id, 1800, 0f, completed = true)

        assertEquals(QuickStart.Target(Programs.ID_C25K, 1, 2), QuickStart.target(app))
    }

    @Test
    fun without_a_program_there_is_nothing_to_start() = runBlocking {
        assertNull(QuickStart.target(app))
    }

    @Test
    fun the_shortcut_is_published_while_there_is_a_next_workout_and_removed_after() {
        val next = NextWorkoutResolver.next(Programs.C25K, emptySet())
        QuickStart.publishShortcut(app, next)

        val shortcut = ShortcutManagerCompat.getDynamicShortcuts(app).single { it.id == QuickStart.SHORTCUT_ID }
        assertEquals(QuickStart.ACTION_START_NEXT_RUN, shortcut.intent.action)
        assertTrue(shortcut.longLabel.toString().isNotBlank())

        QuickStart.publishShortcut(app, null)
        assertTrue(ShortcutManagerCompat.getDynamicShortcuts(app).none { it.id == QuickStart.SHORTCUT_ID })
    }

    @Test
    fun opening_the_app_from_a_quick_start_tap_starts_the_next_workout() {
        runBlocking { prefs.setLastProgramId(Programs.ID_PRE_C25K) }

        ActivityScenario.launch<MainActivity>(QuickStart.intent(app)).use {
            assertTrue(
                "workout started: ${WorkoutService.currentWorkout.value}",
                waitUntil(15_000) {
                    WorkoutService.currentWorkout.value == WorkoutService.WorkoutInfo(Programs.ID_PRE_C25K, 1, 1)
                }
            )
        }
    }

    @Test
    fun a_plain_launch_starts_nothing() {
        runBlocking { prefs.setLastProgramId(Programs.ID_PRE_C25K) }

        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(2_000)
            assertNull(WorkoutService.currentWorkout.value)
        }
    }
}
