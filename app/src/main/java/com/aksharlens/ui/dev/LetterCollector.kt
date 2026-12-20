package com.aksharlens.ui.dev

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.FlexSquare
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.practise.write.InkLog
import com.aksharlens.ui.practise.write.Pt
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import java.io.File

/**
 * Developer mode: write the letter shown, a to z, as often as you like, to gather real finger
 * handwriting for tuning the letter reader. Samples stay in this app's private files and are
 * copied to the clipboard only when asked; nothing leaves the phone by itself.
 */
@Composable
fun LetterCollector(onBack: () -> Unit) {
    val context = LocalContext.current
    val file = remember { File(context.filesDir, "letter-samples.txt") }
    val saved = remember { mutableStateListOf<String>().also { l -> runCatching { if (file.exists()) l.addAll(file.readLines().filter { it.isNotBlank() }) } } }
    var hindi by remember { mutableStateOf(false) }
    var index by remember { mutableIntStateOf(saved.size) }
    val strokes = remember { mutableStateListOf<List<Pt>>() }
    var redraw by remember { mutableIntStateOf(0) }
    var pad by remember { mutableStateOf(1f to 1f) }
    var copied by remember { mutableStateOf(false) }
    val letter = LetterSamples.letterAt(index, hindi)

    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar("Collect letters", onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                ChoiceChip("English", !hindi, { hindi = false; index = 0; strokes.clear() })
                ChoiceChip("हिंदी", hindi, { hindi = true; index = 0; strokes.clear() })
            }
            Text("Write: $letter", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
            Text("${saved.size} saved. Write it your usual way.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
            FlexSquare(
                0.9f,
                Modifier.clip(Shapes.Md).background(AksharColors.Surface).border(2.dp, AksharColors.SurfaceBorder, Shapes.Md)
                    .onSizeChanged { pad = it.width.toFloat() to it.height.toFloat() }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val stroke = mutableListOf(Pt(down.position.x, down.position.y))
                            strokes += stroke.toList()
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                stroke += Pt(change.position.x, change.position.y)
                                strokes[strokes.lastIndex] = stroke.toList()
                                change.consume()
                            }
                            redraw++
                        }
                    },
            ) {
                check(redraw >= 0)
                val ink = strokes.toList()
                Canvas(Modifier.fillMaxSize()) {
                    for (st in ink) {
                        if (st.size == 1) { drawCircle(AksharColors.TextPrimary, 5f, Offset(st[0].x, st[0].y)); continue }
                        val path = Path()
                        st.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                        drawPath(path, AksharColors.TextPrimary, style = Stroke(10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                AksharButton("Clear", { strokes.clear() }, Modifier.weight(1f), ButtonStyle.Outlined)
                AksharButton("Save and next", {
                    if (strokes.isNotEmpty()) {
                        val line = LetterSamples.line(letter, strokes.toList(), pad.first, pad.second)
                        saved += line
                        runCatching { file.appendText(line + "\n") }
                        strokes.clear()
                        index++
                        copied = false
                    }
                }, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                AksharButton("Skip letter", { strokes.clear(); index++ }, Modifier.weight(1f), ButtonStyle.Outlined)
                AksharButton(if (copied) "Copied" else "Copy all", {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    com.aksharlens.core.debug.SensitiveClip.set(cm, "Akshar letters", saved.joinToString("\n"))
                    copied = true
                }, Modifier.weight(1f), ButtonStyle.Outlined)
            }
            AksharButton("Delete saved letters", {
                saved.clear(); runCatching { file.delete() }; index = 0; copied = false
            }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
        }
    }
}

/** Pure helpers for [LetterCollector], so the format is tested on the JVM. */
object LetterSamples {
    /** a..z in a shuffled but fixed order, so a short session still covers many letters. */
    val ORDER: List<Char> = "aqzgfjtbdpkyeiolrhmnusvwcx".toList()

    /** Hindi: vowels, consonants, then the matras on a few consonants. */
    val HINDI: List<String> = listOf(
        "अ", "आ", "इ", "ई", "उ", "ऊ", "ए", "ऐ", "ओ", "औ",
        "क", "ख", "ग", "घ", "च", "छ", "ज", "झ", "ट", "ठ", "ड", "ढ", "ण", "त", "थ", "द", "ध", "न",
        "प", "फ", "ब", "भ", "म", "य", "र", "ल", "व", "श", "ष", "स", "ह",
        "का", "कि", "की", "कु", "कू", "के", "कै", "को", "कौ", "मा", "रि", "सी", "लु", "नू", "बे", "पो",
    )

    fun letterAt(i: Int, hindi: Boolean = false): String =
        if (hindi) HINDI[((i % HINDI.size) + HINDI.size) % HINDI.size]
        else ORDER[((i % ORDER.size) + ORDER.size) % ORDER.size].toString()

    /** "L1\t<letter>\t<pad w>x<pad h>\t<ink in pad units 0..99>" (strokes as in [InkLog]). */
    fun line(letter: String, strokes: List<List<Pt>>, padW: Float, padH: Float): String =
        "L1\t$letter\t${padW.toInt()}x${padH.toInt()}\t" + InkLog.encodeInBox(strokes, padW, padH)
}
