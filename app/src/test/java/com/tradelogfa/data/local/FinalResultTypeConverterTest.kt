package com.tradelogfa.data.local

import com.tradelogfa.domain.model.FinalResultType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FinalResultTypeConverterTest {
    private val converter = FinalResultTypeConverter()

    @Test
    fun `take profit uses TP code`() {
        assertEquals("TP", converter.toStorage(FinalResultType.TAKE_PROFIT))
        assertEquals(FinalResultType.TAKE_PROFIT, converter.fromStorage("TP"))
    }

    @Test
    fun `stop loss uses SL code`() {
        assertEquals("SL", converter.toStorage(FinalResultType.STOP_LOSS))
        assertEquals(FinalResultType.STOP_LOSS, converter.fromStorage("SL"))
    }

    @Test
    fun `break even uses BE code`() {
        assertEquals("BE", converter.toStorage(FinalResultType.BREAK_EVEN))
        assertEquals(FinalResultType.BREAK_EVEN, converter.fromStorage("BE"))
    }

    @Test
    fun `manual close uses MC code`() {
        assertEquals("MC", converter.toStorage(FinalResultType.MANUAL_CLOSE))
        assertEquals(FinalResultType.MANUAL_CLOSE, converter.fromStorage("MC"))
    }

    @Test
    fun `every result type round trips through its stable code`() {
        FinalResultType.entries.forEach { resultType ->
            assertEquals(
                resultType,
                converter.fromStorage(converter.toStorage(resultType)),
            )
        }
    }

    @Test
    fun `invalid stored codes are rejected`() {
        listOf("", "tp", "TAKE_PROFIT", "UNKNOWN").forEach { invalidCode ->
            val error = assertThrows(IllegalArgumentException::class.java) {
                converter.fromStorage(invalidCode)
            }

            assertEquals("Unknown stored final result code: $invalidCode", error.message)
        }
    }
}
