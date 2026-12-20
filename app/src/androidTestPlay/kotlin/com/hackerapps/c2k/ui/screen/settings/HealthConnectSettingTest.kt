package com.hackerapps.c2k.ui.screen.settings

import android.app.Application
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.hackerapps.c2k.R
import com.hackerapps.c2k.data.health.HealthConnectSync
import com.hackerapps.c2k.data.prefs.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class HealthConnectSettingTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val prefs = UserPreferences(app)
    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

    // Grant only: revoking a runtime permission kills the app's process, test runner included.
    @Before
    fun grantAndSwitchOff() {
        HealthConnectSync.PERMISSIONS.forEach { automation.grantRuntimePermission(app.packageName, it) }
        runBlocking { prefs.setHealthConnectEnabled(false) }
    }

    @After fun switchOff() { runBlocking { prefs.setHealthConnectEnabled(false) } }

    private fun setContent() = composeRule.setContent { SettingsScreen(onBack = {}, vm = SettingsViewModel(app)) }

    @Test
    fun with_permission_already_granted_the_switch_turns_saving_on() {
        setContent()
        composeRule.onNodeWithTag("toggle_health_connect").performScrollTo().assertIsOff().performClick()

        composeRule.waitUntil(10_000) { runBlocking { prefs.healthConnectEnabled.first() } }
        composeRule.onNodeWithTag("toggle_health_connect").assertIsOn()
    }

    @Test
    fun switching_off_stops_saving() {
        runBlocking { prefs.setHealthConnectEnabled(true) }
        setContent()
        composeRule.waitUntil(10_000) {
            runCatching { composeRule.onNodeWithTag("toggle_health_connect").assertIsOn() }.isSuccess
        }
        composeRule.onNodeWithTag("toggle_health_connect").performScrollTo().performClick()

        composeRule.waitUntil(10_000) { runBlocking { !prefs.healthConnectEnabled.first() } }
    }

    @Test
    fun a_withdrawn_permission_is_explained_with_a_way_to_allow_it_again() {
        composeRule.setContent {
            HealthConnectSetting(
                enabled = true,
                permitted = false,
                permissions = HealthConnectSync.PERMISSIONS,
                permissionRequest = HealthConnectSync(app).permissionRequest(),
                onEnabledChange = {},
                onPermissionResult = {}
            )
        }
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_health_connect_no_permission)).assertExists()
        composeRule.onNodeWithTag("button_health_connect_grant").assertExists()
        composeRule.onNodeWithTag("toggle_health_connect").assertIsOff()
    }
}
