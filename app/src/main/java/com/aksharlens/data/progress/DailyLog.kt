package com.aksharlens.data.progress

/**
 * One day of practice for the parent report's charts (kept on the phone with the skill memory).
 * The skill history keeps only the last few tries per item, so these daily totals are what lets
 * the report draw weeks of progress. [areas] is each area's average mastery at the end of the day.
 */
data class DayStats(
    val tries: Int = 0,
    val smooth: Int = 0,
    val features: Map<String, Int> = emptyMap(),
    val areas: Map<SkillKind, Float> = emptyMap(),
) {
    fun add(feature: String, outcome: Outcome, kind: SkillKind, areaMastery: Float): DayStats = copy(
        tries = tries + 1,
        smooth = smooth + if (outcome.smooth) 1 else 0,
        features = features + (feature to (features[feature] ?: 0) + 1),
        areas = areas + (kind to areaMastery),
    )
}

/** Done without a hint, a replay or Ollie's help. */
val Outcome.smooth: Boolean get() = this == Outcome.EASY || this == Outcome.OK

/** Which part of the app a try came from, worked out from what was recorded. */
enum class Feature(val parentText: String) {
    TODAY("Today with Ollie"),
    TRACE("Letter Trace"),
    LENS("Live Lens words"),
    WRITING("Writing"),
    SILENT("Silent Reading"),
    SOUNDS("Sound and letter games"),
    OTHER("Other games");

    companion object {
        fun of(id: SkillId, activity: String?, detail: String?, ev: Evidence): Feature = when {
            activity != null -> TODAY
            ev.lens || detail == Signals.LENS_DETAIL -> LENS
            id.kind == SkillKind.READING_FLOW -> SILENT
            id.kind == SkillKind.LETTER_SHAPE -> TRACE
            id.kind == SkillKind.WRITE_WORD || id.kind == SkillKind.SPELLING || detail?.startsWith("wrote ") == true -> WRITING
            id.kind in setOf(SkillKind.LETTER_SOUND, SkillKind.RHYME, SkillKind.FIRST_SOUND, SkillKind.LOOKALIKE, SkillKind.MATRA) -> SOUNDS
            else -> OTHER
        }

        fun parse(name: String): Feature? = entries.firstOrNull { it.name == name }
    }
}
