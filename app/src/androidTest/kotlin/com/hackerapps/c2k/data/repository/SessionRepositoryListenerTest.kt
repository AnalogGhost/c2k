package com.hackerapps.c2k.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hackerapps.c2k.data.db.AppDatabase
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The hooks the health export hangs off: a workout ending and a workout being deleted. */
@RunWith(AndroidJUnit4::class)
class SessionRepositoryListenerTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: SessionRepository
    private val finished = mutableListOf<WorkoutSessionEntity>()
    private val deleted = mutableListOf<Long>()

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repo = SessionRepository(db).also {
            it.listener = object : SessionRepository.Listener {
                override fun onSessionFinished(session: WorkoutSessionEntity) { finished += session }
                override fun onSessionDeleted(sessionId: Long) { deleted += sessionId }
            }
        }
    }

    @After
    fun closeDb() = db.close()

    @Test
    fun the_listener_hears_a_workout_end_with_its_saved_values() = runTest {
        val id = repo.startSession("C25K", 1, 1)
        repo.finishSession(id, durationSeconds = 1800, distanceMeters = 3000f, completed = true)

        val session = finished.single()
        assertEquals(id, session.id)
        assertEquals(1800, session.durationSeconds)
        assertEquals(3000f, session.distanceMeters)
        assertTrue(session.completed)
        assertNotNull(session.completedAt)
    }

    @Test
    fun an_early_stop_is_heard_too() = runTest {
        val id = repo.startSession("C25K", 1, 1)
        repo.finishSession(id, durationSeconds = 300, distanceMeters = 0f, completed = false)
        assertEquals(false, finished.single().completed)
    }

    @Test
    fun a_checkpoint_is_not_an_end() = runTest {
        val id = repo.startSession("C25K", 1, 1)
        repo.checkpointSession(id, durationSeconds = 60, distanceMeters = 100f)
        assertTrue(finished.isEmpty())
    }

    @Test
    fun the_listener_hears_a_workout_deleted() = runTest {
        val id = repo.startSession("C25K", 1, 1)
        repo.deleteSession(id)
        assertEquals(listOf(id), deleted)
    }
}
