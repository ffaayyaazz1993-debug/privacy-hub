package com.privacyhub.app.ui.detox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

/**
 * Kiosk host of the Dumb Phone interface. This activity is the only surface
 * the accessibility guard allows while dumb mode is active (see
 * [com.privacyhub.app.detox.DumbModeManager]); the launcher and every other
 * app bounce back here, including on unlock after a lock.
 */
class DumbPhoneActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DumbPhoneScreen(kiosk = true, onExit = { finish() })
        }
    }
}