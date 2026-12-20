package com.hackerapps.c2k.data.repository

import android.content.Context
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.engine.NextWorkout
import com.hackerapps.c2k.engine.NextWorkoutResolver
import com.hackerapps.c2k.engine.StreakCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** What the home-screen widget and the quick-start shortcut show: the next workout and the streak. */
data class NextRun(val next: NextWorkout?, val streakWeeks: Int)

object NextRunSource {

    fun observe(context: Context, nowMillis: () -> Long = System::currentTimeMillis): Flow<NextRun> {
        val prefs = UserPreferences(context)
        val sessions = (context.applicationContext as C2KApp).sessionRepository.observeAllSessions()
        return combine(prefs.lastProgramId, prefs.repeatedWeek, sessions) { programId, repeated, all ->
            NextRun(
                next = NextWorkoutResolver.resolve(programId, repeated, all),
                streakWeeks = StreakCalculator.compute(all, nowMillis())
            )
        }.distinctUntilChanged()
    }

    suspend fun current(context: Context): NextRun = observe(context).first()
}
