package com.hackerapps.c2k.ui.screen.custom

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.CustomWorkout
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.ui.programName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CustomWorkoutViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = UserPreferences(app)

    private val _draft = MutableStateFlow(CustomWorkout.DEFAULT)
    val draft: StateFlow<CustomWorkout> = _draft.asStateFlow()

    val saved: StateFlow<List<CustomWorkout>> = prefs.customWorkouts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun stepRun(up: Boolean) = _draft.update {
        it.copy(runSeconds = CustomWorkout.step(CustomWorkout.RUN_STEPS, it.runSeconds, up))
    }

    fun stepWalk(up: Boolean) = _draft.update {
        val walk = CustomWorkout.step(CustomWorkout.WALK_STEPS, it.walkSeconds, up)
        // With no walk the workout is one continuous run, so there's nothing to repeat.
        it.copy(walkSeconds = walk, repeats = if (walk == 0) 1 else it.repeats)
    }

    fun stepRepeats(up: Boolean) = _draft.update {
        if (it.walkSeconds == 0) it
        else it.copy(repeats = (it.repeats + if (up) 1 else -1).coerceIn(CustomWorkout.REPEATS))
    }

    fun setWarmup(on: Boolean) = _draft.update { it.copy(warmup = on) }
    fun setCooldown(on: Boolean) = _draft.update { it.copy(cooldown = on) }

    fun load(workout: CustomWorkout) { _draft.value = workout }

    /** Keeps [workout] at the top of the saved list; called as it starts. */
    fun save(workout: CustomWorkout) {
        viewModelScope.launch { prefs.saveCustomWorkout(workout) }
    }

    fun delete(workout: CustomWorkout) {
        viewModelScope.launch { prefs.deleteCustomWorkout(workout) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomWorkoutScreen(
    onStartWorkout: (programId: String) -> Unit,
    onBack: () -> Unit,
    vm: CustomWorkoutViewModel = viewModel()
) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()

    fun start(workout: CustomWorkout) {
        vm.save(workout)
        onStartWorkout(workout.id)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.custom_workout_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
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
                .testTag("custom_workout_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StepperRow(
                            label = stringResource(R.string.custom_workout_run),
                            value = CustomWorkout.clock(draft.runSeconds),
                            tag = "run",
                            canDecrease = draft.runSeconds > CustomWorkout.RUN_STEPS.first(),
                            canIncrease = draft.runSeconds < CustomWorkout.RUN_STEPS.last(),
                            onStep = vm::stepRun
                        )
                        StepperRow(
                            label = stringResource(R.string.custom_workout_walk),
                            value = if (draft.walkSeconds == 0) stringResource(R.string.custom_workout_walk_none)
                                else CustomWorkout.clock(draft.walkSeconds),
                            tag = "walk",
                            canDecrease = draft.walkSeconds > CustomWorkout.WALK_STEPS.first(),
                            canIncrease = draft.walkSeconds < CustomWorkout.WALK_STEPS.last(),
                            onStep = vm::stepWalk
                        )
                        StepperRow(
                            label = stringResource(R.string.custom_workout_repeats),
                            value = "× ${draft.repeats}",
                            tag = "repeats",
                            canDecrease = draft.walkSeconds > 0 && draft.repeats > CustomWorkout.REPEATS.first,
                            canIncrease = draft.walkSeconds > 0 && draft.repeats < CustomWorkout.REPEATS.last,
                            onStep = vm::stepRepeats
                        )
                        SwitchRow(stringResource(R.string.custom_workout_warmup), draft.warmup, "warmup", vm::setWarmup)
                        SwitchRow(stringResource(R.string.custom_workout_cooldown), draft.cooldown, "cooldown", vm::setCooldown)

                        Spacer(Modifier.height(4.dp))
                        Text(programName(draft.id), style = MaterialTheme.typography.titleMedium)
                        val minutes = draft.totalSeconds / 60
                        Text(
                            pluralStringResource(R.plurals.program_preview_duration, minutes, minutes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { start(draft) },
                            modifier = Modifier.fillMaxWidth().testTag("custom_workout_start")
                        ) {
                            Text(stringResource(R.string.program_preview_start))
                        }
                    }
                }
            }

            if (saved.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.custom_workout_saved), style = MaterialTheme.typography.titleLarge)
                }
                items(saved, key = { it.id }) { workout ->
                    SavedWorkoutRow(
                        workout = workout,
                        onLoad = { vm.load(workout) },
                        onStart = { start(workout) },
                        onDelete = { vm.delete(workout) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    tag: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onStep: (up: Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(
            onClick = { onStep(false) },
            enabled = canDecrease,
            modifier = Modifier.testTag("custom_${tag}_less")
        ) {
            Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.custom_workout_less, label))
        }
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 72.dp).testTag("custom_${tag}_value")
        )
        FilledTonalIconButton(
            onClick = { onStep(true) },
            enabled = canIncrease,
            modifier = Modifier.testTag("custom_${tag}_more")
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.custom_workout_more, label))
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag("custom_${tag}_switch"))
    }
}

@Composable
private fun SavedWorkoutRow(
    workout: CustomWorkout,
    onLoad: () -> Unit,
    onStart: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLoad)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(programName(workout.id), style = MaterialTheme.typography.titleMedium)
                val minutes = workout.totalSeconds / 60
                Text(
                    pluralStringResource(R.plurals.program_preview_duration, minutes, minutes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.custom_workout_delete))
            }
            IconButton(onClick = onStart) {
                Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.program_preview_start))
            }
        }
    }
}
