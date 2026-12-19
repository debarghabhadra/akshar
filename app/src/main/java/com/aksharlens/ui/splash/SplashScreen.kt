package com.aksharlens.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.motionMs
import com.aksharlens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the in-app splash stays, after the system's own splash. Short: it's a hello, not a wait. */
const val SPLASH_MS = 1700L

/** The splash name, letter by letter. */
private const val NAME = "Akshar"

/**
 * The app's splash: Ollie in the middle of the cream screen (same place as the system splash, so
 * the hand-over is seamless). A soft teal circle opens behind Ollie, Ollie gives one small hop,
 * "Akshar" rises in letter by letter, an amber line draws under it and "अक्षर" fades in. Then a
 * short fade into the app. Every movement plays once and is at most 400 ms (docs/TEAM_RULES.md rule 6);
 * with reduced motion everything simply shows at once. Shown once per launch.
 */
@Composable
fun WithSplash(content: @Composable () -> Unit) {
    var showing by rememberSaveable { mutableStateOf(true) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(Unit) {
        if (showing) { delay(if (reduced) 900L else SPLASH_MS); showing = false }
    }
    Box(Modifier.fillMaxSize()) {
        content() // the app starts underneath while Ollie says hello
        AnimatedVisibility(visible = showing, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(tween(motionMs(300, reduced)))) {
            SplashView(reduced)
        }
    }
}

@Composable
private fun SplashView(reduced: Boolean) {
    val start = if (reduced) 1f else 0f
    val halo = remember { Animatable(start) }
    val hop = remember { Animatable(0f) }
    val letters = remember { List(NAME.length) { Animatable(start) } }
    val line = remember { Animatable(start) }
    val hindi = remember { Animatable(start) }

    LaunchedEffect(Unit) {
        if (reduced) return@LaunchedEffect
        launch { halo.animateTo(1f, tween(400, easing = LinearOutSlowInEasing)) }
        launch {
            delay(150)
            hop.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
            hop.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        }
        letters.forEachIndexed { i, a -> launch { delay(380L + i * 60L); a.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) } }
        launch { delay(780); line.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
        launch { delay(950); hindi.animateTo(1f, tween(350)) }
    }

    Box(Modifier.fillMaxSize().background(AksharColors.Background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                // Soft circle that opens once behind Ollie.
                Canvas(Modifier.size(200.dp)) {
                    drawCircle(AksharColors.PrimarySoft, radius = size.minDimension / 2f * halo.value)
                }
                Ollie(144.dp, Modifier.graphicsLayer { translationY = -14.dp.toPx() * hop.value })
            }
            Row {
                NAME.forEachIndexed { i, ch ->
                    val a = letters[i].value
                    Text(
                        ch.toString(),
                        style = AksharType.HeadlineLg,
                        color = AksharColors.TextPrimary,
                        modifier = Modifier.graphicsLayer { alpha = a; translationY = (1f - a) * 12.dp.toPx() },
                    )
                }
            }
            // Amber line drawn left to right under the name.
            Canvas(Modifier.width(96.dp).height(4.dp)) {
                val w = size.width * line.value
                if (w > 0f) drawLine(
                    AksharColors.Secondary, Offset((size.width - w) / 2f, size.height / 2f), Offset((size.width + w) / 2f, size.height / 2f),
                    strokeWidth = size.height, cap = StrokeCap.Round,
                )
            }
            Text("अक्षर", style = AksharType.BodyHindi, color = AksharColors.TextSecondary, modifier = Modifier.graphicsLayer { alpha = hindi.value })
            Spacer(Modifier.height(24.dp))
        }
    }
}
