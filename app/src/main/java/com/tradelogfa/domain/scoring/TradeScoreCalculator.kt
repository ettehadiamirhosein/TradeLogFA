package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.TradeFinalResult
import java.time.YearMonth

object TradeScoreCalculator {
    fun score(result: TradeFinalResult): Long = result.score

    fun dailyScore(
        trades: Iterable<CompletedTrade>,
        date: GregorianJournalDate,
    ): Long = trades
        .asSequence()
        .filter { it.journalDate == date }
        .map { it.finalResult.score }
        .exactSum()

    fun monthlyScore(
        trades: Iterable<CompletedTrade>,
        month: YearMonth,
    ): Long = trades
        .asSequence()
        .filter { YearMonth.from(it.journalDate.value) == month }
        .map { it.finalResult.score }
        .exactSum()

    private fun Sequence<Long>.exactSum(): Long =
        fold(0L) { total, score -> Math.addExact(total, score) }
}
