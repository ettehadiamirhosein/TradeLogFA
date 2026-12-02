package com.tradelogfa.presentation.journal

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class TradeFormLabelsTest {
    @Test
    fun `direction and market session use the exact English labels`() {
        assertLabels(
            "trade_direction" to "Direction",
            "trade_direction_buy" to "Buy",
            "trade_direction_sell" to "Sell",
            "trade_session" to "Market Session",
            "trade_session_asia" to "Asia",
            "trade_session_london" to "London",
            "trade_session_new_york" to "New York",
            "trade_session_other" to "Other",
        )
    }

    @Test
    fun `breakEven is a setup label and does not rename BE or other setups`() {
        assertLabels(
            "trade_setup_breakeven" to "breakEven",
            "trade_outcome_be" to "سر‌به‌سر (BE)",
            "trade_setup_mtr" to "MTR",
            "trade_setup_origin_breakout" to "شکست مبدأ",
            "trade_setup_origin_reversal" to "معکوس مبدأ",
            "trade_setup_day_range_breakout" to "شکست سقف و کف روز",
            "trade_setup_day_range_reversal" to "معکوس سقف و کف روز",
            "trade_setup_previous_day_range_breakout" to "شکست سقف و کف روز گذشته",
            "trade_setup_previous_day_range_reversal" to "معکوس سقف و کف روز گذشته",
        )
    }

    private fun assertLabels(vararg expected: Pair<String, String>) {
        // Gradle's :app JVM tests run from the module directory, without Android resource loading.
        val strings = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/values/strings.xml"))
            .getElementsByTagName("string")
        val labels = (0 until strings.length).associate { index ->
            val string = strings.item(index) as Element
            string.getAttribute("name") to string.textContent
        }
        expected.forEach { (name, text) -> assertEquals(name, text, labels[name]) }
    }
}
