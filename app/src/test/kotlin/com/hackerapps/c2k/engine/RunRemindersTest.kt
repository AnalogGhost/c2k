package com.hackerapps.c2k.engine

import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.model.Programs
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunRemindersTest {

    private val london = ZoneId.of("Europe/London")

    // 2026-12-14 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = 12, year: Int = 2026, zone: ZoneId = london) =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone)

    private val sixPm = 18 * 60

    @Test
    fun no_days_means_no_reminder() {
        assertNull(RunReminders.nextTrigger(emptySet(), sixPm, at(14, 9)))
    }

    @Test
    fun a_picked_day_before_its_time_reminds_the_same_day() {
        assertEquals(at(14, 18), RunReminders.nextTrigger(setOf(MONDAY), sixPm, at(14, 9)))
    }

    @Test
    fun once_the_time_has_passed_the_next_picked_day_is_used() {
        assertEquals(at(16, 18), RunReminders.nextTrigger(setOf(MONDAY, WEDNESDAY), sixPm, at(14, 19)))
    }

    @Test
    fun exactly_at_the_reminder_time_moves_on_so_it_cannot_fire_twice() {
        assertEquals(at(16, 18), RunReminders.nextTrigger(setOf(MONDAY, WEDNESDAY), sixPm, at(14, 18)))
    }

    @Test
    fun a_single_day_whose_time_has_passed_comes_round_a_week_later() {
        assertEquals(at(21, 18), RunReminders.nextTrigger(setOf(MONDAY), sixPm, at(14, 18, 1)))
    }

    @Test
    fun the_search_wraps_past_the_end_of_the_week() {
        // Saturday 19th → Monday 21st.
        assertEquals(at(21, 7, 30), RunReminders.nextTrigger(setOf(MONDAY), 7 * 60 + 30, at(19, 12)))
    }

    @Test
    fun the_reminder_keeps_its_local_time_across_a_clock_change() {
        // UK clocks go back on 25 October 2026: a 6pm reminder stays at 6pm local time.
        val friday = at(23, 19, month = 10)
        assertEquals(at(28, 18, month = 10), RunReminders.nextTrigger(setOf(WEDNESDAY), sixPm, friday))
    }

    @Test
    fun a_time_in_the_spring_forward_gap_moves_to_just_after_it() {
        // UK clocks go forward at 01:00 on Sunday 29 March 2026; 01:30 doesn't exist that day.
        val saturday = at(28, 12, month = 3)
        val next = RunReminders.nextTrigger(setOf(SUNDAY), 90, saturday)!!
        assertEquals(29, next.dayOfMonth)
        assertEquals(2, next.hour)
        assertEquals(30, next.minute)
    }

    @Test
    fun the_reminder_follows_the_zone_it_is_given() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val next = RunReminders.nextTrigger(setOf(FRIDAY), sixPm, at(14, 9, zone = tokyo))!!
        assertEquals(tokyo, next.zone)
        assertEquals(at(18, 18, zone = tokyo), next)
    }

    private fun session(startedAt: ZonedDateTime, completed: Boolean = true) = WorkoutSessionEntity(
        programId = Programs.ID_C25K, week = 1, day = 1,
        startedAt = startedAt.toInstant().toEpochMilli(),
        durationSeconds = 1800, distanceMeters = 0f, completed = completed
    )

    @Test
    fun reminds_when_nothing_was_run_today() {
        val yesterday = session(at(13, 18))
        assertTrue(RunReminders.shouldRemind(listOf(yesterday), workoutRunning = false, now = at(14, 18)))
    }

    @Test
    fun no_reminder_once_a_workout_was_started_today_even_if_stopped_early() {
        val morning = session(at(14, 7), completed = false)
        assertFalse(RunReminders.shouldRemind(listOf(morning), workoutRunning = false, now = at(14, 18)))
    }

    @Test
    fun no_reminder_while_a_workout_is_running() {
        assertFalse(RunReminders.shouldRemind(emptyList(), workoutRunning = true, now = at(14, 18)))
    }

    @Test
    fun today_is_the_local_day_not_the_utc_one() {
        // 00:30 on the 14th in Tokyo is still the 13th in UTC.
        val tokyo = ZoneId.of("Asia/Tokyo")
        val justAfterMidnight = session(at(14, 0, 30, zone = tokyo))
        assertFalse(RunReminders.shouldRemind(listOf(justAfterMidnight), false, at(14, 18, zone = tokyo)))
    }

    @Test
    fun the_message_names_the_next_day_and_its_length_in_minutes() {
        val next = NextWorkoutResolver.next(Programs.C25K, emptySet())!!
        // Week 1: 5 min warm-up, 8 × (1 min run + 1.5 min walk), 5 min cool-down = 30 min.
        assertEquals(
            ReminderMessage.NextDay(Programs.ID_C25K, 1, 1, 30),
            RunReminders.message(next)
        )
    }

    @Test
    fun without_a_program_the_message_is_generic() {
        assertEquals(ReminderMessage.Generic, RunReminders.message(null))
    }

    @Test
    fun days_round_trip_through_storage() {
        val days = setOf(SUNDAY, MONDAY, WEDNESDAY)
        assertEquals("1,3,7", RunReminders.encodeDays(days))
        assertEquals(days, RunReminders.decodeDays("1,3,7"))
    }

    @Test
    fun unset_days_fall_back_to_monday_wednesday_friday_and_an_empty_pick_stays_empty() {
        assertEquals(setOf(MONDAY, WEDNESDAY, FRIDAY), RunReminders.decodeDays(null))
        assertEquals(emptySet<Any>(), RunReminders.decodeDays(""))
    }

    @Test
    fun stored_days_ignore_anything_that_is_not_a_day() {
        assertEquals(setOf(MONDAY), RunReminders.decodeDays("1,9,x,0"))
    }
}
