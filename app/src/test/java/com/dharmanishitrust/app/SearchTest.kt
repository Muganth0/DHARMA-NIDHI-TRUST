package com.dharmanishitrust.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private fun entry(
        id: Long, kind: Kind = Kind.DONATION, method: Method = Method.CASH, party: String = "A",
        day: Long = 100, fund: Fund? = Fund.SPECIAL_CARE, receipt: String? = null, phone: String = "", reference: String = ""
    ) = Entry(
        id, "u$id", kind, method, 10_000, day, party, phone, reference, "", "", receipt, null, 1, null, 0,
        listOfNotNull(fund?.let { Allocation(it, 10_000) })
    )

    private val all = listOf(
        entry(1, party = "Ravi Kumar", receipt = "DNT/2026-27/0001", phone = "9876543210"),
        entry(2, kind = Kind.EXPENSE, method = Method.UPI, party = "Sun Stationers", fund = Fund.POOR_STUDENTS, day = 120, reference = "UPI778"),
        entry(3, method = Method.CHEQUE, party = "Meena Devi", fund = Fund.CANCER_CARE, day = 140)
    )

    private fun ids(f: EntryFilter) = Search.apply(all, f).map { it.id }

    @Test fun emptyFilterKeepsEverythingInOrder() = assertEquals(listOf(1L, 2L, 3L), ids(EntryFilter()))
    @Test fun textMatchesNameReceiptPhoneReference() {
        assertEquals(listOf(1L), ids(EntryFilter(text = "ravi")))
        assertEquals(listOf(1L), ids(EntryFilter(text = "0001")))
        assertEquals(listOf(1L), ids(EntryFilter(text = "98765")))
        assertEquals(listOf(2L), ids(EntryFilter(text = "upi778")))
    }
    @Test fun everyWordMustMatch() {
        assertEquals(listOf(3L), ids(EntryFilter(text = "meena cheque")))
        assertEquals(emptyList<Long>(), ids(EntryFilter(text = "meena ravi")))
    }
    @Test fun kindMethodFundFilters() {
        assertEquals(listOf(2L), ids(EntryFilter(kind = Kind.EXPENSE)))
        assertEquals(listOf(3L), ids(EntryFilter(method = Method.CHEQUE)))
        assertEquals(listOf(2L), ids(EntryFilter(fund = Fund.POOR_STUDENTS)))
    }
    @Test fun dateRangeIsInclusive() {
        assertEquals(listOf(2L, 3L), ids(EntryFilter(fromDay = 120)))
        assertEquals(listOf(1L, 2L), ids(EntryFilter(toDay = 120)))
        assertEquals(listOf(2L), ids(EntryFilter(fromDay = 120, toDay = 120)))
    }

    @Test fun amountInWordsIndianSystem() {
        assertEquals("Rupees One Thousand Only", amountInWords(100_000))
        assertEquals("Rupees One Lakh Twenty Five Thousand Only", amountInWords(12_500_000))
        assertEquals("Rupees Two Crore Only", amountInWords(2_000_000_000))
        assertEquals("Rupees Twenty Lakh Only", amountInWords(200_000_000))
        assertEquals("Rupees Five Hundred and Fifty Paise Only", amountInWords(50_050))
    }
    @Test fun receiptTextHasAllDetails() {
        val e = entry(1, party = "Ravi Kumar", day = 20_000, receipt = "DNT/2026-27/0001", reference = "")
            .copy(amountPaise = 150_000, purpose = "School fees")
        val t = receiptText(e, cancelled = false)
        listOf("DHARMA NIDHI TRUST", "DNT/2026-27/0001", "Ravi Kumar", "₹1,500.00", "One Thousand Five Hundred Only", "Special Care Fund", "School fees")
            .forEach { assertEquals(it, true, it in t) }
        assertEquals(false, "CANCELLED" in t)
        assertEquals(true, "CANCELLED" in receiptText(e, cancelled = true))
    }

    @Test fun amountInWordsWithPaise() {
        assertEquals("Rupees One and Fifty Paise Only", amountInWords(150))
        assertEquals("Fifty Paise Only", amountInWords(50))
        assertEquals("Rupees Nineteen Only", amountInWords(1_900))
    }
}
