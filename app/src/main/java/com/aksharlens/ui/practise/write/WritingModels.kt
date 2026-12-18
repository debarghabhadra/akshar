package com.aksharlens.ui.practise.write

import android.content.Context
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.ui.practise.trace.GlyphRender
import com.aksharlens.ui.practise.trace.TraceGuides
import com.aksharlens.ui.practise.trace.TraceLetterData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Builds and keeps the handwriting recogniser's templates (plan W6): stroke guides, thinned
 * letters from the bundled fonts, and this child's own letters (PersonalInk, a private file).
 * Everything stays on the phone.
 */
object WritingModels {
    private val lock = Any()
    private val fontTemplates = HashMap<String, List<HandwritingRecognizer.Template>>()
    private var ink: PersonalInk? = null

    private fun file(context: Context) = File(context.applicationContext.filesDir, "handwriting-2.txt")

    /** The first version could learn a near-miss letter as the meant one; its samples are dropped. */
    private fun oldFile(context: Context) = File(context.applicationContext.filesDir, "handwriting.txt")

    fun personal(context: Context): PersonalInk = synchronized(lock) {
        runCatching { oldFile(context).delete() }
        ink ?: runCatching { PersonalInk.decode(file(context).takeIf { it.exists() }?.readText().orEmpty()) }
            .getOrElse { PersonalInk() }.also { ink = it }
    }

    fun save(context: Context) {
        val text = synchronized(lock) { ink?.encode() } ?: return
        runCatching { file(context).writeText(text) }.onFailure { DevLog.w("ui", "handwriting not saved: ${it.message}") }
    }

    /** "Delete all data". */
    fun clear(context: Context) = synchronized(lock) {
        ink?.clear()
        ink = PersonalInk()
        file(context).delete()
        oldFile(context).delete()
    }

    /** A recogniser that knows [units] (and, for English, all letters). Call off the main thread. */
    suspend fun recognizer(context: Context, lang: Lang, units: Collection<String>): HandwritingRecognizer = withContext(Dispatchers.Default) {
        val hindi = lang == Lang.HINDI
        val keys = LinkedHashSet<String>()
        if (!hindi) keys += ('a'..'z').map { it.toString() }
        units.forEach { keys += WriteCandidates.forUnit(it, hindi) }
        val typeface = GlyphRender.typefaceFor(context, lang)
        val templates = keys.associateWith { k ->
            val guide = TraceGuides.forLetter(k).map { s -> s.points.map { Pt(it.x, it.y) } }
            val fromGuide = if (guide.isEmpty()) emptyList() else HandwritingRecognizer.Template.withSlants(guide)
            val print = if (hindi) emptyList() else PrintShapes.forLetter(k)
            val fromPrint = if (print.isEmpty()) emptyList() else HandwritingRecognizer.Template.withSlants(print)
            val drawn = if (hindi) hindiInk(context)?.strokesFor(k).orEmpty() else emptyList()
            val fromData = if (drawn.isEmpty()) emptyList() else HandwritingRecognizer.Template.withSlants(drawn)
            fromGuide + fromPrint + fromData + fontTemplate(k, typeface)
        }
        HandwritingRecognizer(templates).with(personal(context).templates().filterKeys { it in keys })
    }

    @Volatile private var hindiInk: HindiInkTemplates? = null

    /** Hand-drawn Hindi shapes from the Letter Trace data, read once; null if the file is missing. */
    private fun hindiInk(context: Context): HindiInkTemplates? {
        hindiInk?.let { return it }
        return runCatching {
            val text = context.assets.open(TraceLetterData.ASSET).bufferedReader().use { it.readText() }
            HindiInkTemplates.fromTraceData(TraceLetterData.parse(text))
        }.onFailure { DevLog.w("ui", "Hindi handwriting shapes not loaded: ${it.message}") }
            .getOrNull()?.also { hindiInk = it }
    }

    private fun fontTemplate(unit: String, typeface: android.graphics.Typeface): List<HandwritingRecognizer.Template> {
        synchronized(lock) { fontTemplates[unit]?.let { return it } }
        val t = runCatching {
            val mask = GlyphRender(unit, typeface).mask(100f, 100f, cols = 40)
            val pts = Ink.skeleton(mask.cols, mask.rows, mask.cellsCopy())
            if (pts.size < 4) emptyList() else listOf(HandwritingRecognizer.Template.fromPoints(pts))
        }.getOrElse { emptyList() }
        synchronized(lock) { fontTemplates[unit] = t }
        return t
    }
}
