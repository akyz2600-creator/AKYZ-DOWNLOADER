package com.akyz.downloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.akyz.downloader.ui.AkyzRoot
import com.akyz.downloader.ui.AkyzTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** Petición externa: enlace compartido o toque en una notificación. */
data class LaunchRequest(val sharedText: String? = null, val destination: String? = null)

class MainActivity : ComponentActivity() {
    private val launches = MutableStateFlow<LaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        if (savedInstanceState == null) read(intent)
        setContent {
            AkyzTheme {
                AkyzRoot(launches = launches, onLaunchHandled = { launches.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent?) {
        intent ?: return
        val shared = if (intent.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        val destination = intent.getStringExtra(EXTRA_DESTINATION)
        if (shared != null || destination != null) launches.value = LaunchRequest(shared, destination)
    }

    companion object {
        const val EXTRA_DESTINATION = "destination"
    }
}
