package com.hackerapps.c2k

import android.app.Application
import android.util.Log
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.health.HealthExporter
import com.hackerapps.c2k.data.health.HealthSync
import com.hackerapps.c2k.data.health.createHealthSync
import com.hackerapps.c2k.ui.programDayLabel
import com.hackerapps.c2k.utils.localized
import com.hackerapps.c2k.data.db.AppDatabase
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.data.repository.SessionRepository
import com.hackerapps.c2k.data.repository.NextRunSource
import com.hackerapps.c2k.service.RunReminderScheduler
import com.hackerapps.c2k.ui.QuickStart
import com.hackerapps.c2k.ui.widget.NextRunWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class C2KApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val sessionRepository: SessionRepository by lazy {
        SessionRepository(database).also { it.listener = healthListener }
    }
    val healthSync: HealthSync by lazy { createHealthSync(this) }
    val healthExporter: HealthExporter by lazy {
        HealthExporter(
            sync = healthSync,
            enabled = { UserPreferences(this).healthConnectEnabled.first() },
            title = { programDayLabel(localized(), it.programId, it.week, it.day) },
            onError = { Log.w("HealthExport", "Health Connect refused a write", it) }
        )
    }

    // Off the caller's coroutine: a workout's teardown shouldn't wait on another app.
    private val healthListener = object : SessionRepository.Listener {
        override fun onSessionFinished(session: WorkoutSessionEntity) {
            appScope.launch { healthExporter.exportFinished(session) }
        }
        override fun onSessionDeleted(sessionId: Long) {
            appScope.launch { healthExporter.removeDeleted(sessionId) }
        }
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // A workout runs in this process, so at process start none can be running: any workout
        // that never ended was cut off by Android or a crash. Keep what it recorded. The cutoff
        // keeps a workout started in the next moments out of it.
        val launchedAt = System.currentTimeMillis()
        appScope.launch { sessionRepository.recoverInterruptedSessions(beforeMillis = launchedAt) }
        // One-time cleanup of distances inflated by faulty GPS data recorded before the
        // implied-speed filter existed (issue #30). Flag is set only after a full pass, so
        // an interrupted run simply retries on next launch.
        // The widget and launcher shortcut follow the next workout while the app runs, which is
        // whenever it can change.
        appScope.launch {
            NextRunSource.observe(this@C2KApp).collect {
                NextRunWidget.updateAll(this@C2KApp, it)
                QuickStart.publishShortcut(this@C2KApp, it.next)
            }
        }
        // Keeps the run reminder alarm in step with the settings, for instance after a restore.
        appScope.launch { RunReminderScheduler.reschedule(this@C2KApp) }
        appScope.launch {
            val prefs = UserPreferences(this@C2KApp)
            if (!prefs.gpsDistancesRecomputed.first()) {
                sessionRepository.recomputeSessionDistances()
                prefs.setGpsDistancesRecomputed()
            }
        }
    }
}
