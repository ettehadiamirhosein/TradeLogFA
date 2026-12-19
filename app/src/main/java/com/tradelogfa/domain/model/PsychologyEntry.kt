package com.tradelogfa.domain.model

import java.time.LocalDate

enum class PsychologyMood(val storageCode: String) {
    CALM("calm"),
    FOCUSED("focused"),
    NEUTRAL("neutral"),
    TENSE("tense"),
    TIRED("tired"),
    EXCITED("excited"),
    DISCOURAGED("discouraged"),
}

enum class PsychologyEmotion(val storageCode: String) {
    FEAR("fear"),
    FOMO("fomo"),
    IMPATIENCE("impatience"),
    ANGER("anger"),
    OVERCONFIDENCE("overconfidence"),
    DOUBT("doubt"),
    RELIEF("relief"),
    SATISFACTION("satisfaction"),
}

data class PsychologyEntry(
    val date: LocalDate,
    val preTradeMood: PsychologyMood? = null,
    val postTradeMood: PsychologyMood? = null,
    val discipline: Int? = null,
    val emotions: Set<PsychologyEmotion> = emptySet(),
    val triggers: String = "",
    val mistakes: String = "",
    val strengths: String = "",
    val lessons: String = "",
    val nextDayIntention: String = "",
    val notes: String = "",
) {
    init {
        require(discipline == null || discipline in DISCIPLINE_RANGE)
    }

    val hasContent: Boolean
        get() = preTradeMood != null || postTradeMood != null || discipline != null || emotions.isNotEmpty() ||
            triggers.isNotBlank() || mistakes.isNotBlank() || strengths.isNotBlank() || lessons.isNotBlank() ||
            nextDayIntention.isNotBlank() || notes.isNotBlank()

    val isWithinNoteLimit: Boolean
        get() = listOf(triggers, mistakes, strengths, lessons, nextDayIntention, notes).all { it.length <= MAX_NOTE_LENGTH }

    companion object {
        val DISCIPLINE_RANGE = 1..5
        // Keep a fully populated row comfortably within Android's SQLite cursor window.
        const val MAX_NOTE_LENGTH = 16_384
    }
}
