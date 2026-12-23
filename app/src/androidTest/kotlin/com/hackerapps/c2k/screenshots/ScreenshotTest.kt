package com.hackerapps.c2k.screenshots

import android.Manifest
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.db.entity.RoutePointEntity
import com.hackerapps.c2k.data.db.entity.WorkoutSessionEntity
import com.hackerapps.c2k.data.prefs.CueStyle
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.data.prefs.WeightUnit
import com.hackerapps.c2k.testing.SkipProgramPickerRule
import com.hackerapps.c2k.data.repository.NextRunSource
import com.hackerapps.c2k.ui.MainActivity
import com.hackerapps.c2k.ui.widget.NextRunWidget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.ClassRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.cos
import kotlin.math.sin
import java.util.regex.Pattern
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.SystemClock
import org.junit.After
import tools.fastlane.screengrab.Screengrab
import tools.fastlane.screengrab.UiAutomatorScreenshotStrategy
import tools.fastlane.screengrab.locale.LocaleTestRule

private const val PROGRAM_ID = "C25K"
private const val MS_PER_HOUR = 60 * 60 * 1000L
private const val MS_PER_DAY = 24 * MS_PER_HOUR

// How far into the first run interval the workout shot is taken, so the ring is visibly moving.
private const val WORKOUT_SHOT_DELAY_MS = 40_000L

// How long to let rendered frames reach the display before a capture.
private const val SETTLE_MS = 750L

// The demo run for 01_workout: an easy jog, about 6:25 per km.
private const val DEMO_RUN_START_LATITUDE = 43.6426
private const val DEMO_RUN_START_LONGITUDE = -79.3871
private const val DEMO_RUN_SPEED_MPS = 2.6
private const val GPS_FEED_INTERVAL_MS = 2_000L
private const val METERS_PER_DEGREE_LATITUDE = 111_320.0

private fun ComposeTestRule.waitUntilAssertion(timeoutMillis: Long = 15_000, assertion: () -> Unit) {
    waitUntil(timeoutMillis) {
        try {
            assertion()
            true
        } catch (e: Throwable) {
            // Broader than AssertionError on purpose: this is the only test in the suite using
            // createAndroidComposeRule<MainActivity>() with a real auto-launched Activity (every
            // other screen test calls composeRule.setContent {} explicitly, which blocks until
            // composition happens) — so the very first check here can race MainActivity's own
            // startup and see IllegalStateException("No compose hierarchies found") rather than
            // a plain assertion failure. Retry either the same as "not ready yet".
            false
        }
    }
}

/**
 * Drives the real app through MainActivity to capture the store-listing screenshots
 * (01_workout .. 08_share) via fastlane screengrab, across every locale in Screengrabfile. F-Droid
 * shows these as they are, in name order; tools/store-screenshots frames them for Google Play.
 *
 * Not a correctness test — screen-by-screen behavior is already covered elsewhere in this
 * androidTest source set. This just needs the app to look right along one realistic path.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    companion object {
        @ClassRule
        @JvmField
        val localeTestRule = LocaleTestRule()
    }

    // Pre-granted so every RequestXPermission composable short-circuits to an immediate
    // no-dialog grant. The demo workout uses GPS (simulated by installMockGps), so location is
    // granted here to keep the permission dialog out of the shot. POST_NOTIFICATIONS only
    // exists from Android 13; granting it on an older device fails the whole test, and the
    // older-Android capture is how the fallback colour scheme gets checked.
    @get:Rule(order = 0)
    val permissionRule: GrantPermissionRule = GrantPermissionRule.grant(
        *listOfNotNull(
            Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU },
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.ACCESS_FINE_LOCATION
        ).toTypedArray()
    )

    @get:Rule(order = 1)
    val skipProgramPicker = SkipProgramPickerRule()

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun app() = ApplicationProvider.getApplicationContext<Application>()
    private fun repo() = (app() as C2KApp).sessionRepository
    private fun sessionDao() = (app() as C2KApp).database.sessionDao()

    private fun string(resId: Int, vararg args: Any) = composeRule.activity.getString(resId, *args)

    // The capture reads what is on the display, which can lag the Compose tree the waits above
    // check: 05_history was caught still showing its empty state in about half the locales even
    // though the loaded history was already composed. Let the next frames reach the screen first.
    private fun capture(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(SETTLE_MS)
        Screengrab.screenshot(name)
    }

    private val locationManager get() = app().getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var gpsFeed: Thread? = null

    /**
     * A steady jog north, one fix every two seconds, so 01_workout shows the distance and the
     * large current pace. Through the platform's test provider, like GpsLocationProviderTest.
     */
    private fun installMockGps() {
        device.executeShellCommand("appops set ${app().packageName} android:mock_location allow")
        runCatching { locationManager.removeTestProvider(LocationManager.GPS_PROVIDER) }
        locationManager.addTestProvider(
            LocationManager.GPS_PROVIDER, false, false, false, false, true, true, true,
            ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE
        )
        locationManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    private fun startGpsFeed() {
        gpsFeed = Thread {
            var latitude = DEMO_RUN_START_LATITUDE
            try {
                while (!Thread.currentThread().isInterrupted) {
                    locationManager.setTestProviderLocation(LocationManager.GPS_PROVIDER, Location(LocationManager.GPS_PROVIDER).apply {
                        this.latitude = latitude
                        longitude = DEMO_RUN_START_LONGITUDE
                        accuracy = 4f
                        speed = DEMO_RUN_SPEED_MPS.toFloat()
                        time = System.currentTimeMillis()
                        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                    })
                    latitude += DEMO_RUN_SPEED_MPS * GPS_FEED_INTERVAL_MS / 1000 / METERS_PER_DEGREE_LATITUDE
                    Thread.sleep(GPS_FEED_INTERVAL_MS)
                }
            } catch (_: InterruptedException) {
            }
        }.apply { isDaemon = true; start() }
    }

    @After
    fun removeMockGps() {
        gpsFeed?.interrupt()
        runCatching { locationManager.removeTestProvider(LocationManager.GPS_PROVIDER) }
        device.executeShellCommand("appops set ${app().packageName} android:mock_location default")
    }

    @Before
    fun setUp() {
        Screengrab.setDefaultScreenshotStrategy(UiAutomatorScreenshotStrategy())
        installMockGps()
        runBlocking {
            repo().observeAllSessions().first().forEach { repo().deleteSession(it.id) }
            val prefs = UserPreferences(app())
            // GPS on, fed by installMockGps, so the workout shot shows distance and pace.
            prefs.setTreadmillMode(false)
            // Pin to defaults — otherwise leftover values from manual on-device testing bleed
            // into the 07_settings store screenshot.
            prefs.setCountdownWarning1(10)
            prefs.setCountdownWarning2(5)
            prefs.setCountdownWarning2Enabled(true)
            prefs.setTtsEnabled(true)
            prefs.setCueStyle(CueStyle.VOICE)
            // Otherwise WorkoutViewModel.checkBatteryOptimization() shows a real AlertDialog on
            // top of the workout screen the first time a workout starts, right where 04_workout
            // gets captured.
            prefs.setBatteryPromptDismissed()
            // Pinned for the same reason as the countdown warnings above — without this, leftover
            // weight/unit values from manual on-device testing bleed into 07_settings, and
            // 05_history's calorie figures would be non-deterministic across runs.
            prefs.setWeightKg(70f)
            prefs.setWeightUnit(WeightUnit.KG)
            prefs.setSmartwatchCues(false)
            // The workout shot should open on a run interval rather than the five-minute warm-up.
            prefs.setSkipWarmup(true)
            prefs.setSkipCooldown(false)
            prefs.clearProgression()
            // 01_home's continue button needs a current program. Set it rather than rely on one
            // left on the device: a fresh install (the device tests uninstall the app) has none.
            prefs.setLastProgramId(PROGRAM_ID)
            seedHistory()
        }
    }

    // Week 1 done, leaving Week 2 Day 1 as the natural next "Start" (not "Redo") for the
    // preview and workout screenshots, which the continue button also points at.
    // Sessions sit exactly 14 and 7 days back plus a few hours ago: same weekday, so three
    // consecutive streak weeks regardless of which day of the week the capture runs on (a
    // day-based spread would flip the count at week boundaries), and the latest one keeps
    // 05_history's "This week" card from reading zero.
    // distanceMeters is non-zero (unlike the treadmill mode used live in this test) so
    // 05_history's km/pace and calorie figures have something real to display.
    private suspend fun seedHistory() {
        val now = System.currentTimeMillis()
        fun completedSession(week: Int, day: Int, startedAt: Long) = WorkoutSessionEntity(
            programId = PROGRAM_ID,
            week = week,
            day = day,
            startedAt = startedAt,
            completedAt = startedAt + 25 * 60 * 1000,
            durationSeconds = 25 * 60,
            distanceMeters = 3000f,
            completed = true
        )
        sessionDao().insert(completedSession(week = 1, day = 1, startedAt = now - 14 * MS_PER_DAY))
        sessionDao().insert(completedSession(week = 1, day = 2, startedAt = now - 7 * MS_PER_DAY))
        val latest = sessionDao().insert(completedSession(week = 1, day = 3, startedAt = now - 5 * MS_PER_HOUR))
        seedRoute(latest, startedAt = now - 5 * MS_PER_HOUR)
    }

    // An uneven loop round a park for the newest workout, so 09_share has a route outline to draw.
    // Made-up points, nothing recorded.
    private suspend fun seedRoute(sessionId: Long, startedAt: Long) {
        val points = (0..360).map { i ->
            val t = i / 360.0 * 2 * Math.PI
            val r = 0.0042 + 0.0009 * sin(3 * t) + 0.0005 * cos(5 * t)
            RoutePointEntity(
                sessionId = sessionId,
                latitude = 51.5045 + r * sin(t),
                longitude = -0.1520 + 1.6 * r * cos(t),
                altitudeMeters = null,
                speedMps = 2.2f,
                recordedAt = startedAt + i * 5_000L
            )
        }
        (app() as C2KApp).database.routePointDao().insertAll(points)
    }

    private val device: UiDevice by lazy { UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()) }

    @Test
    fun captureScreenshots() {
        // A run that failed in the shade can leave it open over the app; shut it first.
        device.executeShellCommand("cmd statusbar collapse")
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.program_c25k)).assertExists()
        }
        capture("03_home")

        // The program picker, as Home's "Help me choose" opens it.
        composeRule.onNodeWithTag("home_help_me_choose").performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("picker_level_none").assertExists()
        }
        capture("05_picker")
        composeRule.onNodeWithTag("picker_skip").performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.program_c25k)).assertExists()
        }

        composeRule.onNodeWithText(string(R.string.program_c25k)).performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("day_2_1").assertExists()
        }
        capture("04_program")

        composeRule.onNodeWithTag("day_2_1").performScrollTo().performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.program_preview_start)).assertExists()
        }
        startGpsFeed()
        composeRule.onNodeWithText(string(R.string.program_preview_start)).performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.workout_pause)).assertExists()
        }
        // Let a little real time pass so the ring/elapsed time show something other than 0:00 —
        // WorkoutEngine ticks on a real wall clock here, unlike the virtual clock in
        // WorkoutEngineTest.
        composeRule.waitUntilAssertion(timeoutMillis = 6_000) {
            composeRule.onNodeWithText(string(R.string.workout_elapsed, "0:00")).assertDoesNotExist()
        }
        Thread.sleep(WORKOUT_SHOT_DELAY_MS)
        composeRule.waitUntilAssertion(timeoutMillis = 20_000) {
            composeRule.onNodeWithTag("workout_current_pace").assertExists()
        }
        capture("01_workout")

        // The same workout in the notification shade, as a Live Update on Android 16.
        // The shade doesn't always open on the first pull, so check it shows the workout, and
        // never capture the workout screen in its place.
        // By the notification's own title, in this locale ("Starting-Line-Training" in German).
        val inShade = By.pkg("com.android.systemui").text(string(R.string.notification_title))
        val openShade = {
            repeat(3) {
                if (device.hasObject(inShade)) return@repeat
                device.openNotification()
                device.wait(Until.hasObject(inShade), 5_000)
            }
            check(device.hasObject(inShade)) { "The notification shade didn't open:\n" + dumpWindow() }
        }
        openShade()
        // Only the workout: the emulator's own notifications are dismissed (the workout's is ongoing,
        // so it stays). The button is found by id because its text follows the system language.
        // Clearing them closes the shade, so it's opened again.
        device.findObject(By.res("com.android.systemui:id/dismiss_text"))?.let {
            it.click()
            Thread.sleep(2 * SETTLE_MS)
            openShade()
        }
        Thread.sleep(2 * SETTLE_MS)
        Screengrab.screenshot("02_live_update")
        device.executeShellCommand("cmd statusbar collapse")
        Thread.sleep(SETTLE_MS)

        composeRule.onNodeWithTag("workout_stop_button").performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("workout_stop_confirm_button").assertExists()
        }
        composeRule.onNodeWithTag("workout_stop_confirm_button").performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.program_c25k)).assertExists()
        }

        // Stopping the workout leaves an unfinished Week 2 Day 1 entry that would sit at the top
        // of 07_history; drop it so History shows only the seeded workouts.
        runBlocking {
            repo().observeAllSessions().first().filter { !it.completed }.forEach { repo().deleteSession(it.id) }
        }

        composeRule.onNodeWithContentDescription(string(R.string.history_title)).performClick()
        // Waiting for the title alone isn't enough: the stats card and session list load
        // asynchronously from Room after the title renders, so capturing right after the title
        // exists can race ahead and grab a still-empty screen. The pace tile only ever renders
        // once real (seeded) session data has arrived, so wait for that specifically.
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithText(string(R.string.history_stats_pace)).assertExists()
        }
        capture("07_history")

        // The share image for the newest workout, the first in the list.
        composeRule.onAllNodesWithTag("session_menu")[0].performScrollTo().performClick()
        composeRule.onNodeWithTag("session_share").performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("share_card_preview").assertExists()
        }
        capture("08_share")
        composeRule.onNodeWithTag("share_card_close").performClick()
        composeRule.waitUntilAssertion {
            composeRule.onNodeWithTag("share_card_dialog").assertDoesNotExist()
        }
        composeRule.onNodeWithContentDescription(string(R.string.nav_back)).performClick()

        captureWidget()
    }

    /**
     * The home-screen widget. It's pinned through the launcher's own "add widget" sheet the first
     * time, then stays on the emulator's home screen for every later locale, showing that
     * locale's text: the app updates it as the seeded history loads.
     */
    private fun captureWidget() {
        val manager = AppWidgetManager.getInstance(app())
        val provider = ComponentName(app(), NextRunWidget::class.java)
        if (manager.getAppWidgetIds(provider).isEmpty()) {
            composeRule.runOnUiThread { manager.requestPinAppWidget(provider, null, null) }
            // The launcher's sheet: its add button, found by id as its text follows the system language.
            val add = device.wait(Until.findObject(By.res(Pattern.compile(".*:id/(add_button|add_item_confirm)"))), 10_000)
                ?: device.wait(Until.findObject(By.text(Pattern.compile("(?i)add( to home screen)?"))), 5_000)
            checkNotNull(add) { "The launcher didn't offer to add the widget:\n" + dumpWindow() }
            add.click()
            device.waitForIdle()
        }
        // Redrawn now, in this locale, rather than waiting on the app's own update.
        runBlocking { NextRunWidget.updateAll(app(), NextRunSource.current(app())) }
        device.pressHome()
        device.wait(Until.hasObject(By.pkg(device.launcherPackageName)), 5_000)
        Thread.sleep(3 * SETTLE_MS)
        Screengrab.screenshot("06_widget")
    }

    private fun dumpWindow(): String {
        val out = java.io.ByteArrayOutputStream()
        device.dumpWindowHierarchy(out)
        return out.toString()
    }
}
