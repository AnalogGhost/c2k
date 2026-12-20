package com.hackerapps.c2k.ui.screen.picker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hackerapps.c2k.R
import com.hackerapps.c2k.engine.ProgramRecommender
import com.hackerapps.c2k.engine.RunningGoal
import com.hackerapps.c2k.engine.RunningLevel
import com.hackerapps.c2k.ui.programDescRes
import com.hackerapps.c2k.ui.programName

/**
 * Two quick questions that point a new runner at one program: how long they can run now and,
 * for someone who can already run 5K, what they want next. Shown on first launch and from the
 * home screen's "Help me choose".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramPickerScreen(
    onChooseProgram: (programId: String) -> Unit,
    onSkip: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var level by rememberSaveable { mutableStateOf<RunningLevel?>(null) }
    var goal by rememberSaveable { mutableStateOf<RunningGoal?>(null) }

    val step = when {
        level == null -> Step.LEVEL
        ProgramRecommender.needsGoal(level!!) && goal == null -> Step.GOAL
        else -> Step.RESULT
    }
    // Back steps through the questions before it leaves the screen.
    val stepBack: (() -> Unit)? = when (step) {
        Step.LEVEL -> onBack
        Step.GOAL -> ({ level = null })
        Step.RESULT -> ({ if (goal != null) goal = null else level = null })
    }
    BackHandler(enabled = step != Step.LEVEL) { stepBack?.invoke() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.picker_title)) },
                navigationIcon = {
                    if (stepBack != null) {
                        IconButton(onClick = stepBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step) {
                Step.LEVEL -> {
                    Question(stringResource(R.string.picker_level_question))
                    Answer(R.string.picker_level_none, "picker_level_none") { level = RunningLevel.NONE }
                    Answer(R.string.picker_level_minutes, "picker_level_minutes") { level = RunningLevel.MINUTES }
                    Answer(R.string.picker_level_half_hour, "picker_level_half_hour") { level = RunningLevel.HALF_HOUR }
                    Answer(R.string.picker_level_hour, "picker_level_hour") { level = RunningLevel.HOUR }
                }
                Step.GOAL -> {
                    Question(stringResource(R.string.picker_goal_question))
                    Answer(R.string.picker_goal_further, "picker_goal_further") { goal = RunningGoal.FURTHER }
                    Answer(R.string.picker_goal_longer, "picker_goal_longer") { goal = RunningGoal.LONGER }
                    Answer(R.string.picker_goal_faster, "picker_goal_faster") { goal = RunningGoal.FASTER }
                }
                Step.RESULT -> Recommendation(
                    programId = ProgramRecommender.recommend(level!!, goal),
                    onChoose = onChooseProgram
                )
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onSkip, modifier = Modifier.testTag("picker_skip")) {
                Text(stringResource(R.string.picker_see_all))
            }
        }
    }
}

private enum class Step { LEVEL, GOAL, RESULT }

@Composable
private fun Question(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun Answer(label: Int, tag: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun Recommendation(programId: String, onChoose: (String) -> Unit) {
    Text(stringResource(R.string.picker_result_intro), style = MaterialTheme.typography.titleMedium)
    Card(
        modifier = Modifier.fillMaxWidth().testTag("picker_result_$programId"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(programName(programId), style = MaterialTheme.typography.headlineMedium)
            programDescRes(programId)?.let {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Button(
        onClick = { onChoose(programId) },
        modifier = Modifier.fillMaxWidth().testTag("picker_choose")
    ) {
        Text(stringResource(R.string.picker_choose))
    }
}
