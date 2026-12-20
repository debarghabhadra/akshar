package com.aksharlens.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aksharlens.R
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.motionMs
import com.aksharlens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the splash stays once the app has loaded. Short: it's a hello, not a wait. */
const val SPLASH_MS = 2900L

/** The name as letter tiles, each in one of the app's accent colours, tilted a little like blocks. */
private val NAME_TILES = listOf("A", "k", "s", "h", "a", "r")
private val TILE_TILT = listOf(-6f, 4f, -3f, 5f, -4f, 3f)
private val HINDI_TILES = listOf("अ", "क्ष", "र")

/**
 * The app's only splash ("Letter tiles", approved by Debargha from the animated mock-up).
 * While the app loads, Android shows a plain cream screen ([AksharColors.SplashCream], no icon:
 * values-v31/themes.xml). Then this carries straight on: the picture-book scene fades in with the
 * hills rising a little, the A, अ and book drift into place, Ollie pops in with a small tilt and
 * hops once, A-k-s-h-a-r drops in tile by tile, then अ क्ष र. A short fade into the app.
 * Every movement plays once and is at most 400 ms (docs/TEAM_RULES.md rule 6); with reduced motion it all
 * simply shows at once. Shown once per launch.
 */
@Composable
fun WithSplash(content: @Composable () -> Unit) {
    var showing by rememberSaveable { mutableStateOf(true) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(Unit) {
        if (showing) { delay(if (reduced) 1200L else SPLASH_MS); showing = false }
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
    val scene = remember { Animatable(start) }
    val letters = remember { Animatable(start) }
    val pop = remember { Animatable(start) }
    val hop = remember { Animatable(0f) }
    val tiles = remember { List(NAME_TILES.size) { Animatable(start) } }
    val hindi = remember { List(HINDI_TILES.size) { Animatable(start) } }

    LaunchedEffect(Unit) {
        if (reduced) return@LaunchedEffect
        launch { scene.animateTo(1f, tween(380, easing = LinearOutSlowInEasing)) }
        launch { delay(250); letters.animateTo(1f, tween(400, easing = LinearOutSlowInEasing)) }
        launch {
            delay(150)
            pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
            hop.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
            hop.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
        }
        tiles.forEachIndexed { i, a -> launch { delay(750L + i * 90L); a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) } }
        hindi.forEachIndexed { i, a -> launch { delay(1350L + i * 90L); a.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) } }
    }

    val tileColours = listOf(AksharColors.Primary, AksharColors.Secondary, AksharColors.SoftCoral, AksharColors.SageGreen, AksharColors.Primary, AksharColors.Secondary)
    Box(Modifier.fillMaxSize().background(AksharColors.SplashCream), contentAlignment = Alignment.Center) {
        // Debargha's scene (sky, clouds, hills, books): the same crop as the mock-up, full height, centred.
        Image(
            painterResource(R.drawable.splash_scene), contentDescription = null,
            contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = scene.value; translationY = (1f - scene.value) * 24.dp.toPx() },
        )
        // The A and अ tiles and the little book, a separate layer the same size as the scene so they line up.
        Image(
            painterResource(R.drawable.splash_letters), contentDescription = null,
            contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = letters.value
                translationY = -(1f - letters.value) * 14.dp.toPx()
                val k = 0.97f + 0.03f * letters.value; scaleX = k; scaleY = k
            },
        )
        // Ollie in the middle of the screen, a tilted tile with a white edge.
        val tile = RoundedCornerShape(40.dp)
        Image(
            painterResource(R.drawable.ollie_splash), contentDescription = com.aksharlens.ui.components.tr("Ollie the owl"),
            modifier = Modifier
                .size(172.dp)
                .graphicsLayer {
                    val k = 0.7f + 0.3f * pop.value
                    scaleX = k; scaleY = k; alpha = pop.value.coerceIn(0f, 1f)
                    rotationZ = -4f * pop.value
                    translationY = -16.dp.toPx() * hop.value
                }
                .shadow(14.dp, tile, ambientColor = AksharColors.CardShadow, spotColor = AksharColors.TextPrimary.copy(alpha = 0.25f))
                .clip(tile)
                .border(5.dp, AksharColors.Surface, tile),
        )
        // A-k-s-h-a-r as coloured blocks, dropping in one by one.
        Row(Modifier.offset(y = 147.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NAME_TILES.forEachIndexed { i, ch ->
                val a = tiles[i].value
                Box(
                    Modifier
                        .graphicsLayer { alpha = a.coerceIn(0f, 1f); translationY = -(1f - a) * 40.dp.toPx(); rotationZ = TILE_TILT[i] * a }
                        .size(46.dp, 54.dp)
                        .shadow(3.dp, RoundedCornerShape(12.dp))
                        .background(tileColours[i], RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(ch, style = AksharType.HeadlineLg.copy(fontSize = 31.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold), color = AksharColors.OnPrimary)
                }
            }
        }
        // अ क्ष र underneath, on white tiles.
        Row(Modifier.offset(y = 221.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HINDI_TILES.forEachIndexed { i, ch ->
                val a = hindi[i].value
                Box(
                    Modifier
                        .graphicsLayer { alpha = a; translationY = (1f - a) * 12.dp.toPx() }
                        .widthIn(min = 44.dp).heightIn(min = 48.dp)
                        .background(AksharColors.Surface, RoundedCornerShape(12.dp))
                        .border(2.dp, AksharColors.SurfaceBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(ch, style = AksharType.BodyHindi.copy(fontSize = 25.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold), color = AksharColors.TextPrimary)
                }
            }
        }
    }
}
