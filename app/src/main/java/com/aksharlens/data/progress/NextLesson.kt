package com.aksharlens.data.progress

import com.aksharlens.core.contracts.Lang

/**
 * The parent's "Next lesson" card: what the next Today with Ollie will practise, with one plain
 * reason per pick ("More b and d today, because these were tricky this week"). Built from the same
 * plan the child will get (same inputs and seed). For grown-ups only.
 */
object NextLesson {
    const val MAX_LINES = 5

    fun preview(
        skills: Map<SkillId, SkillState>,
        model: LearnerModel,
        langs: Set<Lang>,
        bookWords: List<String>,
        nowMs: Long,
        check: (String, Lang) -> String? = { word, _ -> word },
    ): List<String> = lines(LessonPlanner.plan(skills, langs, nowMs, LessonPlanner.seedFor(skills, nowMs), model = model, bookWords = bookWords, check = check))

    /** One line per item, most useful reasons first. */
    fun lines(steps: List<LessonStep>): List<String> =
        steps.distinctBy { it.skill }
            .sortedBy { order.indexOf(it.reason) }
            .take(MAX_LINES)
            .map(::line)

    private val order = listOf(PickReason.TRICKY, PickReason.FROM_BOOK, PickReason.GETTING_THERE, PickReason.FADING, PickReason.REVIEW, PickReason.NEW)

    fun line(step: LessonStep): String {
        val id = step.skill
        val what = what(id)
        val plural = id.kind == SkillKind.LOOKALIKE || id.kind == SkillKind.MATRA || id.kind == SkillKind.RHYME || id.kind == SkillKind.FIRST_SOUND
        return when (step.reason) {
            PickReason.TRICKY -> "More ${if (id.kind == SkillKind.LOOKALIKE) "" else "practice with "}$what today, because ${if (plural) "these were" else "this was"} tricky this week."
            PickReason.GETTING_THERE -> "More practice with $what, because ${if (plural) "they are" else "it is"} still new."
            PickReason.FROM_BOOK -> "The word ${id.key} from the book, because they asked Ollie about it in the lens."
            PickReason.FADING -> "A quick refresh of $what, because it has been a few days."
            PickReason.REVIEW -> "A short check on $what, so ${if (plural) "they stay" else "it stays"} easy."
            PickReason.NEW -> "Something new: $what."
        }
    }

    /** Short name of an item for the card, e.g. "b and d", "the sound of म", "the word किताब". */
    fun what(id: SkillId): String = when (id.kind) {
        SkillKind.LOOKALIKE -> id.label
        SkillKind.MATRA -> "the matras ${id.label}"
        SkillKind.LETTER_SOUND -> "the sound of ${id.key}"
        SkillKind.LETTER_SHAPE -> "writing ${id.key}"
        SkillKind.WORD -> "the word ${id.key}"
        SkillKind.WRITE_WORD -> "writing the word ${id.key}"
        SkillKind.RHYME -> "rhymes"
        SkillKind.FIRST_SOUND -> "first sounds in words"
        SkillKind.READING_FLOW -> "keeping their place while reading"
        SkillKind.SPELLING -> ParentReportBuilder.what(id).replaceFirstChar { it.lowercase() }
    }
}
