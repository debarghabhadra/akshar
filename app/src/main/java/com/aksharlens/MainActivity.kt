package com.aksharlens

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aksharlens.ui.navigation.AksharNavHost
import com.aksharlens.ui.theme.AksharTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as AksharApp).graph
        setContent {
            AksharTheme {
                AksharNavHost(graph = graph)
            }
        }
    }
}
