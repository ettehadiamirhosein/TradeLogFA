package com.tradelogfa.presentation.calendar

import android.icu.util.Calendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.time.LocalDate
import java.time.ZoneOffset

data class JalaliDate(
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
) {
    init {
        require(month in 1..12) { "Jalali month must be between 1 and 12." }
        require(dayOfMonth in 1..31) { "Jalali day must be between 1 and 31." }
    }
}

fun interface JalaliDateConverter {
    fun convert(date: LocalDate): JalaliDate
}

class AndroidJalaliDateConverter : JalaliDateConverter {
    override fun convert(date: LocalDate): JalaliDate {
        val calendar = Calendar.getInstance(
            TimeZone.getTimeZone("UTC"),
            ULocale("fa_IR@calendar=persian"),
        )
        check(calendar.type == "persian") {
            "Android ICU Persian calendar is unavailable."
        }
        val epochMillis = date
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        calendar.timeInMillis = epochMillis
        require(calendar.timeInMillis == epochMillis) { "Date is outside the ICU calendar range." }

        return JalaliDate(
            year = calendar.get(Calendar.YEAR),
            month = calendar.get(Calendar.MONTH) + 1,
            dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH),
        )
    }
}

/** A Gregorian date can be representable in Room but outside the ICU timestamp range. */
internal fun JalaliDateConverter.convertForDisplay(date: LocalDate): JalaliDate? = try {
    convert(date)
} catch (_: ArithmeticException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
