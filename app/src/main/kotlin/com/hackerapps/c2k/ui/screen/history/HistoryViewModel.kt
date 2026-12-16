package com.hackerapps.c2k.ui.screen.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.model.CustomWorkout
import com.hackerapps.c2k.data.db.entity.RoutePointEntity
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.engine.CalorieCalculator
import com.hackerapps.c2k.engine.MonthlySummary
import com.hackerapps.c2k.engine.MonthlySummaryCalculator
import com.hackerapps.c2k.engine.StreakCalculator
import com.hackerapps.c2k.engine.WeeklySummary
import com.hackerapps.c2k.engine.WeeklySummaryCalculator
import com.hackerapps.c2k.ui.share.OutlinePoint
import com.hackerapps.c2k.ui.share.RouteOutline
import java.io.File
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class HistoryStats(
    val totalSessions: Int,
    val completedSessions: Int,
    val totalKm: Float,
    val totalTimeSeconds: Int,
    val totalCalories: Int?,
    val fastestPaceSecPerKm: Float?,
    val longestRunMeters: Float?
)

class HistoryViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as C2KApp).sessionRepository
    private val prefs = UserPreferences(app)

    val sessions: StateFlow<List<WorkoutSessionEntity>> = repo.observeAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val weightKg: StateFlow<Float?> = prefs.weightKg
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val stats: StateFlow<HistoryStats> = combine(sessions, weightKg) { list, kg -> computeStats(list, kg) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryStats(0, 0, 0f, 0, null, null, null))

    val streak: StateFlow<Int> = sessions.map { StreakCalculator.compute(it, System.currentTimeMillis()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val weeklySummary: StateFlow<WeeklySummary> = combine(sessions, weightKg) { list, kg ->
        WeeklySummaryCalculator.compute(list, System.currentTimeMillis(), kg)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        WeeklySummaryCalculator.compute(emptyList(), System.currentTimeMillis())
    )

    val monthlySummary: StateFlow<MonthlySummary> = combine(sessions, weightKg) { list, kg ->
        MonthlySummaryCalculator.compute(list, System.currentTimeMillis(), kg)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MonthlySummaryCalculator.compute(emptyList(), System.currentTimeMillis())
    )

    fun deleteSession(session: WorkoutSessionEntity) {
        viewModelScope.launch {
            repo.deleteSession(session.id)
            // Deleting the only run in a program (often a test run, issue #56) also takes the
            // home screen's Continue card for that program away.
            if (prefs.lastProgramId.first() == session.programId && repo.getSessions(session.programId).isEmpty()) {
                prefs.clearLastProgramId()
            }
        }
    }

    /** The session's GPS track as an outline for the share image; empty without GPS. */
    suspend fun routeOutline(sessionId: Long): List<OutlinePoint> =
        RouteOutline.normalized(repo.getRoutePoints(sessionId))

    /** Writes the session's route to a .gpx file and hands it back on the main thread. */
    fun exportGpxFile(session: WorkoutSessionEntity, onResult: (File) -> Unit) {
        viewModelScope.launch {
            val points = repo.getRoutePoints(session.id)
            val file = withContext(Dispatchers.IO) {
                GpxExport.writeFile(getApplication(), session, generateGpx(session, points))
            }
            onResult(file)
        }
    }

    companion object {
        internal fun computeStats(sessions: List<WorkoutSessionEntity>, weightKg: Float? = null): HistoryStats {
            val eligible = sessions.filter { it.completed && it.distanceMeters > 0f }
            return HistoryStats(
                totalSessions       = sessions.size,
                completedSessions   = sessions.count { it.completed },
                totalKm             = sessions.sumOf { it.distanceMeters.toDouble() }.toFloat() / 1000f,
                totalTimeSeconds    = sessions.sumOf { it.durationSeconds },
                totalCalories       = weightKg?.let { kg ->
                    sessions.sumOf { s -> CalorieCalculator.estimateCalories(s.distanceMeters, s.durationSeconds, kg) ?: 0 }
                },
                fastestPaceSecPerKm = eligible.minOfOrNull { it.durationSeconds / (it.distanceMeters / 1000f) },
                longestRunMeters    = eligible.maxOfOrNull { it.distanceMeters }
            )
        }

        internal fun generateGpx(session: WorkoutSessionEntity, points: List<RoutePointEntity>): String {
            // The literal 'Z' declares UTC, so the formatter must actually be in UTC: left on the
            // device zone, every timestamp was local time mislabelled as UTC, and importers
            // placed the run hours off.
            val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val workout = CustomWorkout.parse(session.programId)?.englishName ?: "W${session.week}D${session.day}"
            val name = "Starting Line $workout ${dateFormat.format(Date(session.startedAt))}"
            val sb = StringBuilder()
            sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            sb.appendLine("""<gpx version="1.1" creator="Starting Line" xmlns="http://www.topografix.com/GPX/1/1">""")
            sb.appendLine("""  <trk><name>$name</name><trkseg>""")
            for (pt in points) {
                val time = dateFormat.format(Date(pt.recordedAt))
                val ele = if (pt.altitudeMeters != null) "\n      <ele>${gpxDecimal(pt.altitudeMeters)}</ele>" else ""
                sb.appendLine("""    <trkpt lat="${gpxDecimal(pt.latitude)}" lon="${gpxDecimal(pt.longitude)}">$ele
      <time>$time</time>
    </trkpt>""")
            }
            sb.appendLine("""  </trkseg></trk>""")
            sb.appendLine("""</gpx>""")
            return sb.toString()
        }

        // GPX coordinates are xsd:decimal, which has no exponent; Double.toString switches to
        // "1.0E-4" below 1e-3, i.e. within ~100 m of the equator or the prime meridian.
        private fun gpxDecimal(value: Double): String = BigDecimal.valueOf(value).toPlainString()
    }
}
