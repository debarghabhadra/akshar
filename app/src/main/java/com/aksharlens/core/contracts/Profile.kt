package com.aksharlens.core.contracts

import kotlinx.coroutines.flow.Flow

/** Gentle, non-clinical labels. Parent text and teacher tip are fixed copy (child-safe). */
enum class SupportArea(val parentLabel: String, val teacherTip: String) {
    LETTER_SOUNDS("Matching letters to sounds", "Short daily letter-sound practice with picture cards."),
    RHYME("Hearing rhymes", "Clap and say rhyming pairs before reading."),
    FIRST_SOUNDS("Hearing first sounds", "Say the first sound slowly before the whole word."),
    TRICKY_MATRAS("Tricky matras (ि vs ी)", "Extra 30 seconds for Hindi ि / ी matra words."),
    LETTER_REVERSALS("Letter reversals (b/d)", "Use 1.5x line spacing and point to b/d with a finger."),
}

enum class Strength(val label: String) {
    LETTER_SOUNDS("Letter sounds"),
    RHYME("Hearing rhymes"),
    FIRST_SOUNDS("Phoneme recognition"),
    ENGLISH_SHORT_VOWELS("English short vowels"),
    STORYTELLING("Strong verbal storytelling"),
}

data class ChildProfile(
    val id: Long = 1,
    val firstName: String,
    val age: Int,
    val classLabel: String? = null,
    val languages: Set<Lang> = setOf(Lang.HINDI, Lang.ENGLISH),
    val avatarKey: String = "owl",
)

enum class ReadingEventKind { DECODE_REQUESTED, READ_ALOUD_MATCHED, READ_ALOUD_RETRY }

/** Logged locally whenever the lens decodes a word. Feeds "tricky words" in the profile. */
data class ReadingEvent(
    val word: String,
    val lang: Lang,
    val kind: ReadingEventKind,
    val atMs: Long,
)

/** Plain summary for parents (Stitch "Share" screen). Built from local data only. */
data class ReadingProfile(
    val child: ChildProfile,
    val strengths: List<Strength>,
    val supportAreas: List<SupportArea>,
    val latestScreening: ScreeningResult?,
    /** Most-decoded words, most frequent first (max 10). */
    val trickyWords: List<String>,
    val updatedAtMs: Long,
)

/** Local-only storage (Room). No method may send data off the phone. */
interface ProfileRepository {
    fun observeChild(): Flow<ChildProfile?>
    suspend fun saveChild(child: ChildProfile)
    suspend fun saveScreening(result: ScreeningResult)
    fun observeLatestScreening(): Flow<ScreeningResult?>
    suspend fun recordReadingEvent(event: ReadingEvent)
    fun observeProfile(): Flow<ReadingProfile?>
    suspend fun deleteAll()
    /** Removes the Quick Check results saved at exactly [takenAtMs] (Developer mode's sample row). */
    suspend fun deleteScreeningsTakenAt(takenAtMs: Long) {}
}

/** Content of the teacher QR card. Keep the encoded text <= 300 chars so a 160dp QR scans easily. */
data class TeacherCard(
    val childFirstName: String,
    val classLabel: String?,
    val tips: List<String>,
    val strengths: List<String>,
    val note: String = "Not a diagnosis. Shared by parent. Made offline on this phone.",
)

interface TeacherCardEncoder {
    fun toCard(profile: ReadingProfile): TeacherCard
    /** Plain text readable by any phone camera, offline. */
    fun encode(card: TeacherCard): String

    companion object {
        const val MAX_CHARS = 300
    }
}
