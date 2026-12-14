package com.aksharlens.lens.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aksharlens.core.contracts.DecodedWord
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.ReadingEvent
import com.aksharlens.core.contracts.ReadingEventKind
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.core.di.AppGraph
import com.aksharlens.language.matra.MatraBreakdownCard
import com.aksharlens.lens.LensModule
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.NotoDevanagari
import com.aksharlens.ui.theme.Shapes
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * FROZEN SIGNATURE (Track C's nav calls it). TRACK A owns the body.
 * Skeleton: draws the fake page on cream "paper" instead of a camera preview.
 * TODO(Track A): CameraX PreviewView underneath, CAMERA permission, real overlay mapping
 * (image coords -> view coords for FILL_CENTER), status hints from Ollie, Lock Page.
 */
@Composable
fun LiveLensScreen(graph: AppGraph, onExit: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val demo by graph.demoSafeMode.collectAsState()
    val engine = remember(demo) {
        if (demo) LensModule.demoEngine(context, scope) else LensModule.liveEngine(context, lifecycleOwner, scope)
    }
    DisposableEffect(engine) { onDispose { engine.close(); graph.speaker.stop() } }

    val state by engine.state.collectAsState()
    var decoded by remember { mutableStateOf<Pair<WordBox, DecodedWord>?>(null) }

    LaunchedEffect(engine) {
        engine.dwellEvents.collect { e ->
            if (e is DwellEvent.Completed) {
                val d = graph.wordDecoder.decode(e.word.text)
                decoded = e.word to d
                graph.speaker.speak(d.original, d.lang)
                launch {
                    graph.profileRepository.recordReadingEvent(
                        ReadingEvent(d.original, d.lang, ReadingEventKind.DECODE_REQUESTED, graph.clock.nowMs()),
                    )
                }
            }
        }
    }
    // Hide the popover when the finger moves to another line.
    LaunchedEffect(state.activeLine?.index) {
        if (decoded != null && decoded?.first?.lineIndex != state.activeLine?.index) decoded = null
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(AksharColors.CameraScrim)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val density = LocalDensity.current

        // 1. "Camera" layer: the page text (skeleton stand-in for PreviewView).
        Box(Modifier.fillMaxSize().background(AksharColors.Background))
        state.page?.lines?.forEach { line ->
            line.words.forEach { word ->
                Text(
                    word.text,
                    fontFamily = NotoDevanagari,
                    fontSize = 20.sp,
                    color = AksharColors.TextPrimary,
                    modifier = Modifier.offset { IntOffset((word.box.left * w).roundToInt(), (word.box.top * h).roundToInt()) },
                )
            }
        }

        // 2. Dim everything except the active line (rgba(0,0,0,0.48)).
        Canvas(Modifier.fillMaxSize()) {
            val line = state.activeLine
            val hole = Path()
            if (line != null) {
                val pad = 6.dp.toPx()
                hole.addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = line.box.left * size.width - pad,
                        top = line.box.top * size.height - pad,
                        right = line.box.right * size.width + pad,
                        bottom = line.box.bottom * size.height + pad,
                        cornerRadius = CornerRadius(16.dp.toPx()),
                    ),
                )
            }
            clipPath(hole, clipOp = ClipOp.Difference) { drawRect(AksharColors.LensDim) }
            state.focusedWord?.let { wb ->
                drawRoundRect(
                    color = AksharColors.Primary,
                    topLeft = Offset(wb.box.left * size.width - 4f, wb.box.top * size.height - 4f),
                    size = Size(wb.box.width * size.width + 8f, wb.box.height * size.height + 8f),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                )
            }
            state.finger?.let { f ->
                val c = Offset(f.position.x * size.width, f.position.y * size.height)
                drawCircle(AksharColors.Primary.copy(alpha = 0.2f), radius = 22.dp.toPx(), center = c)
                drawCircle(AksharColors.Primary.copy(alpha = 0.4f), radius = 10.dp.toPx(), center = c)
            }
        }

        // 3. Matra popover, anchored ABOVE the decoded word.
        val current = decoded
        AnimatedVisibility(
            visible = current != null,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 },
            exit = fadeOut(tween(150)),
        ) {
            if (current != null) {
                val (wb, d) = current
                val yPx = (wb.box.top * h) - with(density) { 150.dp.toPx() }
                Box(Modifier.fillMaxWidth().offset { IntOffset(0, yPx.roundToInt().coerceAtLeast(0)) }, contentAlignment = Alignment.TopCenter) {
                    MatraBreakdownCard(
                        word = d,
                        onSpeakWord = { graph.speaker.speak(d.original, d.lang) },
                        onSpeakGlyph = { graph.speaker.speak(it.text, d.lang) },
                    )
                }
            }
        }

        // 4. Top glass bar.
        Row(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .fillMaxWidth()
                .clip(Shapes.Full)
                .background(AksharColors.LensGlass)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Exit Live Lens", tint = AksharColors.OnPrimary) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Akshar", style = AksharType.TitleSm, color = AksharColors.OnPrimary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AirplanemodeActive, null, tint = AksharColors.PrimarySoft, modifier = Modifier.size(13.dp))
                    Text(
                        if (state.status == LensStatus.DEMO_REPLAY || demo) " Offline • Airplane Mode • Demo" else " Offline • Airplane Mode",
                        style = AksharType.LabelSm,
                        color = AksharColors.PrimarySoft,
                    )
                }
            }
            Box(Modifier.size(48.dp))
        }

        // 5. Bottom controls: Ollie, language pill, Lock Page.
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Ollie(52.dp)
            Row(
                Modifier.heightIn(min = 48.dp).clip(Shapes.Full).background(AksharColors.LensGlass)
                    .border(1.dp, AksharColors.OnPrimary.copy(alpha = 0.2f), Shapes.Full).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Translate, null, tint = AksharColors.OnPrimary, modifier = Modifier.size(16.dp))
                Text(" Hindi + English", style = AksharType.LabelSm, color = AksharColors.OnPrimary)
            }
            Row(
                Modifier.heightIn(min = 48.dp).clip(Shapes.Full).background(AksharColors.Primary)
                    .clickable { engine.setPageLocked(!state.pageLocked) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (state.pageLocked) Icons.Filled.Lock else Icons.Filled.LockOpen, null, tint = AksharColors.OnPrimary, modifier = Modifier.size(16.dp))
                Text(if (state.pageLocked) " Page Locked" else " Lock Page", style = AksharType.LabelLg, color = AksharColors.OnPrimary)
            }
        }
    }
}
