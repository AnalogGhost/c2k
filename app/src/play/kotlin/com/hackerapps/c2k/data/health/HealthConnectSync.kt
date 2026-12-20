package com.hackerapps.c2k.data.health

import android.content.Context
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Length
import java.time.ZoneId

/**
 * Health Connect: each run becomes a running exercise session, plus a distance record when GPS
 * measured one. Write-only: Starting Line never reads anything back. The route is left out; it
 * would need its own permission and a consent prompt for every run.
 */
class HealthConnectSync(private val context: Context) : HealthSync {

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    override fun isAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    override val permissions: Set<String> = PERMISSIONS

    override fun permissionRequest(): ActivityResultContract<Set<String>, Set<String>> =
        PermissionController.createRequestPermissionResultContract()

    override suspend fun hasPermissions(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(PERMISSIONS)

    override suspend fun write(workout: HealthWorkout) {
        client.insertRecords(toRecords(workout))
    }

    override suspend fun delete(clientRecordId: String) {
        client.deleteRecords(ExerciseSessionRecord::class, emptyList(), listOf(clientRecordId))
        client.deleteRecords(DistanceRecord::class, emptyList(), listOf(clientRecordId))
    }

    companion object {
        val PERMISSIONS = setOf(
            HealthPermission.getWritePermission(ExerciseSessionRecord::class),
            HealthPermission.getWritePermission(DistanceRecord::class)
        )

        /**
         * The records for one run. A record with a client id that Health Connect already has
         * replaces it, so writing a run twice never doubles it.
         */
        fun toRecords(workout: HealthWorkout, zone: ZoneId = ZoneId.systemDefault()): List<Record> {
            val startOffset = zone.rules.getOffset(workout.start)
            val endOffset = zone.rules.getOffset(workout.end)
            fun metadata() = Metadata.activelyRecorded(
                device = Device(type = Device.TYPE_PHONE),
                clientRecordId = workout.clientRecordId,
                clientRecordVersion = 1
            )
            val session = ExerciseSessionRecord(
                startTime = workout.start,
                startZoneOffset = startOffset,
                endTime = workout.end,
                endZoneOffset = endOffset,
                metadata = metadata(),
                exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
                title = workout.title
            )
            val distance = workout.distanceMeters?.let {
                DistanceRecord(
                    startTime = workout.start,
                    startZoneOffset = startOffset,
                    endTime = workout.end,
                    endZoneOffset = endOffset,
                    distance = Length.meters(it),
                    metadata = metadata()
                )
            }
            return listOfNotNull(session, distance)
        }
    }
}
