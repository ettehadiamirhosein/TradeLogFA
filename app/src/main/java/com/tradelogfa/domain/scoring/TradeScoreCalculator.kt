package com.tradelogfa.domain.scoring

import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.TradeFinalResult
import java.time.YearMonth

object TradeScoreCalculator {
    fun score(result: TradeFinalResult): Int = result.score

    fun dailyScore(
        trades: Iterable<CompletedTrade>,
        date: GregorianJournalDate,
    ): Int = trades
        .asSequence()
        .filter { it.journalDate == date }
        .map { it.finalResult.score }
        .exactSum()

    fun monthlyScore(
        trades: Iterable<CompletedTrade>,
        month: YearMonth,
    ): Int = trades
        .asSequence()
        .filter { YearMonth.from(it.journalDate.value) == month }
        .map { it.finalResult.score }
        .exactSum()

    private fun Sequence<Int>.exactSum(): Int =
        fold(0) { total, score -> Math.addExact(total, score) }
}
