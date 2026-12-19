package com.tradelogfa.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

object MarketSchedule {
    fun isClosed(date: LocalDate): Boolean = when (date.dayOfWeek) {
        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> true
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        -> false
    }
}
