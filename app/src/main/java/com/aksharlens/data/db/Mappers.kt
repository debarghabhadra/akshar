package com.aksharlens.data.db

import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadingEvent
import com.aksharlens.core.contracts.RoundSummary
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.contracts.ScreeningRound
import com.aksharlens.core.contracts.Strength
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.SupportFlag

/* Pure mapping between contracts and Room rows. Unknown enum names are skipped, never crash. */

private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? =
    enumValues<E>().firstOrNull { it.name == name }

private fun csv(values: Iterable<Enum<*>>) = values.joinToString(",") { it.name }

private inline fun <reified E : Enum<E>> fromCsv(text: String): List<E> =
    text.split(',').filter { it.isNotBlank() }.mapNotNull { enumOrNull<E>(it.trim()) }

fun ChildProfile.toEntity() = ChildEntity(
    id = id,
    firstName = firstName.trim(),
    age = age,
    classLabel = classLabel?.trim()?.ifBlank { null },
    languagesCsv = csv(languages),
    avatarKey = avatarKey,
)

fun ChildEntity.toProfile() = ChildProfile(
    id = id,
    firstName = firstName,
    age = age,
    classLabel = classLabel,
    languages = fromCsv<Lang>(languagesCsv).toSet().ifEmpty { setOf(Lang.HINDI, Lang.ENGLISH) },
    avatarKey = avatarKey,
)

fun ScreeningResult.toEntity() = ScreeningResultEntity(
    id = id,
    takenAtMs = takenAtMs,
    lang = lang.name,
    roundsText = rounds.joinToString(";") { "${it.round.name}:${it.matched}:${it.total}:${it.medianResponseMs}" },
    flag = flag.name,
    supportAreasCsv = csv(supportAreas),
    strengthsCsv = csv(strengths),
)

fun ScreeningResultEntity.toResult() = ScreeningResult(
    id = id,
    takenAtMs = takenAtMs,
    lang = enumOrNull<Lang>(lang) ?: Lang.HINDI,
    rounds = roundsText.split(';').filter { it.isNotBlank() }.mapNotNull { part ->
        val p = part.split(':')
        val round = p.getOrNull(0)?.let { enumOrNull<ScreeningRound>(it) } ?: return@mapNotNull null
        RoundSummary(round, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrNull(2)?.toIntOrNull() ?: 0, p.getOrNull(3)?.toLongOrNull() ?: 0)
    },
    flag = enumOrNull<SupportFlag>(flag) ?: SupportFlag.ON_TRACK,
    supportAreas = fromCsv(supportAreasCsv),
    strengths = fromCsv(strengthsCsv),
)

fun ReadingEvent.toEntity() = ReadingEventEntity(word = word, lang = lang.name, kind = kind.name, atMs = atMs)
