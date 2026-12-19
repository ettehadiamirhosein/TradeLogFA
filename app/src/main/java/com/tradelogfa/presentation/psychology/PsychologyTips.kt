package com.tradelogfa.presentation.psychology

import androidx.annotation.StringRes
import com.tradelogfa.R
import com.tradelogfa.presentation.psychology.PsychologyTipCategory.DISCIPLINE
import com.tradelogfa.presentation.psychology.PsychologyTipCategory.EMOTION
import com.tradelogfa.presentation.psychology.PsychologyTipCategory.PATIENCE
import com.tradelogfa.presentation.psychology.PsychologyTipCategory.PROBABILITY
import com.tradelogfa.presentation.psychology.PsychologyTipCategory.REFLECTION
import java.time.LocalDate
import java.time.YearMonth

internal enum class PsychologyTipCategory(@StringRes val label: Int) {
    PROBABILITY(R.string.psychology_category_probability),
    EMOTION(R.string.psychology_category_emotion),
    DISCIPLINE(R.string.psychology_category_discipline),
    REFLECTION(R.string.psychology_category_reflection),
    PATIENCE(R.string.psychology_category_patience),
}

internal data class PsychologyTip(
    @StringRes val title: Int,
    @StringRes val body: Int,
    val category: PsychologyTipCategory,
    @StringRes val source: Int,
    val sourcePage: Int? = null,
)

internal data class DatedPsychologyTip(val date: LocalDate, val tip: PsychologyTip)

internal object PsychologyTips {
    private val DOUGLAS = R.string.psychology_source_douglas
    private val KROSS_SELF_TALK = R.string.psychology_source_kross_self_talk
    private val KROSS_DISTANCE = R.string.psychology_source_kross_distance
    private val KROSS_CHATTER = R.string.psychology_source_kross_chatter
    private val STEENBARGER = R.string.psychology_source_steenbarger
    private val BUFFETT_1996 = R.string.psychology_source_buffett_1996
    private val BUFFETT_1997 = R.string.psychology_source_buffett_1997

    // Order is part of the calendar: each date has the same tip after restart and across journals.
    private val cycle =
        listOf(
            PsychologyTip(R.string.psychology_tip_01_title, R.string.psychology_tip_01_body, PROBABILITY, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_02_title, R.string.psychology_tip_02_body, EMOTION, KROSS_SELF_TALK),
            PsychologyTip(R.string.psychology_tip_03_title, R.string.psychology_tip_03_body, REFLECTION, STEENBARGER, 43),
            PsychologyTip(R.string.psychology_tip_04_title, R.string.psychology_tip_04_body, PATIENCE, BUFFETT_1997),
            PsychologyTip(R.string.psychology_tip_05_title, R.string.psychology_tip_05_body, PROBABILITY, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_06_title, R.string.psychology_tip_06_body, EMOTION, KROSS_DISTANCE),
            PsychologyTip(R.string.psychology_tip_07_title, R.string.psychology_tip_07_body, DISCIPLINE, STEENBARGER, 109),
            PsychologyTip(R.string.psychology_tip_08_title, R.string.psychology_tip_08_body, PATIENCE, BUFFETT_1996),
            PsychologyTip(R.string.psychology_tip_09_title, R.string.psychology_tip_09_body, REFLECTION, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_10_title, R.string.psychology_tip_10_body, EMOTION, KROSS_CHATTER),
            PsychologyTip(R.string.psychology_tip_11_title, R.string.psychology_tip_11_body, REFLECTION, STEENBARGER, 111),
            PsychologyTip(R.string.psychology_tip_12_title, R.string.psychology_tip_12_body, PROBABILITY, BUFFETT_1997),
            PsychologyTip(R.string.psychology_tip_13_title, R.string.psychology_tip_13_body, DISCIPLINE, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_14_title, R.string.psychology_tip_14_body, EMOTION, KROSS_SELF_TALK),
            PsychologyTip(R.string.psychology_tip_15_title, R.string.psychology_tip_15_body, REFLECTION, STEENBARGER, 103),
            PsychologyTip(R.string.psychology_tip_16_title, R.string.psychology_tip_16_body, REFLECTION, BUFFETT_1997),
            PsychologyTip(R.string.psychology_tip_17_title, R.string.psychology_tip_17_body, PROBABILITY, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_18_title, R.string.psychology_tip_18_body, REFLECTION, KROSS_DISTANCE),
            PsychologyTip(R.string.psychology_tip_19_title, R.string.psychology_tip_19_body, DISCIPLINE, STEENBARGER, 118),
            PsychologyTip(R.string.psychology_tip_20_title, R.string.psychology_tip_20_body, PATIENCE, BUFFETT_1997),
            PsychologyTip(R.string.psychology_tip_21_title, R.string.psychology_tip_21_body, EMOTION, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_22_title, R.string.psychology_tip_22_body, EMOTION, KROSS_CHATTER),
            PsychologyTip(R.string.psychology_tip_23_title, R.string.psychology_tip_23_body, DISCIPLINE, STEENBARGER, 114),
            PsychologyTip(R.string.psychology_tip_24_title, R.string.psychology_tip_24_body, PROBABILITY, BUFFETT_1997),
            PsychologyTip(R.string.psychology_tip_25_title, R.string.psychology_tip_25_body, PROBABILITY, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_26_title, R.string.psychology_tip_26_body, EMOTION, KROSS_DISTANCE),
            PsychologyTip(R.string.psychology_tip_27_title, R.string.psychology_tip_27_body, REFLECTION, STEENBARGER, 170),
            PsychologyTip(R.string.psychology_tip_28_title, R.string.psychology_tip_28_body, DISCIPLINE, BUFFETT_1997),
            PsychologyTip(R.string.psychology_tip_29_title, R.string.psychology_tip_29_body, PROBABILITY, DOUGLAS),
            PsychologyTip(R.string.psychology_tip_30_title, R.string.psychology_tip_30_body, DISCIPLINE, STEENBARGER, 123),
        )

    fun forDate(date: LocalDate): PsychologyTip = cycle[Math.floorMod(date.toEpochDay(), cycle.size.toLong()).toInt()]

    /** Rebuild past tips for the chosen month from their dates, without storing viewing history. */
    fun pastIn(month: YearMonth, today: LocalDate, category: PsychologyTipCategory?): List<DatedPsychologyTip> {
        val currentMonth = YearMonth.from(today)
        val lastDay = when {
            month < currentMonth -> month.lengthOfMonth()
            month == currentMonth -> today.dayOfMonth - 1
            else -> return emptyList()
        }
        return (lastDay downTo 1).map { day ->
            val date = month.atDay(day)
            DatedPsychologyTip(date, forDate(date))
        }.filter { category == null || it.tip.category == category }
    }
}
