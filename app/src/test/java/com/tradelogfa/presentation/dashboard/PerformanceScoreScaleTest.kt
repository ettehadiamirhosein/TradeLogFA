package com.tradelogfa.presentation.dashboard

import com.tradelogfa.domain.scoring.DashboardPerformancePoint
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PerformanceScoreScaleTest {
    @Test
    fun `positive and negative only series still include the opening zero`() {
        val positive = scale(3, 9)
        assertEquals(0L, positive.low)
        assertEquals(9L, positive.high)
        assertEquals(1f, positive.heightFraction(0), 0f)

        val negative = scale(-3, -9)
        assertEquals(-9L, negative.low)
        assertEquals(0L, negative.high)
        assertEquals(0f, negative.heightFraction(0), 0f)
    }

    @Test
    fun `zero sits between the extremes in a mixed series`() {
        val scale = scale(-3, 9)
        assertEquals(0f, scale.heightFraction(9), 0f)
        assertEquals(0.75f, scale.heightFraction(0), 0f)
        assertEquals(1f, scale.heightFraction(-3), 0f)
    }

    @Test
    fun `repeated zero scores draw a level trace in the middle`() {
        val scale = scale(0, 0)
        assertEquals(0L, scale.low)
        assertEquals(0L, scale.high)
        assertEquals(0.5f, scale.heightFraction(0), 0f)
    }

    @Test
    fun `score range handles Long limits without overflowing`() {
        val scale = scale(Long.MIN_VALUE, Long.MAX_VALUE)
        assertEquals(0f, scale.heightFraction(Long.MAX_VALUE), 0f)
        assertEquals(0.5f, scale.heightFraction(0), 0f)
        assertEquals(1f, scale.heightFraction(Long.MIN_VALUE), 0f)
    }

    private fun scale(vararg scores: Long): PerformanceScoreScale = PerformanceScoreScale.from(
        scores.map { DashboardPerformancePoint(LocalDate.of(2026, 11, 22), null, 1L, it) },
    )
}
