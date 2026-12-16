package com.hackerapps.c2k.data.model

/**
 * A run/walk workout the runner builds themselves (issue #54): warm-up on or off, run X, walk Y,
 * repeated N times, cool-down on or off.
 *
 * The whole pattern is encoded in its [id], which is saved as the session's program id. History,
 * streaks, summaries, GPX and backups then work unchanged, a past workout still shows what was
 * run after the pattern is deleted, and an older app version that reads a backup skips these
 * sessions like any program it doesn't know. Each one runs as week 1, day 1 of a one-day plan.
 */
data class CustomWorkout(
    val runSeconds: Int,
    val walkSeconds: Int,
    val repeats: Int,
    val warmup: Boolean = true,
    val cooldown: Boolean = true
) {
    init {
        require(runSeconds in RUN_STEPS.first()..RUN_STEPS.last()) { "run $runSeconds" }
        require(walkSeconds in WALK_STEPS.first()..WALK_STEPS.last()) { "walk $walkSeconds" }
        require(repeats in REPEATS) { "repeats $repeats" }
        require(walkSeconds > 0 || repeats == 1) { "a continuous run has no repeats" }
    }

    val id: String get() = "$PREFIX${runSeconds}_${walkSeconds}_${repeats}_${flag(warmup)}${flag(cooldown)}"

    val intervals: List<Interval> get() = buildList {
        if (warmup) add(Interval(IntervalType.WARMUP, WARMUP_SECONDS))
        repeat(repeats) {
            add(Interval(IntervalType.RUN, runSeconds))
            if (walkSeconds > 0) add(Interval(IntervalType.WALK, walkSeconds))
        }
        if (cooldown) add(Interval(IntervalType.COOLDOWN, WARMUP_SECONDS))
    }

    val totalSeconds: Int get() = intervals.sumOf { it.durationSeconds }

    /** English name, for places with no translated strings (tests, logs). The UI uses [CustomWorkoutText]. */
    val englishName: String get() =
        if (walkSeconds == 0) "Run ${clock(runSeconds)}"
        else "Run ${clock(runSeconds)}, walk ${clock(walkSeconds)} × $repeats"

    fun toPlan(): WorkoutPlan = WorkoutPlan(
        programId = id,
        displayName = englishName,
        description = "",
        weeks = listOf(listOf(WorkoutDay(1, 1, intervals)))
    )

    companion object {
        const val PREFIX = "CUSTOM_"
        const val WARMUP_SECONDS = 300

        /** Run lengths the editor steps through, in seconds: 15 seconds to an hour. */
        val RUN_STEPS = listOf(
            15, 30, 45, 60, 90, 120, 150, 180, 240, 300, 360, 420, 480, 540, 600,
            720, 900, 1200, 1500, 1800, 2400, 2700, 3000, 3600
        )

        /** Walk lengths, in seconds. 0 means no walk: one continuous run, so repeats is 1. */
        val WALK_STEPS = listOf(0, 15, 30, 45, 60, 90, 120, 150, 180, 240, 300, 360, 480, 600)

        val REPEATS = 1..30

        /** A first pattern for the editor: Beginner to 5K's week 1. */
        val DEFAULT = CustomWorkout(runSeconds = 60, walkSeconds = 90, repeats = 8)

        fun isCustom(programId: String): Boolean = programId.startsWith(PREFIX)

        /** The pattern a program id encodes, or null if it isn't a valid custom workout id. */
        fun parse(programId: String): CustomWorkout? {
            if (!isCustom(programId)) return null
            val parts = programId.removePrefix(PREFIX).split('_')
            if (parts.size != 4 || parts[3].length != 2 || parts[3].any { it != '0' && it != '1' }) return null
            val run = parts[0].toIntOrNull() ?: return null
            val walk = parts[1].toIntOrNull() ?: return null
            val repeats = parts[2].toIntOrNull() ?: return null
            return runCatching {
                CustomWorkout(run, walk, repeats, warmup = parts[3][0] == '1', cooldown = parts[3][1] == '1')
            }.getOrNull()
        }

        /** "1:30", "10:00", "1:00:00". */
        fun clock(seconds: Int): String {
            val h = seconds / 3600
            val m = seconds % 3600 / 60
            val s = seconds % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }

        /** The step after or before [value] in [steps], staying at the ends. */
        fun step(steps: List<Int>, value: Int, up: Boolean): Int {
            val i = steps.indexOfFirst { it >= value }.let { if (it < 0) steps.lastIndex else it }
            return when {
                up && steps[i] > value -> steps[i]
                up -> steps[minOf(i + 1, steps.lastIndex)]
                else -> steps[maxOf(i - 1, 0)]
            }
        }

        private fun flag(on: Boolean) = if (on) '1' else '0'
    }
}
