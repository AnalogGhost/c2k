package com.hackerapps.c2k.data.health

import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthConnectRecordsTest {

    private val workout = HealthWorkout(
        clientRecordId = "starting-line-session-3",
        title = "Beginner to 5K  •  Week 1, Day 1",
        start = Instant.parse("2026-07-01T17:00:00Z"),
        end = Instant.parse("2026-07-01T17:32:00Z"),
        distanceMeters = 3100.0
    )

    private val london = ZoneId.of("Europe/London")

    @Test
    fun a_run_becomes_a_running_session_with_its_title_and_local_offsets() {
        val session = HealthConnectSync.toRecords(workout, london).filterIsInstance<ExerciseSessionRecord>().single()
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, session.exerciseType)
        assertEquals(workout.title, session.title)
        assertEquals(workout.start, session.startTime)
        assertEquals(workout.end, session.endTime)
        // British Summer Time in July.
        assertEquals(ZoneOffset.ofHours(1), session.startZoneOffset)
        assertEquals("starting-line-session-3", session.metadata.clientRecordId)
    }

    @Test
    fun a_measured_distance_is_its_own_record_over_the_same_span() {
        val distance = HealthConnectSync.toRecords(workout, london).filterIsInstance<DistanceRecord>().single()
        assertEquals(3100.0, distance.distance.inMeters, 0.001)
        assertEquals(workout.start, distance.startTime)
        assertEquals(workout.end, distance.endTime)
        assertEquals("starting-line-session-3", distance.metadata.clientRecordId)
    }

    @Test
    fun without_gps_only_the_session_is_written() {
        val records = HealthConnectSync.toRecords(workout.copy(distanceMeters = null), london)
        assertEquals(listOf(ExerciseSessionRecord::class), records.map { it::class })
    }

    @Test
    fun only_write_permissions_are_asked_for() {
        assertEquals(
            setOf("android.permission.health.WRITE_EXERCISE", "android.permission.health.WRITE_DISTANCE"),
            HealthConnectSync.PERMISSIONS
        )
    }
}
