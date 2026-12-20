package com.hackerapps.c2k.data.health

import androidx.activity.result.contract.ActivityResultContract
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthExportTest {

    private val start = 1_765_000_000_000L

    private fun session(
        id: Long = 7,
        completedAt: Long? = start + 35 * 60_000,
        durationSeconds: Int = 1800,
        distanceMeters: Float = 4200f
    ) = WorkoutSessionEntity(
        id = id, programId = "C25K", week = 2, day = 1, startedAt = start, completedAt = completedAt,
        durationSeconds = durationSeconds, distanceMeters = distanceMeters, completed = true
    )

    // --- HealthWorkout.from ---

    @Test
    fun a_finished_run_spans_its_start_to_its_end_on_the_clock() {
        val w = HealthWorkout.from(session(), "Beginner to 5K  •  Week 2, Day 1")!!
        assertEquals(Instant.ofEpochMilli(start), w.start)
        // 35 minutes on the clock, though only 30 were active: the runner was out for all of it.
        assertEquals(Instant.ofEpochMilli(start + 35 * 60_000), w.end)
        assertEquals(4200.0, w.distanceMeters!!, 0.001)
        assertEquals("Beginner to 5K  •  Week 2, Day 1", w.title)
    }

    @Test
    fun each_session_has_its_own_stable_client_id() {
        assertEquals("starting-line-session-7", HealthWorkout.from(session(id = 7), "")!!.clientRecordId)
        assertEquals(HealthWorkout.clientRecordId(8), HealthWorkout.from(session(id = 8), "")!!.clientRecordId)
    }

    @Test
    fun a_run_without_gps_has_no_distance() {
        assertNull(HealthWorkout.from(session(distanceMeters = 0f), "")!!.distanceMeters)
    }

    @Test
    fun a_run_the_app_was_closed_during_is_not_sent() {
        assertNull(HealthWorkout.from(session(completedAt = null), ""))
    }

    @Test
    fun a_run_with_no_time_is_not_sent() {
        assertNull(HealthWorkout.from(session(durationSeconds = 0), ""))
    }

    @Test
    fun an_end_at_the_start_still_gives_the_record_a_length() {
        val w = HealthWorkout.from(session(completedAt = start), "")!!
        assertTrue(w.end.isAfter(w.start))
    }

    // --- HealthExporter ---

    private class FakeSync(
        var available: Boolean = true,
        var permitted: Boolean = true,
        var fail: Boolean = false
    ) : HealthSync {
        val written = mutableListOf<HealthWorkout>()
        val deleted = mutableListOf<String>()
        override fun isAvailable() = available
        override val permissions = setOf("write")
        override fun permissionRequest(): ActivityResultContract<Set<String>, Set<String>>? = null
        override suspend fun hasPermissions() = permitted
        override suspend fun write(workout: HealthWorkout) {
            if (fail) throw SecurityException("permission withdrawn")
            written += workout
        }
        override suspend fun delete(clientRecordId: String) {
            if (fail) throw SecurityException("permission withdrawn")
            deleted += clientRecordId
        }
    }

    private fun exporter(sync: HealthSync, enabled: Boolean = true, errors: MutableList<Exception> = mutableListOf()) =
        HealthExporter(sync, enabled = { enabled }, title = { "${it.programId} ${it.week}/${it.day}" }, onError = { errors += it })

    @Test
    fun a_finished_run_is_written_with_its_title() = runTest {
        val sync = FakeSync()
        assertTrue(exporter(sync).exportFinished(session()))
        assertEquals("C25K 2/1", sync.written.single().title)
    }

    @Test
    fun nothing_is_written_while_saving_is_switched_off() = runTest {
        val sync = FakeSync()
        assertFalse(exporter(sync, enabled = false).exportFinished(session()))
        assertTrue(sync.written.isEmpty())
    }

    @Test
    fun nothing_is_written_without_permission_or_health_connect() = runTest {
        val noPermission = FakeSync(permitted = false)
        val missing = FakeSync(available = false)
        assertFalse(exporter(noPermission).exportFinished(session()))
        assertFalse(exporter(missing).exportFinished(session()))
        assertTrue(noPermission.written.isEmpty() && missing.written.isEmpty())
    }

    @Test
    fun an_unfinished_run_is_skipped() = runTest {
        val sync = FakeSync()
        assertFalse(exporter(sync).exportFinished(session(completedAt = null)))
        assertTrue(sync.written.isEmpty())
    }

    @Test
    fun a_refused_write_is_reported_and_never_thrown() = runTest {
        val errors = mutableListOf<Exception>()
        assertFalse(exporter(FakeSync(fail = true), errors = errors).exportFinished(session()))
        assertTrue(errors.single() is SecurityException)
    }

    @Test
    fun a_deleted_run_is_removed_even_with_saving_switched_off() = runTest {
        val sync = FakeSync()
        assertTrue(exporter(sync, enabled = false).removeDeleted(7))
        assertEquals(listOf(HealthWorkout.clientRecordId(7)), sync.deleted)
    }

    @Test
    fun without_permission_a_delete_is_not_attempted() = runTest {
        val sync = FakeSync(permitted = false)
        assertFalse(exporter(sync).removeDeleted(7))
        assertTrue(sync.deleted.isEmpty())
    }

    @Test
    fun the_f_droid_build_never_writes() = runTest {
        assertFalse(exporter(NoHealthSync).exportFinished(session()))
        assertFalse(exporter(NoHealthSync).removeDeleted(7))
    }
}
