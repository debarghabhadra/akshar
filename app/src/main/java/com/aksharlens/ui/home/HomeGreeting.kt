package com.aksharlens.ui.home

import com.aksharlens.ui.copy.Say

/**
 * Ollie's hello at the top of Home: "Good morning, Riya!" with a Hindi line. Pure Kotlin so the
 * time-of-day rules and the child-safe copy check run as JVM tests.
 */
object HomeGreeting {
    enum class PartOfDay { MORNING, AFTERNOON, EVENING, NIGHT }

    /** 5–11 morning, 12–16 afternoon, 17–20 evening, otherwise a plain hello. */
    fun partOfDay(hour: Int): PartOfDay = when (hour) {
        in 5..11 -> PartOfDay.MORNING
        in 12..16 -> PartOfDay.AFTERNOON
        in 17..20 -> PartOfDay.EVENING
        else -> PartOfDay.NIGHT
    }

    /** The greeting for [hour] (0–23). A missing or blank name becomes "friend" / "दोस्त", as before. */
    fun say(name: String?, hour: Int): Say {
        val trimmed = name?.trim().orEmpty()
        val (en, hi) = when (partOfDay(hour)) {
            PartOfDay.MORNING -> "Good morning" to "सुप्रभात"
            PartOfDay.AFTERNOON -> "Good afternoon" to "नमस्ते"
            PartOfDay.EVENING -> "Good evening" to "शुभ संध्या"
            PartOfDay.NIGHT -> "Hello" to "नमस्ते"
        }
        val enName = trimmed.ifEmpty { "friend" }
        val hiName = trimmed.ifEmpty { "दोस्त" }
        return Say("$en, $enName!", "$hi, $hiName!")
    }
}
