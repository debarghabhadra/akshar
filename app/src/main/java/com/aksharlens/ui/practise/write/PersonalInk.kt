package com.aksharlens.ui.practise.write

/**
 * The child's own letters, kept to help the recogniser learn their handwriting (plan W6).
 * Up to [PER_LETTER] recent samples per letter, as normalised points. Lives in the app's private
 * files with the skill memory; "Delete all data" clears it. Pure codec + store logic.
 */
class PersonalInk(private val samples: MutableMap<String, MutableList<List<Pt>>> = mutableMapOf()) {

    fun add(letter: String, strokes: List<List<Pt>>) {
        val (pts, _) = Ink.normalise(Ink.resample(strokes, 32))
        if (pts.size < 2) return
        val list = samples.getOrPut(letter) { mutableListOf() }
        list += pts
        while (list.size > PER_LETTER) list.removeAt(0)
    }

    fun count(letter: String): Int = samples[letter]?.size ?: 0

    fun templates(): Map<String, List<HandwritingRecognizer.Template>> =
        samples.mapValues { (_, l) -> l.map { HandwritingRecognizer.Template.fromPoints(it, Ink.normalisedLength(listOf(it))).copy(personal = true) } }

    fun clear() = samples.clear()

    /** One line per sample: "v1\t<letter>\tx,y;x,y;...". Letters are plain text (no tabs). */
    fun encode(): String = buildString {
        for ((k, list) in samples) for (pts in list) {
            append("v1\t").append(k).append('\t')
            append(pts.joinToString(";") { "${fmt(it.x)},${fmt(it.y)}" })
            append('\n')
        }
    }

    companion object {
        const val PER_LETTER = 5

        private fun fmt(v: Float) = ((v * 1000).toInt() / 1000f).toString()

        fun decode(text: String): PersonalInk {
            val map = mutableMapOf<String, MutableList<List<Pt>>>()
            for (line in text.lineSequence()) {
                val parts = line.split('\t')
                if (parts.size != 3 || parts[0] != "v1") continue
                val pts = parts[2].split(';').mapNotNull { p ->
                    val xy = p.split(',')
                    val x = xy.getOrNull(0)?.toFloatOrNull()
                    val y = xy.getOrNull(1)?.toFloatOrNull()
                    if (x == null || y == null) null else Pt(x, y)
                }
                if (pts.size >= 2) map.getOrPut(parts[1]) { mutableListOf() } += pts
            }
            map.values.forEach { while (it.size > PER_LETTER) it.removeAt(0) }
            return PersonalInk(map)
        }
    }
}
