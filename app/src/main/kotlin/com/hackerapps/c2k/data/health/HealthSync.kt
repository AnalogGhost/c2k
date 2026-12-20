package com.hackerapps.c2k.data.health

import androidx.activity.result.contract.ActivityResultContract
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import java.time.Instant

/** A finished run as it goes to a health app: one exercise session, with its distance if tracked. */
data class HealthWorkout(
    /** Stable per session, so writing the same run again replaces it instead of adding a copy. */
    val clientRecordId: String,
    val title: String,
    val start: Instant,
    val end: Instant,
    val distanceMeters: Double?
) {
    companion object {
        fun clientRecordId(sessionId: Long) = "starting-line-session-$sessionId"

        /**
         * Null for a session that never ended (the app was closed during it) or recorded no time.
         * The session spans start to end on the clock, pauses included, as the runner was out
         * for all of it; an end at or before the start is moved a second on, as a health record
         * needs some length.
         */
        fun from(session: WorkoutSessionEntity, title: String): HealthWorkout? {
            val completedAt = session.completedAt ?: return null
            if (session.durationSeconds <= 0) return null
            return HealthWorkout(
                clientRecordId = clientRecordId(session.id),
                title = title,
                start = Instant.ofEpochMilli(session.startedAt),
                end = Instant.ofEpochMilli(maxOf(completedAt, session.startedAt + 1_000)),
                distanceMeters = session.distanceMeters.takeIf { it > 0f }?.toDouble()
            )
        }
    }
}

/**
 * Writes finished runs to the phone's health store: Health Connect in Play builds, nothing in
 * F-Droid builds (see the flavour source sets' createHealthSync). Data stays on the device.
 */
interface HealthSync {
    /** Whether a health store is on this device and usable. */
    fun isAvailable(): Boolean

    /** What to ask for, and how; null where there's nothing to ask. */
    val permissions: Set<String>
    fun permissionRequest(): ActivityResultContract<Set<String>, Set<String>>?

    suspend fun hasPermissions(): Boolean
    suspend fun write(workout: HealthWorkout)
    suspend fun delete(clientRecordId: String)
}

object NoHealthSync : HealthSync {
    override fun isAvailable() = false
    override val permissions: Set<String> = emptySet()
    override fun permissionRequest(): ActivityResultContract<Set<String>, Set<String>>? = null
    override suspend fun hasPermissions() = false
    override suspend fun write(workout: HealthWorkout) = Unit
    override suspend fun delete(clientRecordId: String) = Unit
}

/**
 * Sends each run that ends to [sync] while the runner has it switched on, and takes a run out
 * again when it's deleted from history. Never throws: a health store that refuses (permission
 * withdrawn, app removed) leaves the run in Starting Line as it was.
 */
class HealthExporter(
    private val sync: HealthSync,
    private val enabled: suspend () -> Boolean,
    private val title: (WorkoutSessionEntity) -> String,
    private val onError: (Exception) -> Unit = {}
) {
    /** Returns whether the run was written. */
    suspend fun exportFinished(session: WorkoutSessionEntity): Boolean = guarded {
        if (!sync.isAvailable() || !enabled() || !sync.hasPermissions()) return@guarded false
        val workout = HealthWorkout.from(session, title(session)) ?: return@guarded false
        sync.write(workout)
        true
    }

    /** Returns whether a delete was sent. */
    suspend fun removeDeleted(sessionId: Long): Boolean = guarded {
        if (!sync.isAvailable() || !sync.hasPermissions()) return@guarded false
        sync.delete(HealthWorkout.clientRecordId(sessionId))
        true
    }

    private suspend fun guarded(block: suspend () -> Boolean): Boolean =
        try {
            block()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            onError(e)
            false
        }
}
