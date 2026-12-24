package org.stuvvion.commerce.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.commerce.parseMoney

class MoneyTest {
    @Test fun formatsWithoutFloatingPoint() {
        assertEquals("USD 1,234.56", formatMoney(123456, "USD"))
        assertEquals("USD 0.05", formatMoney(5, "USD"))
        assertEquals("USD 1,000,000.00", formatMoney(100_000_000, "USD"))
    }

    @Test fun parsesPricesStrictly() {
        assertEquals(1250, parseMoney("12.5"))
        assertEquals(1205, parseMoney("12.05"))
        assertEquals(100000, parseMoney("1,000"))
        listOf("1234.5", "1234,50", "1,234.50", "1.234,50").forEach { assertEquals(123450, parseMoney(it), it) }
        assertNull(parseMoney("12.345")); assertNull(parseMoney("-1")); assertNull(parseMoney("abc")); assertNull(parseMoney("1,23,4")); assertNull(parseMoney("1,234,50"))
    }
}
