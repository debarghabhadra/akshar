package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/**
 * Plain-text file format for the skill memory (no JSON library needed, easy to unit-test):
 *   v1
 *   s <kind> <lang> <key> <strength> <tries> <firstMs> <lastMs> <history>
 *   d <epochDay> <practiseMs>
 * Fields are tab-separated and %-escaped. History is "atMs:OUTCOME:detail" joined by ';'.
 * Unknown or broken lines are skipped, so an old or damaged file never crashes the app.
 */
object SkillCodec {
    private const val HEADER = "v1"

    fun encode(skills: Collection<SkillState>, days: Map<Long, Long>): String = buildString {
        appendLine(HEADER)
        for (s in skills) {
            val hist = s.history.joinToString(";") { a -> "${a.atMs}:${a.outcome.name}:${esc(a.detail ?: "")}" }
            appendLine(listOf("s", s.id.kind.name, s.id.lang.name, esc(s.id.key), s.strength.toString(), s.tries.toString(), s.firstMs.toString(), s.lastMs.toString(), esc(hist)).joinToString("\t"))
        }
        for ((day, ms) in days.toSortedMap()) appendLine("d\t$day\t$ms")
    }

    fun decode(text: String): Pair<List<SkillState>, Map<Long, Long>> {
        val skills = mutableListOf<SkillState>()
        val days = mutableMapOf<Long, Long>()
        val lines = text.lines()
        if (lines.firstOrNull()?.trim() != HEADER) return skills to days
        for (line in lines.drop(1)) {
            val f = line.split('\t')
            runCatching {
                when (f[0]) {
                    "s" -> {
                        val id = SkillId(SkillKind.valueOf(f[1]), unesc(f[3]), Lang.valueOf(f[2]))
                        val hist = unesc(f[8]).split(';').filter { it.isNotEmpty() }.mapNotNull { h ->
                            val p = h.split(':', limit = 3)
                            runCatching { Attempt(p[0].toLong(), Outcome.valueOf(p[1]), unesc(p.getOrElse(2) { "" }).ifEmpty { null }) }.getOrNull()
                        }
                        skills += SkillState(id, f[4].toFloat().coerceIn(0f, 1f), f[5].toInt(), f[6].toLong(), f[7].toLong(), hist.takeLast(SkillState.HISTORY))
                    }
                    "d" -> days[f[1].toLong()] = f[2].toLong()
                }
            }
        }
        return skills to days
    }

    private fun esc(s: String) = buildString {
        for (c in s) when (c) {
            '%' -> append("%25"); '\t' -> append("%09"); '\n' -> append("%0A"); '\r' -> append("%0D")
            ';' -> append("%3B"); ':' -> append("%3A")
            else -> append(c)
        }
    }

    private fun unesc(s: String): String {
        if ('%' !in s) return s
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '%' && i + 2 < s.length) {
                val code = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (code != null) { out.append(code.toChar()); i += 3; continue }
            }
            out.append(s[i]); i++
        }
        return out.toString()
    }
}
