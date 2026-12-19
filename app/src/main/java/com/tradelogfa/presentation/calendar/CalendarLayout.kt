package com.tradelogfa.presentation.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

internal val saturdayFirstWeekDays: List<DayOfWeek> = listOf(
    DayOfWeek.SATURDAY,
    DayOfWeek.SUNDAY,
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

internal val persianGregorianMonthNames = listOf(
    "ژانویه",
    "فوریه",
    "مارس",
    "آوریل",
    "مه",
    "ژوئن",
    "ژوئیه",
    "اوت",
    "سپتامبر",
    "اکتبر",
    "نوامبر",
    "دسامبر",
)

private val jalaliMonthNames = listOf(
    "فروردین",
    "اردیبهشت",
    "خرداد",
    "تیر",
    "مرداد",
    "شهریور",
    "مهر",
    "آبان",
    "آذر",
    "دی",
    "بهمن",
    "اسفند",
)

private val shortJalaliMonthNames = listOf(
    "فرو",
    "ارد",
    "خرد",
    "تیر",
    "مرد",
    "شهر",
    "مهر",
    "آبا",
    "آذر",
    "دی",
    "بهم",
    "اسف",
)

internal fun calendarWeeks(month: YearMonth): List<List<LocalDate?>> {
    val firstDate = month.atDay(1)
    val leadingEmptyDays = saturdayFirstWeekDays.indexOf(firstDate.dayOfWeek)
    val cells = buildList<LocalDate?> {
        repeat(leadingEmptyDays) { add(null) }
        repeat(month.lengthOfMonth()) { dayIndex ->
            add(month.atDay(dayIndex + 1))
        }
        while (size % DAYS_IN_WEEK != 0) {
            add(null)
        }
    }
    return cells.chunked(DAYS_IN_WEEK)
}

internal fun formatGregorianMonth(month: YearMonth): String =
    "${persianGregorianMonthNames[month.monthValue - 1]} ${month.year}"

internal fun formatGregorianDate(date: LocalDate): String =
    "${date.dayOfMonth} ${persianGregorianMonthNames[date.monthValue - 1]} ${date.year}"

internal fun formatCompactJalaliDate(date: JalaliDate): String =
    "${date.dayOfMonth.toPersianDigits()} ${shortJalaliMonthNames[date.month - 1]}"

internal fun formatJalaliDate(date: JalaliDate): String =
    "${date.dayOfMonth.toPersianDigits()} ${jalaliMonthNames[date.month - 1]} " +
        "${date.year.toPersianDigits()} هجری"

internal fun formatScore(score: Long): String = when {
    score > 0L -> "+$score"
    score < 0L -> score.toString().replace('-', '−')
    else -> score.toString()
}

internal fun Int.toPersianDigits(): String = buildString {
    this@toPersianDigits.toString().forEach { character ->
        append(
            when (character) {
                in '0'..'9' -> PERSIAN_DIGITS[character - '0']
                else -> character
            },
        )
    }
}

private const val DAYS_IN_WEEK = 7
private const val PERSIAN_DIGITS = "۰۱۲۳۴۵۶۷۸۹"
