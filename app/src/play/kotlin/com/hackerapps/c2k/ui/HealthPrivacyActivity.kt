package com.hackerapps.c2k.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.hackerapps.c2k.ui.screen.settings.HealthPrivacyScreen
import com.hackerapps.c2k.ui.theme.C2KTheme

/**
 * What Health Connect shows when the runner asks why Starting Line wants its permissions, from
 * the permission prompt or Android's privacy settings. Health Connect won't grant anything to an
 * app without it.
 */
class HealthPrivacyActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            C2KTheme { HealthPrivacyScreen(onBack = ::finish) }
        }
    }
}
