package com.aksharlens

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.navigation.AksharNavHost
import com.aksharlens.ui.theme.AksharTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as AksharApp).graph
        // Demo safe mode survives restarts (parent Settings / Developer mode).
        graph.demoSafeMode.value = LocalSettings.get(this).demoSafeMode.value
        setContent {
            AksharTheme {
                AksharNavHost(graph = graph)
            }
        }
    }
}
