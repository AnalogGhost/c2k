package com.hackerapps.c2k.engine

import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

/** What a run reminder says: the runner's next program day, or a plain nudge without one. */
sealed interface ReminderMessage {
    data class NextDay(val programId: String, val week: Int, val day: Int, val minutes: Int) : ReminderMessage
    data object Generic : ReminderMessage
}

/** When run reminders fire and whether one is worth showing. Pure, so it runs on the JVM. */
object RunReminders {

    const val DEFAULT_MINUTE_OF_DAY = 18 * 60
    val DEFAULT_DAYS: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)

    /**
     * The first reminder strictly after [now]: on one of [days] at [minuteOfDay] local time, in
     * [now]'s zone. Null when no day is picked. A time that falls in a daylight-saving gap moves
     * forward by the gap's length, as [ZonedDateTime.of] does.
     */
    fun nextTrigger(days: Set<DayOfWeek>, minuteOfDay: Int, now: ZonedDateTime): ZonedDateTime? {
        if (days.isEmpty()) return null
        val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
        // Eight days covers "today, but the time has passed" with today the only picked day.
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (date.dayOfWeek !in days) continue
            val candidate = ZonedDateTime.of(date, time, now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    /**
     * Whether a reminder due at [now] should show: not when a workout is running, and not when
     * the runner has already started one today, finished or not.
     */
    fun shouldRemind(sessions: List<WorkoutSessionEntity>, workoutRunning: Boolean, now: ZonedDateTime): Boolean {
        if (workoutRunning) return false
        val today = now.toLocalDate()
        return sessions.none { Instant.ofEpochMilli(it.startedAt).atZone(now.zone).toLocalDate() == today }
    }

    fun message(next: NextWorkout?): ReminderMessage =
        if (next == null) ReminderMessage.Generic
        else ReminderMessage.NextDay(
            next.programId, next.week, next.day,
            minutes = (next.workoutDay.totalDurationSeconds + 30) / 60
        )

    /** Days stored as ISO numbers ("1,3,5" for Monday, Wednesday, Friday). */
    fun encodeDays(days: Set<DayOfWeek>): String = days.map { it.value }.sorted().joinToString(",")

    fun decodeDays(stored: String?): Set<DayOfWeek> =
        stored?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n in 1..7 }?.let(DayOfWeek::of) }
            ?.toSet()
            ?: DEFAULT_DAYS
}
