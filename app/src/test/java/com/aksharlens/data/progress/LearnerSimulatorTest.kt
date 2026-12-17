package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow
import kotlin.random.Random

/**
 * Plan task 25: simulated children with known weak spots each do 30 lessons (one a day) through the
 * real planner, skill memory and learning model. Checks that the model finds the weak spots and
 * that first-try success stays around 70 to 80 %. Writes a chart for the pitch to
 * app/build/reports/simulator/adaptive_lessons.svg (and the numbers as CSV beside it).
 */
class LearnerSimulatorTest {
    private val day = SkillRules.DAY_MS
    private val both = setOf(Lang.HINDI, Lang.ENGLISH)

    /** A pretend child: hidden knowledge per item, learning and forgetting at their own pace. */
    private class SimChild(val name: String, val weak: Set<SkillId>, val lensWords: List<String>, seed: Long) {
        val rnd = Random(seed)
        private val known = HashMap<SkillId, Boolean>()
        private val practised = HashMap<SkillId, Int>()
        private val lastSeen = HashMap<SkillId, Long>()

        fun isWeak(id: SkillId) = id in weak

        private fun forget(id: SkillId, nowMs: Long) {
            val last = lastSeen[id] ?: return
            if (known[id] != true) return
            // True half-life grows with practice: 2 days, doubling every 3 tries (weak spots fade faster).
            val h = (if (isWeak(id)) 1.0 else 2.0) * 2.0.pow((practised[id] ?: 0) / 3.0)
            val keep = 2.0.pow(-((nowMs - last) / SkillRules.DAY_MS.toDouble()) / h)
            if (rnd.nextDouble() > keep) known[id] = false
        }

        /** How one try goes; the child may learn from it. */
        fun attempt(id: SkillId, choices: Int?, easier: Boolean, nowMs: Long): Pair<Outcome, Evidence> {
            forget(id, nowMs)
            val k = known.getOrPut(id) { rnd.nextDouble() < if (isWeak(id)) 0.05 else 0.55 }
            val guess = choices?.let { 1.0 / it } ?: 0.1
            var p = if (k) 0.92 else guess
            if (easier) p += (1 - p) * 0.5
            val right = rnd.nextDouble() < p
            val slow = !k && rnd.nextDouble() < 0.6
            val outcome = when {
                right && !slow && rnd.nextDouble() < 0.8 -> Outcome.EASY
                right -> Outcome.OK
                easier -> Outcome.HELPED
                else -> Outcome.STRUGGLED
            }
            if (!k && rnd.nextDouble() < if (isWeak(id)) 0.07 else 0.3) known[id] = true
            practised[id] = (practised[id] ?: 0) + 1
            lastSeen[id] = nowMs
            return outcome to Evidence(responseMs = if (slow) 8_000 else 2_500, choices = choices, hints = if (easier) 1 else 0)
        }
    }

    private data class Run(val child: SimChild, val success: List<Double>, val memory: SkillMemory, val supportFirst10: Set<String>)

    private fun choicesOf(step: LessonStep): Int? = when (step) {
        is LessonStep.Spot -> step.options.size
        is LessonStep.HearFind -> step.options.size
        is LessonStep.FirstSound -> step.options.size
        is LessonStep.Rhyme -> step.options.size
        is LessonStep.Matra -> step.options.size
        else -> null
    }

    private fun simulate(child: SimChild, lessons: Int = 30): Run {
        var t = 1_000 * day
        val memory = SkillMemory(object : SkillStore {
            override fun read(): String? = null
            override fun write(text: String) {}
            override fun delete() {}
        }, now = { t }, saveInline = true)
        // Day 0, as in the app: a Quick Check (letter sounds, rhyme, first sound; 3 choices each)...
        val quickCheck = both.flatMap { l ->
            listOf(SkillId(SkillKind.RHYME, "rhyme", l), SkillId(SkillKind.FIRST_SOUND, "first sound", l)) +
                Curriculum.letters(l).take(3).map { SkillId(SkillKind.LETTER_SOUND, it, l) }
        }
        quickCheck.forEach { id -> child.attempt(id, 3, false, t).let { (o, ev) -> memory.record(id, o, null, ev) } }
        // ...and the child reads with the lens and asks Ollie about a few words (a real signal path).
        child.lensWords.forEach { w -> memory.recordAll(Signals.lensWord(w, Lookalikes.langOf(w))) }
        val success = mutableListOf<Double>()
        val supportFirst10 = mutableSetOf<String>()
        repeat(lessons) { n ->
            t += day
            val plan = LessonPlanner.plan(memory.skills.value, both, t, LessonPlanner.seedFor(memory.skills.value, t), model = memory.model.value)
            val session = LessonSession(plan)
            var right = 0
            var firstTries = 0
            while (!session.isDone) {
                val step = session.current!!
                t += 40_000
                val (outcome, ev) = child.attempt(step.skill, choicesOf(step), step.easier, t)
                memory.record(step.skill, outcome, null, ev, step.activity)
                if (session.index < plan.size) {
                    firstTries++
                    if (outcome.value >= Outcome.OK.value) right++
                }
                session.complete(outcome)
            }
            success += right.toDouble() / firstTries
            if (n < 10) supportFirst10 += ParentReportBuilder.build(memory.skills.value, emptyMap(), emptyList(), t, memory.model.value.weights).support.map { it.title }
        }
        return Run(child, success, memory, supportFirst10)
    }

    private val bd = SkillId(SkillKind.LOOKALIKE, "b|d", Lang.ENGLISH)
    private val rhymeEn = SkillId(SkillKind.RHYME, "rhyme", Lang.ENGLISH)
    private val ghDh = SkillId(SkillKind.LOOKALIKE, "घ|ध", Lang.HINDI)
    private val firstHi = SkillId(SkillKind.FIRST_SOUND, "first sound", Lang.HINDI)
    private val iI = SkillId(SkillKind.MATRA, "ि|ी", Lang.HINDI)
    private val firstEn = SkillId(SkillKind.FIRST_SOUND, "first sound", Lang.ENGLISH)

    private fun children(seed: Long) = listOf(
        SimChild("Asha (b/d, rhymes)", setOf(bd, rhymeEn), emptyList(), seed),
        SimChild("Ravi (घ/ध, first sounds)", setOf(ghDh, firstHi), emptyList(), seed + 1),
        SimChild("Meera (ि/ी, first sounds)", setOf(iI, firstEn), listOf("किताब", "पानी"), seed + 2),
    )

    /** How many times a weak spot was practised, against the average item. */
    private fun practiceRatio(r: Run, w: SkillId): Double =
        (r.memory.get(w)?.tries ?: 0) / r.memory.skills.value.values.map { it.tries }.average()

    @Test
    fun modelFindsTheWeakSpotsAndKeepsSuccessAroundSeventyFivePercent() {
        val runs = children(7).map { simulate(it) }
        for (r in runs) {
            r.child.weak.forEach { w ->
                assertTrue("${r.child.name}: parents saw ${w.label} under support in the first 10 lessons: ${r.supportFirst10}", ParentReportBuilder.what(w) in r.supportFirst10)
                val ratio = practiceRatio(r, w)
                assertTrue("${r.child.name}: ${w.label} practised ${"%.2f".format(ratio)}x the average item", ratio >= 1.5)
            }
            val settled = r.success.drop(5).average()
            assertTrue("${r.child.name}: success after the first 5 lessons ${"%.2f".format(settled)} in 0.70..0.80", settled in 0.70..0.80)
        }
    }

    @Test
    fun acrossThirtySimulatedChildrenWeakSpotsAreFoundAndSuccessStaysInBand() {
        val runs = (0 until 10L).flatMap { s -> children(100 + 10 * s) }.map { simulate(it) }
        val success = runs.map { it.success.drop(5).average() }
        val mean = success.average()
        assertTrue("mean success ${"%.3f".format(mean)} over ${runs.size} children: $success", mean in 0.70..0.80)
        assertTrue("no child far outside the band: $success", success.all { it in 0.62..0.88 })
        val weak = runs.flatMap { r -> r.child.weak.map { r to it } }
        val found = weak.count { (r, w) -> ParentReportBuilder.what(w) in r.supportFirst10 }.toDouble() / weak.size
        assertTrue("weak spots shown to parents in the first 10 lessons: ${"%.2f".format(found)}", found >= 0.9)
        val ratios = weak.map { (r, w) -> practiceRatio(r, w) }
        assertTrue("weak spots get about twice the practice: mean ${"%.2f".format(ratios.average())}", ratios.average() >= 1.8)
        assertTrue("every weak spot gets more than average practice: ${ratios.map { "%.2f".format(it) }}", ratios.all { it > 1.0 })
        writeChart(runs, found, ratios.average())
    }

    /**
     * Chart for the pitch: first-try success per lesson, averaged over all simulated children,
     * against the 70 to 80 % target band.
     */
    private fun writeChart(runs: List<Run>, found: Double, ratio: Double) {
        val n = runs[0].success.size
        val mean = (0 until n).map { i -> runs.map { it.success[i] }.average() }
        fun pct(i: Int, q: Double) = runs.map { it.success[i] }.sorted().let { it[((it.size - 1) * q).toInt()] }
        val lo = (0 until n).map { pct(it, 0.25) }
        val hi = (0 until n).map { pct(it, 0.75) }
        val dir = File("build/reports/simulator").apply { mkdirs() }
        File(dir, "adaptive_lessons.csv").writeText(buildString {
            appendLine("lesson,mean_success,p25,p75")
            for (i in 0 until n) appendLine("${i + 1},${"%.3f".format(mean[i])},${"%.3f".format(lo[i])},${"%.3f".format(hi[i])}")
        })
        val w = 760.0
        val h = 440.0
        val left = 60.0
        val right = 40.0
        val top = 90.0
        val bottom = 60.0
        fun x(i: Int) = left + (w - left - right) * i / (n - 1)
        fun y(v: Double) = top + (h - top - bottom) * (1 - (v - 0.4) / 0.6)
        val svg = buildString {
            appendLine("""<svg xmlns="http://www.w3.org/2000/svg" width="${w.toInt()}" height="${h.toInt()}" viewBox="0 0 $w $h" font-family="sans-serif">""")
            appendLine("""<rect width="100%" height="100%" fill="#FAF7F0"/>""")
            appendLine("""<text x="$left" y="28" font-size="18" fill="#2B2B2B">Lessons adapt to each child: success stays near 75%</text>""")
            appendLine("""<text x="$left" y="52" font-size="13" fill="#6B6B6B">${runs.size} simulated children with known weak spots, 30 daily lessons each, all on the phone.</text>""")
            appendLine("""<text x="$left" y="72" font-size="13" fill="#6B6B6B">Weak spots got ${"%.1f".format(ratio)}x the practice of other items; parents saw ${(found * 100).toInt()}% of them within 10 lessons.</text>""")
            appendLine("""<rect x="$left" y="${y(0.80)}" width="${w - left - right}" height="${y(0.70) - y(0.80)}" fill="#2E7D6B" fill-opacity="0.12"/>""")
            appendLine("""<text x="${w - right - 4}" y="${y(0.80) - 6}" font-size="12" text-anchor="end" fill="#2E7D6B">target 70 to 80%</text>""")
            for (v in listOf(0.4, 0.6, 0.8, 1.0)) {
                appendLine("""<line x1="$left" x2="${w - right}" y1="${y(v)}" y2="${y(v)}" stroke="#DDD6C8" stroke-width="1"/>""")
                appendLine("""<text x="${left - 8}" y="${y(v) + 4}" font-size="12" text-anchor="end" fill="#6B6B6B">${(v * 100).toInt()}%</text>""")
            }
            for (i in listOf(0, 4, 9, 14, 19, 24, 29).filter { it < n }) appendLine("""<text x="${x(i)}" y="${h - bottom + 20}" font-size="12" text-anchor="middle" fill="#6B6B6B">${i + 1}</text>""")
            appendLine("""<text x="${(left + w - right) / 2}" y="${h - 18}" font-size="12" text-anchor="middle" fill="#6B6B6B">lesson (one a day)</text>""")
            appendLine("""<polyline points="${(0 until n).joinToString(" ") { "%.1f,%.1f".format(x(it), y(mean[it])) }}" fill="none" stroke="#5B6BBF" stroke-width="2.5"/>""")
            appendLine("""<text x="${x(0)}" y="${y(0.6) - 8}" font-size="12" fill="#5B6BBF">— first-try success, average of ${runs.size} children</text>""")
            appendLine("</svg>")
        }
        File(dir, "adaptive_lessons.svg").writeText(svg)
    }
}
