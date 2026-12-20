package com.hackerapps.c2k.testing

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.hackerapps.c2k.data.prefs.UserPreferences
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/**
 * Marks the first-launch program picker as answered before the activity starts, for tests that
 * drive the real app from its home screen on a device with no history.
 */
class SkipProgramPickerRule : ExternalResource() {
    override fun before() {
        runBlocking { UserPreferences(ApplicationProvider.getApplicationContext<Application>()).setProgramPickerDone() }
    }
}
