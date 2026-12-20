package com.hackerapps.c2k.ui.screen.settings

import com.hackerapps.c2k.data.prefs.DISTANCE_CUE_SPLITS
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.hackerapps.c2k.data.backup.Backup
import java.time.LocalDate
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import com.hackerapps.c2k.utils.openStorePage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.prefs.CueStyle
import com.hackerapps.c2k.data.prefs.VibrationStrength
import com.hackerapps.c2k.data.prefs.WeightUnit
import com.hackerapps.c2k.engine.tts.TtsDiagnosticResult
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel()
) {
    val ttsEnabled           by vm.ttsEnabled.collectAsStateWithLifecycle()
    val gpsEnabled           by vm.gpsEnabled.collectAsStateWithLifecycle()
    val countdownWarnings    by vm.countdownWarnings.collectAsStateWithLifecycle()
    val countdownWarning1    by vm.countdownWarning1.collectAsStateWithLifecycle()
    val countdownWarning2    by vm.countdownWarning2.collectAsStateWithLifecycle()
    val countdownWarning2Enabled by vm.countdownWarning2Enabled.collectAsStateWithLifecycle()
    val midIntervalCues      by vm.midIntervalCues.collectAsStateWithLifecycle()
    val periodicTimeCues     by vm.periodicTimeCues.collectAsStateWithLifecycle()
    val periodicTimeCueInterval by vm.periodicTimeCueInterval.collectAsStateWithLifecycle()
    val distanceCues by vm.distanceCues.collectAsStateWithLifecycle()
    val distanceCueSplitMeters by vm.distanceCueSplitMeters.collectAsStateWithLifecycle()
    val treadmillMode        by vm.treadmillMode.collectAsStateWithLifecycle()
    val skipWarmup           by vm.skipWarmup.collectAsStateWithLifecycle()
    val skipCooldown         by vm.skipCooldown.collectAsStateWithLifecycle()
    val keepScreenOn         by vm.keepScreenOn.collectAsStateWithLifecycle()
    val vibrationEnabled     by vm.vibrationEnabled.collectAsStateWithLifecycle()
    val vibrationStrength    by vm.vibrationStrength.collectAsStateWithLifecycle()
    val smartwatchCues       by vm.smartwatchCues.collectAsStateWithLifecycle()
    val ttsSpeechRate        by vm.ttsSpeechRate.collectAsStateWithLifecycle()
    val ttsVolume            by vm.ttsVolume.collectAsStateWithLifecycle()
    val cueStyle             by vm.cueStyle.collectAsStateWithLifecycle()
    val ttsAvailableOnDevice by vm.ttsAvailableOnDevice.collectAsStateWithLifecycle()
    val voiceTestState       by vm.voiceTestState.collectAsStateWithLifecycle()
    val weightKg             by vm.weightKg.collectAsStateWithLifecycle()
    val weightUnit           by vm.weightUnit.collectAsStateWithLifecycle()
    val currentLanguageTag   by vm.currentLanguageTag.collectAsStateWithLifecycle()
    val backupMessage        by vm.backupMessage.collectAsStateWithLifecycle()
    val remindersEnabled     by vm.remindersEnabled.collectAsStateWithLifecycle()
    val reminderDays         by vm.reminderDays.collectAsStateWithLifecycle()
    val reminderMinuteOfDay  by vm.reminderMinuteOfDay.collectAsStateWithLifecycle()
    val healthConnectEnabled by vm.healthConnectEnabled.collectAsStateWithLifecycle()
    val healthPermitted      by vm.healthPermitted.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val exportBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(Backup.MIME_TYPE)
    ) { uri -> uri?.let(vm::exportBackup) }
    val importBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(vm::importBackup) }
    LaunchedEffect(backupMessage) {
        backupMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.backupMessageShown()
        }
    }

    DisposableEffect(vm) {
        onDispose { vm.stopVoiceTest() }
    }
    LaunchedEffect(Unit) {
        vm.refreshLanguage()
        vm.refreshHealthPermission()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // imePadding() must come before verticalScroll(), not after: applied first, it
                // shrinks this Column's own measured viewport by the keyboard height, so Compose's
                // automatic scroll-into-view-on-focus (used by the weight field below) correctly
                // sees the focused field as out of view and scrolls to it. Applied after scroll
                // instead, it only pads the scrollable content itself — the viewport never shrinks,
                // so nothing looks "out of view" and the keyboard just sits on top, covering fields.
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            LanguageSetting(
                currentTag = currentLanguageTag,
                onTagChange = vm::setLanguage
            )
            HorizontalDivider()
            RemindersSetting(
                enabled = remindersEnabled,
                days = reminderDays,
                minuteOfDay = reminderMinuteOfDay,
                onEnabledChange = vm::setRemindersEnabled,
                onToggleDay = vm::toggleReminderDay,
                onTimeChange = vm::setReminderMinuteOfDay
            )
            HorizontalDivider()
            SettingsToggle(
                label = stringResource(R.string.settings_tts_enabled),
                checked = ttsEnabled,
                testTag = "toggle_tts_enabled",
                onCheckedChange = vm::setTtsEnabled
            )
            // Tones mode drops the cues that only make sense as words, so their settings hide.
            val tones = cueStyle == CueStyle.TONES
            if (ttsEnabled) {
                CueStyleSetting(style = cueStyle, onStyleChange = vm::setCueStyle)
            }

            // TTS unavailable warning
            if (ttsEnabled && !tones && ttsAvailableOnDevice == false) {
                Text(
                    stringResource(R.string.tts_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider()
            SettingsToggle(
                label = stringResource(R.string.settings_countdown_warnings),
                checked = countdownWarnings,
                enabled = ttsEnabled,
                testTag = "toggle_countdown_warnings",
                onCheckedChange = vm::setCountdownWarnings
            )
            if (ttsEnabled && countdownWarnings) {
                SecondsSlider(
                    label = stringResource(R.string.settings_countdown_warning_1),
                    seconds = countdownWarning1,
                    range = 3f..30f,
                    testTag = "slider_countdown_warning_1",
                    onValueChange = vm::setCountdownWarning1
                )
                SettingsToggle(
                    label = stringResource(R.string.settings_countdown_warning_2),
                    checked = countdownWarning2Enabled,
                    testTag = "toggle_countdown_warning_2",
                    onCheckedChange = vm::setCountdownWarning2Enabled
                )
                if (countdownWarning2Enabled) {
                    SecondsSlider(
                        label = stringResource(R.string.settings_countdown_warning_2),
                        showLabel = false, // the toggle above already carries the "Second warning" label
                        seconds = countdownWarning2,
                        range = 3f..30f,
                        testTag = "slider_countdown_warning_2",
                        onValueChange = vm::setCountdownWarning2
                    )
                }
            }
            if (!tones) {
                HorizontalDivider()
                SettingsToggle(
                    label = stringResource(R.string.settings_mid_interval_cues),
                    checked = midIntervalCues,
                    enabled = ttsEnabled,
                    testTag = "toggle_mid_interval_cues",
                    onCheckedChange = vm::setMidIntervalCues
                )
                HorizontalDivider()
                SettingsToggle(
                    label = stringResource(R.string.settings_periodic_time_cues),
                    checked = periodicTimeCues,
                    enabled = ttsEnabled,
                    testTag = "toggle_periodic_time_cues",
                    onCheckedChange = vm::setPeriodicTimeCues
                )
                if (ttsEnabled && periodicTimeCues) {
                    SecondsSlider(
                        label = stringResource(R.string.settings_periodic_time_cue_interval),
                        seconds = periodicTimeCueInterval,
                        range = 15f..120f,
                        testTag = "slider_periodic_time_cue_interval",
                        onValueChange = vm::setPeriodicTimeCueInterval
                    )
                }
                HorizontalDivider()
                SettingsToggle(
                    label = stringResource(R.string.settings_distance_cues),
                    subtitle = stringResource(R.string.settings_distance_cues_subtitle),
                    checked = distanceCues,
                    enabled = ttsEnabled,
                    testTag = "toggle_distance_cues",
                    onCheckedChange = vm::setDistanceCues
                )
                if (ttsEnabled && distanceCues) {
                    DistanceSplitChoice(
                        splitMeters = distanceCueSplitMeters,
                        onSplitChange = vm::setDistanceCueSplitMeters
                    )
                }
            }
            HorizontalDivider()

            // Voice speed slider (only shown when spoken announcements are on)
            if (ttsEnabled && !tones) {
                ListItem(
                    headlineContent = {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.settings_tts_speed))
                                Text(
                                    "%.1f×".format(ttsSpeechRate),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                            Slider(
                                value = ttsSpeechRate,
                                onValueChange = { vm.setTtsSpeechRate(it) },
                                valueRange = 0.7f..1.3f,
                                steps = 5,
                                modifier = Modifier.testTag("slider_tts_speed")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    stringResource(R.string.settings_tts_speed_slow),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                                Text(
                                    stringResource(R.string.settings_tts_speed_fast),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                )
                HorizontalDivider()
            }
            if (ttsEnabled) {
                ListItem(
                    headlineContent = {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(
                                        if (tones) R.string.settings_tone_volume else R.string.settings_tts_volume
                                    )
                                )
                                Text(
                                    "%.0f%%".format(ttsVolume * 100),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                            Slider(
                                value = ttsVolume,
                                onValueChange = { vm.setTtsVolume(it) },
                                valueRange = 0.2f..1.0f,
                                steps = 3,
                                modifier = Modifier.testTag("slider_tts_volume")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    stringResource(R.string.settings_tts_volume_quiet),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                                Text(
                                    stringResource(R.string.settings_tts_volume_loud),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                )
                if (tones) {
                    OutlinedButton(
                        onClick = vm::testTones,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("button_test_tones")
                    ) {
                        Text(stringResource(R.string.settings_test_tones))
                    }
                } else {
                    VoiceTestControl(
                        state = voiceTestState,
                        onTestVoice = vm::testVoice,
                        onOpenTtsSettings = { openTtsSettings(context) }
                    )
                }
                HorizontalDivider()
            }

            SettingsToggle(
                label = stringResource(R.string.settings_vibration_enabled),
                checked = vibrationEnabled,
                testTag = "toggle_vibration_enabled",
                onCheckedChange = vm::setVibrationEnabled
            )
            if (vibrationEnabled) {
                // With watch cues on, the phone buzzes with the notification instead of playing
                // its own pattern, so the strength setting has nothing to apply to.
                if (!smartwatchCues) {
                    VibrationStrengthSetting(
                        strength = vibrationStrength,
                        onStrengthChange = vm::setVibrationStrength
                    )
                }
                SettingsToggle(
                    label = stringResource(R.string.settings_vibration_smartwatch),
                    checked = smartwatchCues,
                    subtitle = if (smartwatchCues) stringResource(R.string.settings_vibration_watch_caption) else null,
                    testTag = "toggle_smartwatch_cues",
                    onCheckedChange = vm::setSmartwatchCues
                )
            }
            HorizontalDivider()
            SettingsToggle(
                label = stringResource(R.string.settings_treadmill_mode),
                checked = treadmillMode,
                testTag = "toggle_treadmill_mode",
                onCheckedChange = vm::setTreadmillMode
            )
            HorizontalDivider()
            SettingsToggle(
                label = stringResource(R.string.settings_skip_warmup),
                checked = skipWarmup,
                subtitle = stringResource(R.string.settings_skip_warmup_cooldown_caption),
                testTag = "toggle_skip_warmup",
                onCheckedChange = vm::setSkipWarmup
            )
            SettingsToggle(
                label = stringResource(R.string.settings_skip_cooldown),
                checked = skipCooldown,
                testTag = "toggle_skip_cooldown",
                onCheckedChange = vm::setSkipCooldown
            )
            HorizontalDivider()
            SettingsToggle(
                label = stringResource(R.string.settings_gps_enabled),
                checked = gpsEnabled,
                enabled = !treadmillMode,
                testTag = "toggle_gps_enabled",
                onCheckedChange = vm::setGpsEnabled
            )
            HorizontalDivider()
            SettingsToggle(
                label = stringResource(R.string.settings_keep_screen_on),
                checked = keepScreenOn,
                testTag = "toggle_keep_screen_on",
                onCheckedChange = vm::setKeepScreenOn
            )
            HorizontalDivider()
            WeightSetting(
                weightKg = weightKg,
                weightUnit = weightUnit,
                onWeightChange = vm::setWeightKg,
                onUnitChange = vm::setWeightUnit
            )
            HorizontalDivider()
            // Play builds with Health Connect on the phone only.
            val healthRequest = vm.healthSync.permissionRequest()
            if (healthRequest != null && vm.healthSync.isAvailable()) {
                HealthConnectSetting(
                    enabled = healthConnectEnabled,
                    permitted = healthPermitted,
                    permissions = vm.healthSync.permissions,
                    permissionRequest = healthRequest,
                    onEnabledChange = vm::setHealthConnectEnabled,
                    onPermissionResult = vm::onHealthPermissionResult
                )
                HorizontalDivider()
            }
            BackupSetting(
                onExport = { exportBackup.launch(Backup.fileName(LocalDate.now())) },
                // Some file managers label .json files as plain text or untyped.
                onImport = { importBackup.launch(arrayOf(Backup.MIME_TYPE, "text/plain", "application/octet-stream")) }
            )
            HorizontalDivider()
            // A plain link to the store page; no in-app review library, so F-Droid builds stay free.
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_rate)) },
                modifier = Modifier.clickable { context.openStorePage() }.testTag("button_rate")
            )
        }
    }
}

@Composable
private fun BackupSetting(onExport: () -> Unit, onImport: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_backup)) },
        supportingContent = { Text(stringResource(R.string.settings_backup_caption)) }
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
    ) {
        OutlinedButton(onClick = onExport, modifier = Modifier.testTag("button_export_backup")) {
            Text(stringResource(R.string.settings_backup_export))
        }
        OutlinedButton(onClick = onImport, modifier = Modifier.testTag("button_import_backup")) {
            Text(stringResource(R.string.settings_backup_import))
        }
    }
}

@Composable
private fun LanguageSetting(
    currentTag: String,
    onTagChange: (String) -> Unit
) {
    val languages = listOf(
        "" to R.string.language_system_default,
        "en" to R.string.language_en,
        "de" to R.string.language_de,
        "es" to R.string.language_es,
        "fr" to R.string.language_fr,
        "gl" to R.string.language_gl,
        "pt-BR" to R.string.language_pt_br,
        "ru" to R.string.language_ru,
        "tr" to R.string.language_tr
    )
    val currentLabelRes = languages.find { it.first == currentTag }?.second
        ?: R.string.language_system_default
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_language)) },
        trailingContent = {
            SettingsDropdownPicker(
                items = languages,
                itemLabel = { stringResource(it.second) },
                onItemSelected = { onTagChange(it.first) },
                anchor = { onClick ->
                    TextButton(
                        onClick = onClick,
                        modifier = Modifier.testTag("button_language")
                    ) {
                        Text(stringResource(currentLabelRes))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                }
            )
        }
    )
}

@Composable
private fun <T> SettingsDropdownPicker(
    items: List<T>,
    itemLabel: @Composable (T) -> String,
    onItemSelected: (T) -> Unit,
    anchor: @Composable (onClick: () -> Unit) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        anchor { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(itemLabel(item)) },
                    onClick = {
                        expanded = false
                        onItemSelected(item)
                    }
                )
            }
        }
    }
}

@Composable
private fun CueStyleSetting(
    style: CueStyle,
    onStyleChange: (CueStyle) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_cue_style)) },
        supportingContent = if (style == CueStyle.TONES) {
            { Text(stringResource(R.string.settings_cue_style_tones_caption)) }
        } else null,
        trailingContent = {
            Box {
                TextButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("button_cue_style")
                ) {
                    Text(stringResource(style.labelRes))
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    CueStyle.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            onClick = {
                                showMenu = false
                                onStyleChange(option)
                            },
                            modifier = Modifier.testTag("cue_style_${option.name.lowercase()}")
                        )
                    }
                }
            }
        }
    )
}

private val CueStyle.labelRes: Int
    get() = when (this) {
        CueStyle.VOICE -> R.string.settings_cue_style_voice
        CueStyle.TONES -> R.string.settings_cue_style_tones
    }

@Composable
private fun VibrationStrengthSetting(
    strength: VibrationStrength,
    onStrengthChange: (VibrationStrength) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_vibration_strength)) },
        trailingContent = {
            Box {
                TextButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("button_vibration_strength")
                ) {
                    Text(stringResource(strength.labelRes))
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    VibrationStrength.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            onClick = {
                                showMenu = false
                                onStrengthChange(option)
                            },
                            modifier = Modifier.testTag(
                                "vibration_strength_${option.name.lowercase()}"
                            )
                        )
                    }
                }
            }
        }
    )
}

private val VibrationStrength.labelRes: Int
    get() = when (this) {
        VibrationStrength.LIGHT -> R.string.settings_vibration_strength_light
        VibrationStrength.MEDIUM -> R.string.settings_vibration_strength_medium
        VibrationStrength.STRONG -> R.string.settings_vibration_strength_strong
    }

@Composable
internal fun VoiceTestControl(
    state: VoiceTestState,
    onTestVoice: () -> Unit,
    onOpenTtsSettings: () -> Unit
) {
    val running = state == VoiceTestState.Initializing || state == VoiceTestState.Speaking
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        OutlinedButton(
            onClick = onTestVoice,
            enabled = !running,
            modifier = Modifier.testTag("button_test_voice")
        ) {
            Text(stringResource(R.string.settings_tts_test_voice))
        }

        val status = when (state) {
            VoiceTestState.Idle -> null
            VoiceTestState.Initializing -> R.string.settings_tts_test_initializing
            VoiceTestState.Speaking -> R.string.settings_tts_test_speaking
            VoiceTestState.Completed -> R.string.settings_tts_test_completed
            is VoiceTestState.Failed -> when (state.result) {
                TtsDiagnosticResult.NoEngineInstalled -> R.string.settings_tts_test_no_engine
                TtsDiagnosticResult.VoiceUnavailable -> R.string.settings_tts_test_voice_unavailable
                TtsDiagnosticResult.SynthesisOrServiceFailure -> R.string.settings_tts_test_synthesis_failure
                TtsDiagnosticResult.AudioOutputFailure -> R.string.settings_tts_test_output_failure
                TtsDiagnosticResult.Success -> R.string.settings_tts_test_completed
            }
        }
        if (status != null) {
            Text(
                text = stringResource(status),
                style = MaterialTheme.typography.bodySmall,
                color = if (state is VoiceTestState.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .padding(top = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("text_voice_test_status")
            )
        }
        if (state is VoiceTestState.Failed) {
            TextButton(
                onClick = onOpenTtsSettings,
                modifier = Modifier.testTag("button_open_tts_settings")
            ) {
                Text(stringResource(R.string.settings_tts_open_settings))
            }
        }
    }
}

internal fun openTtsSettings(context: Context) {
    val ttsSettings = Intent(TTS_SETTINGS_ACTION).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val preferredAction = preferredTtsSettingsAction(
        ttsSettings.resolveActivity(context.packageManager) != null
    )
    if (preferredAction == TTS_SETTINGS_ACTION) {
        try {
            context.startActivity(ttsSettings)
            return
        } catch (_: ActivityNotFoundException) {
            // A ROM can advertise an activity that is unavailable when launched.
        } catch (_: SecurityException) {
            // Some ROMs expose the destination but do not allow third-party apps to open it.
        }
    }
    context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    })
}

internal const val TTS_SETTINGS_ACTION = "com.android.settings.TTS_SETTINGS"

internal fun preferredTtsSettingsAction(ttsDestinationAvailable: Boolean): String =
    if (ttsDestinationAvailable) TTS_SETTINGS_ACTION else Settings.ACTION_SETTINGS

@Composable
private fun WeightSetting(
    weightKg: Float?,
    weightUnit: WeightUnit,
    onWeightChange: (Float) -> Unit,
    onUnitChange: (WeightUnit) -> Unit
) {
    var showUnitMenu by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // null = "showing whatever weightKg currently resolves to" (stays reactive to the async
    // DataStore load); becomes non-null the moment the user types, so their in-progress edit
    // (e.g. "6.") isn't clobbered by the round-tripped value. Resets to null on unit switch so
    // the field re-syncs freshly converted into the new unit.
    var pendingText by remember(weightUnit) { mutableStateOf<String?>(null) }
    val weightText = pendingText ?: (weightKg?.let { formatWeight(weightUnit.fromKg(it)) } ?: "")
    ListItem(
        headlineContent = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.settings_weight))
                    Spacer(Modifier.width(16.dp))
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { newText ->
                            pendingText = newText
                            parseWeightKg(newText, weightUnit)?.let(onWeightChange)
                        },
                        placeholder = { Text(stringResource(R.string.settings_weight_not_set)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("field_weight")
                    )
                    Spacer(Modifier.width(8.dp))
                    Box {
                        TextButton(
                            onClick = { showUnitMenu = true },
                            modifier = Modifier.testTag("button_weight_unit")
                        ) {
                            Text(stringResource(weightUnit.labelRes))
                        }
                        DropdownMenu(
                            expanded = showUnitMenu,
                            onDismissRequest = { showUnitMenu = false }
                        ) {
                            WeightUnit.entries.forEach { unit ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(unit.labelRes)) },
                                    onClick = {
                                        showUnitMenu = false
                                        onUnitChange(unit)
                                    }
                                )
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.settings_weight_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    )
}

@Composable
private fun SecondsSlider(
    label: String,
    seconds: Int,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    showLabel: Boolean = true,
    onValueChange: (Int) -> Unit
) {
    ListItem(
        headlineContent = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (showLabel) label else "")
                    Text(
                        "%d s".format(seconds),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
                Slider(
                    value = seconds.toFloat(),
                    onValueChange = { onValueChange(it.roundToInt()) },
                    valueRange = range,
                    steps = (range.endInclusive - range.start).toInt() - 1,
                    // The visible label is a separate node (or hidden), so name the slider itself
                    // for screen readers.
                    modifier = Modifier
                        .testTag(testTag)
                        .semantics { contentDescription = label }
                )
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DistanceSplitChoice(splitMeters: Int, onSplitChange: (Int) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_distance_cue_split)) },
        trailingContent = {
            SingleChoiceSegmentedButtonRow {
                DISTANCE_CUE_SPLITS.forEachIndexed { index, meters ->
                    SegmentedButton(
                        selected = meters == splitMeters,
                        onClick = { onSplitChange(meters) },
                        shape = SegmentedButtonDefaults.itemShape(index, DISTANCE_CUE_SPLITS.size),
                        modifier = Modifier.testTag("segment_distance_split_$meters")
                    ) {
                        Text(
                            stringResource(
                                if (meters == 500) R.string.settings_distance_split_500m
                                else R.string.settings_distance_split_1km
                            )
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun SettingsToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
            )
        }
    )
}
