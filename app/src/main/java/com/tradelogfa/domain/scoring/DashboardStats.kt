package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.FinalResultType
import com.tradelogfa.domain.model.GregorianJournalDate
import java.time.LocalDate
import java.time.YearMonth

data class DashboardDaySummary(val date: LocalDate, val tradeCount: Long, val score: Long)

/**
 * Real, non-cached dashboard figures derived from completed trades.
 *
 * Scores are scoring units (TP(n)=+n, SL(n)=-n, BE/MC=0), NOT monetary profit/loss.
 * Derived scores and counts are checked; nothing is persisted.
 */
data class DashboardStats(
    val totalTrades: Long,
    val totalScore: Long,
    val todayTradeCount: Long,
    val todayScore: Long,
    val monthTradeCount: Long,
    val monthScore: Long,
    val takeProfitCount: Long,
    val stopLossCount: Long,
    val breakEvenCount: Long,
    val manualCloseCount: Long,
    val recentDays: List<DashboardDaySummary>,
) {
    val hasAnyTrades: Boolean get() = totalTrades > 0L
    val lastTradeDate: LocalDate? get() = recentDays.firstOrNull()?.date
}

object DashboardStatsCalculator {
    fun calculate(
        trades: List<CompletedTrade>,
        today: LocalDate,
    ): DashboardStats {
        val currentMonth = YearMonth.from(today)
        val todayKey = GregorianJournalDate(today)

        var totalScore = 0L
        var todayScore = 0L
        var monthScore = 0L
        var todayCount = 0L
        var monthCount = 0L
        var takeProfit = 0L
        var stopLoss = 0L
        var breakEven = 0L
        var manualClose = 0L
        val recentDays = sortedMapOf<LocalDate, DashboardDaySummary>()

        for (trade in trades) {
            val score = trade.finalResult.score
            totalScore = Math.addExact(totalScore, score)

            val date = trade.journalDate.value
            // Retain only the latest distinct Gregorian days, independent of input order.
            val recentDay = recentDays[date]
            if (recentDay != null) {
                recentDays[date] = recentDay.copy(
                    tradeCount = Math.incrementExact(recentDay.tradeCount),
                    score = Math.addExact(recentDay.score, score),
                )
            } else if (recentDays.size < RECENT_DAY_COUNT || date > recentDays.firstKey()) {
                if (recentDays.size == RECENT_DAY_COUNT) recentDays.remove(recentDays.firstKey())
                recentDays[date] = DashboardDaySummary(date, tradeCount = 1L, score = score)
            }

            if (trade.journalDate == todayKey) {
                todayCount = Math.incrementExact(todayCount)
                todayScore = Math.addExact(todayScore, score)
            }
            if (YearMonth.from(date) == currentMonth) {
                monthCount = Math.incrementExact(monthCount)
                monthScore = Math.addExact(monthScore, score)
            }

            when (trade.finalResult.type) {
                FinalResultType.TAKE_PROFIT -> takeProfit = Math.incrementExact(takeProfit)
                FinalResultType.STOP_LOSS -> stopLoss = Math.incrementExact(stopLoss)
                FinalResultType.BREAK_EVEN -> breakEven = Math.incrementExact(breakEven)
                FinalResultType.MANUAL_CLOSE -> manualClose = Math.incrementExact(manualClose)
            }
        }

        return DashboardStats(
            totalTrades = trades.size.toLong(),
            totalScore = totalScore,
            todayTradeCount = todayCount,
            todayScore = todayScore,
            monthTradeCount = monthCount,
            monthScore = monthScore,
            takeProfitCount = takeProfit,
            stopLossCount = stopLoss,
            breakEvenCount = breakEven,
            manualCloseCount = manualClose,
            recentDays = recentDays.values.reversed(),
        )
    }

    private const val RECENT_DAY_COUNT = 3
}
