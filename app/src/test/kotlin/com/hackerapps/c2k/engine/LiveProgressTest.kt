package com.hackerapps.c2k.engine

import com.hackerapps.c2k.data.model.Interval
import com.hackerapps.c2k.data.model.IntervalType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveProgressTest {

    private val intervals = listOf(
        Interval(IntervalType.WARMUP, 300),
        Interval(IntervalType.RUN, 60),
        Interval(IntervalType.WALK, 90),
        Interval(IntervalType.COOLDOWN, 300)
    )

    private fun active(index: Int, remaining: Int) = WorkoutState.Active(
        currentInterval = intervals[index],
        nextInterval = intervals.getOrNull(index + 1),
        intervalIndex = index,
        totalIntervals = intervals.size,
        remainingRunIntervals = 1,
        secondsRemainingInInterval = remaining,
        elapsedSessionSeconds = 0,
        sessionId = 1
    )

    @Test
    fun the_bar_has_one_segment_per_interval_with_its_length_and_type() {
        val live = LiveProgress.of(intervals, active(0, 300))!!
        assertEquals(
            listOf(
                LiveProgress.Segment(300, IntervalType.WARMUP),
                LiveProgress.Segment(60, IntervalType.RUN),
                LiveProgress.Segment(90, IntervalType.WALK),
                LiveProgress.Segment(300, IntervalType.COOLDOWN)
            ),
            live.segments
        )
        assertEquals(750, live.totalSeconds)
    }

    @Test
    fun progress_is_the_finished_intervals_plus_time_into_the_current_one() {
        // Warm-up done (300) and 45 of the run's 60 seconds.
        val live = LiveProgress.of(intervals, active(1, 15))!!
        assertEquals(345, live.progressSeconds)
        assertEquals(IntervalType.RUN, live.currentType)
    }

    @Test
    fun the_chip_shows_the_time_left_in_the_interval() {
        assertEquals("0:15", LiveProgress.of(intervals, active(1, 15))!!.chipText)
        assertEquals("5:00", LiveProgress.of(intervals, active(3, 300))!!.chipText)
    }

    @Test
    fun the_start_of_the_workout_is_at_zero_and_the_end_is_full() {
        assertEquals(0, LiveProgress.of(intervals, active(0, 300))!!.progressSeconds)
        assertEquals(750, LiveProgress.of(intervals, active(3, 0))!!.progressSeconds)
    }

    @Test
    fun remaining_time_beyond_the_interval_never_drives_progress_backwards() {
        val live = LiveProgress.of(intervals, active(1, 999))!!
        assertEquals(300, live.progressSeconds)
    }

    @Test
    fun an_index_past_the_intervals_draws_nothing() {
        val state = active(1, 10).copy(intervalIndex = 9)
        assertNull(LiveProgress.of(intervals, state))
        assertNull(LiveProgress.of(emptyList(), active(0, 10)))
    }
}
