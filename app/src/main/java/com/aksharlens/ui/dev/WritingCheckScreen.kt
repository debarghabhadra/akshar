package com.aksharlens.ui.dev

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.handwriting.HandwritingReader
import com.aksharlens.data.handwriting.PageScore
import com.aksharlens.data.handwriting.TestSheet
import com.aksharlens.data.handwriting.TestSheets
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.SectionLabel
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One photo of a sheet, as the phone's own reader read it. */
private class SheetPhoto(val sheet: Int, val read: String, val result: PageScore, val ms: Long, val how: String)

/**
 * Developer mode › Writing reader check: the team photographs the printed dictation sheets
 * (planned misspellings, so the right answer is known) and this screen runs the app's own
 * Show Ollie my writing reader on them and counts how many words came out exactly as written.
 * Grown-up only, behind the parent gate and Developer mode. Photos are read in memory and not
 * kept; Copy all puts the lines on this phone's clipboard only.
 */
@Composable
fun WritingCheckScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheets = remember { runCatching { TestSheets.parse(context.assets.open("handwriting/test_sheets.txt").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList()) }
    val cleanPhoto by LocalSettings.get(context).cleanWritingPhoto.collectAsState()
    var sheet by remember { mutableStateOf(1) }
    val done = remember { mutableStateListOf<SheetPhoto>() }
    var busy by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val reader = remember { ReaderHolder() }
    DisposableEffect(Unit) { onDispose { reader.close() } }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        val target = sheets.firstOrNull { it.number == sheet } ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            for ((k, uri) in uris.withIndex()) {
                busy = "Reading photo ${k + 1} of ${uris.size}…"
                val one = withContext(Dispatchers.Default) { readOne(context, uri, target, reader, cleanPhoto) }
                if (one != null) done += one else DevLog.w("ui", "writing check: photo ${k + 1} could not be read")
            }
            busy = null
        }
    }

    AksharScreen {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
            TopBar("Writing reader check", onBack)
            Text(
                "Print the dictation sheets, write each one by hand exactly as printed (the spelling mistakes are on purpose), " +
                    "photograph it, then pick the sheet number and the photos here.",
                style = AksharType.BodyMd, color = AksharColors.TextSecondary,
            )
            SectionLabel("Sheet")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                sheets.forEach { s -> ChoiceChip("${s.number}", sheet == s.number, { sheet = s.number }, style = AksharType.LabelLg) }
            }
            sheets.firstOrNull { it.number == sheet }?.let { s ->
                AksharCard(Modifier.fillMaxWidth()) {
                    Column { s.lines.forEach { l -> Text(l.joinToString(" ") { it.first }, style = AksharType.BodyMd, color = AksharColors.TextPrimary) } }
                }
            }
            AksharButton(busy ?: "Pick photos of sheet $sheet", {
                if (busy == null) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, Modifier.fillMaxWidth(), icon = Icons.Filled.PhotoLibrary)
            if (done.isNotEmpty()) {
                val total = done.fold(PageScore()) { a, p -> a + p.result }
                SectionLabel("All photos (${done.size})")
                AksharCard(Modifier.fillMaxWidth()) { Text(total.summary(), style = AksharType.BodyMd, color = AksharColors.TextPrimary) }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                    AksharButton(if (copied) "Copied" else "Copy all", {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        com.aksharlens.core.debug.SensitiveClip.set(cm, "Akshar writing check", report(done, total, cleanPhoto))
                        copied = true
                    }, Modifier.weight(1f), ButtonStyle.Outlined, Icons.Filled.ContentCopy)
                    AksharButton("Clear", { done.clear(); copied = false }, Modifier.weight(1f), ButtonStyle.Outlined, Icons.Filled.DeleteSweep)
                }
                done.asReversed().forEach { p ->
                    AksharCard(Modifier.fillMaxWidth()) {
                        Column {
                            Text("Sheet ${p.sheet} · ${p.result.wordsOk}/${p.result.words} words · ${p.ms / 100 / 10.0} s · ${p.how}", style = AksharType.TitleSm, color = AksharColors.TextPrimary)
                            Text(p.read, style = AksharType.LabelMd.copy(fontFamily = FontFamily.Monospace), color = AksharColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

private class ReaderHolder {
    private var r: HandwritingReader? = null
    private var tried = false
    @Synchronized fun get(context: Context): HandwritingReader? {
        if (!tried) { tried = true; r = HandwritingReader.open(context.applicationContext) }
        return r
    }
    @Synchronized fun close() { r?.close(); r = null }
}

private fun readOne(context: Context, uri: Uri, sheet: TestSheet, holder: ReaderHolder, clean: Boolean): SheetPhoto? = runCatching {
    val reader = holder.get(context) ?: return null
    val bmp = loadPhoto(context, uri) ?: return null
    val t0 = System.currentTimeMillis()
    val words = try { reader.read(bmp, guessMeant = false, cleanPage = clean) } finally { bmp.recycle() }
    val ms = System.currentTimeMillis() - t0
    val result = PageScore.of(sheet.words, words.map { it.written to it.sure })
    SheetPhoto(sheet.number, words.joinToString(" ") { it.written }, result, ms, reader.lastHow)
}.onFailure { DevLog.w("ui", "writing check stopped: ${it.message}") }.getOrNull()

/** The photo the way the camera held it, at most 2048 px on its long side (as the Show Ollie camera takes it). */
private fun loadPhoto(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? {
    val cr = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val deg = cr.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
    if (deg == 0f && scale == 1f) return raw
    val m = Matrix().apply { postScale(scale, scale); postRotate(deg) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
}

private fun report(done: List<SheetPhoto>, total: PageScore, clean: Boolean): String = buildString {
    appendLine("Akshar writing reader check (${done.size} photos, clean-up ${if (clean) "on" else "off"})")
    appendLine("ALL: ${total.summary()}")
    for ((i, p) in done.withIndex()) {
        appendLine("${i + 1}. sheet ${p.sheet} | ${p.result.summary()} | ${p.ms} ms | ${p.how}")
        appendLine("   read: ${p.read}")
    }
}
