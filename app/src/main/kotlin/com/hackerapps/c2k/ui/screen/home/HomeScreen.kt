package com.hackerapps.c2k.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.model.WorkoutPlan
import com.hackerapps.c2k.engine.NextWorkout
import com.hackerapps.c2k.engine.ProgressionSuggestion
import com.hackerapps.c2k.service.WorkoutService
import com.hackerapps.c2k.ui.programDescRes
import com.hackerapps.c2k.ui.programDayLabel
import com.hackerapps.c2k.ui.programName
import com.hackerapps.c2k.ui.programNameRes
import com.hackerapps.c2k.ui.programPrereqRes
import com.hackerapps.c2k.ui.screen.history.HistoryViewModel
import com.hackerapps.c2k.ui.screen.history.SessionActions
import com.hackerapps.c2k.ui.screen.history.SessionMenu
import com.hackerapps.c2k.ui.screen.history.rememberSessionActions
import com.hackerapps.c2k.ui.screen.program.WorkoutPreviewSheet
import com.hackerapps.c2k.ui.theme.GreenText
import com.hackerapps.c2k.ui.theme.RunOrangeText
import com.hackerapps.c2k.ui.theme.RunOrange
import com.hackerapps.c2k.ui.theme.WarmCoolGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onSelectProgram: (String) -> Unit,
    onContinueWorkout: (programId: String, week: Int, day: Int) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenContributors: () -> Unit,
    onOpenCustomWorkout: () -> Unit = {},
    onOpenProgramPicker: () -> Unit = {},
    vm: HomeViewModel = viewModel(),
    historyVm: HistoryViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val sessionActions = rememberSessionActions(historyVm)

    // Preview sheet state for the "Continue" shortcut
    var showContinuePreview by remember { mutableStateOf(false) }

    state.nextWorkout?.let { next ->
        if (showContinuePreview) {
            WorkoutPreviewSheet(
                week = next.week,
                day = next.day,
                workoutDay = next.workoutDay,
                isCompleted = false,
                onDismiss = { showContinuePreview = false },
                onStart = {
                    showContinuePreview = false
                    onContinueWorkout(next.programId, next.week, next.day)
                }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_title)) },
                actions = {
                    IconButton(onClick = onOpenContributors) {
                        Icon(Icons.Default.People, contentDescription = stringResource(R.string.contributors_title))
                    }
                    IconButton(onClick = onOpenGuide) {
                        Icon(Icons.Default.MenuBook, contentDescription = stringResource(R.string.guide_title))
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Default.History, contentDescription = stringResource(R.string.history_title))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .testTag("home_screen_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
        ) {
            if (state.streak > 0) {
                item {
                    Text(
                        pluralStringResource(R.plurals.home_streak, state.streak, state.streak),
                        style = MaterialTheme.typography.bodyMedium,
                        color = RunOrangeText
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }

            if (state.workoutActive) {
                item {
                    ActiveWorkoutBanner(
                        info = state.activeWorkoutInfo,
                        onClick = {
                            state.activeWorkoutInfo?.let {
                                onContinueWorkout(it.programId, it.week, it.day)
                            }
                        }
                    )
                }
            }

            state.finishedProgram?.let { finished ->
                item {
                    FinishedProgramCard(
                        finished = finished,
                        onSelectProgram = onSelectProgram,
                        onDismiss = vm::dismissContinue
                    )
                }
            }

            // "Continue" shortcut — opens preview before starting
            state.nextWorkout?.let { next ->
                item {
                    ContinueWorkoutCard(
                        next = next,
                        onClick = { showContinuePreview = true },
                        onDismiss = vm::dismissContinue
                    )
                }
                state.suggestion?.let { suggestion ->
                    item {
                        ProgressionSuggestionCard(
                            suggestion = suggestion,
                            onAccept = {
                                when (suggestion) {
                                    is ProgressionSuggestion.RepeatWeek ->
                                        vm.repeatWeek(next.programId, suggestion.week)
                                    is ProgressionSuggestion.TryPreC25K -> vm.tryPreC25K()
                                }
                            },
                            onDismiss = vm::dismissSuggestion
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.home_choose_program),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenProgramPicker, modifier = Modifier.testTag("home_help_me_choose")) {
                        Text(stringResource(R.string.home_help_me_choose))
                    }
                }
            }

            items(state.programs) { plan ->
                ProgramCard(plan = plan, onClick = { onSelectProgram(plan.programId) })
            }

            item {
                CustomWorkoutCard(onClick = onOpenCustomWorkout)
            }

            if (state.recentSessions.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.home_recent_workouts),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(4.dp))
                }
                items(state.recentSessions.take(5)) { session ->
                    RecentSessionRow(session, sessionActions)
                }
            }

        }
    }
}

@Composable
private fun ProgramCard(plan: WorkoutPlan, onClick: () -> Unit) {
    val displayName = programNameRes(plan.programId)?.let { stringResource(it) } ?: plan.displayName
    val description = programDescRes(plan.programId)?.let { stringResource(it) } ?: plan.description
    val prereqRes = programPrereqRes(plan.programId)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // weight(1f) so a long translated title wraps within its own reserved space
                // instead of crowding the "X weeks" label with no gap between them.
                Text(
                    displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.home_program_weeks, plan.totalWeeks),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            if (description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            if (prereqRes != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(prereqRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun CustomWorkoutCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("home_custom_workout")
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.custom_workout_title),
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.custom_workout_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun ActiveWorkoutBanner(
    info: WorkoutService.WorkoutInfo?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = WarmCoolGreen.copy(alpha = 0.15f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = GreenText)
            Text(
                stringResource(R.string.home_workout_active),
                style = MaterialTheme.typography.bodyLarge,
                color = GreenText
            )
        }
    }
}

@Composable
private fun ContinueWorkoutCard(next: NextWorkout, onClick: () -> Unit, onDismiss: () -> Unit) {
    val displayName = programNameRes(next.programId)?.let { stringResource(it) } ?: next.displayName
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Text(
                stringResource(R.string.home_continue_workout, displayName, next.week, next.day),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("home_continue_dismiss")) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.home_continue_dismiss))
            }
        }
    }
}

@Composable
private fun FinishedProgramCard(
    finished: FinishedProgram,
    onSelectProgram: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("home_finished_program"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = RunOrangeText)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.celebration_title, programName(finished.programId)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("home_finished_dismiss")) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.home_continue_dismiss))
                }
            }
            if (finished.nextPrograms.isEmpty()) {
                Text(stringResource(R.string.home_finished_no_next), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(stringResource(R.string.celebration_next_title), style = MaterialTheme.typography.bodyMedium)
                for (id in finished.nextPrograms) {
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = { onSelectProgram(id) },
                        modifier = Modifier.fillMaxWidth().testTag("home_finished_next_$id")
                    ) {
                        Text(programName(id))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressionSuggestionCard(
    suggestion: ProgressionSuggestion,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val (body, action) = when (suggestion) {
        is ProgressionSuggestion.RepeatWeek -> pluralStringResource(
            R.plurals.progression_body_repeat_week,
            suggestion.earlyStops, suggestion.earlyStops, suggestion.week
        ) to stringResource(R.string.progression_action_repeat_week, suggestion.week)
        is ProgressionSuggestion.TryPreC25K -> pluralStringResource(
            R.plurals.progression_body_pre_c25k,
            suggestion.earlyStops, suggestion.earlyStops
        ) to stringResource(R.string.progression_action_pre_c25k)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("progression_suggestion"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.progression_title),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                // The default text-button colour is the theme's primary, which is hard to read on
                // the tertiary container; use the card's own content colour instead.
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    modifier = Modifier.testTag("button_progression_dismiss")
                ) {
                    Text(stringResource(R.string.progression_action_dismiss))
                }
                FilledTonalButton(
                    onClick = onAccept,
                    modifier = Modifier.testTag("button_progression_accept")
                ) {
                    Text(action)
                }
            }
        }
    }
}

@Composable
private fun RecentSessionRow(session: WorkoutSessionEntity, actions: SessionActions) {
    val label = programDayLabel(session.programId, session.week, session.day, nameFirst = false)
    val date = SimpleDateFormat("EEE d MMM", Locale.getDefault())
        .format(Date(session.startedAt))
    var menuOpen by remember { mutableStateOf(false) }
    val menuLabel = stringResource(R.string.cd_more_options)
    // A tap opens the same menu as a History card's ⋮ (issue #56).
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = menuLabel) { menuOpen = true }
                .testTag("home_recent_session")
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // weight(1f) + ellipsis so a long program name can never crowd the date out with no gap
            // between them (SpaceBetween alone collapses to zero gap once the two texts' combined
            // natural width exceeds the row).
            Text(
                label,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(date, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
        }
        SessionMenu(session, actions, expanded = menuOpen, onDismiss = { menuOpen = false })
    }
}
