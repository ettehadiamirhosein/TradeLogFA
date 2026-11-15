package com.tradelogfa.domain.model

import java.time.LocalDate

@JvmInline
value class GregorianJournalDate(val value: LocalDate) {
    val year: Int
        get() = value.year

    val month: Int
        get() = value.monthValue

    val dayOfMonth: Int
        get() = value.dayOfMonth

    companion object {
        fun of(year: Int, month: Int, dayOfMonth: Int): GregorianJournalDate =
            GregorianJournalDate(LocalDate.of(year, month, dayOfMonth))
    }
}
