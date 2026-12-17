package com.aksharlens.lens.tracking

import com.aksharlens.core.contracts.NPoint
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Polish plan tasks 1, 2 and 7: the same filmed page, the same hand-held shake, tracked by the
 * old translation-only tracker and by the new one. Prints the numbers for the pitch and checks
 * that the new tracker is at least as good on every one.
 */
class TrackerShakeBenchmarkTest {
    private val w = 120
    private val h = 160
    private val cx = w / 2f
    private val cy = h / 2f
    private val page = SyntheticPage()

    /** Points spread over the page (where words would be), in key-frame normalised coordinates. */
    private val probes = buildList { for (i in 1..4) for (j in 1..5) add(NPoint(i / 5f, j / 6f)) }

    private class Score(var frames: Int = 0, var lost: Int = 0, var lostEvents: Int = 0, var err: Double = 0.0, var errN: Int = 0, var worst: Float = 0f) {
        fun meanErrPx() = if (errN == 0) Float.NaN else (err / errN).toFloat()
        fun lostPct() = 100f * lost / frames
        override fun toString() = "lost %.1f%% of frames (%d events), mean error %.2f px, worst %.1f px".format(lostPct(), lostEvents, meanErrPx(), worst)
    }

    /** Runs [poses] through a tracker; [track] returns the predicted normalised point or null when lost. */
    private fun run(poses: List<SyntheticPage.Pose>, setKey: (LumaFrame) -> Unit, track: (LumaFrame) -> ((NPoint) -> NPoint)?): Score {
        val rnd = Random(4)
        val p0 = poses.first()
        setKey(page.frame(p0, rnd = rnd))
        val s = Score()
        var wasLost = false
        for (pose in poses.drop(1)) {
            val f = page.frame(pose, rnd = rnd)
            s.frames++
            val m = track(f)
            if (m == null) {
                s.lost++
                if (!wasLost) s.lostEvents++
                wasLost = true
                continue
            }
            wasLost = false
            for (k in probes) {
                // Truth: key point -> page point (undo the key pose) -> current pose.
                val (px, py) = p0.unmap(k.x * w, k.y * h, cx, cy)
                val (tx, ty) = pose.map(px, py, cx, cy)
                val q = m(k)
                val e = hypot(q.x * w - tx, q.y * h - ty)
                s.err += e
                s.errN++
                s.worst = maxOf(s.worst, e)
            }
        }
        return s
    }

    private fun compare(name: String, poses: List<SyntheticPage.Pose>): Pair<Score, Score> {
        val old = LegacyPageTracker()
        val oldScore = run(poses, old::setKeyframe) { f ->
            when (val r = old.track(f)) {
                is LegacyPageTracker.Result.Tracked -> { p -> NPoint(p.x + r.transform.dx, p.y + r.transform.dy) }
                else -> null
            }
        }
        val new = PageTracker()
        val newScore = run(poses, new::setKeyframe) { f ->
            when (val r = new.track(f)) {
                is PageTracker.Result.Tracked -> { p -> r.transform.map(p) }
                else -> null
            }
        }
        println("[$name] before: $oldScore")
        println("[$name] after:  $newScore")
        return oldScore to newScore
    }

    private fun poses(seconds: Float = 10f, fps: Int = 30, at: (Float) -> SyntheticPage.Pose) =
        (0 until (seconds * fps).toInt()).map { at(it / fps.toFloat()) }

    @Test
    fun trackingIsCheap() {
        val t = PageTracker().apply { setKeyframe(page.frame(SyntheticPage.Pose())) }
        val frames = (0 until 60).map { page.frame(SyntheticPage.Pose(tx = (it % 7).toFloat(), angle = 0.01f * (it % 5))) }
        repeat(3) { frames.forEach(t::track) } // warm up the JIT
        val start = System.nanoTime()
        frames.forEach(t::track)
        val ms = (System.nanoTime() - start) / 1e6 / frames.size
        println("[cost] %.2f ms per frame on this JVM".format(ms))
        assertTrue("$ms ms per frame", ms < 20.0)
    }

    @Test
    fun handHeldShake() {
        // Slow sway plus tremor, a little tilt and zoom breathing, and two quick jolts.
        val (old, new) = compare("hand-held shake", poses { t ->
            val jolt = if (t in 3f..3.3f || t in 7f..7.25f) 5f * sin(2 * PI.toFloat() * 7f * t) else 0f
            SyntheticPage.Pose(
                tx = 4f * sin(2 * PI.toFloat() * 0.4f * t) + 1.2f * sin(2 * PI.toFloat() * 6f * t) + jolt,
                ty = 3f * sin(2 * PI.toFloat() * 0.3f * t + 1f) + 1f * sin(2 * PI.toFloat() * 5f * t) + jolt * 0.6f,
                angle = 0.035f * sin(2 * PI.toFloat() * 0.25f * t),
                scale = 1f + 0.03f * sin(2 * PI.toFloat() * 0.2f * t),
            )
        })
        assertTrue("lost: $new vs $old", new.lost <= old.lost)
        assertTrue("error: $new vs $old", new.meanErrPx() < old.meanErrPx())
        assertTrue("new tracker loses the page: $new", new.lostPct() < 5f)
    }

    @Test
    fun tiltedAndZoomedBook() {
        // The book is turned 5 degrees and the phone moves 6 % closer over 3 s.
        val (old, new) = compare("tilt + zoom", poses(seconds = 3f) { t ->
            val k = (t / 3f).coerceAtMost(1f)
            SyntheticPage.Pose(tx = 2f * k, angle = 0.087f * k, scale = 1f + 0.06f * k)
        })
        assertTrue("error: $new vs $old", new.meanErrPx() < old.meanErrPx() || old.lost > new.lost)
        assertTrue("new tracker error ${new.meanErrPx()} px", new.meanErrPx() < 1.5f)
        assertTrue("new tracker loses the page: $new", new.lostPct() < 5f)
    }

    @Test
    fun quickShakeStaysInsideTheSearchWindow() {
        // 8 px moves between frames (a fast flick), back and forth.
        val (old, new) = compare("fast flick", poses(seconds = 2f) { t ->
            SyntheticPage.Pose(tx = 12f * sin(2 * PI.toFloat() * 3f * t), ty = 6f * sin(2 * PI.toFloat() * 3f * t))
        })
        assertTrue("new tracker loses the page: $new", new.lostPct() < 10f)
        assertTrue("error: $new vs $old", new.meanErrPx() < old.meanErrPx())
    }
}
