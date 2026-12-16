package com.hackerapps.c2k.ui.screen.history

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.engine.CalorieCalculator
import com.hackerapps.c2k.engine.MonthlySummary
import com.hackerapps.c2k.engine.PeriodTotals
import com.hackerapps.c2k.engine.WeeklySummary
import com.hackerapps.c2k.ui.programDayLabel
import com.hackerapps.c2k.data.model.CustomWorkout
import com.hackerapps.c2k.ui.theme.GreenText
import com.hackerapps.c2k.ui.theme.RunOrangeText
import com.hackerapps.c2k.ui.theme.RunOrange
import com.hackerapps.c2k.ui.share.ShareCardDialog
import com.hackerapps.c2k.ui.share.ShareCardStats
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    vm: HistoryViewModel = viewModel()
) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val streak by vm.streak.collectAsStateWithLifecycle()
    val weeklySummary by vm.weeklySummary.collectAsStateWithLifecycle()
    val monthlySummary by vm.monthlySummary.collectAsStateWithLifecycle()
    val weightKg by vm.weightKg.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var shareTarget by remember { mutableStateOf<WorkoutSessionEntity?>(null) }

    shareTarget?.let { session ->
        ShareCardDialog(
            stats = ShareCardStats.of(session),
            loadRoute = { vm.routeOutline(session.id) },
            message = null,
            onDismiss = { shareTarget = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
                actions = {
                    if (sessions.isNotEmpty()) {
                        IconButton(onClick = {
                            val csv = buildCsv(sessions)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Starting Line Workout History")
                                putExtra(Intent.EXTRA_TEXT, csv)
                            }
                            context.startActivity(
                                Intent.createChooser(intent, context.getString(R.string.history_export_chooser))
                            )
                        }) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.history_export))
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (sessions.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.history_empty))
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { Spacer(Modifier.height(4.dp)) }

                if (streak > 0) {
                    item {
                        Text(
                            pluralStringResource(R.plurals.home_streak, streak, streak),
                            style = MaterialTheme.typography.bodyMedium,
                            color = RunOrangeText,
                            modifier = Modifier.testTag("history_streak")
                        )
                    }
                }

                item {
                    WeeklySummaryCard(weeklySummary)
                }

                item { Spacer(Modifier.height(4.dp)) }

                item {
                    MonthlySummaryCard(monthlySummary)
                }

                // Aggregate stats card
                item {
                    StatsCard(stats)
                }

                item { Spacer(Modifier.height(4.dp)) }

                items(sessions, key = { it.id }) { session ->
                    SwipeToDeleteSession(
                        session = session,
                        weightKg = weightKg,
                        onDelete = { vm.deleteSession(session.id) },
                        onShare = { shareTarget = session },
                        onExportGpx = { hasRoute ->
                            if (hasRoute) {
                                vm.exportGpxFile(session) { file ->
                                    val intent = GpxExport.shareIntent(
                                        context, file, "Starting Line route W${session.week}D${session.day}"
                                    )
                                    context.startActivity(
                                        Intent.createChooser(intent, context.getString(R.string.history_export_gpx_chooser))
                                    )
                                }
                            }
                        }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun WeeklySummaryCard(summary: WeeklySummary) {
    PeriodSummaryCard(
        sectionLabel = stringResource(R.string.history_week_section_this_week),
        totals = summary.thisWeek,
        comparisonText = if (summary.lastWeek.hasActivity) {
            stringResource(
                R.string.history_week_last_week,
                "%.1f".format(summary.lastWeek.totalKm),
                formatDuration(summary.lastWeek.totalTimeSeconds)
            )
        } else null
    )
}

@Composable
private fun MonthlySummaryCard(summary: MonthlySummary) {
    PeriodSummaryCard(
        sectionLabel = stringResource(R.string.history_month_section_this_month),
        totals = summary.thisMonth,
        comparisonText = if (summary.lastMonth.hasActivity) {
            stringResource(
                R.string.history_month_last_month,
                "%.1f".format(summary.lastMonth.totalKm),
                formatDuration(summary.lastMonth.totalTimeSeconds)
            )
        } else null
    )
}

@Composable
private fun PeriodSummaryCard(sectionLabel: String, totals: PeriodTotals, comparisonText: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            StatsSectionLabel(sectionLabel)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem(
                    value = totals.completedSessions.toString(),
                    label = pluralStringResource(R.plurals.history_stats_workouts, totals.completedSessions)
                )
                StatItem(
                    value = "%.1f".format(totals.totalKm),
                    label = stringResource(R.string.history_stats_km)
                )
                StatItem(
                    value = formatDuration(totals.totalTimeSeconds),
                    label = stringResource(R.string.history_stats_time)
                )
                totals.totalCalories?.let { kcal ->
                    StatItem(
                        value = kcal.toString(),
                        label = stringResource(R.string.history_stats_calories)
                    )
                }
            }
            if (comparisonText != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    comparisonText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun StatsCard(stats: HistoryStats) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            StatsSectionLabel(stringResource(R.string.history_stats_section_totals))
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem(
                    value = stats.completedSessions.toString(),
                    label = pluralStringResource(R.plurals.history_stats_workouts, stats.completedSessions)
                )
                StatItem(
                    value = "%.1f".format(stats.totalKm),
                    label = stringResource(R.string.history_stats_km)
                )
                StatItem(
                    value = formatDuration(stats.totalTimeSeconds),
                    label = stringResource(R.string.history_stats_time)
                )
            }
            if (stats.totalCalories != null || stats.fastestPaceSecPerKm != null || stats.longestRunMeters != null) {
                Spacer(Modifier.height(16.dp))
                StatsSectionLabel(stringResource(R.string.history_stats_section_bests))
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    if (stats.totalCalories != null) {
                        StatItem(
                            value = stats.totalCalories.toString(),
                            label = stringResource(R.string.history_stats_calories)
                        )
                    }
                    stats.fastestPaceSecPerKm?.let { pace ->
                        StatItem(
                            value = stringResource(
                                R.string.workout_pace,
                                "%d:%02d".format((pace / 60).toInt(), (pace % 60).toInt())
                            ),
                            label = stringResource(R.string.history_stats_pace)
                        )
                    }
                    stats.longestRunMeters?.let { meters ->
                        StatItem(
                            value = "%.2f %s".format(meters / 1000f, stringResource(R.string.history_stats_km)),
                            label = stringResource(R.string.history_stats_longest)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.6f)
    )
}

@Composable
internal fun StatItem(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDeleteSession(
    session: WorkoutSessionEntity,
    weightKg: Float?,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onExportGpx: (hasRoute: Boolean) -> Unit
) {
    var showConfirm by remember { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) showConfirm = true
            false
        }
    )

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(stringResource(R.string.history_delete_title)) },
            text = { Text(stringResource(R.string.history_delete_message)) },
            confirmButton = {
                TextButton(onClick = { onDelete(); showConfirm = false }) {
                    Text(stringResource(R.string.history_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(stringResource(R.string.history_delete_cancel))
                }
            }
        )
    }

    val deleteLabel = stringResource(R.string.history_delete_confirm)
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        // Swiping is the visual way to delete; screen-reader users get the same through the
        // accessibility actions menu, which opens the same confirmation.
        modifier = Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(deleteLabel) { showConfirm = true; true })
        },
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.history_delete_confirm),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    ) {
        SessionCard(
            session = session,
            weightKg = weightKg,
            onExportGpx = { onExportGpx(session.distanceMeters > 0f) },
            onShare = onShare
        )
    }
}

@Composable
private fun SessionCard(
    session: WorkoutSessionEntity,
    weightKg: Float?,
    onExportGpx: () -> Unit,
    onShare: () -> Unit
) {
    val label = programDayLabel(session.programId, session.week, session.day)
    val date = SimpleDateFormat("EEE d MMM yyyy  HH:mm", Locale.getDefault())
        .format(Date(session.startedAt))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (session.completed) {
                        Icon(Icons.Default.CheckCircle, contentDescription = stringResource(R.string.cd_completed), tint = GreenText)
                        Spacer(Modifier.width(8.dp))
                    }
                    // weight(1f) here (not just on the enclosing Row above) matters when this
                    // text wraps to a second line: without it, Compose measures Text's wrap width
                    // against the row's full width rather than what's actually left after the
                    // icon, so a wrapped second line renders back under the icon instead of
                    // staying indented under the first line.
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
                // GPX export button — only shown when the session has GPS distance recorded
                if (session.distanceMeters > 0f) {
                    IconButton(onClick = onExportGpx) {
                        Icon(
                            Icons.Default.Route,
                            contentDescription = stringResource(R.string.history_export_gpx),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(onClick = onShare, modifier = Modifier.testTag("history_share")) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_card_title),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                date,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(4.dp))
            if (session.distanceMeters > 0f) {
                val km = "%.2f".format(session.distanceMeters / 1000f)
                val base = "$km ${stringResource(R.string.history_stats_km)}  •  ${formatDuration(session.durationSeconds)}"
                val calories = weightKg?.let {
                    CalorieCalculator.estimateCalories(session.distanceMeters, session.durationSeconds, it)
                }
                Text(
                    if (calories != null) "$base  •  $calories ${stringResource(R.string.history_stats_calories)}" else base,
                    style = MaterialTheme.typography.bodyLarge
                )
            } else {
                Text(formatDuration(session.durationSeconds), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

internal fun buildCsv(sessions: List<WorkoutSessionEntity>): String {
    val header = "Program,Week,Day,Date,Duration,Distance_m,Completed"
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    val rows = sessions.map { s ->
        val name = Programs.all().find { it.programId == s.programId }?.displayName
            ?: CustomWorkout.parse(s.programId)?.englishName?.let { "\"$it\"" }
            ?: s.programId
        val date = dateFormat.format(Date(s.startedAt))
        "$name,${s.week},${s.day},$date,${formatDuration(s.durationSeconds)},${s.distanceMeters.toInt()},${s.completed}"
    }
    return (listOf(header) + rows).joinToString("\n")
}

internal fun formatDuration(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
