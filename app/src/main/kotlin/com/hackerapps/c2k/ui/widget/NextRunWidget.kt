package com.hackerapps.c2k.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.repository.NextRun
import com.hackerapps.c2k.data.repository.NextRunSource
import com.hackerapps.c2k.ui.MainActivity
import com.hackerapps.c2k.ui.QuickStart
import com.hackerapps.c2k.ui.programName
import com.hackerapps.c2k.utils.localized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Home-screen widget: the next workout, its length and the weekly streak, with a button that
 * starts it. Without a program it offers to open the app instead.
 */
class NextRunWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                manager.updateAppWidget(appWidgetIds, views(context, NextRunSource.current(context)))
            } catch (e: Exception) {
                Log.w(TAG, "Widget update failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "NextRunWidget"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Redraws every placed widget; does nothing when there are none. */
        fun updateAll(context: Context, run: NextRun) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, NextRunWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, run))
        }

        fun views(context: Context, run: NextRun): RemoteViews {
            val text = context.localized()
            val views = RemoteViews(context.packageName, R.layout.widget_next_run)
            val next = run.next
            if (next != null) {
                views.setTextViewText(R.id.widget_title, programName(text, next.programId))
                val minutes = (next.workoutDay.totalDurationSeconds + 30) / 60
                views.setTextViewText(R.id.widget_detail, text.getString(R.string.widget_detail, next.week, next.day, minutes))
                views.setTextViewText(R.id.widget_start, text.getString(R.string.widget_start))
                views.setOnClickPendingIntent(R.id.widget_start, quickStart(context))
            } else {
                views.setTextViewText(R.id.widget_title, text.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_detail, text.getString(R.string.widget_no_program))
                views.setTextViewText(R.id.widget_start, text.getString(R.string.widget_open))
                views.setOnClickPendingIntent(R.id.widget_start, openApp(context))
            }
            if (run.streakWeeks > 0) {
                views.setTextViewText(
                    R.id.widget_streak,
                    text.resources.getQuantityString(R.plurals.home_streak, run.streakWeeks, run.streakWeeks)
                )
                views.setViewVisibility(R.id.widget_streak, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_streak, View.GONE)
            }
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            return views
        }

        private fun quickStart(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 1, QuickStart.intent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
