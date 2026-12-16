package com.hackerapps.c2k.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.CustomWorkout
import com.hackerapps.c2k.data.model.Programs

/**
 * The name a runner sees for any program id: a built-in program's translated name, a custom
 * workout's pattern ("Run 3:00, walk 1:00 × 8"), or the raw id for a program this version
 * doesn't have.
 */
fun programName(context: Context, programId: String): String {
    programNameRes(programId)?.let { return context.getString(it) }
    CustomWorkout.parse(programId)?.let { return customWorkoutName(context, it) }
    return programId
}

fun customWorkoutName(context: Context, workout: CustomWorkout): String =
    if (workout.walkSeconds == 0) {
        context.getString(R.string.custom_workout_name_continuous, CustomWorkout.clock(workout.runSeconds))
    } else {
        context.getString(
            R.string.custom_workout_name,
            CustomWorkout.clock(workout.runSeconds), CustomWorkout.clock(workout.walkSeconds), workout.repeats
        )
    }

@Composable
fun programName(programId: String): String {
    LocalConfiguration.current // re-read when the language changes, as stringResource does
    return programName(LocalContext.current, programId)
}

/**
 * "Beginner to 5K  •  Week 2, Day 3", or just the name for a custom workout, which has no weeks.
 * [separator] goes between the two.
 */
fun programDayLabel(context: Context, programId: String, week: Int, day: Int, separator: String = "  •  ", nameFirst: Boolean = true): String {
    val name = programName(context, programId)
    if (CustomWorkout.isCustom(programId)) return name
    val weekDay = context.getString(R.string.history_week_day, week, day)
    return if (nameFirst) "$name$separator$weekDay" else "$weekDay$separator$name"
}

@Composable
fun programDayLabel(programId: String, week: Int, day: Int, separator: String = "  •  ", nameFirst: Boolean = true): String {
    LocalConfiguration.current
    return programDayLabel(LocalContext.current, programId, week, day, separator, nameFirst)
}

@StringRes
fun programNameRes(programId: String): Int? = when (programId) {
    Programs.ID_PRE_C25K -> R.string.program_pre_c25k
    Programs.ID_C25K  -> R.string.program_c25k
    Programs.ID_C210K -> R.string.program_c210k
    Programs.ID_B210K -> R.string.program_b210k
    Programs.ID_OHR   -> R.string.program_ohr
    Programs.ID_5KI   -> R.string.program_5ki
    Programs.ID_BHM   -> R.string.program_bhm
    else -> null
}

@StringRes
fun programDescRes(programId: String): Int? = when (programId) {
    Programs.ID_PRE_C25K -> R.string.program_pre_c25k_desc
    Programs.ID_C25K  -> R.string.program_c25k_desc
    Programs.ID_C210K -> R.string.program_c210k_desc
    Programs.ID_B210K -> R.string.program_b210k_desc
    Programs.ID_OHR   -> R.string.program_ohr_desc
    Programs.ID_5KI   -> R.string.program_5ki_desc
    Programs.ID_BHM   -> R.string.program_bhm_desc
    else -> null
}

@StringRes
fun programPrereqRes(programId: String): Int? = when (programId) {
    Programs.ID_C210K -> R.string.program_prereq_after_c25k
    Programs.ID_B210K -> R.string.program_prereq_after_c25k
    Programs.ID_OHR   -> R.string.program_prereq_after_b210k_or_c25k
    Programs.ID_5KI   -> R.string.program_prereq_for_5k_runners
    Programs.ID_BHM   -> R.string.program_prereq_for_60min_runners
    else -> null
}
