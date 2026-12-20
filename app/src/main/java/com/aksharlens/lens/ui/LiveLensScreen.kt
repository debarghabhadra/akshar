package com.aksharlens.lens.ui

import android.provider.Settings
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.aksharlens.ui.components.Text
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import com.aksharlens.data.progress.Signals
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.data.progress.recordAll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aksharlens.core.contracts.DecodedWord
import com.aksharlens.core.contracts.DwellEvent
import com.aksharlens.core.contracts.LensEngine
import com.aksharlens.core.contracts.LensState
import com.aksharlens.core.contracts.LensStatus
import com.aksharlens.core.contracts.ReadingEvent
import com.aksharlens.core.contracts.ReadingEventKind
import com.aksharlens.core.contracts.WordBox
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.language.matra.MatraBreakdownCard
import com.aksharlens.lens.DemoRecordable
import com.aksharlens.lens.LensBackdrop
import com.aksharlens.lens.LensModule
import com.aksharlens.lens.TorchControl
import com.aksharlens.lens.TrackingQuality
import com.aksharlens.lens.camera.CameraUseCases
import com.aksharlens.lens.overlay.ImageToViewMapper
import com.aksharlens.lens.overlay.PopoverPlacement
import com.aksharlens.lens.overlay.PxRect
import com.aksharlens.lens.tracking.AboveFingerWordLocator
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Motion
import com.aksharlens.ui.theme.Shapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val TAG = "lens"

/**
 * FROZEN SIGNATURE (Track C's nav calls it). TRACK A owns the body.
 *
 * Layers, bottom to top: camera preview (or the demo page picture), the overlay (dim mask with a
 * clear strip over the active line, teal halo on the focused word, soft fingertip dot), the matra
 * popover above the decoded word, the glass top bar and the bottom controls.
 */
@Composable
fun LiveLensScreen(graph: AppGraph, onExit: () -> Unit) {
    val demo by graph.demoSafeMode.collectAsState()
    // "Try the practice page" opens the built-in page for this visit only. It no longer turns on
    // the grown-up Demo safe mode, so the next "Read my book" asks for the camera again.
    var practice by remember { mutableStateOf(false) }
    if (demo || practice) {
        LensContent(graph, demo = true, onExit = onExit)
    } else {
        CameraPermissionGate(onExit = onExit, onUseDemo = { practice = true }, barHelp = false) {
            LensContent(graph, demo = false, onExit = onExit)
        }
    }
}

@Composable
private fun LensContent(graph: AppGraph, demo: Boolean, onExit: () -> Unit) {
    val context = LocalContext.current
    com.aksharlens.ui.components.LightStatusBarIcons()
    com.aksharlens.ui.practise.CountPracticeTime()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val engine: LensEngine = remember(demo) {
        DevLog.i(TAG, "lens opened (${if (demo) "demo" else "live"})")
        if (demo) LensModule.demoEngine(context, scope) else LensModule.liveEngine(context, lifecycleOwner, scope)
    }
    DisposableEffect(engine) {
        onDispose {
            engine.close()
            graph.speaker.stop()
        }
    }

    val state by engine.state.collectAsState()
    var decoded by remember(engine) { mutableStateOf<Pair<WordBox, DecodedWord>?>(null) }
    val reducedMotion = remember { animationsOff(context) }

    // The page the decoded word was read from: its box is followed on that page (task 6).
    var decodedPageId by remember(engine) { mutableStateOf<Long?>(null) }

    fun decode(word: WordBox, source: String) {
        decodedPageId = state.page?.pageId
        scope.launch {
            val d = graph.wordDecoder.decode(word.text)
            decoded = word to d
            graph.speaker.speak(d.original, d.lang)
            DevLog.d(TAG, "decode ($source): ${word.text}")
            // The demo page is a recording, not the child's book: its words never go into the
            // parent report or the practice history.
            if (demo) return@launch
            graph.profileRepository.recordReadingEvent(
                ReadingEvent(d.original, d.lang, ReadingEventKind.DECODE_REQUESTED, graph.clock.nowMs()),
            )
            SkillMemory.get(context).recordAll(Signals.lensWord(d.original, d.lang))
        }
    }

    LaunchedEffect(engine) {
        engine.dwellEvents.collect { e -> if (e is DwellEvent.Completed) decode(e.word, "dwell") }
    }
    // Hide the card as soon as the finger points at another word, so an old word never
    // stays up while the child is already on the next one.
    LaunchedEffect(state.focusedWord?.id, state.activeLine?.index) {
        val shown = decoded ?: return@LaunchedEffect
        // A fresh read renumbers the words; ids from another page can't be compared.
        if (state.page?.pageId != decodedPageId) return@LaunchedEffect
        val word = state.focusedWord
        val line = state.activeLine
        if ((word != null && word.id != shown.first.id) || (line != null && shown.first.lineIndex != line.index)) decoded = null
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(AksharColors.CameraScrim)) {
        val viewW = constraints.maxWidth.toFloat()
        val viewH = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val page = state.page
        LaunchedEffect(page?.recognizedAtMs) {
            if (!demo) page?.let { p -> com.aksharlens.data.progress.RecentPage.set(p.lines.flatMap { l -> l.words.map { it.text } }, System.currentTimeMillis()) }
        }
        val backdrop = (engine as? LensBackdrop)?.backdrop
        val imgW = backdrop?.width?.toFloat() ?: page?.imageWidth?.toFloat() ?: 960f
        val imgH = backdrop?.height?.toFloat() ?: page?.imageHeight?.toFloat() ?: 1280f
        // Camera and recorded photo: FILL_CENTER like the preview. Built-in page: fit, so no word is cut off.
        val fill = !demo || backdrop != null
        val mapper = remember(imgW, imgH, viewW, viewH, fill) { ImageToViewMapper(imgW, imgH, viewW, viewH, fill) }

        // 1. Picture of the page: live camera, the recorded demo photo, or the page text on paper.
        when {
            !demo -> CameraPreview(Modifier.fillMaxSize())
            backdrop != null -> Image(
                bitmap = remember(backdrop) { backdrop.asImageBitmap() },
                contentDescription = null,
                contentScale = ContentScale.Crop, // same as FILL_CENTER
                modifier = Modifier.fillMaxSize(),
            )
            else -> PaperPage(state, mapper)
        }

        // 2. Overlay. Tapping a word is the backup input (RISKS R4): same popover path.
        // While tracking recovers (grace period) the last highlight stays, a little faded.
        val recovering by ((engine as? TrackingQuality)?.recovering ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
        LensOverlay(
            state = state,
            mapper = mapper,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (recovering) 0.6f else 1f }.pointerInput(page, mapper) {
                detectTapGestures { pos ->
                    val p = page ?: return@detectTapGestures
                    val n = mapper.unmap(pos.x, pos.y)
                    // The line under the tap (nearest centre if lines overlap), and only if the
                    // tap is on or near that line's words; a tap elsewhere closes the card.
                    val line = p.lines.filter { l ->
                        val pad = l.box.height * 0.3f
                        n.y in (l.box.top - pad)..(l.box.bottom + pad) &&
                            n.x in (l.box.left - 0.03f)..(l.box.right + 0.03f)
                    }.minByOrNull { l -> kotlin.math.abs(n.y - (l.box.top + l.box.bottom) / 2f) }
                    val word = line?.let { AboveFingerWordLocator.nearestWordInX(n.x, it) }
                    if (word != null) decode(word, "tap") else decoded = null
                }
            },
        )

        // 3. Matra popover, anchored above the decoded word and kept on screen.
        val current = decoded
        var cardSize by remember { mutableStateOf(IntSize.Zero) }
        // Where the card sits relative to its word, chosen once when it opens. After that the
        // card moves with the word's tracked box, so a shake moves it with the page instead of
        // making it jump to a new spot (polish plan task 6).
        var cardOffset by remember(current) { mutableStateOf<Offset?>(null) }
        AnimatedVisibility(
            visible = current != null,
            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(Motion.PopoverEnter)) + slideInVertically(tween(Motion.PopoverEnter)) { it / 4 },
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(Motion.PopoverExit)),
        ) {
            if (current != null) {
                val (wb, d) = current
                val live = state.page?.takeIf { it.pageId == decodedPageId }
                    ?.lines?.firstOrNull { it.index == wb.lineIndex }?.words?.firstOrNull { it.id == wb.id }
                val anchor = mapper.map((live ?: wb).box)
                val margin = with(density) { 16.dp.toPx() }
                val topInset = with(density) { 96.dp.toPx() }
                val pos = PopoverPlacement.place(
                    anchor = anchor,
                    w = cardSize.width.toFloat(),
                    h = cardSize.height.toFloat(),
                    viewW = viewW,
                    viewH = viewH,
                    gap = with(density) { 12.dp.toPx() },
                    margin = margin,
                    topInset = topInset,
                )
                val fixed = cardOffset
                if (fixed == null && cardSize != IntSize.Zero) cardOffset = Offset(pos.x - anchor.left, pos.y - anchor.top)
                val placed = if (fixed == null) Offset(pos.x, pos.y) else Offset(
                    (anchor.left + fixed.x).coerceIn(margin, (viewW - cardSize.width - margin).coerceAtLeast(margin)),
                    (anchor.top + fixed.y).coerceIn(topInset, (viewH - cardSize.height - margin).coerceAtLeast(topInset)),
                )
                Box(
                    Modifier
                        .offset { IntOffset(placed.x.roundToInt(), placed.y.roundToInt()) }
                        .widthIn(max = with(density) { (viewW - 2 * margin).toDp() })
                        .onSizeChanged { cardSize = it }
                        .graphicsLayer { alpha = if (cardSize == IntSize.Zero) 0f else 1f },
                ) {
                    MatraBreakdownCard(
                        word = d,
                        onSpeakWord = { graph.speaker.speak(d.original, d.lang) },
                        onSpeakGlyph = { graph.speaker.speak(it.text, d.lang) },
                    )
                }
            }
        }

        // 4. Top glass bar. Long-press the title for 2 s to switch demo safe mode (RISKS R6).
        //    Grown-up tools: the hidden holds work only while Developer mode is on (debug builds).
        val devTools = remember { com.aksharlens.data.settings.DataWipe.isDebugBuild(context) } &&
            com.aksharlens.data.settings.LocalSettings.get(context).developerMode.collectAsState().value
        TopGlassBar(
            demo = demo || state.status == LensStatus.DEMO_REPLAY,
            onExit = onExit,
            onToggleDemo = if (!devTools) null else ({
                graph.demoSafeMode.value = !graph.demoSafeMode.value
                DevLog.i(TAG, "demo safe mode -> ${graph.demoSafeMode.value} (long-press)")
            }),
        )

        // 5. Bottom: Ollie (+ hint), language pill, Lock Page.
        //    Hidden grown-up feature: hold Ollie 2 s in live mode to record the demo page.
        val recorder = engine as? DemoRecordable
        val recording by (recorder?.recordingDemo ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
        var recordNote by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(recording) {
            if (!recording && recordNote == RECORDING) {
                recordNote = "Demo page saved"
                delay(3_000)
                recordNote = null
            }
        }
        val torch = engine as? TorchControl
        val torchAvailable by (torch?.torchAvailable ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
        val torchOn by (torch?.torchOn ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
        BottomControls(
            state = state,
            cardShown = decoded != null,
            showTorch = torchAvailable && (torchOn || state.status == LensStatus.LOW_LIGHT),
            torchOn = torchOn,
            onToggleTorch = { torch?.setTorch(!torchOn) },
            note = if (recording) RECORDING else recordNote,
            modifier = Modifier.align(Alignment.BottomCenter),
            onToggleLock = { engine.setPageLocked(!state.pageLocked) },
            // Live camera only: the demo page is a recording and stays the same.
            onNewPage = if (demo) null else {
                {
                    DevLog.i(TAG, "new page tapped")
                    graph.speaker.stop()
                    decoded = null
                    decodedPageId = null
                    com.aksharlens.data.progress.RecentPage.clear()
                    engine.rescan()
                }
            },
            onHoldOllie = {
                if (recorder != null && devTools) {
                    recordNote = if (recorder.recordDemo()) RECORDING else "Show me a page first"
                    if (recordNote != RECORDING) scope.launch { delay(3_000); recordNote = null }
                }
            },
        )
    }
}

/** CameraX preview under the overlay. FILL_CENTER matches [ImageToViewMapper]. */
@Composable
private fun CameraPreview(modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember { CameraUseCases.preview() }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                preview.setSurfaceProvider(surfaceProvider)
            }
        },
    )
    LaunchedEffect(preview) { CameraUseCases.bind(context, owner, preview) }
    DisposableEffect(preview) {
        onDispose {
            // Unbind on the main thread via the provider future; fire-and-forget.
            val future = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context)
            future.addListener({ runCatching { future.get().unbind(preview) } }, androidx.core.content.ContextCompat.getMainExecutor(context))
        }
    }
}

/** Built-in demo page (no photo): the words drawn on cream paper where their boxes are. */
@Composable
private fun PaperPage(state: LensState, mapper: ImageToViewMapper) {
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().background(AksharColors.Background)) {
        state.page?.lines?.forEach { line ->
            line.words.forEach { word ->
                val r = mapper.map(word.box)
                val fontSize = with(density) { (r.height * 0.62f).toSp() }
                Text(
                    word.text,
                    fontFamily = com.aksharlens.ui.theme.AppFonts.hindi,
                    fontSize = if (fontSize.value > 4f) fontSize else 20.sp,
                    color = AksharColors.TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) },
                )
            }
        }
    }
}

/** Dim mask 0.48 except the active line strip (only while a line is active), teal halo on the focused word, fingertip dot (A7). */
@Composable
private fun LensOverlay(state: LensState, mapper: ImageToViewMapper, modifier: Modifier) {
    Canvas(modifier) {
        val line = state.activeLine
        val page = state.page
        // Dim the page only while a line is highlighted; with no line the page stays clear,
        // so it never looks dark and "stuck" while the lens waits for a finger.
        if (page != null && line != null) {
            val hole = Path()
            run {
                val pad = 6.dp.toPx()
                // Strip spans the whole line width (plus padding), as in the Stitch Live Lens screen.
                val r: PxRect = mapper.map(line.box).inset(pad)
                hole.addRoundRect(RoundRect(r.left, r.top, r.right, r.bottom, CornerRadius(16.dp.toPx())))
            }
            clipPath(hole, clipOp = ClipOp.Difference) { drawRect(AksharColors.LensDim) }
        }
        state.focusedWord?.let { wb ->
            val r = mapper.map(wb.box).inset(4.dp.toPx())
            drawRoundRect(
                color = AksharColors.Primary,
                topLeft = Offset(r.left, r.top),
                size = Size(r.width, r.height),
                cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }
        state.finger?.let { f ->
            val p = mapper.map(f.position)
            val c = Offset(p.x, p.y)
            drawCircle(AksharColors.Primary.copy(alpha = 0.2f), radius = 22.dp.toPx(), center = c)
            drawCircle(AksharColors.Primary.copy(alpha = 0.4f), radius = 10.dp.toPx(), center = c)
        }
    }
}

@Composable
private fun TopGlassBar(demo: Boolean, onExit: () -> Unit, onToggleDemo: (() -> Unit)?) {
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
        IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, com.aksharlens.ui.components.tr("Exit Live Lens"), tint = AksharColors.OnPrimary) }
        Column(
            Modifier.weight(1f).let { m -> if (onToggleDemo != null) m.holdFor(2_000, onToggleDemo) else m },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Akshar", style = AksharType.TitleSm, color = AksharColors.OnPrimary)
            // No "offline" reminder on child screens (Debargha, 2026-12-20); only the demo mark stays.
            if (demo) Text("Demo", style = AksharType.LabelSm, color = AksharColors.PrimarySoft)
        }
        Box(Modifier.size(48.dp))
    }
}

/** Runs [action] after the element is held for [ms] (no visible timer; it just happens). */
private fun Modifier.holdFor(ms: Long, action: () -> Unit): Modifier = pointerInput(ms) {
    detectTapGestures(
        onPress = {
            kotlinx.coroutines.coroutineScope {
                val timer = launch { delay(ms); action() }
                tryAwaitRelease()
                timer.cancel()
            }
        },
    )
}

private const val RECORDING = "Recording the demo page…"

@Composable
private fun BottomControls(
    state: LensState,
    cardShown: Boolean,
    showTorch: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    note: String?,
    modifier: Modifier,
    onToggleLock: () -> Unit,
    onNewPage: (() -> Unit)?,
    onHoldOllie: () -> Unit,
) {
    val newPageLabel = com.aksharlens.ui.components.tr("Read a new page")
    // While a word card is open, Ollie's hint would only compete with it.
    val hint = note ?: LensHints.forState(state).takeUnless { cardShown }
    Column(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (hint != null) {
                Row(
                    Modifier
                        .clip(Shapes.Md)
                        .background(AksharColors.Surface)
                        .border(1.dp, AksharColors.SurfaceBorder, Shapes.Md)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) { Text(hint, style = AksharType.BodyMd, color = AksharColors.TextPrimary) }
            }
            if (showTorch) {
                Row(
                    Modifier.heightIn(min = 48.dp).clip(Shapes.Full)
                        .background(if (torchOn) AksharColors.Secondary else AksharColors.LensGlass)
                        .clickable(role = Role.Button, onClick = onToggleTorch).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (torchOn) Icons.Filled.FlashlightOff else Icons.Filled.FlashlightOn,
                        null,
                        tint = AksharColors.OnPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(if (torchOn) " Light off" else " Light on", style = AksharType.LabelLg, color = AksharColors.OnPrimary)
                }
            }
        }
        if (onNewPage != null && state.page != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Row(
                    Modifier.heightIn(min = 48.dp).clip(Shapes.Full).background(AksharColors.LensGlass)
                        .border(1.dp, AksharColors.OnPrimary.copy(alpha = 0.2f), Shapes.Full)
                        .clickable(role = Role.Button, onClickLabel = newPageLabel, onClick = onNewPage)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Refresh, null, tint = AksharColors.OnPrimary, modifier = Modifier.size(16.dp))
                    Text(" New page", style = AksharType.LabelLg, color = AksharColors.OnPrimary)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Ollie(52.dp, Modifier.holdFor(2_000, onHoldOllie))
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
                    .clickable(role = Role.Button, onClick = onToggleLock).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (state.pageLocked) Icons.Filled.Lock else Icons.Filled.LockOpen, null, tint = AksharColors.OnPrimary, modifier = Modifier.size(16.dp))
                Text(if (state.pageLocked) " Page Locked" else " Lock Page", style = AksharType.LabelLg, color = AksharColors.OnPrimary)
            }
        }
    }
}

private fun animationsOff(context: android.content.Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
