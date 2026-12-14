package com.aksharlens.data.qr

import com.aksharlens.core.contracts.ReadingProfile
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.TeacherCard
import com.aksharlens.core.contracts.TeacherCardEncoder

/**
 * Plain-text classroom card for the teacher QR (PRD M5, TASKS C6).
 *  - First name only (no surname, no age), class if known, 2-3 tips, strengths, "Not a diagnosis".
 *  - No URL: any camera app shows the text, offline.
 *  - Always <= [TeacherCardEncoder.MAX_CHARS]: tips and strengths are dropped whole, never cut
 *    mid-sentence, and the note is always kept.
 */
class PlainTextTeacherCardEncoder : TeacherCardEncoder {

    override fun toCard(profile: ReadingProfile): TeacherCard {
        val fromAreas = profile.supportAreas.map { it.teacherTip }
        val tips = (fromAreas + GENERAL_TIPS).distinct().take(3)
        return TeacherCard(
            childFirstName = firstNameOnly(profile.child.firstName),
            classLabel = profile.child.classLabel,
            tips = tips,
            strengths = profile.strengths.take(2).map { it.label },
        )
    }

    override fun encode(card: TeacherCard): String {
        var tips = card.tips
        var strengths = card.strengths
        while (true) {
            val text = render(card, tips, strengths)
            if (text.length <= TeacherCardEncoder.MAX_CHARS) return text
            when {
                strengths.isNotEmpty() -> strengths = strengths.dropLast(1)
                tips.size > 1 -> tips = tips.dropLast(1)
                else -> return text.take(TeacherCardEncoder.MAX_CHARS - card.note.length - 1).trimEnd() + "\n" + card.note
            }
        }
    }

    private fun render(card: TeacherCard, tips: List<String>, strengths: List<String>) = buildString {
        append("Akshar - Classroom Support Card\n")
        append(firstNameOnly(card.childFirstName))
        card.classLabel?.takeIf { it.isNotBlank() }?.let { append(" (").append(it.trim()).append(')') }
        append('\n')
        if (tips.isNotEmpty()) {
            append("What helps:\n")
            tips.forEach { append("- ").append(it).append('\n') }
        }
        if (strengths.isNotEmpty()) append("Strengths: ").append(strengths.joinToString(", ")).append('\n')
        append(card.note)
    }

    companion object {
        /** Used when the parent profile has fewer than 3 support areas. Same wording as Stitch. */
        val GENERAL_TIPS = listOf(
            "1.5x line spacing on printed worksheets.",
            "Silent reading option instead of cold-calling aloud.",
        )

        fun firstNameOnly(name: String): String = name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()

        /** Icons for each tip on the Teacher View, by support area. */
        val TIP_AREAS: Map<String, SupportArea> = SupportArea.entries.associateBy { it.teacherTip }
    }
}
