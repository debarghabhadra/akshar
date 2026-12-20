package com.aksharlens.lens.gaze
import org.junit.Test
import java.io.File
class TraceReplayProbe {
    @Test fun replay() {
        val out = StringBuilder()
        val f = File(System.getenv("GAZE_TRACE") ?: return)
        val tr = GazeTrace.decode(f.readText())
        val cal0 = if (System.getenv("GAZE_REFIT") != null && tr.looks.isNotEmpty()) GazeCalibration.fromFive(tr.looks).cal!! else tr.cal!!
        val gazeV = System.getenv("GAZE_V")
        val cal = if (gazeV != null) { val (t, b) = gazeV.split(",").map { it.toFloat() }; GazeCalibration(cal0.left, cal0.right, t, b, cal0.quality, cal0.noise, cal0.useHead, cal0.useRefined, vHead = false) } else cal0
        println("REPLAY cal ${cal.left} ${cal.right} top ${cal.top} bottom ${cal.bottom} vHead ${cal.vHead} noise ${cal.noise} lines ${cal.hasLines}")
        for ((i, p) in tr.pages.withIndex()) {
            val ss = p.samples
            val dts = ss.zipWithNext { a, b -> b.tMs - a.tMs }.sorted()
            println("REPLAY page $i samples ${ss.size} median dt ${dts[dts.size/2]} ms")
            val r = TextPathReader().read(ss, cal, p.page)
            println("REPLAY   " + ReadingScore.score(r, p.script!!, p.page, p.startMs).line() + " sigma ${r.sigmaX} reliable ${r.reliable}")
            // true word vs gaze, per sample (h, hc, v, hr)
            for (s in ss) {
                val w = p.script!!.wordAt(s.tMs - p.startMs - 250)
                val wd = p.page.words.getOrNull(w)
                out.append("t=${s.tMs - p.startMs} word=${wd?.text} x=${wd?.x} line=${wd?.line} h=${s.h} hc=${s.hc} v=${s.v} vc=${s.vc} hr=${s.hr}\n")
            }
        }
        File("/tmp/rows.txt").writeText(out.toString())
    }
}
