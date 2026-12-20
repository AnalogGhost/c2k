package com.hackerapps.c2k.ui.widget

import android.app.Application
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.model.Programs
import com.hackerapps.c2k.data.repository.NextRun
import com.hackerapps.c2k.engine.NextWorkoutResolver
import com.hackerapps.c2k.ui.programName
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NextRunWidgetTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    /** Inflates the widget as a launcher would and returns its root view. */
    private fun render(run: NextRun): View {
        var view: View? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            view = NextRunWidget.views(app, run).apply(app, FrameLayout(app))
        }
        return view!!
    }

    private fun View.text(id: Int) = findViewById<TextView>(id).text.toString()

    @Test
    fun the_widget_shows_the_next_workout_and_a_start_button() {
        val next = NextWorkoutResolver.next(Programs.C25K, emptySet())
        val view = render(NextRun(next, streakWeeks = 0))

        assertEquals(programName(app, Programs.ID_C25K), view.text(R.id.widget_title))
        assertEquals(app.getString(R.string.widget_detail, 1, 1, 30), view.text(R.id.widget_detail))
        assertEquals(app.getString(R.string.widget_start), view.text(R.id.widget_start))
        assertEquals(View.GONE, view.findViewById<View>(R.id.widget_streak).visibility)
    }

    @Test
    fun a_streak_is_shown_when_there_is_one() {
        val next = NextWorkoutResolver.next(Programs.C25K, setOf(1 to 1))
        val view = render(NextRun(next, streakWeeks = 3))

        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.widget_streak).visibility)
        assertEquals(app.resources.getQuantityString(R.plurals.home_streak, 3, 3), view.text(R.id.widget_streak))
        assertEquals(app.getString(R.string.widget_detail, 1, 2, 30), view.text(R.id.widget_detail))
    }

    @Test
    fun without_a_program_the_widget_offers_to_open_the_app() {
        val view = render(NextRun(next = null, streakWeeks = 0))

        assertEquals(app.getString(R.string.app_name), view.text(R.id.widget_title))
        assertEquals(app.getString(R.string.widget_no_program), view.text(R.id.widget_detail))
        assertEquals(app.getString(R.string.widget_open), view.text(R.id.widget_start))
    }

    @Test
    fun updating_with_no_widget_placed_does_nothing() {
        NextRunWidget.updateAll(app, NextRun(next = null, streakWeeks = 0))
    }
}
