package com.hackerapps.c2k.engine

import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.data.model.WorkoutDay
import com.hackerapps.c2k.data.model.WorkoutPlan
import com.hackerapps.c2k.data.prefs.RepeatedWeek

data class NextWorkout(
    val programId: String,
    val displayName: String,
    val week: Int,
    val day: Int,
    val workoutDay: WorkoutDay
)

/**
 * The runner's next workout in the program they're following. Shared by the home screen's
 * Continue card, run reminders, the home-screen widget and the quick-start shortcut, so they all
 * point at the same day.
 */
object NextWorkoutResolver {

    /** The next workout in [lastProgramId], or null with no program or nothing left in it. */
    fun resolve(
        lastProgramId: String?,
        repeated: RepeatedWeek?,
        sessions: List<WorkoutSessionEntity>
    ): NextWorkout? {
        val plan = Programs.all().find { it.programId == lastProgramId } ?: return null
        return next(plan, completedDays(plan, sessions), repeated, sessions)
    }

    fun completedDays(plan: WorkoutPlan, sessions: List<WorkoutSessionEntity>): Set<Pair<Int, Int>> =
        sessions
            .filter { it.programId == plan.programId && it.completed }
            .map { it.week to it.day }
            .toSet()

    fun next(
        plan: WorkoutPlan,
        completedDays: Set<Pair<Int, Int>>,
        repeated: RepeatedWeek? = null,
        sessions: List<WorkoutSessionEntity> = emptyList()
    ): NextWorkout? {
        // A week the runner chose to repeat comes first; once it's done again, the plan's
        // usual next workout (the day they were stuck on) takes over.
        val (week, day) = ProgressionAdvisor.nextInRepeatedWeek(plan, repeated, sessions)
            ?: plan.nextWorkout(completedDays)
            ?: return null
        return NextWorkout(plan.programId, plan.displayName, week, day, plan.weeks[week - 1][day - 1])
    }
}
