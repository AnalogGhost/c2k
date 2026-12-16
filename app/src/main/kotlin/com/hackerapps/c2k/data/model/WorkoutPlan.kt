package com.hackerapps.c2k.data.model

data class WorkoutDay(
    val week: Int,
    val day: Int,
    val intervals: List<Interval>
) {
    val totalDurationSeconds: Int get() = intervals.sumOf { it.durationSeconds }

    /**
     * Drops the warm-up and/or cool-down intervals, for users who already warm up getting to
     * their run or cool down on the way home (issue #43) — the run/walk intervals that are the
     * actual program are untouched. Every program day has at least one RUN interval outside the
     * warm-up/cool-down, so this never empties the list.
     */
    fun skipping(warmup: Boolean, cooldown: Boolean): WorkoutDay =
        copy(
            intervals = intervals.filterNot {
                (warmup && it.type == IntervalType.WARMUP) || (cooldown && it.type == IntervalType.COOLDOWN)
            }
        )
}

data class WorkoutPlan(
    val programId: String,
    val displayName: String,
    val description: String,
    val weeks: List<List<WorkoutDay>>,
    val prerequisite: String? = null
) {
    val totalWeeks: Int get() = weeks.size

    /**
     * The day as it will actually be run, with the skip warm-up/cool-down settings applied. A
     * custom workout's own warm-up and cool-down switches already say what the runner wants, so
     * the settings leave it alone.
     */
    fun workoutDay(week: Int, day: Int, skipWarmup: Boolean, skipCooldown: Boolean): WorkoutDay {
        val workoutDay = weeks[week - 1][day - 1]
        return if (CustomWorkout.isCustom(programId)) workoutDay
        else workoutDay.skipping(warmup = skipWarmup, cooldown = skipCooldown)
    }

    /**
     * The (week, day) to suggest next: the first uncompleted day *after* the latest completed
     * one, in plan order. Scanning for the earliest gap instead would point users who
     * deliberately skip ahead (e.g. start at week 3 because weeks 1-2 are too easy) back at
     * week 1 day 1 forever. Null when nothing remains after the latest completed day.
     */
    fun nextWorkout(completedDays: Set<Pair<Int, Int>>): Pair<Int, Int>? {
        val ordered = weeks.flatten().map { it.week to it.day }
        val lastCompletedIdx = ordered.indexOfLast { it in completedDays }
        return ordered.drop(lastCompletedIdx + 1).firstOrNull { it !in completedDays }
    }
}
