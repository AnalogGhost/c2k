package com.hackerapps.c2k.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.IntervalType
import com.hackerapps.c2k.engine.LiveProgress

/** A notification action: its label and what it sends. */
internal data class NotificationButton(val label: String, val intent: PendingIntent)

/**
 * The ongoing workout notification. On Android 16 and later it asks to be a Live Update: a chip
 * in the status bar with the time left in the interval, and on the lock screen a bar split into
 * the workout's intervals, coloured as on the workout screen. Earlier versions get a plain
 * progress bar under the same text.
 */
internal object WorkoutNotification {

    // The interval fill colours from ui/theme/Color.kt, as ARGB for the platform.
    private const val RUN_COLOR = 0xFFFF6B35.toInt()
    private const val WALK_COLOR = 0xFF4A90D9.toInt()
    private const val WARM_COOL_COLOR = 0xFF7BC67E.toInt()

    // Notification.EXTRA_REQUEST_PROMOTED_ONGOING, public from API 37; on 36 the key is the
    // documented way to ask, and Notification.Builder.setRequestPromotedOngoing() sets the same.
    const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    fun color(type: IntervalType): Int = when (type) {
        IntervalType.RUN -> RUN_COLOR
        IntervalType.WALK -> WALK_COLOR
        IntervalType.WARMUP, IntervalType.COOLDOWN -> WARM_COOL_COLOR
    }

    fun build(
        context: Context,
        channelId: String,
        text: String,
        live: LiveProgress?,
        paused: Boolean,
        open: PendingIntent,
        buttons: List<NotificationButton>
    ): Notification =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            buildLiveUpdate(context, channelId, text, live, paused, open, buttons)
        } else {
            NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setSilent(true)
                // No personal data here — just interval/time/progress — so show it in full on a
                // locked screen instead of NotificationCompat's default VISIBILITY_PRIVATE, which
                // Android redacts to "Content hidden" unless the user has separately opted in to
                // showing all notification content on the lock screen.
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .apply { live?.let { setProgress(it.totalSeconds, it.progressSeconds, false) } }
                .apply { buttons.forEach { addAction(0, it.label, it.intent) } }
                .build()
        }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun buildLiveUpdate(
        context: Context,
        channelId: String,
        text: String,
        live: LiveProgress?,
        paused: Boolean,
        open: PendingIntent,
        buttons: List<NotificationButton>
    ): Notification {
        val builder = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_WORKOUT)
            // Promotion needs an uncoloured, standard-style notification and
            // POST_PROMOTED_NOTIFICATIONS; Android shows it as an ordinary one otherwise.
            .setColorized(false)
            .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
        buttons.forEach { builder.addAction(Notification.Action.Builder(null as Icon?, it.label, it.intent).build()) }
        if (live != null) {
            builder.setShortCriticalText(
                if (paused) context.getString(R.string.notification_chip_paused) else live.chipText
            )
            builder.setStyle(
                Notification.ProgressStyle()
                    .setStyledByProgress(true)
                    .setProgressSegments(
                        live.segments.map { Notification.ProgressStyle.Segment(it.seconds).setColor(color(it.type)) }
                    )
                    .setProgress(live.progressSeconds)
            )
        }
        return builder.build()
    }
}
