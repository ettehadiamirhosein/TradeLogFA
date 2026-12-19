package com.tradelogfa.domain.model

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketScheduleTest {
    @Test
    fun `Saturday and Sunday are closed while Monday through Friday are open`() {
        val sunday = LocalDate.of(2026, 11, 15)
        assertTrue(MarketSchedule.isClosed(sunday.minusDays(1)))
        assertTrue(MarketSchedule.isClosed(sunday))
        assertFalse(MarketSchedule.isClosed(sunday.plusDays(1)))
        assertFalse(MarketSchedule.isClosed(sunday.plusDays(2)))
        assertFalse(MarketSchedule.isClosed(sunday.plusDays(3)))
        assertFalse(MarketSchedule.isClosed(sunday.plusDays(4)))
        assertFalse(MarketSchedule.isClosed(sunday.plusDays(5)))
        assertTrue(MarketSchedule.isClosed(sunday.plusDays(6)))
    }
}
