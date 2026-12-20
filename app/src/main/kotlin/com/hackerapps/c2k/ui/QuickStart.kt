package com.hackerapps.c2k.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.repository.NextRunSource
import com.hackerapps.c2k.engine.NextWorkout
import com.hackerapps.c2k.service.WorkoutService
import com.hackerapps.c2k.utils.localized

/**
 * Starting the next workout in one tap, from the home-screen widget, the launcher shortcut or a
 * run reminder. Each opens MainActivity with [ACTION_START_NEXT_RUN]; which workout that is gets
 * decided when it opens, so a tap on a widget drawn hours ago still starts the right day.
 */
object QuickStart {

    const val ACTION_START_NEXT_RUN = "com.hackerapps.c2k.action.START_NEXT_RUN"
    const val SHORTCUT_ID = "next_run"

    data class Target(val programId: String, val week: Int, val day: Int)

    fun intent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_START_NEXT_RUN)
            // A fresh task, so the workout opens over home whatever the app was showing.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    fun isQuickStart(intent: Intent?): Boolean = intent?.action == ACTION_START_NEXT_RUN

    /** The workout to open: the one already running if any, else the runner's next one. */
    suspend fun target(context: Context): Target? {
        WorkoutService.currentWorkout.value?.let { return Target(it.programId, it.week, it.day) }
        return NextRunSource.current(context).next?.let { Target(it.programId, it.week, it.day) }
    }

    /** Shows "Start next run" in the launcher's long-press menu while there is a next workout. */
    fun publishShortcut(context: Context, next: NextWorkout?) {
        if (next == null) {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(SHORTCUT_ID))
            return
        }
        val localized = context.localized()
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
            .setShortLabel(localized.getString(R.string.shortcut_next_run_short))
            .setLongLabel(localized.getString(R.string.shortcut_next_run_long, next.week, next.day))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_run))
            .setIntent(intent(context))
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }
}
