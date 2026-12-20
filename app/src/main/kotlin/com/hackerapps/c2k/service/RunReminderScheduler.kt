package com.hackerapps.c2k.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hackerapps.c2k.C2KApp
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.prefs.UserPreferences
import com.hackerapps.c2k.engine.NextWorkoutResolver
import com.hackerapps.c2k.engine.ReminderMessage
import com.hackerapps.c2k.engine.RunReminders
import com.hackerapps.c2k.ui.MainActivity
import com.hackerapps.c2k.ui.QuickStart
import com.hackerapps.c2k.ui.programName
import com.hackerapps.c2k.utils.localized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/**
 * Run-day reminders: one local alarm at a time, set for the next picked day, which posts a
 * notification naming the runner's next workout and then sets the alarm after it. No server and
 * no exact-alarm permission: an inexact alarm that may arrive a few minutes late is fine for this.
 */
object RunReminderScheduler {

    const val ACTION_REMIND = "com.hackerapps.c2k.action.RUN_REMINDER"
    const val CHANNEL_ID = "run_reminders"
    const val NOTIFICATION_ID = 10
    private const val REQUEST_CODE = 10
    private const val TAG = "RunReminders"

    /** Sets the alarm for the next reminder from the saved settings, or cancels it if they're off. */
    suspend fun reschedule(context: Context, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime? {
        val prefs = UserPreferences(context)
        val next = if (prefs.remindersEnabled.first()) {
            RunReminders.nextTrigger(prefs.reminderDays.first(), prefs.reminderMinuteOfDay.first(), now)
        } else null
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (next == null) {
            pendingIntent(context, PendingIntent.FLAG_NO_CREATE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
        } else {
            alarms.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                next.toInstant().toEpochMilli(),
                pendingIntent(context, 0)!!
            )
        }
        return next
    }

    /** Whether a reminder alarm is currently set. */
    fun isScheduled(context: Context): Boolean = pendingIntent(context, PendingIntent.FLAG_NO_CREATE) != null

    private fun pendingIntent(context: Context, flags: Int): PendingIntent? = PendingIntent.getBroadcast(
        context, REQUEST_CODE,
        Intent(context, RunReminderReceiver::class.java).setAction(ACTION_REMIND),
        flags or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /**
     * Posts today's reminder if it's still worth showing (see [RunReminders.shouldRemind]).
     * Returns whether it did.
     */
    suspend fun remindIfDue(context: Context, now: ZonedDateTime = ZonedDateTime.now()): Boolean {
        val app = context.applicationContext as C2KApp
        val prefs = UserPreferences(context)
        if (!prefs.remindersEnabled.first()) return false
        val sessions = app.sessionRepository.observeAllSessions().first()
        if (!RunReminders.shouldRemind(sessions, WorkoutService.isRunning.value, now)) return false
        val next = NextWorkoutResolver.resolve(prefs.lastProgramId.first(), prefs.repeatedWeek.first(), sessions)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        createChannel(context)
        @Suppress("MissingPermission") // areNotificationsEnabled() is false without POST_NOTIFICATIONS
        manager.notify(NOTIFICATION_ID, buildNotification(context.localized(), RunReminders.message(next)))
        return true
    }

    fun createChannel(context: Context) {
        val localized = context.localized()
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                localized.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }

    fun buildNotification(context: Context, message: ReminderMessage): Notification {
        val text = when (message) {
            is ReminderMessage.NextDay -> context.getString(
                R.string.reminder_text_next_day,
                programName(context, message.programId), message.week, message.day, message.minutes
            )
            ReminderMessage.Generic -> context.getString(R.string.reminder_text_generic)
        }
        val open = PendingIntent.getActivity(
            context, REQUEST_CODE,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .apply {
                if (message is ReminderMessage.NextDay) {
                    val start = PendingIntent.getActivity(
                        context, REQUEST_CODE + 1, QuickStart.intent(context),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    addAction(0, context.getString(R.string.widget_start), start)
                }
            }
            .build()
    }

    internal fun log(message: String, e: Throwable? = null) = Log.w(TAG, message, e)
}

/**
 * Fires at reminder time, and after a reboot, an app update or a clock or time zone change, all
 * of which drop or misplace a set alarm.
 */
class RunReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                val now = ZonedDateTime.now()
                if (intent.action == RunReminderScheduler.ACTION_REMIND) {
                    RunReminderScheduler.remindIfDue(context, now)
                    // From a minute on, so an alarm delivered a moment early can't set itself again.
                    RunReminderScheduler.reschedule(context, now.plusMinutes(1))
                } else {
                    RunReminderScheduler.reschedule(context, now)
                }
            } catch (e: Exception) {
                RunReminderScheduler.log("Reminder handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
