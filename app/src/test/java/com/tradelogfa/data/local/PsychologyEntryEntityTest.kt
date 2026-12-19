package com.tradelogfa.data.local

import com.tradelogfa.domain.model.PsychologyEmotion
import com.tradelogfa.domain.model.PsychologyEntry
import com.tradelogfa.domain.model.PsychologyMood
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PsychologyEntryEntityTest {
    @Test
    fun `Gregorian leap day and Persian free text survive the Room mapping`() {
        val entry = PsychologyEntry(
            LocalDate.of(2024, 2, 29), PsychologyMood.NEUTRAL, PsychologyMood.CALM, 5,
            setOf(PsychologyEmotion.RELIEF, PsychologyEmotion.FOMO),
            triggers = "پیام؛ عجله", mistakes = "بی‌توجهی", strengths = "مکث", lessons = "بازخوانی",
            nextDayIntention = "تمرکز", notes = "خط اول,|\nخط دوم 🙂",
        )
        val entity = entry.toEntity()
        assertEquals(entry.date.toEpochDay(), entity.journalDateEpochDay)
        assertEquals("fomo,relief", entity.emotions)
        assertEquals("neutral", entity.preTradeMood)
        assertEquals(entry, entity.toDomain())
    }

    @Test
    fun `empty optional fields and a negative epoch day survive the Room mapping`() {
        val entry = PsychologyEntry(LocalDate.of(1969, 12, 31))
        assertFalse(entry.hasContent)
        assertEquals(-1L, entry.toEntity().journalDateEpochDay)
        assertEquals(entry, entry.toEntity().toDomain())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `discipline rating cannot be outside the supported scale`() {
        PsychologyEntry(LocalDate.of(2024, 2, 29), discipline = 6)
    }
}
