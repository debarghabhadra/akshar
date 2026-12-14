package com.aksharlens.core.fakes

import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.ProfileRepository
import com.aksharlens.core.contracts.ReadingEvent
import com.aksharlens.core.contracts.ReadingEventKind
import com.aksharlens.core.contracts.ReadingProfile
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.contracts.Strength
import com.aksharlens.core.contracts.SupportArea
import com.aksharlens.core.contracts.TeacherCard
import com.aksharlens.core.contracts.TeacherCardEncoder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** In-memory repository, pre-filled with the Stitch demo child (Aarav, 7). Lost on app restart. */
class InMemoryProfileRepository(
    seedChild: ChildProfile? = ChildProfile(firstName = "Aarav", age = 7, classLabel = "Class 2"),
) : ProfileRepository {
    private val child = MutableStateFlow(seedChild)
    private val latest = MutableStateFlow<ScreeningResult?>(null)
    private val events = MutableStateFlow<List<ReadingEvent>>(emptyList())

    override fun observeChild(): Flow<ChildProfile?> = child
    override suspend fun saveChild(child: ChildProfile) { this.child.value = child }
    override suspend fun saveScreening(result: ScreeningResult) { latest.value = result }
    override fun observeLatestScreening(): Flow<ScreeningResult?> = latest
    override suspend fun recordReadingEvent(event: ReadingEvent) { events.value = events.value + event }

    override fun observeProfile(): Flow<ReadingProfile?> = combine(child, latest, events) { c, s, e ->
        c ?: return@combine null
        val tricky = e.filter { it.kind == ReadingEventKind.DECODE_REQUESTED }
            .groupingBy { it.word }.eachCount()
            .entries.sortedByDescending { it.value }.take(10).map { it.key }
        val support = (s?.supportAreas.orEmpty() +
            if (tricky.any { w -> w.contains('ि') || w.contains('ी') }) listOf(SupportArea.TRICKY_MATRAS) else emptyList())
            .distinct()
        ReadingProfile(
            child = c,
            strengths = s?.strengths?.ifEmpty { null } ?: listOf(Strength.FIRST_SOUNDS, Strength.ENGLISH_SHORT_VOWELS),
            supportAreas = support.ifEmpty { listOf(SupportArea.TRICKY_MATRAS, SupportArea.LETTER_REVERSALS) },
            latestScreening = s,
            trickyWords = tricky,
            updatedAtMs = maxOf(s?.takenAtMs ?: 0L, e.maxOfOrNull { it.atMs } ?: 0L),
        )
    }

    override suspend fun deleteAll() {
        child.value = null; latest.value = null; events.value = emptyList()
    }
}

class SimpleTeacherCardEncoder : TeacherCardEncoder {
    override fun toCard(profile: ReadingProfile) = TeacherCard(
        childFirstName = profile.child.firstName,
        classLabel = profile.child.classLabel,
        tips = profile.supportAreas.take(3).map { it.teacherTip },
        strengths = profile.strengths.take(2).map { it.label },
    )

    override fun encode(card: TeacherCard): String = buildString {
        append("Akshar - Classroom Support Card\n")
        append(card.childFirstName)
        card.classLabel?.let { append(" (").append(it).append(")") }
        append("\nWhat helps:\n")
        card.tips.forEach { append("- ").append(it).append('\n') }
        if (card.strengths.isNotEmpty()) append("Strengths: ").append(card.strengths.joinToString(", ")).append('\n')
        append(card.note)
    }.take(TeacherCardEncoder.MAX_CHARS)
}
