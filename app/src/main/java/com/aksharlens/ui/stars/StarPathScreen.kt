package com.aksharlens.ui.stars

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.LocalAppLanguage
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.OllieMood
import com.aksharlens.ui.components.Text
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.components.bilingualLines
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ollie's star path for the child (idea 8, Debargha 2026-12-19): every day with practice lights
 * one star, and Ollie stands on the newest one. No numbers, no streaks, nothing lost for a missed
 * day. A full path of [StarPath.STARS] starts a fresh one.
 */
@Composable
fun StarPathScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val days by remember { SkillMemory.get(context).days }.collectAsState()
    val lit = StarPath.lit(days.count { it.value > 0 })
    val appLang = LocalAppLanguage.current
    val (main, second) = bilingualLines(StarPath.titleEn, StarPath.titleHi, appLang)

    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar("My stars", onBack) {
                IconButton(onClick = {
                    if (appLang == com.aksharlens.data.settings.AppLanguage.HINDI) graph.speaker.speak(StarPath.titleHi, Lang.HINDI)
                    else graph.speaker.speak(StarPath.titleEn, Lang.ENGLISH)
                }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Hear Ollie", tint = AksharColors.Primary) }
            }
            Text(main, style = AksharType.HeadlineMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Center)
            if (second != null) Text(second, style = AksharType.BodyHindi, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
            // The path fills the space between the title and the button (no scrolling).
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().clip(Shapes.Lg).background(AksharColors.Secondary)
                    .clearAndSetSemantics { contentDescription = if (lit == 0) "Ollie's star path. Practise today to light the first star." else "Ollie's star path" },
            ) {
                val w = maxWidth
                val h = maxHeight
                val node = minOf(w, h) * 0.12f
                Canvas(Modifier.fillMaxSize()) {
                    val pts = StarPath.points.map { Offset(it.first * size.width, it.second * size.height) }
                    val dash = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                    drawPath(dash, AksharColors.OnSecondary.copy(alpha = 0.55f), style = Stroke(node.toPx() * 0.3f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, node.toPx() * 0.7f))))
                    pts.forEachIndexed { i, p ->
                        if (i == lit - 1) return@forEachIndexed
                        val r = node.toPx() / 2
                        val on = i < lit
                        drawCircle(AksharColors.OnSecondary.copy(alpha = if (on) 1f else 0.22f), r, p)
                        star(p, r * 0.62f, if (on) AksharColors.Secondary else null)
                    }
                }
                // Ollie stands on the newest star (at the start before the first one).
                val at = StarPath.points[(lit - 1).coerceAtLeast(0)]
                val ollie = node * 1.7f
                Box(Modifier.offset(x = w * at.first - ollie / 2, y = h * at.second - ollie / 2)) {
                    Ollie(ollie, mood = if (lit >= StarPath.STARS) OllieMood.Amazed else if (lit == 0) OllieMood.Hello else OllieMood.Joyful)
                }
            }
            AksharButton("Let's go!", onBack, Modifier.fillMaxWidth().padding(bottom = 8.dp), ButtonStyle.Amber)
        }
    }
}

/** A five-point star; [fill] null draws an outline for a star still to come. */
private fun DrawScope.star(c: Offset, r: Float, fill: androidx.compose.ui.graphics.Color?) {
    val path = Path()
    for (i in 0 until 10) {
        val a = Math.PI / 5 * i - Math.PI / 2
        val rr = if (i % 2 == 0) r else r * 0.45f
        val x = c.x + (rr * cos(a)).toFloat()
        val y = c.y + (rr * sin(a)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (fill != null) drawPath(path, fill) else drawPath(path, AksharColors.OnSecondary, style = Stroke(r * 0.16f))
}

/** The path's shape and how many stars are lit (pure, so it is unit-tested). */
object StarPath {
    const val STARS = 12
    const val titleEn = "Look how far we've come!"
    const val titleHi = "देखो हम कितना आगे आ गए!"

    /** Star positions in the card (0..1), from the bottom left winding up to the top. */
    val points: List<Pair<Float, Float>> = listOf(
        0.16f to 0.90f, 0.42f to 0.86f, 0.70f to 0.82f, 0.84f to 0.70f, 0.64f to 0.60f, 0.36f to 0.58f,
        0.16f to 0.48f, 0.30f to 0.36f, 0.58f to 0.34f, 0.82f to 0.25f, 0.68f to 0.13f, 0.40f to 0.09f,
    )

    /** Stars lit on the current path for [practiceDays] days with practice: 0, then 1..[STARS]. */
    fun lit(practiceDays: Int): Int = if (practiceDays <= 0) 0 else (practiceDays - 1) % STARS + 1
}
