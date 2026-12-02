// MainActivity - Single Compose Activity hosting the redesigned app (NexaRoot).
package com.asylo.nexa

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.asylo.nexa.shell.AuthGateViewModel
import com.asylo.nexa.shell.DeepLinkHandler
import com.asylo.nexa.shell.NexaRoot

/**
 * Launched `singleTop`. The splash screen stays until the session is restored; deep links from
 * the launch intent and from every later intent are validated and parked in [AuthGateViewModel],
 * which applies them only once a user is signed in.
 */
class MainActivity : ComponentActivity() {

    private val authGate: AuthGateViewModel by viewModels { AuthGateViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { authGate.isLoading() }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // A recreated Activity already handed its launch intent over (kept in SavedStateHandle).
        if (savedInstanceState == null) DeepLinkHandler.handle(intent, authGate)
        addOnNewIntentListener { DeepLinkHandler.handle(it, authGate) }
        setContent { NexaRoot(authGate = authGate) }
    }
}
