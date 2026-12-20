package com.hackerapps.c2k.service

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.ui.programName
import java.time.DayOfWeek
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RunReminderSchedulerTest {

    @get:Rule
    val notifications: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = UserPreferences(app)
    private val repo = (app as C2KApp).sessionRepository
    private val notificationManager = app.getSystemService(NotificationManager::class.java)

    private fun reset() = runBlocking {
        prefs.setRemindersEnabled(false)
        prefs.setReminderDays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        prefs.setReminderMinuteOfDay(18 * 60)
        prefs.clearLastProgramId()
        prefs.clearProgression()
        repo.observeAllSessions().first().forEach { repo.deleteSession(it.id) }
        RunReminderScheduler.reschedule(app)
        notificationManager.cancel(RunReminderScheduler.NOTIFICATION_ID)
    }

    @Before fun before() = reset()
    @After fun after() = reset()

    private fun postedReminderText(): String? =
        notificationManager.activeNotifications
            .firstOrNull { it.id == RunReminderScheduler.NOTIFICATION_ID }
            ?.notification?.extras?.getCharSequence("android.text")?.toString()

    // notify() hands the notification to the system asynchronously.
    private fun awaitReminderText(timeoutMs: Long = 5_000): String? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            postedReminderText()?.let { return it }
            Thread.sleep(50)
        }
        return null
    }

    @Test
    fun turning_reminders_on_sets_an_alarm_for_the_next_picked_day() = runBlocking {
        prefs.setRemindersEnabled(true)
        prefs.setReminderDays(setOf(DayOfWeek.WEDNESDAY))
        prefs.setReminderMinuteOfDay(7 * 60)
        // A Monday at noon.
        val monday = ZonedDateTime.parse("2026-12-14T12:00:00Z[UTC]")

        val next = RunReminderScheduler.reschedule(app, monday)

        assertEquals(ZonedDateTime.parse("2026-12-16T07:00:00Z[UTC]"), next)
        assertTrue(RunReminderScheduler.isScheduled(app))
    }

    @Test
    fun turning_reminders_off_cancels_the_alarm() = runBlocking {
        prefs.setRemindersEnabled(true)
        RunReminderScheduler.reschedule(app)
        assertTrue(RunReminderScheduler.isScheduled(app))

        prefs.setRemindersEnabled(false)
        assertNull(RunReminderScheduler.reschedule(app))

        assertFalse(RunReminderScheduler.isScheduled(app))
    }

    @Test
    fun unpicking_every_day_cancels_the_alarm() = runBlocking {
        prefs.setRemindersEnabled(true)
        RunReminderScheduler.reschedule(app)
        prefs.setReminderDays(emptySet())

        assertNull(RunReminderScheduler.reschedule(app))
        assertFalse(RunReminderScheduler.isScheduled(app))
    }

    @Test
    fun a_due_reminder_names_the_runners_next_workout() = runBlocking {
        prefs.setRemindersEnabled(true)
        prefs.setLastProgramId(Programs.ID_C25K)

        assertTrue(RunReminderScheduler.remindIfDue(app))

        val text = awaitReminderText()
        assertNotNull(text)
        val expected = app.getString(R.string.reminder_text_next_day, programName(app, Programs.ID_C25K), 1, 1, 30)
        assertEquals(expected, text)
    }

    @Test
    fun a_reminder_for_a_program_day_can_start_it_straight_away() {
        val next = com.hackerapps.c2k.engine.NextWorkoutResolver.next(Programs.C25K, emptySet())
        val n = RunReminderScheduler.buildNotification(app, com.hackerapps.c2k.engine.RunReminders.message(next))
        assertEquals(listOf(app.getString(R.string.widget_start)), n.actions.map { it.title.toString() })

        val generic = RunReminderScheduler.buildNotification(app, com.hackerapps.c2k.engine.ReminderMessage.Generic)
        assertNull(generic.actions)
    }

    @Test
    fun without_a_program_the_reminder_is_a_plain_nudge() = runBlocking {
        prefs.setRemindersEnabled(true)

        assertTrue(RunReminderScheduler.remindIfDue(app))

        assertEquals(app.getString(R.string.reminder_text_generic), awaitReminderText())
    }

    @Test
    fun no_reminder_after_a_run_today() = runBlocking {
        prefs.setRemindersEnabled(true)
        val id = repo.startSession(Programs.ID_C25K, 1, 1)
        repo.finishSession(id, 1800, 0f, completed = true)

        assertFalse(RunReminderScheduler.remindIfDue(app))
        assertNull(postedReminderText())
    }

    @Test
    fun no_reminder_once_reminders_are_off() = runBlocking {
        assertFalse(RunReminderScheduler.remindIfDue(app))
        assertNull(postedReminderText())
    }
}
