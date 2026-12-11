package com.dharmanishitrust.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class VoiceDraftTest {
    private val today = LocalDate.of(2026, 12, 11).toEpochDay()

    @Test
    fun parsesEnglishDonationWithUpiAndPurpose() {
        val d = VoiceDraftParser.parse(
            "Donation from Ravi Kumar 5000 rupees GPay Special Care fund for festival food",
            today
        )
        assertEquals(Kind.DONATION, d.kind)
        assertEquals(Method.UPI, d.method)
        assertEquals(500_000L, d.amountPaise)
        assertEquals("5000", d.amountInputText())
        assertEquals(Fund.SPECIAL_CARE, d.fund)
        assertEquals("Ravi Kumar", d.party)
        assertEquals("festival food", d.purpose)
        assertEquals(today, d.epochDay)
    }

    @Test
    fun parsesEnglishSpokenWordsChequeAndYesterday() {
        val d = VoiceDraftParser.parse(
            "Cheque 456789 from Meena Devi two thousand five hundred rupees Cancer Care fund yesterday",
            today
        )
        assertEquals(Kind.DONATION, d.kind)
        assertEquals(Method.CHEQUE, d.method)
        assertEquals("456789", d.reference)
        assertEquals("Meena Devi", d.party)
        assertEquals(250_000L, d.amountPaise)
        assertEquals(Fund.CANCER_CARE, d.fund)
        assertEquals(today - 1, d.epochDay)
    }

    @Test
    fun parsesEnglishExpenseAndScaledLakhs() {
        val d = VoiceDraftParser.parse(
            "Expense paid to Murugan Stores 1.5 lakh rupees bank transfer Poor Students fund for school books",
            today
        )
        assertEquals(Kind.EXPENSE, d.kind)
        assertEquals(Method.BANK, d.method)
        assertEquals(15_000_000L, d.amountPaise)
        assertEquals(Fund.POOR_STUDENTS, d.fund)
        assertEquals("Murugan Stores", d.party)
        assertEquals("school books", d.purpose)
    }

    @Test
    fun parsesTamilDonation() {
        val d = VoiceDraftParser.parse(
            "ரவி குமார் 5000 ரூபாய் கூகுள் பே புற்றுநோய் நிதி நன்கொடை",
            today
        )
        assertEquals(Kind.DONATION, d.kind)
        assertEquals(Method.UPI, d.method)
        assertEquals(500_000L, d.amountPaise)
        assertEquals(Fund.CANCER_CARE, d.fund)
        assertEquals("ரவி குமார்", d.party)
    }

    @Test
    fun parsesTamilSpokenNumbersAndExpense() {
        val d = VoiceDraftParser.parse(
            "செலவு முருகன் கடை இரண்டாயிரத்து ஐந்நூறு ரூபாய் அன்னதானம் நிதி ரொக்கம்",
            today
        )
        assertEquals(Kind.EXPENSE, d.kind)
        assertEquals(Method.CASH, d.method)
        assertEquals(250_000L, d.amountPaise)
        assertEquals(Fund.ANNADHANAM, d.fund)
        assertEquals("முருகன் கடை", d.party)
    }

    @Test
    fun parsesMixedTamilEnglishSpeechOutputAndPhone() {
        val d = VoiceDraftParser.parse(
            "ரவி 9876543210 1500 ரூபாய் GPay Poor Students fund",
            today
        )
        assertEquals(Kind.DONATION, d.kind)
        assertEquals("9876543210", d.phone)
        assertEquals(150_000L, d.amountPaise)
        assertEquals(Method.UPI, d.method)
        assertEquals(Fund.POOR_STUDENTS, d.fund)
        assertEquals("ரவி", d.party)
    }

    @Test
    fun parsesTransfersInEnglishAndTamil() {
        val toBank = VoiceDraftParser.parse("Cash deposited to bank 10000 rupees", today)
        assertEquals(Kind.TRANSFER, toBank.kind)
        assertEquals(Method.TO_BANK, toBank.method)
        assertEquals(1_000_000L, toBank.amountPaise)
        assertEquals("", toBank.party)

        val toCash = VoiceDraftParser.parse("வங்கியிலிருந்து எடுத்த ரொக்கம் ஐயாயிரம் ரூபாய்", today)
        assertEquals(Kind.TRANSFER, toCash.kind)
        assertEquals(Method.TO_CASH, toCash.method)
        assertEquals(500_000L, toCash.amountPaise)
    }

    @Test
    fun blankInputProducesEmptyDraft() {
        val d = VoiceDraftParser.parse("   ", today)
        assertEquals("", d.rawText)
        assertNull(d.amountPaise)
        assertEquals("", d.party)
    }

    @Test
    fun tamilDisplayLabelsAndReceiptFormattingWork() {
        assertEquals("அருட்பெருஞ்ஜோதி அன்னதான நிதி", Fund.ANNADHANAM.displayTitle(AppLang.TA))
        assertEquals("காசோலை", Method.CHEQUE.displayLabel(AppLang.TA))

        val e = Entry(
            id = 1, uid = "u1", kind = Kind.DONATION, method = Method.UPI, amountPaise = 200_000,
            epochDay = today, party = "ரவி", phone = "", reference = "UPI123", purpose = "",
            remarks = "", receiptNo = "DNT/2026-27/0001", chequeStatus = null, mult = 1,
            reversalOf = null, createdAt = 0L, allocations = listOf(Allocation(Fund.DHARMA_NIDHI, 200_000))
        )
        val taReceipt = receiptText(e, cancelled = false, lang = AppLang.TA)
        assertTrue("தர்ம நிதி அறக்கட்டளை" in taReceipt)
        assertTrue("DNT/2026-27/0001" in taReceipt)
        assertTrue("தர்ம நிதி அறக்கட்டளை" in taReceipt)
    }
}
