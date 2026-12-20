package com.hackerapps.c2k.ui

import com.hackerapps.c2k.ui.screen.settings.orderedWeek
import java.time.DayOfWeek
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderedWeekTest {

    @Test
    fun the_reminder_days_start_on_the_locales_first_day_of_the_week() {
        assertEquals(DayOfWeek.SUNDAY, orderedWeek(Locale.US).first())
        assertEquals(DayOfWeek.MONDAY, orderedWeek(Locale.GERMANY).first())
    }

    @Test
    fun every_day_appears_once() {
        assertEquals(DayOfWeek.entries.toSet(), orderedWeek(Locale.FRANCE).toSet())
        assertEquals(7, orderedWeek(Locale.FRANCE).size)
    }
}
