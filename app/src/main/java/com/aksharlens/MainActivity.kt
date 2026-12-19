package com.aksharlens

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.navigation.AksharNavHost
import com.aksharlens.ui.theme.AksharTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The manifest starts with the splash theme (Ollie on cream); the app itself uses the plain one.
        setTheme(R.style.Theme_AksharLens)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as AksharApp).graph
        // Demo safe mode survives restarts (parent Settings / Developer mode).
        graph.demoSafeMode.value = LocalSettings.get(this).demoSafeMode.value
        // Load the spelling list behind the splash, so lessons only ever show correct spellings.
        val app = applicationContext
        Thread { com.aksharlens.data.progress.PracticeWords.load(app) }.apply { isDaemon = true }.start()
        setContent {
            val language by LocalSettings.get(this).appLanguage.collectAsState()
            AksharTheme {
                CompositionLocalProvider(com.aksharlens.ui.components.LocalAppLanguage provides (language ?: com.aksharlens.data.settings.AppLanguage.BOTH)) {
                    com.aksharlens.ui.splash.WithSplash { AksharNavHost(graph = graph) }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app closes the grown-up area: the code is asked again next time.
        com.aksharlens.ui.parent.ParentSession.lock()
    }
}
