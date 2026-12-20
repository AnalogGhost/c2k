package com.hackerapps.c2k.ui.navigation

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.engine.ProgramRecommender
import com.hackerapps.c2k.ui.QuickStart
import com.hackerapps.c2k.ui.screen.picker.ProgramPickerScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hackerapps.c2k.ui.screen.contributors.ContributorsScreen
import com.hackerapps.c2k.ui.screen.custom.CustomWorkoutScreen
import com.hackerapps.c2k.ui.screen.guide.GuideScreen
import com.hackerapps.c2k.ui.screen.history.HistoryScreen
import com.hackerapps.c2k.ui.screen.home.HomeScreen
import com.hackerapps.c2k.ui.screen.program.ProgramSelectScreen
import com.hackerapps.c2k.ui.screen.settings.SettingsScreen
import com.hackerapps.c2k.ui.screen.workout.WorkoutScreen

object Routes {
    const val HOME     = "home"
    const val PROGRAM  = "program/{programId}"
    const val WORKOUT  = "workout/{programId}/{week}/{day}"
    const val HISTORY  = "history"
    const val SETTINGS = "settings"
    const val GUIDE         = "guide"
    const val CONTRIBUTORS  = "contributors"
    const val CUSTOM        = "custom"
    const val PICKER        = "picker"

    fun program(programId: String) = "program/$programId"
    fun workout(programId: String, week: Int, day: Int) = "workout/$programId/$week/$day"
}

/** Whether to open the program picker on launch; see [ProgramRecommender.shouldOffer]. */
suspend fun shouldOfferProgramPicker(context: Context): Boolean {
    val prefs = UserPreferences(context)
    val sessions = (context.applicationContext as C2KApp).sessionRepository.observeAllSessions().first()
    return ProgramRecommender.shouldOffer(
        answered = prefs.programPickerDone.first(),
        hasSessions = sessions.isNotEmpty(),
        hasProgram = prefs.lastProgramId.first() != null
    )
}

@Composable
fun NavGraph(quickStartRequested: Boolean = false, onQuickStartHandled: () -> Unit = {}) {
    val context = LocalContext.current
    // Decided once, before anything shows, so a new runner never sees home flash first. Saved, so
    // the graph keeps the same start destination when the activity is recreated.
    var startDestination by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (startDestination == null) {
            startDestination = if (shouldOfferProgramPicker(context)) Routes.PICKER else Routes.HOME
        }
    }
    val start = startDestination ?: return
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    // Leaving the picker either way: home goes to the bottom of a fresh back stack, so Back from
    // a chosen program returns there however the picker was reached.
    fun leavePicker(programId: String?) {
        scope.launch { UserPreferences(context).setProgramPickerDone() }
        navController.navigate(Routes.HOME) { popUpTo(navController.graph.id) { inclusive = true } }
        programId?.let { navController.navigate(Routes.program(it)) }
    }

    // A widget, shortcut or reminder asked for the next workout: open it over home. With no
    // workout to start (no program, or it's finished) home is the right place to land.
    LaunchedEffect(quickStartRequested) {
        if (!quickStartRequested) return@LaunchedEffect
        QuickStart.target(context)?.let { target ->
            navController.navigate(Routes.workout(target.programId, target.week, target.day)) {
                popUpTo(Routes.HOME)
                launchSingleTop = true
            }
        }
        onQuickStartHandled()
    }

    NavHost(navController = navController, startDestination = start) {

        composable(Routes.PICKER) {
            ProgramPickerScreen(
                onChooseProgram = { leavePicker(it) },
                onSkip = { leavePicker(null) },
                // From home there's somewhere to go back to; on first launch Back leaves the app.
                onBack = if (navController.previousBackStackEntry != null) {
                    { navController.popBackStack() }
                } else null
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onSelectProgram      = { navController.navigate(Routes.program(it)) },
                onContinueWorkout    = { programId, week, day ->
                    navController.navigate(Routes.workout(programId, week, day))
                },
                onOpenHistory        = { navController.navigate(Routes.HISTORY) },
                onOpenSettings       = { navController.navigate(Routes.SETTINGS) },
                onOpenGuide          = { navController.navigate(Routes.GUIDE) },
                onOpenContributors   = { navController.navigate(Routes.CONTRIBUTORS) },
                onOpenCustomWorkout  = { navController.navigate(Routes.CUSTOM) },
                onOpenProgramPicker  = { navController.navigate(Routes.PICKER) }
            )
        }

        composable(
            route = Routes.PROGRAM,
            arguments = listOf(navArgument("programId") { type = NavType.StringType })
        ) { backStack ->
            val programId = backStack.arguments!!.getString("programId")!!
            ProgramSelectScreen(
                programId = programId,
                onStartWorkout = { week, day ->
                    navController.navigate(Routes.workout(programId, week, day))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.WORKOUT,
            arguments = listOf(
                navArgument("programId") { type = NavType.StringType },
                navArgument("week")      { type = NavType.IntType },
                navArgument("day")       { type = NavType.IntType }
            )
        ) { backStack ->
            val args = backStack.arguments!!
            WorkoutScreen(
                programId = args.getString("programId")!!,
                week      = args.getInt("week"),
                day       = args.getInt("day"),
                onFinished = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onOpenProgram = { programId ->
                    navController.navigate(Routes.program(programId)) { popUpTo(Routes.HOME) }
                }
            )
        }

        composable(Routes.CUSTOM) {
            CustomWorkoutScreen(
                onStartWorkout = { programId -> navController.navigate(Routes.workout(programId, 1, 1)) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.HISTORY) {
            HistoryScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.GUIDE) {
            GuideScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.CONTRIBUTORS) {
            ContributorsScreen(onBack = { navController.popBackStack() })
        }
    }
}
