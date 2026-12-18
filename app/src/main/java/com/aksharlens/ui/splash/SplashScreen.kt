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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.aksharlens.R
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
 * The app's only splash. The system's own launch screen is plain cream (no icon, see
 * values-v31/themes.xml), so the child sees one splash, not the icon and then this. Ollie pops in
 * over a soft amber glow and gives one small hop, a few English and Hindi letters drift in around
 * him, "Akshar" rises letter by letter, an amber line draws under it and "अक्षर" fades in. Then a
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

/** Letters that drift in once around Ollie: English and Hindi, in the app's soft accent colours. */
private data class FloatLetter(val ch: String, val x: Int, val y: Int, val hindi: Boolean, val tint: Int)

private val FLOAT_LETTERS = listOf(
    FloatLetter("A", -118, -150, false, 0), FloatLetter("अ", 112, -168, true, 1),
    FloatLetter("क", -138, 30, true, 2), FloatLetter("b", 132, 12, false, 0),
    FloatLetter("म", -96, 170, true, 1), FloatLetter("s", 104, 160, false, 2),
)

@Composable
private fun SplashView(reduced: Boolean) {
    val start = if (reduced) 1f else 0f
    val halo = remember { Animatable(start) }
    val pop = remember { Animatable(start) }
    val hop = remember { Animatable(0f) }
    val floats = remember { List(FLOAT_LETTERS.size) { Animatable(start) } }
    val letters = remember { List(NAME.length) { Animatable(start) } }
    val line = remember { Animatable(start) }
    val hindi = remember { Animatable(start) }

    LaunchedEffect(Unit) {
        if (reduced) return@LaunchedEffect
        launch { halo.animateTo(1f, tween(400, easing = LinearOutSlowInEasing)) }
        launch {
            pop.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            hop.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
            hop.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        }
        floats.forEachIndexed { i, a -> launch { delay(200L + i * 50L); a.animateTo(1f, tween(400, easing = LinearOutSlowInEasing)) } }
        letters.forEachIndexed { i, a -> launch { delay(420L + i * 60L); a.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) } }
        launch { delay(820); line.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
        launch { delay(980); hindi.animateTo(1f, tween(350)) }
    }

    val tints = listOf(AksharColors.Primary, AksharColors.Secondary, AksharColors.SoftCoral)
    Box(Modifier.fillMaxSize().background(AksharColors.Background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(300.dp, 360.dp), contentAlignment = Alignment.Center) {
                // Soft amber glow that opens once behind Ollie.
                Canvas(Modifier.size(260.dp)) {
                    drawCircle(AksharColors.Secondary.copy(alpha = 0.16f), radius = size.minDimension / 2f * halo.value)
                    drawCircle(AksharColors.Secondary.copy(alpha = 0.10f), radius = size.minDimension / 2.8f * halo.value)
                }
                // A few letters drift in towards Ollie and stay, faint, like a page of letters.
                FLOAT_LETTERS.forEachIndexed { i, f ->
                    val a = floats[i].value
                    Text(
                        f.ch,
                        style = (if (f.hindi) AksharType.DisplayReading else AksharType.HeadlineLg).copy(fontSize = 30.sp, lineHeight = 40.sp),
                        color = tints[f.tint].copy(alpha = 0.55f),
                        modifier = Modifier.offset(x = f.x.dp, y = f.y.dp).graphicsLayer {
                            alpha = a
                            translationX = -f.x.dp.toPx() * 0.25f * (1f - a)
                            translationY = -f.y.dp.toPx() * 0.25f * (1f - a)
                        },
                    )
                }
                // The app-icon picture (sharper than the small mood tiles at this size).
                Image(
                    painterResource(R.drawable.ollie_splash), contentDescription = "Ollie the owl",
                    modifier = Modifier.size(176.dp).graphicsLayer {
                        val k = 0.82f + 0.18f * pop.value
                        scaleX = k; scaleY = k; alpha = pop.value
                        translationY = -14.dp.toPx() * hop.value
                    },
                )
            }
            Row {
                NAME.forEachIndexed { i, ch ->
                    val a = letters[i].value
                    Text(
                        ch.toString(),
                        style = AksharType.HeadlineLg.copy(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
                        color = AksharColors.TextPrimary,
                        modifier = Modifier.graphicsLayer { alpha = a; translationY = (1f - a) * 12.dp.toPx() },
                    )
                }
            }
            // Amber line drawn from the middle out under the name.
            Canvas(Modifier.width(112.dp).height(5.dp)) {
                val w = size.width * line.value
                if (w > 0f) drawLine(
                    AksharColors.Secondary, Offset((size.width - w) / 2f, size.height / 2f), Offset((size.width + w) / 2f, size.height / 2f),
                    strokeWidth = size.height, cap = StrokeCap.Round,
                )
            }
            Text("अक्षर", style = AksharType.BodyHindi.copy(fontSize = 22.sp, lineHeight = 32.sp), color = AksharColors.TextSecondary, modifier = Modifier.graphicsLayer { alpha = hindi.value })
            Spacer(Modifier.height(32.dp))
        }
    }
}
