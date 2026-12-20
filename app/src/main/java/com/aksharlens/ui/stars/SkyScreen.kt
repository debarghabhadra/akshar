package com.aksharlens.ui.stars

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.data.progress.SkyStore
import com.aksharlens.data.settings.AppLanguage
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.LocalAppLanguage
import com.aksharlens.ui.components.Text
import com.aksharlens.ui.components.tr
import com.aksharlens.ui.copy.HindiCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.AppFonts
import com.aksharlens.ui.theme.Motion
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The stars page: the child's night sky (Debargha, 2026-12-20). Every practice day makes one
 * star ready; the child joins it to the last star with a finger (or taps it), and 12 stars make
 * a simple picture (kite, fish, house, rocket, heart, tree). A finished picture glows and goes
 * into the sky book, opened from the small book button. No numbers, nothing lost for a missed day.
 */
@Composable
fun SkyScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val days by remember { SkillMemory.get(context).days }.collectAsState()
    val store = remember { SkyStore.get(context) }
    val joined by store.joined.collectAsState()
    val ready = days.count { it.value > 0 }
    val plan = SkyPlan.of(ready, joined)
    var showBook by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showBook) { showBook = false }
    if (showBook) {
        SkyBook(plan, onBack = { showBook = false })
    } else {
        NightSky(graph, plan, onJoin = { store.join(ready) }, onBook = { showBook = true }, onBack = onBack)
    }
}

@Composable
private fun NightSky(graph: AppGraph, plan: SkyPlan, onJoin: () -> Unit, onBook: () -> Unit, onBack: () -> Unit) {
    com.aksharlens.ui.components.LightStatusBarIcons()
    val appLang = LocalAppLanguage.current
    val child by remember { graph.profileRepository.observeChild() }.collectAsState(initial = null)
    val name = child?.firstName?.trim().orEmpty()
    val title = if (plan.done) plan.shape.drewEn else if (name.isNotEmpty()) "$name's night sky" else "My night sky"
    val line = when {
        plan.done -> "Look how it shines!"
        plan.canJoin && plan.lit == 0 && plan.finished.isEmpty() -> "Here is your first star! Tap it to light it up."
        plan.canJoin && plan.lit == 0 -> "A new picture begins! Tap the star to light it up."
        plan.canJoin -> "Today's star is here! Join it with your finger."
        plan.lit == 0 && plan.finished.isEmpty() -> "Practise today to get your first star."
        else -> "Every day you practise, a new star joins in."
    }
    fun say(en: String) {
        // Both languages: Ollie speaks the family's first language (CT-12), like the rest of the app.
        val hindi = appLang == AppLanguage.HINDI ||
            (appLang == AppLanguage.BOTH && com.aksharlens.data.settings.LocalSettings.get(graph.app).defaultLang.value == Lang.HINDI)
        if (hindi) graph.speaker.speak(HindiCopy.translate(en) ?: en, Lang.HINDI)
        else graph.speaker.speak(en, Lang.ENGLISH)
    }
    // Ollie says the picture's name once, when the last star is joined.
    var wasDone by remember { mutableStateOf(plan.done) }
    LaunchedEffect(plan.done) {
        if (plan.done && !wasDone) say(plan.shape.drewEn)
        wasDone = plan.done
    }
    val glow by animateFloatAsState(if (plan.done) 1f else 0f, tween(Motion.Max), label = "glow")

    Box(
        Modifier.fillMaxSize().background(AksharColors.SkyNight).statusBarsPadding().navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = Spacing.ReadingColumnMax).fillMaxSize().padding(horizontal = Spacing.ScreenPadding, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", AksharColors.SkyGlass, AksharColors.OnSkyNight, onBack)
                Spacer(Modifier.weight(1f))
                RoundButton(Icons.AutoMirrored.Filled.MenuBook, "Open my sky book", AksharColors.SkyGlass, AksharColors.SkyGold, onBook)
                Spacer(Modifier.size(8.dp))
                RoundButton(Icons.AutoMirrored.Filled.VolumeUp, "Hear Ollie", AksharColors.SkyGlass, AksharColors.OnSkyNight, onClick = { say(if (plan.done) title else line) })
            }
            Spacer(Modifier.size(4.dp))
            Text(title, style = headline(appLang), color = AksharColors.OnSkyNight, textAlign = TextAlign.Center)
            Text(line, style = body(appLang), color = AksharColors.OnSkyNightSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
            // Extra room below: the bottom star's glow ring must not reach under the button (audit2).
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp, bottom = 28.dp), contentAlignment = Alignment.Center) {
                SkyDrawing(
                    shape = plan.shape, lit = plan.lit, canJoin = plan.canJoin, glow = glow, onJoin = onJoin,
                    modifier = Modifier.fillMaxHeight().aspectRatio(SkyShape.WIDTH / SkyShape.HEIGHT, matchHeightConstraintsFirst = true),
                    decorated = true,
                )
            }
            if (plan.done) {
                Row(
                    Modifier.padding(bottom = 12.dp).clip(Shapes.Full).background(AksharColors.SkyGlass).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = AksharColors.SkyGold, modifier = Modifier.size(20.dp))
                    Text("Added to your sky book", style = AksharType.LabelLg, color = AksharColors.OnSkyNight)
                }
            }
            AksharButton("Let's go!", onBack, Modifier.fillMaxWidth(), ButtonStyle.Amber)
        }
    }
}

/** The sky book: one cream screen with a card for every finished picture, newest first. */
@Composable
private fun SkyBook(plan: SkyPlan, onBack: () -> Unit) {
    val appLang = LocalAppLanguage.current
    AksharScreen {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth()) {
                RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", AksharColors.Surface, AksharColors.TextSecondary, onBack, border = AksharColors.SurfaceBorder)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = AksharColors.Secondary, modifier = Modifier.size(28.dp))
                Text("My sky book", style = headline(appLang), color = AksharColors.TextPrimary)
            }
            val empty = plan.finished.isEmpty() && !plan.showInProgress
            Text(
                if (empty) "Your pictures will live here. Join the stars to draw your first one!" else "All the pictures you drew in the sky.",
                style = body(appLang), color = AksharColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
            if (!empty) {
                val cards = buildList {
                    if (plan.showInProgress) add(Card(plan.shapeNumber, plan.lit, false))
                    if (plan.done) add(Card(plan.shapeNumber, SkyShape.STARS, true))
                    plan.finished.reversed().filter { !(plan.done && it == plan.shapeNumber) }.forEach { add(Card(it, SkyShape.STARS, true)) }
                }
                LazyVerticalGrid(
                    GridCells.Fixed(2),
                    Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Position key: the same picture can be drawn twice, so the shape number is not unique.
                    itemsIndexed(cards, key = { i, _ -> i }) { _, c -> BookCard(c, appLang) }
                }
            }
        }
    }
}

private data class Card(val shapeNumber: Int, val lit: Int, val done: Boolean)

@Composable
private fun BookCard(card: Card, appLang: AppLanguage) {
    val shape = SkyShapes.at(card.shapeNumber)
    val radius = 20.dp
    val dashColor = AksharColors.Secondary
    val label = if (!card.done) "Still drawing…" else if (appLang == AppLanguage.HINDI) shape.hi else shape.en
    Column(
        Modifier
            .clip(RoundedCornerShape(radius))
            .background(AksharColors.Surface)
            .then(
                if (card.done) Modifier.border(1.dp, AksharColors.SurfaceBorder, RoundedCornerShape(radius))
                else Modifier.drawBehind {
                    val w = 2.dp.toPx()
                    drawRoundRect(
                        dashColor, topLeft = Offset(w / 2, w / 2), size = size.copy(size.width - w, size.height - w),
                        cornerRadius = CornerRadius(radius.toPx()), style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                    )
                },
            )
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(AksharColors.SkyNight), contentAlignment = Alignment.Center) {
            SkyDrawing(shape, card.lit, canJoin = false, glow = if (card.done) 1f else 0f, onJoin = {}, modifier = Modifier.fillMaxSize(0.86f).aspectRatio(SkyShape.WIDTH / SkyShape.HEIGHT), small = true)
        }
        Text(
            label,
            style = (if (appLang == AppLanguage.HINDI) AksharType.TitleSm.copy(fontFamily = AppFonts.hindi) else AksharType.TitleSm),
            color = if (card.done) AksharColors.TextPrimary else AksharColors.AmberText,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The picture: lit lines in soft gold, the rest as a faint dotted outline. When [canJoin], the
 * ready star waits with a ring, and the child drags from the last star to it (or taps it).
 */
@Composable
private fun SkyDrawing(
    shape: SkyShape,
    lit: Int,
    canJoin: Boolean,
    glow: Float,
    onJoin: () -> Unit,
    modifier: Modifier = Modifier,
    decorated: Boolean = false,
    small: Boolean = false,
) {
    var finger by remember { mutableStateOf<Offset?>(null) }
    val touch = with(LocalDensity.current) { 48.dp.toPx() }
    val stars = shape.stars
    val target = if (canJoin && lit < stars.size) stars[lit] else null
    val from = if (canJoin && lit > 0) stars[lit - 1] else null
    val joinLabel = tr(if (lit == 0) "Light today's star" else "Join today's star")
    val description = tr("Stars in the night sky")

    Canvas(
        modifier
            .semantics {
                // Sky Book cards (small) are read by their own name below the picture, so each
                // card does not repeat "Stars in the night sky" to TalkBack (audit3).
                if (!small) contentDescription = description
                if (target != null) onClick(label = joinLabel) { onJoin(); true }
            }
            .pointerInput(shape, lit, canJoin) {
                if (target == null) return@pointerInput
                detectTapGestures { p ->
                    val k = size.width / SkyShape.WIDTH
                    if (hypot(p.x - target.first * k, p.y - target.second * k) < touch) onJoin()
                }
            }
            .pointerInput(shape, lit, canJoin) {
                if (target == null || from == null) return@pointerInput
                var pos = Offset.Zero
                var fromStar = false
                detectDragGestures(
                    // A line is drawn only from the last lit star (audit3 CT-12): a drag that starts
                    // anywhere else on the sky draws nothing and joins nothing.
                    onDragStart = {
                        val k = size.width / SkyShape.WIDTH
                        pos = it
                        fromStar = hypot(it.x - from.first * k, it.y - from.second * k) < touch * 1.5f
                        finger = if (fromStar) it else null
                    },
                    onDrag = { change, amount ->
                        if (fromStar) { pos += amount; finger = pos; change.consume() }
                    },
                    onDragEnd = {
                        val k = size.width / SkyShape.WIDTH
                        if (fromStar && hypot(pos.x - target.first * k, pos.y - target.second * k) < touch) onJoin()
                        finger = null
                    },
                    onDragCancel = { finger = null },
                )
            },
    ) {
        val k = size.width / SkyShape.WIDTH
        fun o(p: Pair<Float, Float>) = Offset(p.first * k, p.second * k)
        val gold = AksharColors.SkyGold
        val white = AksharColors.OnSkyNight
        val line = (if (small) 4.dp else 3.dp).toPx()

        if (decorated) {
            // A few faint far-away stars and the moon (still, never twinkling).
            listOf(18f to 24f, 292f to 30f, 10f to 120f, 300f to 110f, 20f to 250f, 296f to 260f, 140f to 6f, 270f to 330f, 30f to 330f, 250f to 14f)
                .forEach { drawCircle(white.copy(alpha = 0.45f), 1.6.dp.toPx(), o(it)) }
            drawCircle(AksharColors.SkyMoon, 15 * k, Offset(30 * k, 30 * k))
            drawCircle(AksharColors.SkyNight, 13 * k, Offset(37 * k, 25 * k))
        }

        if (glow > 0f) {
            val c = Offset(size.width / 2, size.height * 0.48f)
            drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.32f * glow), Color.Transparent), c, size.width * 0.6f), size.width * 0.6f, c)
            val fill = Path().apply { shape.outline.forEachIndexed { i, p -> if (i == 0) moveTo(p.first * k, p.second * k) else lineTo(p.first * k, p.second * k) }; close() }
            drawPath(fill, gold.copy(alpha = 0.22f * glow))
        }

        shape.segments.forEach { s ->
            val a = Offset(s.x1 * k, s.y1 * k)
            val b = Offset(s.x2 * k, s.y2 * k)
            if (s.litBy < lit) {
                if (glow > 0f) drawLine(gold.copy(alpha = 0.28f * glow), a, b, line * 5, StrokeCap.Round)
                drawLine(gold.copy(alpha = 0.35f), a, b, line * 3, StrokeCap.Round)
                drawLine(gold, a, b, line, StrokeCap.Round)
            } else {
                drawLine(white.copy(alpha = 0.3f), a, b, 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 7.dp.toPx())))
            }
        }

        // The line the child is drawing right now.
        val f = finger
        if (from != null && f != null) drawLine(white, o(from), f, 3.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 9.dp.toPx())))

        val r = (if (small) 14f else 11f) * k
        stars.forEachIndexed { i, p ->
            val c = o(p)
            when {
                i < lit -> {
                    drawCircle(gold.copy(alpha = 0.35f), r, c)
                    star(c, r, gold, white)
                }
                target != null && i == lit -> {
                    drawCircle(gold.copy(alpha = 0.18f), 27 * k, c)
                    drawCircle(white, 18 * k, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                    star(c, 13 * k, white, gold)
                }
                else -> {
                    drawCircle(AksharColors.SkyNight, 9 * k, c)
                    star(c, 9 * k, null, white.copy(alpha = 0.55f))
                }
            }
        }
        // Where to start the finger: a soft white dot on the last star.
        if (from != null && f == null) {
            drawCircle(white.copy(alpha = 0.9f), 15 * k, o(from))
            drawCircle(white.copy(alpha = 0.5f), 23 * k, o(from), style = Stroke(2.dp.toPx()))
        }
    }
}

/** A five-point star; [fill] null draws only its outline. */
private fun DrawScope.star(c: Offset, r: Float, fill: Color?, edge: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val a = Math.PI / 5 * i - Math.PI / 2
        val rr = if (i % 2 == 0) r else r * 0.46f
        val x = c.x + (rr * cos(a)).toFloat()
        val y = c.y + (rr * sin(a)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    if (fill != null) drawPath(path, fill)
    drawPath(path, edge, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, bg: Color, tint: Color, onClick: () -> Unit, border: Color? = null) {
    val spoken = tr(label)
    Box(
        Modifier
            .size(Spacing.TouchTarget)
            .clip(CircleShape)
            .background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClickLabel = spoken, onClick = onClick)
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

private fun headline(lang: AppLanguage): TextStyle =
    if (lang == AppLanguage.HINDI) AksharType.HeadlineLg.copy(fontFamily = AppFonts.hindi) else AksharType.HeadlineLg

private fun body(lang: AppLanguage): TextStyle =
    if (lang == AppLanguage.HINDI) AksharType.BodyHindi else AksharType.BodyMd
