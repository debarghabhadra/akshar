package com.aksharlens

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.navigation.AksharNavHost
import com.aksharlens.ui.theme.AksharTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The manifest starts with the splash theme (plain cream); the app itself uses the plain one.
        setTheme(R.style.Theme_AksharLens)
        super.onCreate(savedInstanceState)
        // Keeps the last crash's stack on the phone for Developer mode (nothing is sent anywhere).
        // Installed once per process (AksharApp); this call is a no-op after the first.
        com.aksharlens.ui.dev.CrashNote.install(this)
        enableEdgeToEdge()
        val graph = (application as AksharApp).graph
        // Demo safe mode survives restarts (parent Settings / Developer mode).
        graph.demoSafeMode.value = LocalSettings.get(this).demoSafeMode.value
        // Load the spelling list behind the splash, so lessons only ever show correct spellings.
        val app = applicationContext
        Thread { com.aksharlens.data.progress.PracticeWords.load(app) }.apply { isDaemon = true }.start()
        // The family's letter style, set before the first frame so text never jumps.
        com.aksharlens.ui.theme.applyAppFont(LocalSettings.get(this).appFont.value)
        com.aksharlens.ui.theme.applyHindiFont(LocalSettings.get(this).hindiFont.value, LocalSettings.get(this).roomyHindi.value)
        setContent {
            val language by LocalSettings.get(this).appLanguage.collectAsState()
            val font by LocalSettings.get(this).appFont.collectAsState()
            androidx.compose.runtime.LaunchedEffect(font) { com.aksharlens.ui.theme.applyAppFont(font) }
            val hindiFont by LocalSettings.get(this).hindiFont.collectAsState()
            val roomy by LocalSettings.get(this).roomyHindi.collectAsState()
            androidx.compose.runtime.LaunchedEffect(hindiFont, roomy) { com.aksharlens.ui.theme.applyHindiFont(hindiFont, roomy) }
            AksharTheme {
                CompositionLocalProvider(com.aksharlens.ui.components.LocalAppLanguage provides (language ?: com.aksharlens.data.settings.AppLanguage.BOTH)) {
                    // After an error closed the app: show the details once, with a Copy button, then start.
                    // Debug builds only: release builds keep the note for Developer mode and never show it.
                    // Read off the main thread (audit3): the note lives in its own prefs file.
                    var crash by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        if (com.aksharlens.data.settings.DataWipe.isDebugBuild(this@MainActivity)) {
                            crash = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.aksharlens.ui.dev.CrashNote.unseen(this@MainActivity) }
                        }
                    }
                    val c = crash
                    if (c != null) {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.aksharlens.ui.theme.AksharColors.Background))
                        com.aksharlens.ui.dev.CrashNote.Notice(c) { crash = null }
                    } else {
                        com.aksharlens.ui.splash.WithSplash { AksharNavHost(graph = graph) }
                    }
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
