package com.tradelogfa.domain.model

data class CompletedTrade(
    val journalDate: GregorianJournalDate,
    val finalResult: TradeFinalResult,
    val details: TradeDetails = TradeDetails(),
)
