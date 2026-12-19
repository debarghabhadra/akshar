package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/** Everything in the skill file: items, practice days and the child's learned model. */
data class SkillFile(val skills: List<SkillState>, val days: Map<Long, Long>, val model: LearnerModel, val log: Map<Long, DayStats> = emptyMap())

/**
 * Plain-text file format for the skill memory (no JSON library needed, easy to unit-test):
 *   v2
 *   s <kind> <lang> <key> <strength> <tries> <firstMs> <lastMs> <history> <right> <helped> <hard> <slow> <lens>
 *   d <epochDay> <practiseMs>
 *   w <hlr weights, comma-separated>
 *   a <kind/activity> <wins> <losses>
 *   y <epochDay> <tries> <smooth> <FEATURE=count,...> <KIND=mastery,...>   (daily totals for the report)
 * Fields are tab-separated and %-escaped. History is "atMs:OUTCOME:activity:detail" joined by ';'.
 * v1 files (no counts, history "atMs:OUTCOME:detail", no model lines) still load: their counts are
 * rebuilt from the history kept. Unknown or broken lines are skipped, so an old or damaged file
 * never crashes the app.
 */
object SkillCodec {
    private const val HEADER = "v2"
    private const val V1 = "v1"

    fun encode(skills: Collection<SkillState>, days: Map<Long, Long>, model: LearnerModel = LearnerModel.DEFAULT, log: Map<Long, DayStats> = emptyMap()): String = buildString {
        appendLine(HEADER)
        for (s in skills) {
            val hist = s.history.joinToString(";") { a -> "${a.atMs}:${a.outcome.name}:${esc(a.activity ?: "")}:${esc(a.detail ?: "")}" }
            appendLine(
                listOf(
                    "s", s.id.kind.name, s.id.lang.name, esc(s.id.key), s.strength.toString(), s.tries.toString(), s.firstMs.toString(), s.lastMs.toString(), esc(hist),
                    s.right.toString(), s.helped.toString(), s.hard.toString(), s.slow.toString(), s.lens.toString(),
                ).joinToString("\t"),
            )
        }
        for ((day, ms) in days.toSortedMap()) appendLine("d\t$day\t$ms")
        appendLine("w\t" + model.weights.joinToString(","))
        for ((k, a) in model.arms.toSortedMap()) appendLine("a\t${esc(k)}\t${a.wins}\t${a.losses}")
        for ((day, d) in log.toSortedMap()) {
            val f = d.features.entries.joinToString(",") { "${it.key}=${it.value}" }
            val a = d.areas.entries.joinToString(",") { "${it.key.name}=${it.value}" }
            appendLine("y\t$day\t${d.tries}\t${d.smooth}\t$f\t$a")
        }
    }

    fun decode(text: String): SkillFile {
        val skills = mutableListOf<SkillState>()
        val days = mutableMapOf<Long, Long>()
        var weights = Forgetting.PRIOR
        val arms = mutableMapOf<String, Arm>()
        val log = mutableMapOf<Long, DayStats>()
        val lines = text.lines()
        val version = lines.firstOrNull()?.trim()
        if (version != HEADER && version != V1) return SkillFile(skills, days, LearnerModel.DEFAULT)
        val v1 = version == V1
        for (line in lines.drop(1)) {
            val f = line.split('\t')
            runCatching {
                when (f[0]) {
                    "s" -> {
                        val id = SkillId(SkillKind.valueOf(f[1]), unesc(f[3]), Lang.valueOf(f[2]))
                        val hist = unesc(f[8]).split(';').filter { it.isNotEmpty() }.mapNotNull { h ->
                            runCatching {
                                if (v1) {
                                    val p = h.split(':', limit = 3)
                                    Attempt(p[0].toLong(), Outcome.valueOf(p[1]), unesc(p.getOrElse(2) { "" }).ifEmpty { null })
                                } else {
                                    val p = h.split(':', limit = 4)
                                    Attempt(p[0].toLong(), Outcome.valueOf(p[1]), unesc(p.getOrElse(3) { "" }).ifEmpty { null }, unesc(p.getOrElse(2) { "" }).ifEmpty { null })
                                }
                            }.getOrNull()
                        }.takeLast(SkillState.HISTORY)
                        val base = SkillState(id, f[4].toFloat().coerceIn(0f, 1f), f[5].toInt(), f[6].toLong(), f[7].toLong(), hist)
                        skills += if (f.size >= 14) {
                            base.copy(right = f[9].toInt(), helped = f[10].toInt(), hard = f[11].toInt(), slow = f[12].toInt(), lens = f[13].toInt())
                        } else {
                            base.copy(
                                right = hist.count { it.outcome == Outcome.EASY || it.outcome == Outcome.OK },
                                helped = hist.count { it.outcome == Outcome.HELPED },
                                hard = hist.count { it.outcome == Outcome.STRUGGLED },
                                lens = hist.count { it.detail == Signals.LENS_DETAIL },
                            )
                        }
                    }
                    "d" -> days[f[1].toLong()] = f[2].toLong()
                    "w" -> f[1].split(',').map { it.toDouble() }.takeIf { w -> w.size == Forgetting.FEATURES && w.all { it.isFinite() } }?.let { weights = it }
                    "a" -> arms[unesc(f[1])] = Arm(f[2].toDouble().coerceAtLeast(0.0), f[3].toDouble().coerceAtLeast(0.0))
                    "y" -> {
                        fun pairs(s: String?) = s.orEmpty().split(',').filter { '=' in it }.map { it.substringBefore('=') to it.substringAfter('=') }
                        val features = pairs(f.getOrNull(4)).mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it } }.toMap()
                        val areas = pairs(f.getOrNull(5)).mapNotNull { (k, v) ->
                            val kind = runCatching { SkillKind.valueOf(k) }.getOrNull()
                            val m = v.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
                            if (kind != null && m != null) kind to m else null
                        }.toMap()
                        log[f[1].toLong()] = DayStats(f[2].toInt().coerceAtLeast(0), f[3].toInt().coerceAtLeast(0), features, areas)
                    }
                }
            }
        }
        return SkillFile(skills, days, LearnerModel(weights, arms), log)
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
