package com.aksharlens.ui.guide

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.settings.AppLanguage
import com.aksharlens.data.settings.GuideStore
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.LocalAppLanguage
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Motion
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.theme.rememberReducedMotion
import com.aksharlens.ui.components.OllieMood

/**
 * Where the guide's targets are on screen (window coordinates), filled by the controls themselves
 * through [guideTarget]. Null outside a guided screen, so controls register nothing there.
 */
val LocalGuideTargets = compositionLocalOf<SnapshotStateMap<String, Rect>?> { null }

/** The "?" action for the screen's TopBar; null when the screen has no guide. */
val LocalGuideHelp = compositionLocalOf<(() -> Unit)?> { null }

/** Marks this control as the guide target [key] (a button's text, or a TARGET_ constant). */
fun Modifier.guideTarget(key: String): Modifier = composed {
    val targets = LocalGuideTargets.current
    if (targets == null) return@composed this
    // A control that leaves the screen (Today's "Let's start" once the lesson begins) takes its
    // spot with it, so the guide never lights up an empty place.
    androidx.compose.runtime.DisposableEffect(targets, key) { onDispose { targets.remove(key) } }
    this.onGloballyPositioned { targets[key] = it.boundsInWindow() }
}

/**
 * Wraps a feature screen: shows its guide the first time (unless guides are off), lets the TopBar
 * "?" replay it, and lets controls register as spotlight targets. No timers, no auto-advance.
 *
 * [onGuideShown] runs with true when the guide opens and false when it closes.
 * [autoShow] false means the guide never opens by itself, only from the "?" (Live Lens, which
 * goes straight to the camera).
 * [floatingHelp] draws a "?" itself, for screens without the shared TopBar (Live Lens).
 */
@Composable
fun GuidedScreen(
    graph: AppGraph,
    feature: GuideFeature,
    floatingHelp: Boolean = false,
    autoShow: Boolean = true,
    onGuideShown: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val store = remember { GuideStore.get(graph.app) }
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(feature) {
        if (autoShow && store.shouldAutoShow(feature.name)) {
            DevLog.i("ui", "guide ${feature.name} (first time)")
            showing = true
            onGuideShown(true)
        }
    }
    val targets = remember { mutableStateMapOf<String, Rect>() }
    val openHelp: () -> Unit = {
        if (!showing) {
            DevLog.i("ui", "guide ${feature.name} (replay)")
            showing = true
            onGuideShown(true)
        }
    }
    CompositionLocalProvider(LocalGuideTargets provides targets, LocalGuideHelp provides openHelp) {
        Box(Modifier.fillMaxSize()) {
            content()
            if (floatingHelp && !showing) {
                // Sits in the empty 48 dp slot at the right end of the lens glass bar.
                HelpButton(openHelp, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 18.dp, end = 28.dp))
            }
            FeatureGuideOverlay(
                graph = graph,
                feature = feature,
                visible = showing,
                targets = targets,
                lightScrim = feature == GuideFeature.LIVE_LENS,
                onClose = { finished ->
                    showing = false
                    store.markSeen(feature.name)
                    graph.speaker.stop()
                    onGuideShown(false)
                    DevLog.i("ui", "guide ${feature.name} ${if (finished) "finished" else "skipped"}")
                },
            )
        }
    }
}

/** Round "?" that replays the screen's guide. 48 dp touch target. */
@Composable
fun HelpButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val helpLabel = com.aksharlens.ui.components.tr("Show me how this works")
    Box(
        modifier
            .size(Spacing.TouchTarget)
            .clip(CircleShape)
            .background(AksharColors.Surface)
            .border(1.dp, AksharColors.SurfaceBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = helpLabel },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = AksharColors.Primary)
    }
}

@Composable
private fun FeatureGuideOverlay(
    graph: AppGraph,
    feature: GuideFeature,
    visible: Boolean,
    targets: Map<String, Rect>,
    lightScrim: Boolean,
    onClose: (finished: Boolean) -> Unit,
) {
    val reduced = rememberReducedMotion()
    var step by remember(visible) { mutableIntStateOf(0) }
    val steps = feature.steps
    val current = steps[step.coerceIn(0, steps.lastIndex)]
    val appLang = LocalAppLanguage.current

    // Child guides are read aloud in Ollie's recorded voice: each step once, when it appears, never
    // repeated on its own. Grown-up guides stay silent (their card still shows the steps).
    LaunchedEffect(visible, step) {
        if (!visible || feature.forGrownUps) return@LaunchedEffect
        val (text, lang) = GuideSpeech.line(current.say, appLang)
        graph.speaker.speak(text, lang)
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduced) EnterTransition.None else fadeIn(tween(Motion.PopoverEnter)),
        exit = if (reduced) ExitTransition.None else fadeOut(tween(Motion.PopoverExit)),
    ) {
        var origin by remember { mutableStateOf(Offset.Zero) }
        val density = LocalDensity.current
        val hole = current.target?.let { targets[it] }?.translate(-origin)
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { origin = it.positionInWindow() },
        ) {
            // Scrim with a spotlight hole. It does not take touches, so the child can also tap
            // the lit-up control itself.
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                drawRect(AksharColors.CameraScrim.copy(alpha = if (lightScrim) 0.25f else 0.55f))
                if (hole != null) {
                    val pad = with(density) { 8.dp.toPx() }
                    val r = hole.inflate(pad)
                    val corner = CornerRadius(with(density) { 16.dp.toPx() })
                    drawRoundRect(
                        color = AksharColors.CameraScrim,
                        topLeft = r.topLeft,
                        size = Size(r.width, r.height),
                        cornerRadius = corner,
                        blendMode = BlendMode.Clear,
                    )
                    drawRoundRect(
                        color = AksharColors.Secondary,
                        topLeft = r.topLeft,
                        size = Size(r.width, r.height),
                        cornerRadius = corner,
                        style = Stroke(width = with(density) { 3.dp.toPx() }),
                    )
                }
            }
            // The card goes where it does not cover the spotlight: top when the target is low.
            val screenMid = with(density) { (LocalContext.current.resources.displayMetrics.heightPixels / 2f) }
            val cardAtTop = lightScrim || (hole != null && hole.center.y > screenMid)
            GuideCard(
                feature = feature,
                step = step,
                count = steps.size,
                say = current.say,
                onNext = { if (step < steps.lastIndex) step++ else onClose(true) },
                onBack = if (step > 0) ({ step-- }) else null,
                onSkip = { onClose(false) },
                modifier = Modifier.align(if (cardAtTop) Alignment.TopCenter else Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun BoxScope.GuideCard(
    feature: GuideFeature,
    step: Int,
    count: Int,
    say: com.aksharlens.ui.copy.Say,
    onNext: () -> Unit,
    onBack: (() -> Unit)?,
    onSkip: () -> Unit,
    modifier: Modifier,
) {
    val stepTpl = com.aksharlens.ui.components.tr("Step {0} of {1}")
    val last = step == count - 1
    Column(
        modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.ScreenPadding, vertical = 24.dp)
            .widthIn(max = Spacing.ReadingColumnMax)
            .fillMaxWidth()
            .clip(com.aksharlens.ui.theme.Shapes.Lg)
            .background(AksharColors.Background)
            .border(1.dp, AksharColors.SurfaceBorder, com.aksharlens.ui.theme.Shapes.Lg)
            .padding(Spacing.CardPadding)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OllieSays(say, ollieSize = 56.dp, mood = OllieMood.Idea)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // Step dots: progress through steps, never time.
            repeat(count) { i ->
                Box(
                    Modifier.size(8.dp).clip(CircleShape)
                        .background(if (i <= step) AksharColors.Secondary else AksharColors.SurfaceBorder),
                )
            }
            Text(
                "  ${step + 1} of $count",
                style = AksharType.LabelSm,
                color = AksharColors.TextSecondary,
                modifier = Modifier.semantics { contentDescription = stepTpl.replace("{0}", "${step + 1}").replace("{1}", "$count") },
            )
        }
        // One button under the other, full width, the main one first.
        AksharButton(
            when {
                !last -> "Next"
                feature == GuideFeature.LIVE_LENS -> "Try my book"
                else -> "Got it"
            },
            onNext,
            Modifier.fillMaxWidth(),
            ButtonStyle.Teal,
        )
        if (onBack != null) AksharButton("Back", onBack, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
        AksharButton("Skip", onSkip, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
    }
}

/** Which line Ollie says aloud for the family's language. Pure, unit-tested. */
object GuideSpeech {
    fun line(say: com.aksharlens.ui.copy.Say, appLang: AppLanguage): Pair<String, Lang> = when {
        appLang == AppLanguage.HINDI && say.hi != null -> say.hi to Lang.HINDI
        appLang == AppLanguage.BOTH && say.hi != null -> say.hi to Lang.HINDI
        else -> say.en to Lang.ENGLISH
    }
}

