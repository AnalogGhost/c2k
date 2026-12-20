package com.hackerapps.c2k.ui.screen.settings

import android.app.Application
import android.net.Uri
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.data.backup.Backup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.hackerapps.c2k.data.model.IntervalType
import com.hackerapps.c2k.data.prefs.CueStyle
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.data.prefs.VibrationStrength
import com.hackerapps.c2k.data.prefs.WeightUnit
import com.hackerapps.c2k.engine.tone.Chime
import com.hackerapps.c2k.engine.tone.TonePlayer
import com.hackerapps.c2k.engine.tts.TtsManager
import com.hackerapps.c2k.engine.RunReminders
import com.hackerapps.c2k.service.RunReminderScheduler
import com.hackerapps.c2k.service.VibrationPatterns
import java.time.DayOfWeek
import com.hackerapps.c2k.service.VibrationPlayer
import com.hackerapps.c2k.engine.tts.DiagnosticTts
import com.hackerapps.c2k.engine.tts.TtsDiagnosticResult
import com.hackerapps.c2k.R

sealed interface VoiceTestState {
    data object Idle : VoiceTestState
    data object Initializing : VoiceTestState
    data object Speaking : VoiceTestState
    data object Completed : VoiceTestState
    data class Failed(val result: TtsDiagnosticResult) : VoiceTestState
}

class SettingsViewModel @JvmOverloads constructor(
    app: Application,
    private val diagnosticTtsFactory: (Application, Float, Float) -> DiagnosticTts =
        { application, rate, volume -> TtsManager(application, rate, volume) }
) : AndroidViewModel(app) {

    private val _currentLanguageTag = MutableStateFlow(
        AppCompatDelegate.getApplicationLocales().toLanguageTags()
    )
    val currentLanguageTag = _currentLanguageTag.asStateFlow()

    fun refreshLanguage() {
        _currentLanguageTag.value = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    }

    fun setLanguage(tag: String) {
        val locales = if (tag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
        _currentLanguageTag.value = tag
    }

    private val prefs = UserPreferences(app)
    private val sessions = (app as C2KApp).sessionRepository

    // The outcome of the last export or import, shown once by the screen and then cleared.
    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage = _backupMessage.asStateFlow()

    fun backupMessageShown() {
        _backupMessage.value = null
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            _backupMessage.value = try {
                val text = sessions.exportBackup().encode()
                withContext(Dispatchers.IO) {
                    // "wt" truncates, so saving over a longer, older backup leaves no tail behind.
                    val out = app.contentResolver.openOutputStream(uri, "wt")
                        ?: error("no output stream")
                    out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                app.getString(R.string.backup_export_done)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                app.getString(R.string.backup_export_failed)
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            _backupMessage.value = try {
                val text = withContext(Dispatchers.IO) {
                    val input = app.contentResolver.openInputStream(uri) ?: error("no input stream")
                    input.use { it.readBytes().toString(Charsets.UTF_8) }
                }
                val added = sessions.importBackup(Backup.decode(text))
                if (added == 0) app.getString(R.string.backup_import_nothing_new)
                else app.resources.getQuantityString(R.plurals.backup_import_done, added, added)
            } catch (e: Backup.NewerBackupException) {
                app.getString(R.string.backup_import_too_new)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                app.getString(R.string.backup_import_failed)
            }
        }
    }

    val healthSync = (app as C2KApp).healthSync

    val healthConnectEnabled = prefs.healthConnectEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    // Rechecked when Settings opens and after each permission prompt, as the runner can withdraw
    // it in Health Connect at any time.
    private val _healthPermitted = MutableStateFlow(false)
    val healthPermitted = _healthPermitted.asStateFlow()

    fun refreshHealthPermission() {
        viewModelScope.launch {
            _healthPermitted.value = healthSync.isAvailable() && runCatching { healthSync.hasPermissions() }.getOrDefault(false)
        }
    }

    fun setHealthConnectEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setHealthConnectEnabled(enabled) }
    }

    /** Turns saving on once the prompt grants everything; a refusal leaves it as it was. */
    fun onHealthPermissionResult(granted: Boolean) {
        _healthPermitted.value = granted
        if (granted) setHealthConnectEnabled(true)
    }

    val remindersEnabled = prefs.remindersEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val reminderDays = prefs.reminderDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RunReminders.DEFAULT_DAYS)

    val reminderMinuteOfDay = prefs.reminderMinuteOfDay
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RunReminders.DEFAULT_MINUTE_OF_DAY)

    // Each change sets the reminder alarm again, or cancels it.
    private fun changeReminders(change: suspend () -> Unit) {
        viewModelScope.launch {
            change()
            RunReminderScheduler.reschedule(getApplication())
        }
    }

    fun setRemindersEnabled(enabled: Boolean) = changeReminders { prefs.setRemindersEnabled(enabled) }

    fun toggleReminderDay(day: DayOfWeek) = changeReminders {
        val days = prefs.reminderDays.first()
        prefs.setReminderDays(if (day in days) days - day else days + day)
    }

    fun setReminderMinuteOfDay(minuteOfDay: Int) = changeReminders { prefs.setReminderMinuteOfDay(minuteOfDay) }

    val ttsEnabled = prefs.ttsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val gpsEnabled = prefs.gpsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val countdownWarnings = prefs.countdownWarnings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val countdownWarning1 = prefs.countdownWarning1
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 10)

    val countdownWarning2 = prefs.countdownWarning2
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 5)

    val countdownWarning2Enabled = prefs.countdownWarning2Enabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val keepScreenOn = prefs.keepScreenOn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val vibrationEnabled = prefs.vibrationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val vibrationStrength = prefs.vibrationStrength
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VibrationStrength.MEDIUM)

    val smartwatchCues = prefs.smartwatchCues
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val cueStyle = prefs.cueStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CueStyle.VOICE)

    val ttsSpeechRate = prefs.ttsSpeechRate
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1.0f)

    val ttsVolume = prefs.ttsVolume
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1.0f)

    val midIntervalCues = prefs.midIntervalCues
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val periodicTimeCues = prefs.periodicTimeCues
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val periodicTimeCueInterval = prefs.periodicTimeCueInterval
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 30)

    val distanceCues = prefs.distanceCues
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val distanceCueSplitMeters = prefs.distanceCueSplitMeters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1000)

    val ttsAvailableOnDevice = TtsManager.isAvailableOnDevice
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TtsManager.isAvailableOnDevice.value)

    private val _voiceTestState = MutableStateFlow<VoiceTestState>(VoiceTestState.Idle)
    val voiceTestState: StateFlow<VoiceTestState> = _voiceTestState.asStateFlow()
    private var diagnosticTts: DiagnosticTts? = null
    private var voiceTestGeneration = 0

    fun testVoice() {
        stopVoiceTest()
        val generation = ++voiceTestGeneration
        _voiceTestState.value = VoiceTestState.Initializing
        val manager = diagnosticTtsFactory(getApplication(), ttsSpeechRate.value, ttsVolume.value)
        diagnosticTts = manager
        manager.diagnose(
            text = getApplication<Application>().getString(R.string.settings_tts_test_phrase),
            onSpeaking = {
                if (generation == voiceTestGeneration) _voiceTestState.value = VoiceTestState.Speaking
            },
            onResult = { result ->
                if (generation != voiceTestGeneration) return@diagnose
                _voiceTestState.value = if (result == TtsDiagnosticResult.Success) {
                    VoiceTestState.Completed
                } else {
                    VoiceTestState.Failed(result)
                }
                diagnosticTts?.shutdown()
                diagnosticTts = null
            }
        )
    }

    private var toneTest: Job? = null

    // Plays the run chime, then the walk chime: the pair a runner most needs to tell apart.
    fun testTones() {
        stopVoiceTest()
        val player = TonePlayer(getApplication(), ttsVolume.value)
        toneTest = viewModelScope.launch {
            try {
                player.play(Chime.RUN)
                player.speaking.first { !it }
                delay(TONE_TEST_PAUSE_MS)
                player.play(Chime.WALK)
                player.speaking.first { !it }
            } finally {
                player.shutdown()
            }
        }
    }

    // Stops any voice or tone test still playing.
    fun stopVoiceTest() {
        voiceTestGeneration++
        diagnosticTts?.shutdown()
        diagnosticTts = null
        toneTest?.cancel()
        toneTest = null
    }

    fun setTtsEnabled(v: Boolean)        { viewModelScope.launch { prefs.setTtsEnabled(v) } }
    fun setGpsEnabled(v: Boolean)        { viewModelScope.launch { prefs.setGpsEnabled(v) } }
    fun setCountdownWarnings(v: Boolean) { viewModelScope.launch { prefs.setCountdownWarnings(v) } }
    fun setCountdownWarning1(v: Int)     { viewModelScope.launch { prefs.setCountdownWarning1(v) } }
    fun setCountdownWarning2(v: Int)     { viewModelScope.launch { prefs.setCountdownWarning2(v) } }
    fun setCountdownWarning2Enabled(v: Boolean) { viewModelScope.launch { prefs.setCountdownWarning2Enabled(v) } }
    fun setKeepScreenOn(v: Boolean)      { viewModelScope.launch { prefs.setKeepScreenOn(v) } }
    fun setVibrationEnabled(v: Boolean)  {
        viewModelScope.launch {
            prefs.setVibrationEnabled(v)
            if (v && !smartwatchCues.value) previewVibration(vibrationStrength.value)
        }
    }
    fun setVibrationStrength(v: VibrationStrength) {
        viewModelScope.launch {
            prefs.setVibrationStrength(v)
            previewVibration(v)
        }
    }
    fun setSmartwatchCues(v: Boolean)    { viewModelScope.launch { prefs.setSmartwatchCues(v) } }
    fun setTtsSpeechRate(v: Float)       { viewModelScope.launch { prefs.setTtsSpeechRate(v) } }
    fun setTtsVolume(v: Float)           { viewModelScope.launch { prefs.setTtsVolume(v) } }
    fun setCueStyle(v: CueStyle)         { viewModelScope.launch { prefs.setCueStyle(v) } }
    fun setMidIntervalCues(v: Boolean)   { viewModelScope.launch { prefs.setMidIntervalCues(v) } }
    fun setPeriodicTimeCues(v: Boolean)  { viewModelScope.launch { prefs.setPeriodicTimeCues(v) } }
    fun setPeriodicTimeCueInterval(v: Int) { viewModelScope.launch { prefs.setPeriodicTimeCueInterval(v) } }
    fun setDistanceCues(v: Boolean) { viewModelScope.launch { prefs.setDistanceCues(v) } }
    fun setDistanceCueSplitMeters(v: Int) { viewModelScope.launch { prefs.setDistanceCueSplitMeters(v) } }

    val treadmillMode = prefs.treadmillMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setTreadmillMode(v: Boolean)     { viewModelScope.launch { prefs.setTreadmillMode(v) } }

    val skipWarmup = prefs.skipWarmup
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val skipCooldown = prefs.skipCooldown
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setSkipWarmup(v: Boolean)         { viewModelScope.launch { prefs.setSkipWarmup(v) } }
    fun setSkipCooldown(v: Boolean)       { viewModelScope.launch { prefs.setSkipCooldown(v) } }

    val weightKg = prefs.weightKg
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val weightUnit = prefs.weightUnit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    fun setWeightKg(v: Float)            { viewModelScope.launch { prefs.setWeightKg(v) } }
    fun setWeightUnit(v: WeightUnit)      { viewModelScope.launch { prefs.setWeightUnit(v) } }

    private fun previewVibration(strength: VibrationStrength) {
        VibrationPlayer.play(
            getApplication(),
            VibrationPatterns.forInterval(IntervalType.RUN, strength)
        )
    }

    private companion object {
        const val TONE_TEST_PAUSE_MS = 400L
    }

    override fun onCleared() {
        stopVoiceTest()
        super.onCleared()
    }
}
