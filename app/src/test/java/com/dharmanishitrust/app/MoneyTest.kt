package com.dharmanishitrust.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test fun parsesWholeAndDecimalAmounts() {
        assertEquals(150_000L, parseRupeesToPaise("1500"))
        assertEquals(150_050L, parseRupeesToPaise("1,500.5"))
        assertEquals(25L, parseRupeesToPaise("0.25"))
        assertEquals(1L, parseRupeesToPaise("0.01"))
        assertEquals(99_999_999_999L, parseRupeesToPaise("99,99,99,999.99"))
        assertEquals(100L, parseRupeesToPaise("  1  "))
    }

    @Test fun rejectsInvalidAmounts() {
        listOf("", " ", "0", "0.00", "-5", "abc", "1.234", "1..2", ".5", "5.", "1e3", "1000000000", "1 000")
            .forEach { assertNull("'$it' should be rejected", parseRupeesToPaise(it)) }
    }

    @Test fun formatsWithIndianGrouping() {
        assertEquals("₹0.00", formatRupees(0))
        assertEquals("₹5.00", formatRupees(500))
        assertEquals("₹999.99", formatRupees(99_999))
        assertEquals("₹1,000.00", formatRupees(100_000))
        assertEquals("₹1,23,456.78", formatRupees(12_345_678))
        assertEquals("₹99,99,99,999.99", formatRupees(MAX_PAISE))
        assertEquals("-₹2,500", formatRupees(-250_000, decimals = false))
    }

    @Test fun roundTripsThroughParseAndFormat() {
        listOf(1L, 99L, 100L, 12_345L, 12_345_678L, MAX_PAISE).forEach {
            assertEquals(it, parseRupeesToPaise(formatRupees(it).removePrefix("₹")))
        }
    }

    @Test fun parsesOnlyRealCalendarDates() {
        assertNotNull(parseDate("29/02/2028"))
        assertNotNull(parseDate("11/12/2026"))
        listOf("31/04/2026", "29/02/2027", "2026-12-11", "1/1/2026", "", "aa/bb/cccc")
            .forEach { assertNull("'$it' should be rejected", parseDate(it)) }
    }
}
