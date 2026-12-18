package com.aksharlens.ui.practise.write

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.progress.Curriculum
import com.aksharlens.data.progress.Lookalikes
import com.aksharlens.data.progress.RecentPage
import com.aksharlens.data.progress.Signal
import com.aksharlens.data.progress.Signals
import com.aksharlens.data.progress.SkillKind
import com.aksharlens.data.progress.SkillMemory
import com.aksharlens.data.progress.WordCheck
import com.aksharlens.data.progress.WordPairing
import com.aksharlens.data.progress.WritingCheck
import com.aksharlens.data.handwriting.HandwritingReader
import com.aksharlens.data.handwriting.HandwrittenWord
import com.aksharlens.data.handwriting.KnownWordCheck
import com.aksharlens.data.handwriting.WayUp
import com.aksharlens.data.handwriting.PageWord
import com.aksharlens.data.handwriting.WritingPage
import com.aksharlens.data.handwriting.WritingPageStore
import androidx.compose.runtime.DisposableEffect
import com.aksharlens.data.progress.recordAll
import com.aksharlens.lens.camera.StillPhoto
import com.aksharlens.lens.camera.StillPhotoPreview
import com.aksharlens.lens.ocr.MlKitPageReader
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.PinnedActionsColumn
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.components.WrittenWordLine
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Source { COPIED, DICTATED, FREE }
private enum class Stage { CHOOSE, PHOTO, READING, CONFIRM, THANKS }

/**
 * One row on the grown-up confirm screen. [read] is the handwriting reader's own reading of the
 * word (null when typed or read by ML Kit): its backwards letters and "Please check" only apply
 * while the written word is still as the reader read it.
 */
private class PairRow(intended: String, written: String, val read: HandwrittenWord? = null) {
    var intended by mutableStateOf(intended)
    var written by mutableStateOf(written)
    val guessed = read != null && read.maybeMeant.isNotEmpty() && intended == read.maybeMeant.first()
    val asRead: Boolean get() = read != null && written.trim() == read.written
    val backwards: List<Int> get() = if (asRead) read!!.backwards else emptyList()
    val unsure: Boolean get() = asRead && !read!!.sure
}

/**
 * "Check my writing" (plan W3/W4): a grown-up photographs a page the child wrote, confirms the
 * words, and the patterns go into skill memory. The photo is never saved. The child sees only
 * Ollie's thank-you and what they will practise; the word-by-word view is for grown-ups.
 */
@Composable
fun WritingPhotoScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(Stage.CHOOSE) }
    var source by remember { mutableStateOf(Source.FREE) }
    var dictated by remember { mutableStateOf("") }
    val rows = remember { mutableStateListOf<PairRow>() }
    var practise by remember { mutableStateOf<List<String>>(emptyList()) }
    var note by remember { mutableStateOf<String?>(null) }
    // Kept for the whole screen: the camera must stay bound until the photo is taken.
    val photo = remember { StillPhoto() }
    var taking by remember { mutableStateOf(false) }
    // The handwriting reader (English): loaded once when the screen opens, closed when it goes.
    val handwriting = remember { HandwritingHolder() }
    DisposableEffect(Unit) { onDispose { handwriting.close() } }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    AksharScreen {
        // The buttons for each step are pinned at the bottom; the word list scrolls.
        PinnedActionsColumn(
            top = { TopBar("Show Ollie my writing", onBack) },
            actions = {
                when (stage) {
                    Stage.PHOTO -> {
                        if (!granted) AksharButton("Allow camera", { ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth(), ButtonStyle.Teal)
                        if (granted) AksharButton(if (taking) "Taking the photo…" else "Take the photo", {
                            if (taking) return@AksharButton
                            taking = true
                            scope.launch {
                                // Take the photo while the preview (and its camera) is still on screen.
                                val bmp = photo.take()
                                taking = false
                                stage = Stage.READING
                                val read = if (bmp == null) PhotoRead(emptyList(), null) else readWords(bmp, handwriting, context)
                                bmp?.recycle()
                                val written = read.words
                                DevLog.i("ui", "writing photo: ${written.size} words read" + if (read.hand != null) " (handwriting reader)" else "")
                                rows.clear()
                                rows += pairRows(source, dictated, read, graph)
                                note = when {
                                    bmp == null -> "The photo didn't work. You can type the words instead."
                                    written.isEmpty() -> "Ollie couldn't read this page. You can type the words instead."
                                    else -> null
                                }
                                stage = Stage.CONFIRM
                            }
                        }, Modifier.fillMaxWidth())
                        AksharButton("Type the words instead", { rows.clear(); rows += PairRow("", ""); stage = Stage.CONFIRM }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    }
                    Stage.CONFIRM -> {
                        AksharButton("Add a word", { rows += PairRow("", "") }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                        AksharButton("Save to Ollie's lessons", {
                            val kept = rows.filter { it.intended.isNotBlank() && it.written.isNotBlank() }
                            val pairs = kept.map { it.intended.trim() to it.written.trim() }
                            val checks = WritingCheck.checkAll(pairs)
                            val signals = Signals.writing(checks, dictation = source != Source.FREE) +
                                Signals.backwards(kept.filter { it.backwards.isNotEmpty() }.map { it.written.trim() to it.backwards })
                            // The parent report shows this page word by word (written, meant, what changed).
                            WritingPageStore.get(context).write(WritingPage(System.currentTimeMillis(), kept.map {
                                PageWord(it.intended.trim(), it.written.trim(), it.backwards, sure = !it.unsure, guessed = it.guessed && it.intended == it.read?.maybeMeant?.firstOrNull())
                            }))
                            SkillMemory.get(context).recordAll(signals)
                            DevLog.i("ui", "writing check saved: ${pairs.size} words, ${signals.size} signals")
                            practise = practiseCards(signals)
                            stage = Stage.THANKS
                        }, Modifier.fillMaxWidth())
                    }
                    Stage.THANKS -> {
                        AksharButton("Done", onBack, Modifier.fillMaxWidth())
                    }
                    else -> Unit
                }
            },
        ) {
            when (stage) {
                Stage.CHOOSE -> {
                    OllieSays("Show me your writing! A grown-up can help take the photo.", Modifier.fillMaxWidth())
                    Text("For grown-ups: what did your child write?", style = AksharType.TitleSm, color = AksharColors.TextPrimary, modifier = Modifier.fillMaxWidth())
                    if (RecentPage.words.isNotEmpty()) {
                        AksharButton("They copied the page we just read", { source = Source.COPIED; stage = Stage.PHOTO }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    }
                    OutlinedTextField(
                        value = dictated, onValueChange = { dictated = it },
                        textStyle = AksharType.BodyMd,
                        placeholder = { Text("Words you read out to them (type them here)", style = AksharType.BodyMd, color = AksharColors.TextSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (dictated.isNotBlank()) {
                        AksharButton("Words I read out", { source = Source.DICTATED; stage = Stage.PHOTO }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
                    }
                    AksharButton("Their own writing", { source = Source.FREE; stage = Stage.PHOTO }, Modifier.fillMaxWidth())
                    Text("The photo stays on this phone and is not saved.", style = AksharType.LabelMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                }
                Stage.PHOTO -> {
                    Text("Hold the phone above the page so all the words fit.", style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                    if (granted) {
                        Box(Modifier.fillMaxWidth().heightIn(max = 380.dp).aspectRatio(3f / 4f, matchHeightConstraintsFirst = true).clip(Shapes.Lg)) {
                            StillPhotoPreview(photo, Modifier.fillMaxSize())
                        }
                    } else {
                        OllieSays("I need the camera to see your writing. The photo stays on this phone.", Modifier.fillMaxWidth())
                    }
                }
                Stage.READING -> {
                    Spacer(Modifier.height(40.dp))
                    Ollie(100.dp)
                    Text("Ollie is reading your writing…", style = AksharType.TitleMd, color = AksharColors.TextPrimary)
                }
                Stage.CONFIRM -> {
                    Text("For grown-ups: check each word", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary, modifier = Modifier.fillMaxWidth())
                    Text(
                        "Left: the word they meant. Right: how it came out on the page. Fix anything Ollie misread. Remove words you're not sure about.",
                        style = AksharType.BodyMd, color = AksharColors.TextSecondary,
                    )
                    note?.let { Text(it, style = AksharType.LabelLg, color = AksharColors.TextSecondary) }
                    // Words written just as meant need no checking: list them on one line, not as rows.
                    val right = rows.filter { it.intended.isNotBlank() && it.intended.trim().equals(it.written.trim(), ignoreCase = true) && it.backwards.isEmpty() && !it.unsure }
                    if (right.isNotEmpty()) {
                        Text(
                            "Written just right: " + right.joinToString(", ") { it.written.trim() },
                            style = AksharType.BodyMd, color = AksharColors.SageGreen, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    rows.forEachIndexed { i, r ->
                        if (r in right) return@forEachIndexed
                        // The word as it is on the page, so the grown-up checks Ollie's reading
                        // against the writing itself (kept in memory only, never saved).
                        r.read?.image?.let { img ->
                            Image(
                                img.asImageBitmap(), contentDescription = "The word as written on the page",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.heightIn(max = 64.dp).clip(Shapes.Sm),
                            )
                        }
                        if (r.read != null && r.written.isBlank()) {
                            Text("Ollie couldn't read this one. Type what you see, or remove it.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                        } else if (r.read != null) {
                            // What Ollie read: changed letters highlighted, backwards letters shown
                            // mirrored, "Please check" when the reading was not sure.
                            WrittenWordLine(
                                meant = r.intended, written = r.written, backwards = r.backwards, unsure = r.unsure,
                                maybe = if (source == Source.FREE) r.read.maybeMeant else emptyList(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(r.intended, { r.intended = it }, Modifier.weight(1f), singleLine = true, textStyle = AksharType.BodyMd,
                                placeholder = { Text("meant", style = AksharType.LabelMd, color = AksharColors.TextSecondary) })
                            Text("came out as", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
                            OutlinedTextField(r.written, { r.written = it }, Modifier.weight(1f), singleLine = true, textStyle = AksharType.BodyMd,
                                placeholder = { Text("written", style = AksharType.LabelMd, color = AksharColors.TextSecondary) })
                            IconButton({ rows.removeAt(i) }, Modifier.size(48.dp)) { Icon(Icons.Filled.Close, "Remove this word", tint = AksharColors.TextSecondary) }
                        }
                    }
                }
                Stage.THANKS -> {
                    Spacer(Modifier.height(16.dp))
                    Ollie(120.dp)
                    Text("Thanks for showing me your writing!", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary, textAlign = TextAlign.Center)
                    if (practise.isNotEmpty()) {
                        Text("Let's practise these together:", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
                        practise.forEach { p ->
                            AksharCard(Modifier.fillMaxWidth()) { Text(p, style = AksharType.TitleSm, color = AksharColors.TextPrimary) }
                        }
                    } else {
                        Text("Keep writing, it's lovely to see!", style = AksharType.BodyMd, color = AksharColors.TextSecondary)
                    }
                }
            }
        }
    }
}

/**
 * OCR the photo with the bundled models; words in reading order. A notebook is often photographed
 * sideways, so when the upright pass finds little, the photo is also read turned 90° each way and
 * the reading with the most letters wins.
 */
/** Words read from the photo; [hand]: the handwriting reader's words, when it read the page. */
private class PhotoRead(val words: List<String>, val hand: List<HandwrittenWord>?)

/** Loads the handwriting reader once, off the main thread, and closes it with the screen. */
private class HandwritingHolder {
    private var reader: HandwritingReader? = null
    private var tried = false
    @Synchronized fun get(context: android.content.Context): HandwritingReader? {
        if (!tried) { tried = true; reader = HandwritingReader.open(context.applicationContext) }
        return reader
    }
    @Synchronized fun close() { reader?.close(); reader = null }
}

/**
 * English handwriting goes to the handwriting reader (trained for children's writing, keeps the
 * spelling as written, spots backwards letters). Hindi, and any page it can't read, stay with
 * the bundled ML Kit reading. ML Kit's pass also finds which way round the page is.
 */
private suspend fun readWords(bmp: Bitmap, holder: HandwritingHolder, context: android.content.Context): PhotoRead = withContext(Dispatchers.Default) {
    val (words, deg) = readWordsMlKit(bmp)
    val hindi = words.count { w -> w.any { it in '\u0900'..'\u097F' } }
    if (hindi * 2 > words.size && words.isNotEmpty()) return@withContext PhotoRead(words, null)
    val hand = runCatching {
        val reader = holder.get(context) ?: return@runCatching null
        fun readAt(d: Float): List<HandwrittenWord> {
            val img = if (d % 360f == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, android.graphics.Matrix().apply { postRotate(d) }, true)
            return try { reader.read(img) } finally { if (img !== bmp) img.recycle() }
        }
        // ML Kit's "most letters" guess of which way up the page is can be fooled by handwriting
        // (upside-down writing still gives it plenty of letters), so our reader reads the page
        // both ways round and keeps the way it reads more confidently.
        val a = readAt(deg)
        val b = readAt(deg + 180f)
        val ca = WayUp.confidence(a.map { it.written.length to it.conf })
        val cb = WayUp.confidence(b.map { it.written.length to it.conf })
        DevLog.i("ui", "writing photo: upright %.2f, turned %.2f".format(ca, cb))
        if (cb > ca) b else a
    }.onFailure { DevLog.w("ui", "handwriting reader stopped: ${it.message}") }.getOrNull()
    if (hand.isNullOrEmpty()) PhotoRead(words, null) else PhotoRead(hand.map { it.written }, hand)
}

/** ML Kit reading and the turn (degrees) that read best. */
private suspend fun readWordsMlKit(bmp: Bitmap): Pair<List<String>, Float> = withContext(Dispatchers.Default) {
    val reader = MlKitPageReader()
    fun letters(words: List<String>) = PhotoReading.letters(words)
    suspend fun readOf(img: Bitmap): List<String> =
        PhotoReading.fixAll(ReadingOrder.order(reader.read(img, System.currentTimeMillis()).words.map { it.text to it.box }))
    suspend fun readAt(deg: Float): List<String> {
        val img = if (deg == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
        return try {
            readOf(img)
        } finally {
            if (img !== bmp) img.recycle()
        }
    }
    try {
        var best = readAt(0f)
        var bestDeg = 0f
        // Short pages are often photographed sideways: try every way round and keep the best.
        if (letters(best) < 40) {
            for (deg in listOf(90f, 270f, 180f)) {
                val words = readAt(deg)
                if (letters(words) > letters(best)) { best = words; bestDeg = deg }
            }
        }
        // Faint pencil: read a high-contrast grey copy (the best way round) too, and keep the better reading.
        if (letters(best) < 40) {
            runCatching {
                val turned = if (bestDeg == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, android.graphics.Matrix().apply { postRotate(bestDeg) }, true)
                val px = IntArray(turned.width * turned.height)
                turned.getPixels(px, 0, turned.width, 0, 0, turned.width, turned.height)
                val clear = Bitmap.createBitmap(PhotoReading.enhance(px), turned.width, turned.height, Bitmap.Config.ARGB_8888)
                if (turned !== bmp) turned.recycle()
                try { readOf(clear) } finally { clear.recycle() }
            }.onFailure { DevLog.w("ui", "writing OCR, high-contrast pass stopped: ${it.message}") }
                .getOrNull()?.let { if (letters(it) > letters(best)) best = it }
        }
        best to bestDeg
    } catch (e: Exception) {
        DevLog.w("ui", "writing OCR stopped: ${e.message}")
        emptyList<String>() to 0f
    } finally {
        reader.close()
    }
}

private fun pairRows(source: Source, dictated: String, read: PhotoRead, graph: AppGraph): List<PairRow> {
    val written = read.words
    val hand = read.hand
    // Words the app knows were meant: pair them, then give each pair the reader's details back.
    fun withDetails(meant: List<String>, pairs: () -> List<Pair<String, String>>): List<PairRow> {
        if (hand == null) return pairs().map { PairRow(it.first, it.second) }
        return knownRows(meant.filter { WritingCheck.normalise(it).isNotEmpty() }, hand)
    }
    return when (source) {
        Source.COPIED -> withDetails(RecentPage.words) { WordPairing.align(RecentPage.words, written) }
        Source.DICTATED -> dictated.split(Regex("\\s+")).let { m -> withDetails(m) { WordPairing.align(m, written) } }
        // Free writing read by the handwriting reader: its guesser (trained on real children's
        // spelling mistakes) suggests the meant word, but only fills it in when the letters were
        // read clearly; a word Ollie could hardly read is left for the grown-up to type.
        Source.FREE -> if (hand != null) hand.map { w ->
            PairRow(if (w.sure) w.maybeMeant.firstOrNull().orEmpty() else "", if (w.guess) "" else w.written, w)
        } else freeRows(written, graph)
    }.ifEmpty { listOf(PairRow("", "")) }
}

/**
 * Meant words known: each one is checked against the ink of the word paired with it (which
 * spelling of the meant word the ink fits best), instead of trusting the free reading. A meant
 * word with no written word is left for the grown-up.
 */
private fun knownRows(meant: List<String>, hand: List<HandwrittenWord>): List<PairRow> {
    val pairs = KnownWordCheck.pair(meant, hand.map { it.written }) { i, j ->
        val w = hand[j]
        w.evidence?.let { KnownWordCheck.check(it, meant[i], w.written) } ?: KnownWordCheck.Checked(w.written, w.sure)
    }
    return meant.indices.map { i ->
        val p = pairs[i] ?: return@map PairRow(meant[i], "")
        val w = hand[p.first]; val c = p.second
        val checked = w.copy(
            written = c.spelling, sure = c.sure,
            backwards = if (c.spelling.length == w.written.length) w.backwards else emptyList(),
            conf = if (c.sure) 1.0 else w.conf,
        )
        PairRow(meant[i], c.spelling, checked)
    }
}

private fun freeRows(written: List<String>, graph: AppGraph): List<PairRow> = run {
    val vocab = Lang.entries.flatMap { WriteWords.forLang(it) } + Curriculum.soundWords.values.flatten() + RecentPage.words +
        graph.app.let { SkillMemory.get(it).skills.value.keys.filter { k -> k.kind == SkillKind.WORD || k.kind == SkillKind.WRITE_WORD }.map { k -> k.key } }
    WordPairing.guess(written, vocab).map { PairRow(it.first.orEmpty(), it.second) }
}

/** Child-friendly practice cards, at most three, from the patterns found. */
private fun practiseCards(signals: List<Signal>): List<String> = signals.mapNotNull { s ->
    when (s.id.kind) {
        SkillKind.LOOKALIKE -> "Letters ${s.id.label}"
        SkillKind.MATRA -> "Matras ${s.id.label}"
        SkillKind.SPELLING -> if (s.id.key == "order" || s.id.key == "reversed") "Putting letters in order" else "Words with \"${s.id.key.substringBefore('|')}\""
        else -> null
    }
}.distinct().take(3).ifEmpty {
    signals.filter { it.id.kind == SkillKind.WRITE_WORD && it.outcome != com.aksharlens.data.progress.Outcome.EASY }.take(3).map { "Writing \"${it.id.key}\"" }
}
