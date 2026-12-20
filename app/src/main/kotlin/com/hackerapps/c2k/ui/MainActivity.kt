package com.hackerapps.c2k.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.compose.runtime.mutableStateOf
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.hackerapps.c2k.ui.navigation.NavGraph
import com.hackerapps.c2k.ui.theme.C2KTheme

class MainActivity : AppCompatActivity() {

    // Set by a widget, shortcut or reminder tap; cleared once NavGraph has opened the workout.
    // Not on a recreated activity, which would otherwise start the workout a second time.
    private val quickStartRequested = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (QuickStart.isQuickStart(intent)) quickStartRequested.value = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        quickStartRequested.value = savedInstanceState == null && QuickStart.isQuickStart(intent)
        // Lock portrait at runtime on phones only: a manifest screenOrientation lock
        // trips Play's large-screen checks, and Android 16 ignores it on sw600dp+
        // devices anyway. Large screens rotate freely and get the landscape layouts.
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp < 600) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        enableEdgeToEdge()
        setContent {
            C2KTheme {
                NavGraph(
                    quickStartRequested = quickStartRequested.value,
                    onQuickStartHandled = { quickStartRequested.value = false }
                )
            }
        }
    }
}
