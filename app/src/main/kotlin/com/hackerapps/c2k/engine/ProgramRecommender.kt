package com.hackerapps.c2k.engine

import com.hackerapps.c2k.data.model.Programs

/** How long the runner can run without stopping today, the first-launch picker's first question. */
enum class RunningLevel {
    /** Not a minute yet. */
    NONE,
    /** A minute or two. */
    MINUTES,
    /** About 30 minutes, roughly 5K. */
    HALF_HOUR,
    /** An hour. */
    HOUR
}

/** What a runner who can already manage 5K wants next, the picker's second question. */
enum class RunningGoal {
    /** Run 10K. */
    FURTHER,
    /** Run for an hour. */
    LONGER,
    /** Run 5K faster. */
    FASTER
}

/** Turns the first-launch picker's answers into one program. */
object ProgramRecommender {

    /** Only a runner who can already manage 5K has more than one sensible next step. */
    fun needsGoal(level: RunningLevel): Boolean = level == RunningLevel.HALF_HOUR

    fun recommend(level: RunningLevel, goal: RunningGoal? = null): String = when (level) {
        RunningLevel.NONE -> Programs.ID_PRE_C25K
        RunningLevel.MINUTES -> Programs.ID_C25K
        RunningLevel.HALF_HOUR -> when (goal) {
            RunningGoal.LONGER -> Programs.ID_OHR
            RunningGoal.FASTER -> Programs.ID_5KI
            RunningGoal.FURTHER, null -> Programs.ID_B210K
        }
        RunningLevel.HOUR -> Programs.ID_BHM
    }

    /**
     * Whether to open the picker on launch: only for a new runner, never for someone who has run
     * or picked a program already, including everyone upgrading from an earlier version.
     */
    fun shouldOffer(answered: Boolean, hasSessions: Boolean, hasProgram: Boolean): Boolean =
        !answered && !hasSessions && !hasProgram
}
