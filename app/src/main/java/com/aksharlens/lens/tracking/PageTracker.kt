package com.aksharlens.lens.tracking

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Tracks the page between OCR passes (TASKS A9, polish plan tasks 1-2) on tiny luma frames.
 *
 * The OCR frame becomes the keyframe. It is split into a grid of tiles; every textured tile is
 * block-matched (sum of absolute differences) in the current frame around where the last
 * transform predicts it, with a sub-pixel peak. Then a similarity (slide + tilt + zoom) is fitted
 * to the tile matches with outlier rejection (every pair of matches proposes a model, the one
 * most tiles agree with wins, then a least-squares refit on those tiles). A hand covering part
 * of the page only spoils some tiles, which the fit ignores.
 *
 * Coarse to fine: a narrow search at full size first; if that finds no model, a wide search on a
 * half-size copy, refined at full size. So a quick shake stays inside the search window.
 *
 * When the page has moved, tilted or zoomed a lot but is tracked well, the current frame becomes
 * the new keyframe (the motion so far is kept), so tile patches never drift too far from what
 * the camera sees.
 */
class PageTracker(
    private val gridX: Int = 6,
    private val gridY: Int = 8,
    private val patchFraction: Float = 0.6f,
    private val nearRadius: Int = 3,
    private val farRadiusFraction: Float = 0.1f,
    private val minTexture: Float = 6f,
    private val minInlierRatio: Float = 0.45f,
    private val minInliers: Int = 4,
    private val inlierTolPx: Float = 1.5f,
    private val maxShift: Float = 0.3f,
    private val maxScaleChange: Float = 0.25f,
    private val maxRotation: Float = 0.35f,
    private val maxSadPerPixel: Float = 28f,
    private val rebaseShift: Float = 0.06f,
    private val rebaseScale: Float = 0.05f,
    private val rebaseRotation: Float = 0.05f,
) {
    sealed interface Result {
        data class Tracked(val transform: PageTransform, val inlierRatio: Float) : Result
        data object Lost : Result
        data object NoKeyframe : Result
    }

    /** Similarity in pixels as a complex map z -> s z + t, s = a + ib, t = tx + i ty. */
    internal data class Sim(val a: Float, val b: Float, val tx: Float, val ty: Float) {
        fun x(px: Float, py: Float) = a * px - b * py + tx
        fun y(px: Float, py: Float) = b * px + a * py + ty
        fun then(o: Sim) = Sim(o.a * a - o.b * b, o.a * b + o.b * a, o.x(tx, ty), o.y(tx, ty))
        val scale get() = hypot(a, b)
        val angle get() = atan2(b, a)

        companion object {
            val IDENTITY = Sim(1f, 0f, 0f, 0f)
        }
    }

    private class Match(val x: Float, val y: Float, val u: Float, val v: Float)

    private var key: LumaFrame? = null
    private var keyCoarse: LumaFrame? = null
    /** OCR frame -> keyframe. */
    private var base = Sim.IDENTITY
    /** Keyframe -> last tracked frame (the prediction for the next one). */
    private var last = Sim.IDENTITY
    /** Where the next frame is expected (last motion plus part of its velocity). */
    private var predicted = Sim.IDENTITY

    /** How many tiles were tried and how many agreed, last frame (for DevLog). */
    var lastTiles = 0
        private set
    var lastInliers = 0
        private set

    val hasKeyframe: Boolean get() = key != null

    fun setKeyframe(frame: LumaFrame) {
        key = frame
        keyCoarse = half(frame)
        base = Sim.IDENTITY
        last = Sim.IDENTITY
        predicted = Sim.IDENTITY
    }

    fun clear() {
        key = null
        keyCoarse = null
    }

    fun track(frame: LumaFrame): Result {
        val k = key ?: return Result.NoKeyframe
        if (k.width != frame.width || k.height != frame.height) return Result.Lost

        // Coarse to fine first (a wide search on half-size frames, refined at full size), so a
        // quick flick can't lock onto a look-alike stroke nearby; a narrow full-size search is
        // the fallback when the half-size frames are too blurry to match.
        var fit = estimate(k, frame, coarse = half(frame))
        if (fit == null) fit = estimate(k, frame, coarse = null)
        if (fit == null) {
            predicted = last // the velocity is unknown now
            return Result.Lost
        }
        val (m, ratio) = fit

        if (abs(m.scale - 1f) > maxScaleChange || abs(m.angle) > maxRotation) return Result.Lost
        val total = base.then(m)
        val cx = frame.width / 2f
        val cy = frame.height / 2f
        if (abs(total.x(cx, cy) - cx) > maxShift * frame.width || abs(total.y(cx, cy) - cy) > maxShift * frame.height) {
            return Result.Lost
        }
        // Constant-velocity prediction for the next frame.
        val vx = 0.7f * (m.tx - last.tx)
        val vy = 0.7f * (m.ty - last.ty)
        predicted = m.then(Sim(1f, 0f, vx, vy))
        last = m

        // Re-key on a clearly tracked frame once the page has moved, tilted or zoomed a lot.
        val moved = abs(m.x(cx, cy) - cx) > rebaseShift * frame.width || abs(m.y(cx, cy) - cy) > rebaseShift * frame.height
        if (ratio >= 0.7f && lastInliers >= 8 && (moved || abs(m.scale - 1f) > rebaseScale || abs(m.angle) > rebaseRotation)) {
            key = frame
            keyCoarse = half(frame)
            base = total
            predicted = Sim(1f, 0f, vx, vy)
            last = Sim.IDENTITY
        }
        return Result.Tracked(toNormalised(total, frame.width, frame.height), ratio)
    }

    private fun toNormalised(s: Sim, w: Int, h: Int): PageTransform {
        val aspect = h.toFloat() / w
        return PageTransform(
            dx = s.tx / w,
            dy = s.ty / h,
            m00 = s.a,
            m01 = -s.b * aspect,
            m10 = s.b / aspect,
            m11 = s.a,
        )
    }

    /** Tile matches, then a robust similarity fit. Null if the match is not trustworthy. */
    private fun estimate(k: LumaFrame, f: LumaFrame, coarse: LumaFrame?): Pair<Sim, Float>? {
        val tw = k.width / gridX
        val th = k.height / gridY
        val pw = (tw * patchFraction).roundToInt().coerceAtLeast(4)
        val ph = (th * patchFraction).roundToInt().coerceAtLeast(4)
        val kc = keyCoarse
        val matches = ArrayList<Match>(gridX * gridY)
        for (gy in 0 until gridY) for (gx in 0 until gridX) {
            val x0 = gx * tw + (tw - pw) / 2
            val y0 = gy * th + (th - ph) / 2
            if (texture(k, x0, y0, pw, ph) < minTexture) continue
            val cx = x0 + pw / 2f
            val cy = y0 + ph / 2f
            // Where the last motion puts this tile now.
            val px = (predicted.x(cx, cy) - cx).roundToInt()
            val py = (predicted.y(cx, cy) - cy).roundToInt()
            val hit = if (coarse == null || kc == null) {
                search(k, f, x0, y0, pw, ph, px, py, nearRadius)
            } else {
                val r = (farRadiusFraction * coarse.width).roundToInt().coerceAtLeast(2)
                val c = search(kc, coarse, x0 / 2, y0 / 2, pw / 2, ph / 2, px / 2, py / 2, r) ?: continue
                search(k, f, x0, y0, pw, ph, c.first.roundToInt() * 2, c.second.roundToInt() * 2, 2)
            } ?: continue
            matches += Match(cx, cy, cx + hit.first, cy + hit.second)
        }
        lastTiles = matches.size
        lastInliers = 0
        if (matches.size < 3) return null
        val model = robustFit(matches, k.width) ?: return null
        lastInliers = model.second
        val ratio = model.second.toFloat() / matches.size
        if (model.second < minOf(minInliers, matches.size) || ratio < minInlierRatio) return null
        return model.first to ratio
    }

    /** Best shift (sub-pixel) of the patch at ([x0],[y0]) around ([cx],[cy]); null if unsure. */
    private fun search(k: LumaFrame, f: LumaFrame, x0: Int, y0: Int, w: Int, h: Int, cx: Int, cy: Int, radius: Int): Pair<Float, Float>? {
        val side = 2 * radius + 1
        var best = Long.MAX_VALUE
        var bi = -1
        for (j in 0 until side) for (i in 0 until side) {
            val dx = cx - radius + i
            val dy = cy - radius + j
            if (x0 + dx < 0 || y0 + dy < 0 || x0 + dx + w > f.width || y0 + dy + h > f.height) continue
            // Cap the sum a little above the best so the neighbours of the peak stay exact.
            val s = sad(k, f, x0, y0, w, h, dx, dy, if (best == Long.MAX_VALUE) Long.MAX_VALUE else best * 4 + 1)
            if (s < best) {
                best = s
                bi = j * side + i
            }
        }
        if (bi < 0) return null
        if (best.toFloat() / (w * h) > maxSadPerPixel) return null
        val bxi = bi % side
        val byi = bi / side
        // Best match on the search border means the real shift is probably outside it.
        if (bxi == 0 || byi == 0 || bxi == side - 1 || byi == side - 1) return null
        // The neighbours may have been cut short by the early exit: measure them exactly.
        val bdx = cx - radius + bxi
        val bdy = cy - radius + byi
        fun exact(ox: Int, oy: Int): Long {
            val dx = bdx + ox
            val dy = bdy + oy
            if (x0 + dx < 0 || y0 + dy < 0 || x0 + dx + w > f.width || y0 + dy + h > f.height) return Long.MAX_VALUE
            return sad(k, f, x0, y0, w, h, dx, dy, Long.MAX_VALUE)
        }
        val sx = subPixel(exact(-1, 0), best, exact(1, 0))
        val sy = subPixel(exact(0, -1), best, exact(0, 1))
        return (cx - radius + bxi + sx) to (cy - radius + byi + sy)
    }

    /** Equiangular (V-shape) peak fit, which suits SAD better than a parabola. */
    private fun subPixel(l: Long, c: Long, r: Long): Float {
        if (l == Long.MAX_VALUE || r == Long.MAX_VALUE) return 0f
        val hi = maxOf(l, r) - c
        if (hi <= 0) return 0f
        return ((l - r).toFloat() / (2f * hi)).coerceIn(-0.5f, 0.5f)
    }

    /**
     * Every pair of well-separated matches proposes a similarity, plus the median shift as a
     * slide-only model. The proposal most matches agree with wins and is refitted on them.
     * Returns the model and its inlier count.
     */
    private fun robustFit(m: List<Match>, width: Int): Pair<Sim, Int>? {
        val tol2 = inlierTolPx * inlierTolPx
        fun inliers(s: Sim) = m.count { val ex = s.x(it.x, it.y) - it.u; val ey = s.y(it.x, it.y) - it.v; ex * ex + ey * ey <= tol2 }

        val mdx = median(m.map { it.u - it.x })
        val mdy = median(m.map { it.v - it.y })
        var best = Sim(1f, 0f, mdx, mdy)
        var bestN = inliers(best)
        val minSep = width * 0.2f
        for (i in m.indices) for (j in i + 1 until m.size) {
            val p = m[i]
            val q = m[j]
            val ax = q.x - p.x
            val ay = q.y - p.y
            val d2 = ax * ax + ay * ay
            if (d2 < minSep * minSep) continue
            val bx = q.u - p.u
            val by = q.v - p.v
            // s = (b / a) as complex numbers.
            val sa = (bx * ax + by * ay) / d2
            val sb = (by * ax - bx * ay) / d2
            if (abs(hypot(sa, sb) - 1f) > maxScaleChange || abs(atan2(sb, sa)) > maxRotation) continue
            val s = Sim(sa, sb, p.u - (sa * p.x - sb * p.y), p.v - (sb * p.x + sa * p.y))
            val n = inliers(s)
            if (n > bestN) {
                bestN = n
                best = s
            }
        }
        if (bestN < 3) return null
        val inl = m.filter { val ex = best.x(it.x, it.y) - it.u; val ey = best.y(it.x, it.y) - it.v; ex * ex + ey * ey <= tol2 }
        return (refit(inl, width) ?: best) to inl.size
    }

    /**
     * Least-squares similarity on the inliers. If they sit close together (one corner of the
     * page visible), tilt and zoom are not measurable: slide only.
     */
    private fun refit(m: List<Match>, width: Int): Sim? {
        if (m.isEmpty()) return null
        val mx = m.sumOf { it.x.toDouble() }.toFloat() / m.size
        val my = m.sumOf { it.y.toDouble() }.toFloat() / m.size
        val mu = m.sumOf { it.u.toDouble() }.toFloat() / m.size
        val mv = m.sumOf { it.v.toDouble() }.toFloat() / m.size
        var sxx = 0f
        var sa = 0f
        var sb = 0f
        for (p in m) {
            val x = p.x - mx
            val y = p.y - my
            val u = p.u - mu
            val v = p.v - mv
            sxx += x * x + y * y
            sa += x * u + y * v
            sb += x * v - y * u
        }
        val spread = sqrt(sxx / m.size)
        if (m.size < 4 || spread < width * 0.15f) return Sim(1f, 0f, mu - mx, mv - my)
        val a = sa / sxx
        val b = sb / sxx
        return Sim(a, b, mu - (a * mx - b * my), mv - (b * mx + a * my))
    }

    private fun sad(k: LumaFrame, f: LumaFrame, x0: Int, y0: Int, w: Int, h: Int, dx: Int, dy: Int, cap: Long): Long {
        var s = 0L
        for (y in 0 until h) {
            val kr = (y0 + y) * k.width + x0
            val fr = (y0 + y + dy) * f.width + x0 + dx
            for (x in 0 until w) s += abs(k.data[kr + x] - f.data[fr + x])
            if (s >= cap) return s // early exit: already far worse than the best
        }
        return s
    }

    /** Standard deviation of the tile; flat paper has none, so it can't be matched. */
    private fun texture(k: LumaFrame, x0: Int, y0: Int, w: Int, h: Int): Float {
        var s = 0.0
        var s2 = 0.0
        for (y in y0 until y0 + h) for (x in x0 until x0 + w) {
            val v = k[x, y].toDouble()
            s += v
            s2 += v * v
        }
        val n = (w * h).toDouble()
        val mean = s / n
        return sqrt((s2 / n - mean * mean).coerceAtLeast(0.0)).toFloat()
    }

    private fun median(v: List<Float>): Float = v.sorted()[v.size / 2]

    companion object {
        /** Half-size copy (2x2 average) for the coarse search. */
        fun half(f: LumaFrame): LumaFrame {
            val w = f.width / 2
            val h = f.height / 2
            val out = IntArray(w * h)
            for (y in 0 until h) {
                val r0 = 2 * y * f.width
                val r1 = r0 + f.width
                for (x in 0 until w) {
                    val i = 2 * x
                    out[y * w + x] = (f.data[r0 + i] + f.data[r0 + i + 1] + f.data[r1 + i] + f.data[r1 + i + 1] + 2) shr 2
                }
            }
            return LumaFrame(w, h, out)
        }
    }
}
