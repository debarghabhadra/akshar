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
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Source { COPIED, DICTATED, FREE }
private enum class Stage { CHOOSE, PHOTO, READING, CONFIRM, THANKS }

/** One row on the grown-up confirm screen. */
private class PairRow(intended: String, written: String) {
    var intended by mutableStateOf(intended)
    var written by mutableStateOf(written)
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
                                val written = if (bmp == null) emptyList() else readWords(bmp)
                                bmp?.recycle()
                                DevLog.i("ui", "writing photo: ${written.size} words read")
                                rows.clear()
                                rows += pairRows(source, dictated, written, graph)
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
                            val pairs = rows.filter { it.intended.isNotBlank() && it.written.isNotBlank() }.map { it.intended.trim() to it.written.trim() }
                            val checks = WritingCheck.checkAll(pairs)
                            val signals = Signals.writing(checks, dictation = source != Source.FREE)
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
                    val right = rows.filter { it.intended.isNotBlank() && it.intended.trim().equals(it.written.trim(), ignoreCase = true) }
                    if (right.isNotEmpty()) {
                        Text(
                            "Written just right: " + right.joinToString(", ") { it.written.trim() },
                            style = AksharType.BodyMd, color = AksharColors.SageGreen, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    rows.forEachIndexed { i, r ->
                        if (r in right) return@forEachIndexed
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(r.intended, { r.intended = it }, Modifier.weight(1f), singleLine = true, textStyle = AksharType.BodyMd,
                                placeholder = { Text("meant", style = AksharType.LabelMd, color = AksharColors.TextSecondary) })
                            Text("came out as", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
                            OutlinedTextField(r.written, { r.written = it }, Modifier.weight(1f), singleLine = true, textStyle = AksharType.BodyMd)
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
private suspend fun readWords(bmp: Bitmap): List<String> = withContext(Dispatchers.Default) {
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
        best
    } catch (e: Exception) {
        DevLog.w("ui", "writing OCR stopped: ${e.message}")
        emptyList()
    } finally {
        reader.close()
    }
}

private fun pairRows(source: Source, dictated: String, written: List<String>, graph: AppGraph): List<PairRow> = when (source) {
    Source.COPIED -> WordPairing.align(RecentPage.words, written).map { PairRow(it.first, it.second) }
    Source.DICTATED -> WordPairing.align(dictated.split(Regex("\\s+")), written).map { PairRow(it.first, it.second) }
    Source.FREE -> {
        val vocab = Lang.entries.flatMap { WriteWords.forLang(it) } + Curriculum.soundWords.values.flatten() + RecentPage.words +
            graph.app.let { SkillMemory.get(it).skills.value.keys.filter { k -> k.kind == SkillKind.WORD || k.kind == SkillKind.WRITE_WORD }.map { k -> k.key } }
        WordPairing.guess(written, vocab).map { PairRow(it.first.orEmpty(), it.second) }
    }
}.ifEmpty { listOf(PairRow("", "")) }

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
