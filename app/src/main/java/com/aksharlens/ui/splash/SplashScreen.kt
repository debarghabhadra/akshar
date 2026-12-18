package com.aksharlens.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.motionMs
import com.aksharlens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

/** How long the in-app splash stays, after the system's own splash. Short: it's a hello, not a wait. */
const val SPLASH_MS = 1100L

/**
 * The app's splash: Ollie in the middle of the cream screen (same place as the system splash, so
 * the hand-over is seamless), the name in English and Hindi, then a short fade into the app.
 * Shown once per launch, not on rotation or when coming back. No spinner, no timer, no loop.
 */
@Composable
fun WithSplash(content: @Composable () -> Unit) {
    var showing by rememberSaveable { mutableStateOf(true) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(Unit) {
        if (showing) { delay(SPLASH_MS); showing = false }
    }
    Box(Modifier.fillMaxSize()) {
        content() // the app starts underneath while Ollie says hello
        AnimatedVisibility(visible = showing, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(tween(motionMs(300, reduced)))) {
            SplashView()
        }
    }
}

@Composable
private fun SplashView() {
    Box(Modifier.fillMaxSize().background(AksharColors.Background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Ollie(144.dp)
            Text("Akshar", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
            Text("अक्षर", style = AksharType.BodyHindi, color = AksharColors.TextSecondary)
        }
    }
}
