package com.tradelogfa.presentation.psychology

import com.tradelogfa.R
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PsychologyTipsTest {
    @Test
    fun `a calendar day has one stable tip and 30 consecutive days cover the full catalog`() {
        val today = LocalDate.of(2024, 2, 29)
        val cycle = (0L..29L).map { PsychologyTips.forDate(today.plusDays(it)) }
        assertEquals(30, cycle.map { it.title }.toSet().size)
        assertEquals(30, cycle.map { it.body }.toSet().size)
        assertEquals(PsychologyTipCategory.entries.toSet(), cycle.map { it.category }.toSet())
        assertEquals(cycle.first(), PsychologyTips.forDate(today.plusDays(30)))
        assertNotEquals(cycle.first(), PsychologyTips.forDate(today.plusDays(1)))
        assertEquals(
            setOf(
                R.string.psychology_source_douglas, R.string.psychology_source_kross_self_talk,
                R.string.psychology_source_kross_distance, R.string.psychology_source_kross_chatter,
                R.string.psychology_source_steenbarger, R.string.psychology_source_buffett_1996,
                R.string.psychology_source_buffett_1997,
            ),
            cycle.map { it.source }.toSet(),
        )
    }

    @Test
    fun `archive can browse an older leap month newest first and filter every category`() {
        val today = LocalDate.of(2025, 1, 1)
        val month = YearMonth.of(2024, 2)
        val archive = PsychologyTips.pastIn(month, today, null)
        assertEquals((29 downTo 1).map(month::atDay), archive.map { it.date })
        assertTrue(archive.all { it.tip == PsychologyTips.forDate(it.date) })
        PsychologyTipCategory.entries.forEach { category ->
            val filtered = PsychologyTips.pastIn(month, today, category)
            assertTrue(filtered.isNotEmpty())
            assertEquals(archive.filter { it.tip.category == category }, filtered)
        }
    }

    @Test
    fun `archive excludes today and future days even across month boundaries`() {
        val today = LocalDate.of(2025, 1, 4)
        val month = YearMonth.from(today)
        assertEquals((1L..3L).map(today::minusDays), PsychologyTips.pastIn(month, today, null).map { it.date })
        assertTrue(PsychologyTips.pastIn(month, month.atDay(1), null).isEmpty())
        assertTrue(PsychologyTips.pastIn(month.plusMonths(1), today, null).isEmpty())
    }

    @Test
    fun `negative epoch days and the earliest supported date have a valid tip`() {
        val epoch = LocalDate.ofEpochDay(0)
        assertEquals(R.string.psychology_tip_01_title, PsychologyTips.forDate(epoch).title)
        assertEquals(R.string.psychology_tip_30_title, PsychologyTips.forDate(epoch.minusDays(1)).title)
        val firstMonth = YearMonth.from(LocalDate.MIN)
        assertTrue(PsychologyTips.pastIn(firstMonth, LocalDate.MIN, null).isEmpty())
        assertEquals(LocalDate.MIN, PsychologyTips.pastIn(firstMonth, LocalDate.MIN.plusDays(1), null).single().date)
    }
}
