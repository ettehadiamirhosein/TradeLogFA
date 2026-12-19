package com.tradelogfa.presentation.dashboard

import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardOverviewPresentationTest {
    @Test
    fun `overview goes from one column on narrow content to two on phones and four on wide screens`() {
        assertEquals(1, overviewColumnCount(248f, fontScale = 1f))
        assertEquals(2, overviewColumnCount(296f, fontScale = 1f))
        assertEquals(4, overviewColumnCount(496f, fontScale = 1f))
        assertEquals(2, overviewColumnCount(496f, fontScale = 1.3f))
        assertEquals(1, overviewColumnCount(296f, fontScale = 2f))
    }

    @Test
    fun `decimal scores use a leading sign and at most two fraction digits`() {
        assertEquals("+0٫5", formatDashboardDecimal(0.5, fractionDigits = 2, signed = true))
        assertEquals("−12٫35", formatDashboardDecimal(-12.349, fractionDigits = 2, signed = true))
        assertEquals("0", formatDashboardDecimal(0.0, fractionDigits = 2, signed = true))
        assertEquals("0", formatDashboardDecimal(-0.001, fractionDigits = 2, signed = true))
    }

    @Test
    fun `win rates and percentage point differences use display precision without relative growth`() {
        assertEquals("66٫7", formatDashboardDecimal(200.0 / 3.0, fractionDigits = 1))
        assertEquals("100", formatDashboardDecimal(100.0, fractionDigits = 1))
        assertEquals("+10", formatDashboardDecimal(10.0, fractionDigits = 1, signed = true))
        assertEquals("−2٫4", formatDashboardDecimal(-2.39, fractionDigits = 1, signed = true))
    }
}
