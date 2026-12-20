package com.aksharlens.ui.practise.trace

/** The two tabs of the letter library. */
enum class TraceTab(val label: String) { ENGLISH("English"), HINDI("हिंदी") }

/**
 * The letter library's groups, in the order the → button walks through them. [chip] shows the
 * letters themselves, so a child who can't read the labels can still pick. [title] is the line
 * above the tiles.
 */
enum class TraceGroup(val tab: TraceTab, val chip: String, val title: String) {
    MIXED_UP(TraceTab.ENGLISH, "b d", "Letters that look alike"),
    LOWER(TraceTab.ENGLISH, "a b c", "a – z"),
    UPPER(TraceTab.ENGLISH, "A B C", "A – Z"),
    SWAR(TraceTab.HINDI, "अ आ इ", "स्वर · अ से अः"),
    VYANJAN(TraceTab.HINDI, "क ख ग", "व्यंजन · क से ज्ञ"),
    JUKTA(TraceTab.HINDI, "क्ष त्र", "संयुक्ताक्षर"),
    MATRA(TraceTab.HINDI, "का कि", "मात्रा · pick a letter"),
}

/**
 * What the library shows, built from [TraceCards] (pure Kotlin, tested). Every group is a plain
 * list of cards, except matras: the child picks a letter first ([matraBases]) and then sees that
 * letter's matra forms ([matrasFor]).
 */
object TraceLibrary {
    /**
     * Where Letter Trace opens (audit3): Hindi letters (स्वर) for a Hindi-only family, the
     * English letters that look alike otherwise. Falls back to English if no Hindi set is bundled.
     */
    fun startGroup(appLanguage: com.aksharlens.data.settings.AppLanguage?, hindiReady: Boolean = has(TraceGroup.SWAR)): TraceGroup =
        if (appLanguage == com.aksharlens.data.settings.AppLanguage.HINDI && hindiReady) TraceGroup.SWAR else TraceGroup.MIXED_UP

    fun groups(tab: TraceTab): List<TraceGroup> = TraceGroup.entries.filter { it.tab == tab && has(it) }

    fun has(group: TraceGroup): Boolean =
        if (group == TraceGroup.MATRA) matraBases().isNotEmpty() else cards(group).isNotEmpty()

    /** The cards of a group. For [TraceGroup.MATRA], [base] is the letter picked first. */
    fun cards(group: TraceGroup, base: String? = null): List<TraceCard> = when (group) {
        TraceGroup.MIXED_UP -> TraceCards.mixedUp
        TraceGroup.LOWER -> TraceCards.english
        TraceGroup.UPPER -> TraceCards.capitals
        TraceGroup.SWAR -> TraceCards.hindi.filter { it.group == "vowel" }
        TraceGroup.VYANJAN -> TraceCards.hindi.filter { it.group in setOf("consonant", "conjunct", "flap", "nukta") }
        TraceGroup.JUKTA -> TraceCards.hindi.filter { it.group == "juktakhor" }
        TraceGroup.MATRA -> base?.let { matrasFor(it) }.orEmpty()
    }

    /** Letters that can take matras: the 33 consonants that have their parts marked. */
    fun matraBases(): List<TraceCard> =
        if (TraceCards.matras.isEmpty()) emptyList()
        else TraceCards.hindi.filter { it.group == "consonant" && MatraBuilder.canBuild(it) }

    private val built = mutableMapOf<String, List<TraceCard>>()

    /** Every matra form of [base]: the real ones for क, built from [base]'s own strokes otherwise. */
    fun matrasFor(base: String): List<TraceCard> = built.getOrPut(base) {
        val ka = TraceCards.hindi.firstOrNull { it.letter == "क" }
        val c = TraceCards.hindi.firstOrNull { it.letter == base }
        when {
            base == "क" || ka == null || c == null -> TraceCards.matras
            else -> TraceCards.matras.mapNotNull { m -> MatraBuilder.build(ka, m, c) }
        }
    }

    /**
     * Where → goes after the last card of a group: the next group in the same tab (back to the
     * first after the last). For matras, the next letter's matras come first.
     */
    fun nextGroup(group: TraceGroup, base: String?): Pair<TraceGroup, String?> {
        if (group == TraceGroup.MATRA && base != null) {
            val bases = matraBases().map { it.letter }
            val i = bases.indexOf(base)
            if (i in 0 until bases.size - 1) return group to bases[i + 1]
        }
        val inTab = groups(group.tab)
        val next = inTab[(inTab.indexOf(group) + 1).mod(inTab.size)]
        return next to if (next == TraceGroup.MATRA) matraBases().firstOrNull()?.letter else null
    }

    /** The group a card belongs to, for opening the library on the right tab. */
    fun groupOf(card: TraceCard): TraceGroup = when {
        card.lang == com.aksharlens.core.contracts.Lang.ENGLISH ->
            if (card.letter.all { it.isUpperCase() }) TraceGroup.UPPER else TraceGroup.LOWER
        card.group == "vowel" -> TraceGroup.SWAR
        card.group == "juktakhor" -> TraceGroup.JUKTA
        card.group == "matra" -> TraceGroup.MATRA
        else -> TraceGroup.VYANJAN
    }
}

/**
 * Builds a matra form (गि, मो, …) from the ready-made क form (कि, को, …): क's strokes are swapped
 * for the letter's own, and each matra mark is moved to the same place on the new letter. Marks
 * on the left follow the letter's left end, marks on the right its right end, and marks above or
 * below its upright stem, with everything in between stretched evenly. Pure Kotlin.
 */
object MatraBuilder {
    private const val SAME = 0.006f

    fun canBuild(c: TraceCard): Boolean = c.roles.size == c.strokes.size && "shirorekha" in c.roles

    fun build(ka: TraceCard, kaMatra: TraceCard, c: TraceCard): TraceCard? {
        if (!canBuild(ka) || !canBuild(c) || kaMatra.roles.size != kaMatra.strokes.size) return null
        // र takes ु and ू in its own special shapes (रु, रू), which can't be built this way.
        if (c.letter == "र" && (kaMatra.letter.endsWith("ु") || kaMatra.letter.endsWith("ू"))) return null
        val kaParts = ka.strokes.filterIndexed { i, _ -> ka.roles[i] != "shirorekha" }
        // How far क moved inside the matra form (left for का, right for कि).
        // Found from क's body, the one part a matra mark never looks like.
        val kaBody = ka.strokes.filterIndexed { i, _ -> ka.roles[i] == "body" }.maxByOrNull { it.points.size } ?: return null
        val dx = kaMatra.strokes.firstNotNullOfOrNull { s -> shiftBetween(kaBody, s) } ?: return null
        // A letter's ends are where its own shape (not its headline) starts and stops, so a mark
        // keeps the same gap from the letter: थ, ध, भ, श have only half a headline.
        fun ends(t: TraceCard): Pair<Float, Float> {
            val parts = t.strokes.filterIndexed { i, _ -> t.roles[i] != "shirorekha" }
            return parts.minOf { s -> s.points.minOf { it.x } } + dx to parts.maxOf { s -> s.points.maxOf { it.x } } + dx
        }
        val (kaL, kaR) = ends(ka)
        val kaS = stemX(ka) + dx
        val (cL, cR) = ends(c)
        val cS = (stemX(c) + dx).coerceIn(cL + 0.02f, cR - 0.02f)
        val knots = listOf(kaL to cL, kaS.coerceIn(kaL + 0.02f, kaR - 0.02f) to cS, kaR to cR)
        fun mapX(x: Float): Float {
            if (x <= knots[0].first) return x + knots[0].second - knots[0].first
            if (x >= knots[2].first) return x + knots[2].second - knots[2].first
            val (a, b) = if (x <= knots[1].first) knots[0] to knots[1] else knots[1] to knots[2]
            val t = (x - a.first) / (b.first - a.first).coerceAtLeast(1e-4f)
            return a.second + t * (b.second - a.second)
        }

        val cBody = c.strokes.filterIndexed { i, _ -> c.roles[i] != "shirorekha" }
            .map { s -> StrokeGuide(s.points.map { GuidePoint(it.x + dx, it.y) }) }
        val out = mutableListOf<StrokeGuide>()
        var placedLetter = false
        kaMatra.strokes.forEachIndexed { i, s ->
            val isKa = kaParts.any { k -> shiftBetween(k, s)?.let { kotlin.math.abs(it - dx) < SAME } == true }
            when {
                isKa -> if (!placedLetter) { out += cBody; placedLetter = true }
                else -> out += StrokeGuide(placeMark(s, kaMatra.roles[i], kaL, kaR, kaS, cL, cR, cS, ::mapX))
            }
        }
        if (!placedLetter) return null
        val fitted = fitInBox(out)
        val sign = kaMatra.letter.removePrefix("क")
        return kaMatra.copy(
            letter = c.letter + sign,
            sound = c.letter + sign,
            strokes = fitted,
            tolerances = List(fitted.size) { TraceLetterData.BAND },
            roles = emptyList(),
        )
    }

    /**
     * Moves one matra mark from क to the new letter. The headline and the long hooks of ि and ी
     * stretch to the new letter's width ([mapX]); every other mark keeps its shape and moves
     * with the part it hangs from: marks below and small marks above follow the stem, marks
     * beside the letter follow that side.
     */
    private fun placeMark(
        s: StrokeGuide, role: String, kaL: Float, kaR: Float, kaS: Float, cL: Float, cR: Float, cS: Float, mapX: (Float) -> Float,
    ): List<GuidePoint> {
        val minX = s.points.minOf { it.x }
        val maxX = s.points.maxOf { it.x }
        val below = s.points.minOf { it.y } >= 0.7f
        val above = s.points.maxOf { it.y } <= 0.31f
        if (role == "shirorekha" || (above && maxX - minX > 0.15f)) return s.points.map { GuidePoint(mapX(it.x), it.y) }
        val mid = (minX + maxX) / 2f
        val by = when {
            below -> cS - kaS
            mid < kaL -> cL - kaL
            mid > kaR -> cR - kaR
            else -> cS - kaS
        }
        return s.points.map { GuidePoint(it.x + by, it.y) }
    }

    /** The x shift that turns stroke [k] into [s] (same shape, moved sideways), or null. */
    private fun shiftBetween(k: StrokeGuide, s: StrokeGuide): Float? {
        if (k.points.size != s.points.size) return null
        val d = s.points[0].x - k.points[0].x
        val same = k.points.indices.all { i ->
            kotlin.math.abs(s.points[i].x - k.points[i].x - d) < SAME && kotlin.math.abs(s.points[i].y - k.points[i].y) < SAME
        }
        return if (same) d else null
    }

    /** The upright stem's x (the right-most one), or the middle of the headline when there is none. */
    private fun stemX(c: TraceCard): Float {
        val stems = c.strokes.filterIndexed { i, _ -> c.roles[i] == "stem" }
        if (stems.isNotEmpty()) return stems.maxOf { s -> s.points.map { it.x }.average().toFloat() }
        val shiro = c.strokes[c.roles.indexOf("shirorekha")]
        return (shiro.points.minOf { it.x } + shiro.points.maxOf { it.x }) / 2f
    }

    /** Keeps a wide letter inside the box: squeezed sideways about the middle if it would spill out. */
    private fun fitInBox(strokes: List<StrokeGuide>): List<StrokeGuide> {
        val lo = strokes.minOf { s -> s.points.minOf { it.x } }
        val hi = strokes.maxOf { s -> s.points.maxOf { it.x } }
        val margin = 0.04f
        if (lo >= margin && hi <= 1f - margin) return strokes
        val mid = (lo + hi) / 2f
        val k = ((1f - 2 * margin) / (hi - lo)).coerceAtMost(1f)
        return strokes.map { s -> StrokeGuide(s.points.map { GuidePoint(0.5f + (it.x - mid) * k, it.y) }) }
    }
}
