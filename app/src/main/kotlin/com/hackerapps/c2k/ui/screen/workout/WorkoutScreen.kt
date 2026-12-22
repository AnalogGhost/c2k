package com.hackerapps.c2k.ui.screen.workout

import androidx.core.content.ContextCompat
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.model.IntervalType
import com.hackerapps.c2k.engine.CalorieCalculator
import com.hackerapps.c2k.engine.WorkoutState
import com.hackerapps.c2k.service.WorkoutService
import com.hackerapps.c2k.ui.component.RequestActivityRecognitionPermission
import com.hackerapps.c2k.ui.component.RequestLocationPermission
import com.hackerapps.c2k.ui.component.RequestNotificationPermission
import com.hackerapps.c2k.ui.programName
import com.hackerapps.c2k.ui.programNameRes
import com.hackerapps.c2k.data.model.CustomWorkout
import androidx.compose.material3.OutlinedCard
import androidx.compose.ui.res.pluralStringResource
import com.hackerapps.c2k.data.model.ProgramSummary
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.ui.programDescRes
import com.hackerapps.c2k.ui.screen.history.StatItem
import com.hackerapps.c2k.ui.screen.history.formatDuration
import com.hackerapps.c2k.engine.Celebration
import com.hackerapps.c2k.utils.openStorePage
import com.hackerapps.c2k.utils.shareText
import com.hackerapps.c2k.ui.share.ShareCardDialog
import com.hackerapps.c2k.ui.share.ShareCardStats
import com.hackerapps.c2k.ui.screen.workout.components.IntervalRing
import com.hackerapps.c2k.ui.theme.GreenText
import com.hackerapps.c2k.ui.theme.intervalTextColor
import com.hackerapps.c2k.ui.theme.RunOrange
import com.hackerapps.c2k.ui.theme.WalkBlue
import com.hackerapps.c2k.ui.theme.WarmCoolGreen
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    programId: String,
    week: Int,
    day: Int,
    onFinished: () -> Unit,
    onOpenProgram: (String) -> Unit,
    vm: WorkoutViewModel = viewModel()
) {
    val context = LocalContext.current
    val workoutState by vm.workoutState.collectAsStateWithLifecycle()
    val distanceMeters by vm.distanceMeters.collectAsStateWithLifecycle()
    val pace by vm.currentPaceMinPerKm.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()
    // "Hold to lock" or "Hold to unlock", for a moment after a short tap or a back gesture.
    var lockHint by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(lockHint) {
        if (lockHint != null) {
            delay(LOCK_HINT_MILLIS)
            lockHint = null
        }
    }
    val onTooShort = { lockHint = if (locked) R.string.workout_hold_to_unlock else R.string.workout_hold_to_lock }
    val keepScreenOn by vm.keepScreenOn.collectAsStateWithLifecycle()
    val treadmillMode by vm.treadmillMode.collectAsStateWithLifecycle()
    val programSummary by vm.programSummary.collectAsStateWithLifecycle()
    val locationNeeded by vm.locationNeeded.collectAsStateWithLifecycle()
    val showBatteryPrompt by vm.showBatteryPrompt.collectAsStateWithLifecycle()
    val startFailed by vm.startFailed.collectAsStateWithLifecycle()
    val serviceRunning by WorkoutService.isRunning.collectAsStateWithLifecycle()
    val gpsActive by vm.gpsActive.collectAsStateWithLifecycle()
    val hasGpsLock by vm.hasGpsLock.collectAsStateWithLifecycle()
    val personalBest by vm.personalBest.collectAsStateWithLifecycle()
    val weightKg by vm.weightKg.collectAsStateWithLifecycle()
    val celebration by vm.celebration.collectAsStateWithLifecycle()

    var notificationPermissionDone by rememberSaveable { mutableStateOf(false) }
    // Needed every workout, GPS or not — WorkoutService always starts as a "health" foreground
    // service type (see WorkoutService.handleStart), which Android 14+ requires this for.
    var activityRecognitionPermissionDone by rememberSaveable { mutableStateOf(false) }
    // Location is only asked for when the workout will use GPS: not with GPS tracking off or in
    // treadmill mode.
    var locationPermissionDone by rememberSaveable { mutableStateOf(false) }
    val permissionResolved = locationPermissionDone || locationNeeded == false
    var showStopDialog by remember { mutableStateOf(false) }
    var showShareCard by remember { mutableStateOf(false) }

    val programName = programName(programId)

    val completed = workoutState as? WorkoutState.Completed
    if (showShareCard && completed != null) {
        val finished = celebration == Celebration.PROGRAM_FINISHED
        val endedAt = remember(completed.sessionId) { System.currentTimeMillis() }
        ShareCardDialog(
            stats = ShareCardStats(
                programId = programId, week = week, day = day, finishedProgram = finished,
                durationSeconds = completed.elapsedSessionSeconds, distanceMeters = distanceMeters,
                startedAt = endedAt
            ),
            loadRoute = { vm.routeOutline(completed.sessionId) },
            message = if (finished) stringResource(R.string.celebration_share_text, programName) else null,
            onDismiss = { showShareCard = false }
        )
    }

    if (!notificationPermissionDone) {
        RequestNotificationPermission { notificationPermissionDone = true }
    } else if (!activityRecognitionPermissionDone) {
        RequestActivityRecognitionPermission { activityRecognitionPermissionDone = true }
    } else if (locationNeeded == true && !locationPermissionDone) {
        RequestLocationPermission { locationPermissionDone = true }
    }

    LaunchedEffect(activityRecognitionPermissionDone, permissionResolved) {
        // Runs again whenever the screen is recreated; the ViewModel turns that into a
        // reconnect, or sends the user home when process death ended the workout.
        if (activityRecognitionPermissionDone && permissionResolved &&
            vm.startWorkout(programId, week, day) == StartDecision.LEAVE
        ) onFinished()
    }

    BackHandler {
        when {
            workoutState is WorkoutState.Completed -> onFinished()
            // Locked, back is a stray touch like any other.
            locked -> lockHint = R.string.workout_hold_to_unlock
            else -> showStopDialog = true
        }
    }

    DisposableEffect(keepScreenOn) {
        val window = (context as? android.app.Activity)?.window
        if (keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    if (showBatteryPrompt) {
        AlertDialog(
            onDismissRequest = { vm.dismissBatteryPrompt() },
            title = { Text(stringResource(R.string.battery_opt_title)) },
            text = { Text(stringResource(R.string.battery_opt_message)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.dismissBatteryPrompt()
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = "package:${context.packageName}".toUri()
                        }
                    )
                }) { Text(stringResource(R.string.battery_opt_open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissBatteryPrompt() }) {
                    Text(stringResource(R.string.battery_opt_dismiss))
                }
            }
        )
    }

    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text(stringResource(R.string.workout_stop_title)) },
            text = { Text(stringResource(R.string.workout_stop_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.stop()
                        showStopDialog = false
                        onFinished()
                    },
                    modifier = Modifier.testTag("workout_stop_confirm_button")
                ) { Text(stringResource(R.string.workout_stop_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialog = false }) {
                    Text(stringResource(R.string.workout_stop_cancel))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Text(
                    if (CustomWorkout.isCustom(programId)) programName
                    else stringResource(R.string.workout_title, programName, stringResource(R.string.history_week_day, week, day))
                )
            })
        }
    ) { padding ->
        val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            when (val s = workoutState) {
                is WorkoutState.Active -> ActiveWorkoutContent(
                    state = s,
                    distanceMeters = distanceMeters,
                    pace = pace,
                    gpsActive = gpsActive,
                    hasGpsLock = hasGpsLock,
                    treadmillMode = treadmillMode,
                    isLandscape = isLandscape,
                    locked = locked,
                    lockHint = lockHint,
                    onLockedChange = { vm.setLocked(it); lockHint = null },
                    onLockTooShort = onTooShort,
                    onPause = { vm.pause() },
                    onPreviousInterval = { vm.skipToPreviousInterval() },
                    onNextInterval = { vm.skipToNextInterval() },
                    onStop = { showStopDialog = true }
                )
                is WorkoutState.Paused -> PausedWorkoutContent(
                    state = s.snapshot,
                    isLandscape = isLandscape,
                    locked = locked,
                    lockHint = lockHint,
                    onLockedChange = { vm.setLocked(it); lockHint = null },
                    onLockTooShort = onTooShort,
                    onResume = { vm.resume() },
                    onStop = { showStopDialog = true }
                )
                is WorkoutState.Completed -> CompletedContent(
                    state = s,
                    distanceMeters = distanceMeters,
                    personalBest = personalBest,
                    weightKg = weightKg,
                    celebration = celebration,
                    programName = programName,
                    programSummary = programSummary,
                    nextPrograms = Programs.nextPrograms(after = programId),
                    onOpenProgram = onOpenProgram,
                    onShare = { text -> context.shareText(text) },
                    onShareImage = { showShareCard = true },
                    onRate = { context.openStorePage() },
                    onDone = onFinished
                )
                else -> if (startFailed) {
                    StartFailedContent(
                        // Rechecked on every recomposition, including after returning from the
                        // app's settings.
                        activityPermissionMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) !=
                            PackageManager.PERMISSION_GRANTED,
                        onOpenAppSettings = {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(Uri.fromParts("package", context.packageName, null))
                            )
                        },
                        onRetry = { vm.retryStart(programId, week, day) },
                        onBack = onFinished
                    )
                } else {
                    Text(if (serviceRunning) stringResource(R.string.workout_reconnecting) else stringResource(R.string.workout_starting))
                }
            }
        }
    }
}

/**
 * Shown when Android refused to start the workout. On Android 14+ that's almost always the
 * Physical activity permission (needed for the workout's foreground service unless GPS is in
 * use), so say so when it's missing, and offer the way to grant it.
 */
@Composable
internal fun StartFailedContent(
    activityPermissionMissing: Boolean,
    onOpenAppSettings: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.testTag("start_failed"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            stringResource(R.string.workout_start_failed_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(
                if (activityPermissionMissing) R.string.workout_start_failed_activity_permission
                else R.string.workout_start_failed_generic
            ),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        if (activityPermissionMissing) {
            Button(onClick = onOpenAppSettings, modifier = Modifier.testTag("button_open_app_settings")) {
                Text(stringResource(R.string.workout_start_failed_open_settings))
            }
        }
        OutlinedButton(onClick = onRetry, modifier = Modifier.testTag("button_retry_start")) {
            Text(stringResource(R.string.workout_start_failed_retry))
        }
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.workout_start_failed_back))
        }
    }
}

@Composable
internal fun ActiveWorkoutContent(
    state: WorkoutState.Active,
    distanceMeters: Float,
    pace: String?,
    gpsActive: Boolean,
    hasGpsLock: Boolean,
    treadmillMode: Boolean,
    isLandscape: Boolean,
    locked: Boolean,
    lockHint: Int?,
    onLockedChange: (Boolean) -> Unit,
    onLockTooShort: () -> Unit,
    onPause: () -> Unit,
    onPreviousInterval: () -> Unit,
    onNextInterval: () -> Unit,
    onStop: () -> Unit
) {
    val ringColor = intervalColor(state.currentInterval.type)
    val label = intervalLabel(state.currentInterval.type)
    val intervalProgress = 1f - state.secondsRemainingInInterval.toFloat() /
            state.currentInterval.durationSeconds.toFloat()

    LinearProgressIndicator(
        progress = { state.intervalIndex.toFloat() / state.totalIntervals },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(24.dp))

    val ring: @Composable (Dp) -> Unit = { ringSize ->
        IntervalRing(
            progress = intervalProgress.coerceIn(0f, 1f),
            ringColor = ringColor,
            contentDescription = stringResource(R.string.cd_interval_remaining, label, formatTime(state.secondsRemainingInInterval)),
            size = ringSize
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.titleLarge, color = intervalTextColor(state.currentInterval.type))
                Spacer(Modifier.height(4.dp))
                Text(
                    formatTime(state.secondsRemainingInInterval),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    val details: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Next interval hint
            state.nextInterval?.let { next ->
                val nextLabel = intervalLabel(next.type)
                Text(
                    stringResource(R.string.workout_next_interval, nextLabel, formatTime(next.durationSeconds)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = intervalTextColor(next.type)
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                stringResource(R.string.workout_elapsed, formatTime(state.elapsedSessionSeconds)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            Text(
                stringResource(R.string.workout_interval_progress, state.intervalIndex + 1, state.totalIntervals),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )

            when {
                treadmillMode -> {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        treadmillEffortCue(state.currentInterval.type),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }
                distanceMeters > 0f -> {
                    Spacer(Modifier.height(8.dp))
                    // Large enough to read at a glance mid-run; over the last 15 seconds, so steady.
                    if (pace != null) {
                        Text(
                            stringResource(R.string.workout_pace, pace),
                            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("workout_current_pace")
                        )
                        Text(
                            stringResource(R.string.workout_current_pace),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        stringResource(R.string.workout_distance_km, distanceMeters / 1000f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                gpsActive && !hasGpsLock -> {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.workout_acquiring_gps),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }

    val controls: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FilledTonalButton(onClick = onPause, enabled = !locked, modifier = Modifier.testTag("workout_pause_button")) {
                    Icon(Icons.Default.Pause, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.workout_pause))
                }
                OutlinedButton(onClick = onStop, enabled = !locked, modifier = Modifier.testTag("workout_stop_button")) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.workout_stop))
                }
            }
            val nextLabel = when (state.currentInterval.type) {
                IntervalType.WARMUP -> R.string.workout_skip_warmup
                IntervalType.COOLDOWN -> R.string.workout_skip_cooldown
                else -> R.string.workout_skip_next
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextButton(
                    onClick = onPreviousInterval,
                    // Nothing comes before the first interval.
                    enabled = !locked && state.intervalIndex > 0,
                    modifier = Modifier.testTag("workout_skip_previous_button")
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.workout_skip_back))
                }
                TextButton(
                    onClick = onNextInterval,
                    enabled = !locked,
                    modifier = Modifier.testTag("workout_skip_next_button")
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(nextLabel))
                }
            }
            Spacer(Modifier.height(8.dp))
            LockControl(locked, lockHint, onLockedChange, onLockTooShort)
        }
    }

    if (isLandscape) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp)
        ) {
            ring(180.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                details()
                Spacer(Modifier.height(24.dp))
                controls()
            }
        }
    } else {
        ring(220.dp)
        Spacer(Modifier.height(12.dp))
        details()
        Spacer(Modifier.height(32.dp))
        controls()
    }
}

@Composable
internal fun PausedWorkoutContent(
    state: WorkoutState.Active,
    isLandscape: Boolean,
    locked: Boolean,
    lockHint: Int?,
    onLockedChange: (Boolean) -> Unit,
    onLockTooShort: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    val ringColor = intervalColor(state.currentInterval.type)
    val label = intervalLabel(state.currentInterval.type)
    val intervalProgress = 1f - state.secondsRemainingInInterval.toFloat() /
            state.currentInterval.durationSeconds.toFloat()

    LinearProgressIndicator(
        progress = { state.intervalIndex.toFloat() / state.totalIntervals },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(24.dp))

    val ring: @Composable (Dp) -> Unit = { ringSize ->
        IntervalRing(
            progress = intervalProgress.coerceIn(0f, 1f),
            ringColor = ringColor,
            contentDescription = stringResource(R.string.cd_interval_paused, label),
            size = ringSize
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.titleLarge, color = intervalTextColor(state.currentInterval.type))
                Spacer(Modifier.height(4.dp))
                Text(
                    formatTime(state.secondsRemainingInInterval),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    val details: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.workout_paused_label),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.workout_elapsed, formatTime(state.elapsedSessionSeconds)),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }

    val controls: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onResume, enabled = !locked, modifier = Modifier.testTag("workout_resume_button")) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.workout_resume))
                }
                OutlinedButton(onClick = onStop, enabled = !locked, modifier = Modifier.testTag("workout_stop_button")) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.workout_stop))
                }
            }
            Spacer(Modifier.height(8.dp))
            LockControl(locked, lockHint, onLockedChange, onLockTooShort)
        }
    }

    if (isLandscape) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp)
        ) {
            ring(180.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                details()
                Spacer(Modifier.height(24.dp))
                controls()
            }
        }
    } else {
        ring(220.dp)
        Spacer(Modifier.height(16.dp))
        details()
        Spacer(Modifier.height(32.dp))
        controls()
    }
}

@Composable
internal fun CompletedContent(
    state: WorkoutState.Completed,
    distanceMeters: Float,
    personalBest: WorkoutSessionEntity?,
    weightKg: Float?,
    celebration: Celebration?,
    programName: String,
    programSummary: ProgramSummary?,
    nextPrograms: List<String>,
    onOpenProgram: (String) -> Unit,
    onShare: (String) -> Unit,
    onShareImage: () -> Unit = {},
    onRate: () -> Unit,
    onDone: () -> Unit
) {
    val finishedProgram = celebration == Celebration.PROGRAM_FINISHED
    val shareText = stringResource(
        if (finishedProgram) R.string.celebration_share_text else R.string.celebration_share_text_week_three,
        programName
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Column only centers each Text's own bounding box — a Text that wraps to multiple lines
        // (a longer translation, or a narrow screen) still left-aligns its lines by default
        // unless textAlign is set explicitly, which looked inconsistent next to everything else
        // on this screen being centered.
        Text(
            if (finishedProgram) stringResource(R.string.celebration_title, programName)
            else stringResource(R.string.workout_complete_title),
            style = MaterialTheme.typography.headlineLarge,
            color = GreenText,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(
                when {
                    state.skippedRun -> R.string.workout_skipped_run_not_counted
                    finishedProgram -> R.string.celebration_message
                    else -> R.string.workout_complete_message
                }
            ),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.workout_complete_time, formatTime(state.elapsedSessionSeconds)),
            style = MaterialTheme.typography.titleLarge
        )
        if (distanceMeters > 0f) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.workout_distance_km, distanceMeters / 1000f),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(4.dp))
            val calories = weightKg?.let {
                CalorieCalculator.estimateCalories(distanceMeters, state.elapsedSessionSeconds, it)
            }
            if (calories != null) {
                Text(
                    stringResource(R.string.workout_calories_burned, calories),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            } else {
                Text(
                    stringResource(R.string.workout_calories_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }

        // Personal best comparison
        if (personalBest != null) {
            Spacer(Modifier.height(16.dp))
            val prevTime = formatTime(personalBest.durationSeconds)
            val isFaster = state.elapsedSessionSeconds < personalBest.durationSeconds
            if (isFaster) {
                Text(
                    stringResource(R.string.workout_new_best),
                    style = MaterialTheme.typography.titleMedium,
                    color = GreenText
                )
            }
            Text(
                stringResource(R.string.workout_previous_best, prevTime),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
        }

        if (finishedProgram && programSummary != null) {
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.celebration_totals),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().testTag("celebration_totals"),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem(
                    value = programSummary.workouts.toString(),
                    label = pluralStringResource(R.plurals.history_stats_workouts, programSummary.workouts)
                )
                if (programSummary.distanceMeters > 0f) {
                    StatItem(
                        value = "%.1f".format(programSummary.distanceMeters / 1000f),
                        label = stringResource(R.string.history_stats_km)
                    )
                }
                StatItem(
                    value = formatDuration(programSummary.durationSeconds),
                    label = stringResource(R.string.history_stats_time)
                )
            }
        }

        if (finishedProgram && nextPrograms.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.celebration_next_title), style = MaterialTheme.typography.titleMedium)
            for (id in nextPrograms) {
                Spacer(Modifier.height(8.dp))
                OutlinedCard(
                    onClick = { onOpenProgram(id) },
                    modifier = Modifier.fillMaxWidth().testTag("celebration_next_$id")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            programNameRes(id)?.let { stringResource(it) } ?: id,
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                        programDescRes(id)?.let {
                            Text(
                                stringResource(it),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        if (celebration == Celebration.WEEK_THREE) {
            Spacer(Modifier.height(24.dp))
            Card(modifier = Modifier.fillMaxWidth().testTag("celebration_week_three")) {
                Column(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.celebration_week_three_title),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.celebration_week_three_message),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Row {
                        TextButton(onClick = { onShare(shareText) }, modifier = Modifier.testTag("celebration_share_button")) {
                            Text(stringResource(R.string.celebration_share))
                        }
                        TextButton(onClick = onRate, modifier = Modifier.testTag("celebration_rate_button")) {
                            Text(stringResource(R.string.settings_rate))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))
        OutlinedButton(onClick = onShareImage, modifier = Modifier.testTag("workout_share_button")) {
            Text(stringResource(R.string.celebration_share))
        }
        if (finishedProgram) {
            TextButton(onClick = onRate, modifier = Modifier.testTag("celebration_rate_button")) {
                Text(stringResource(R.string.settings_rate))
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = onDone) {
            Text(stringResource(R.string.workout_done))
        }
    }
}

private fun intervalColor(type: IntervalType) = when (type) {
    IntervalType.RUN      -> RunOrange
    IntervalType.WALK     -> WalkBlue
    IntervalType.WARMUP,
    IntervalType.COOLDOWN -> WarmCoolGreen
}

@Composable
private fun intervalLabel(type: IntervalType) = when (type) {
    IntervalType.RUN      -> stringResource(R.string.workout_interval_run)
    IntervalType.WALK     -> stringResource(R.string.workout_interval_walk)
    IntervalType.WARMUP   -> stringResource(R.string.workout_interval_warmup)
    IntervalType.COOLDOWN -> stringResource(R.string.workout_interval_cooldown)
}

@Composable
private fun treadmillEffortCue(type: IntervalType) = when (type) {
    IntervalType.RUN      -> stringResource(R.string.workout_treadmill_effort_run)
    IntervalType.WALK     -> stringResource(R.string.workout_treadmill_effort_walk)
    IntervalType.WARMUP   -> stringResource(R.string.workout_treadmill_effort_warmup)
    IntervalType.COOLDOWN -> stringResource(R.string.workout_treadmill_effort_cooldown)
}

private fun formatTime(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%d:%02d".format(m, s)
}

/** How long "Hold to lock" or "Hold to unlock" stays up after a short tap or a back gesture. */
private const val LOCK_HINT_MILLIS = 2_500L

/** The lock button, with the hint below it when there is one. */
@Composable
internal fun LockControl(locked: Boolean, hint: Int?, onLockedChange: (Boolean) -> Unit, onTooShort: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HoldToLockButton(locked = locked, onLockedChange = onLockedChange, onTooShort = onTooShort)
        // Always takes its line, so the controls above don't move when it appears.
        Text(
            hint?.let { stringResource(it) } ?: "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.testTag("workout_lock_hint")
        )
    }
}
