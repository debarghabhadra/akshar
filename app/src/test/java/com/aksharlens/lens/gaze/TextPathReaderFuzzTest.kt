package com.aksharlens.lens.gaze

import org.junit.Test
import kotlin.random.Random

class TextPathReaderFuzzTest {
    @Test
    fun neverThrowsOnOddInput() {
        val rnd = Random(9)
        val pagesText = listOf(
            listOf("सुबह का समय था।", "बच्चे साथ मिलकर", "स्कूल जा रहे थे।", "धूप खिली हुई थी।"),
            listOf("Hi."), listOf("A b", "c"),
        )
        repeat(3000) { k ->
            val lines = pagesText[k % pagesText.size]
            val page = ReadingPage.estimate(lines, 4)
            val cal = GazeCalibration(
                rnd.nextFloat(), rnd.nextFloat(),
                if (rnd.nextBoolean()) Float.NaN else rnd.nextFloat() - 0.5f, if (rnd.nextBoolean()) Float.NaN else rnd.nextFloat(),
                rnd.nextFloat(), if (rnd.nextBoolean()) 0f else rnd.nextFloat(), rnd.nextBoolean(), rnd.nextBoolean(),
            )
            val n = rnd.nextInt(0, 400)
            var t = rnd.nextLong(0, 1_000_000)
            val samples = List(n) {
                t += rnd.nextLong(0, 200)
                fun v() = when (rnd.nextInt(10)) { 0 -> Float.NaN; 1 -> 1e6f; else -> rnd.nextFloat() }
                GazeSample(t, v(), rnd.nextInt(10) > 0, rnd.nextInt(10) > 0, v(), v() - 0.5f, v() - 0.5f, v())
            }
            try {
                val r = TextPathReader().read(samples, cal, page)
                TextPathReader().rhythm(r, page)
                "x %.3f %.2f".format(r.sigmaX, page.minGap)
            } catch (e: Throwable) {
                throw AssertionError("case $k cal=${cal.left},${cal.right},${cal.top},${cal.bottom},${cal.useRefined} n=$n", e)
            }
        }
    }
}
