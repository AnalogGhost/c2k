package com.hackerapps.c2k.service

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.Interval
import com.hackerapps.c2k.data.model.IntervalType
import com.hackerapps.c2k.engine.LiveProgress
import com.hackerapps.c2k.engine.WorkoutState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutNotificationTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    private val intervals = listOf(
        Interval(IntervalType.WARMUP, 300),
        Interval(IntervalType.RUN, 60),
        Interval(IntervalType.WALK, 90)
    )

    private val running = WorkoutState.Active(
        currentInterval = intervals[1], nextInterval = intervals[2], intervalIndex = 1,
        totalIntervals = 3, remainingRunIntervals = 1, secondsRemainingInInterval = 20,
        elapsedSessionSeconds = 340, sessionId = 1
    )

    private val pending = PendingIntent.getActivity(app, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)

    private fun build(live: LiveProgress?, paused: Boolean = false): Notification = WorkoutNotification.build(
        context = app,
        channelId = "workout_channel",
        text = "Run  0:20  •  2/3",
        live = live,
        paused = paused,
        open = pending,
        buttons = listOf(NotificationButton("Pause", pending), NotificationButton("Stop", pending))
    )

    @Test
    fun the_notification_keeps_its_text_actions_and_lock_screen_visibility() {
        val n = build(LiveProgress.of(intervals, running))
        assertEquals("Run  0:20  •  2/3", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Pause", "Stop"), n.actions.map { it.title.toString() })
        assertEquals(Notification.VISIBILITY_PUBLIC, n.visibility)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    @SdkSuppress(maxSdkVersion = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun before_android_16_the_workout_shows_as_a_progress_bar() {
        val n = build(LiveProgress.of(intervals, running))
        assertEquals(450, n.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(340, n.extras.getInt(Notification.EXTRA_PROGRESS))
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.BAKLAVA)
    fun on_android_16_the_workout_asks_to_be_a_live_update() {
        val n = build(LiveProgress.of(intervals, running))
        assertTrue(n.extras.getBoolean(WorkoutNotification.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertTrue("meets Android's rules for a Live Update", n.hasPromotableCharacteristics())
        assertEquals(Notification.ProgressStyle::class.java.name, n.extras.getString(Notification.EXTRA_TEMPLATE))
        assertEquals("0:20", n.shortCriticalText)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.BAKLAVA)
    fun the_live_update_bar_is_split_into_the_workouts_intervals() {
        val n = build(LiveProgress.of(intervals, running))
        val style = Notification.Builder.recoverBuilder(app, n).style as Notification.ProgressStyle
        assertEquals(listOf(300, 60, 90), style.progressSegments.map { it.length })
        assertEquals(
            listOf(IntervalType.WARMUP, IntervalType.RUN, IntervalType.WALK).map(WorkoutNotification::color),
            style.progressSegments.map { it.color }
        )
        assertEquals(340, style.progress)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.BAKLAVA)
    fun a_paused_workout_says_so_in_the_status_bar_chip() {
        val n = build(LiveProgress.of(intervals, running), paused = true)
        assertEquals(app.getString(R.string.notification_chip_paused), n.shortCriticalText)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.BAKLAVA)
    fun the_app_may_post_live_updates() {
        assertTrue(app.getSystemService(NotificationManager::class.java).canPostPromotedNotifications())
    }

    @Test
    fun with_nothing_to_measure_there_is_no_bar() {
        val n = build(live = null)
        assertFalse(n.extras.containsKey(Notification.EXTRA_PROGRESS_MAX) && n.extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0)
    }
}
