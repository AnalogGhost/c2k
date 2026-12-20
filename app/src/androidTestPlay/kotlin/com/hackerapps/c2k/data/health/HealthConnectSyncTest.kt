package com.hackerapps.c2k.data.health

import android.app.Application
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Against the real Health Connect, built into Android 14 and later. Write-only, so the test
 * checks that Health Connect accepts each call rather than reading records back.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class HealthConnectSyncTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val sync = HealthConnectSync(app)
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

    // Grant only: revoking a runtime permission kills the app's process, test runner included.
    // HealthExportTest covers a withdrawn permission with a fake.
    @Before
    fun grant() = HealthConnectSync.PERMISSIONS.forEach { automation.grantRuntimePermission(app.packageName, it) }

    private val workout = HealthWorkout(
        clientRecordId = "starting-line-test-${System.nanoTime()}",
        title = "Test run",
        start = Instant.now().minusSeconds(40 * 60),
        end = Instant.now().minusSeconds(5 * 60),
        distanceMeters = 4000.0
    )

    @Test
    fun health_connect_is_available_on_the_device() {
        assertTrue(sync.isAvailable())
    }

    @Test
    fun the_granted_write_permissions_are_recognised() = runBlocking {
        assertTrue(sync.hasPermissions())
    }

    @Test
    fun a_run_is_written_rewritten_and_deleted() = runBlocking {
        sync.write(workout)
        // Same client id: replaces rather than duplicates, and must not be refused.
        sync.write(workout.copy(title = "Test run, again"))
        sync.delete(workout.clientRecordId)
    }

    @Test
    fun a_run_without_distance_is_accepted() = runBlocking {
        sync.write(workout.copy(clientRecordId = workout.clientRecordId + "-nodist", distanceMeters = null))
        sync.delete(workout.clientRecordId + "-nodist")
    }
}
