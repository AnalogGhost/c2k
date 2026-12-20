package com.hackerapps.c2k.engine

import com.hackerapps.c2k.data.model.Interval
import com.hackerapps.c2k.data.model.IntervalType

/**
 * A workout's progress as the lock screen and status bar show it: the whole workout as one bar
 * split into its intervals, how far along it is, and the time left in the current interval for
 * the status bar chip. Built from the same state as the workout screen, so they never disagree.
 */
data class LiveProgress(
    val segments: List<Segment>,
    /** Seconds of the workout done, the bar's filled length. */
    val progressSeconds: Int,
    val totalSeconds: Int,
    val secondsRemainingInInterval: Int,
    val currentType: IntervalType
) {
    data class Segment(val seconds: Int, val type: IntervalType)

    /** "1:23", the time left in the current interval. */
    val chipText: String get() = clock(secondsRemainingInInterval)

    companion object {
        /**
         * Null when [intervals] doesn't match [state] (an index past the end), so a stale
         * notification is skipped rather than drawn wrong.
         */
        fun of(intervals: List<Interval>, state: WorkoutState.Active): LiveProgress? {
            if (state.intervalIndex !in intervals.indices) return null
            val done = intervals.take(state.intervalIndex).sumOf { it.durationSeconds }
            val current = intervals[state.intervalIndex]
            val intoCurrent = (current.durationSeconds - state.secondsRemainingInInterval)
                .coerceIn(0, current.durationSeconds)
            return LiveProgress(
                segments = intervals.map { Segment(it.durationSeconds, it.type) },
                progressSeconds = done + intoCurrent,
                totalSeconds = intervals.sumOf { it.durationSeconds },
                secondsRemainingInInterval = state.secondsRemainingInInterval.coerceAtLeast(0),
                currentType = current.type
            )
        }

        fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
    }
}
