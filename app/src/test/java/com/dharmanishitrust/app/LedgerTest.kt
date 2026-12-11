package com.dharmanishitrust.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LedgerTest {
    private val today = LocalDate.of(2026, 12, 11).toEpochDay()
    private var counter = 0
    private val books = mutableListOf<Entry>()

    private fun uid() = "u" + (++counter)

    private fun save(new: NewEntry, allowDuplicate: Boolean = false): Verdict {
        val v = Ledger.check(books, new, today, allowDuplicate)
        if (v == Verdict.Ok) books += Ledger.build(books, new, 0L).copy(id = books.size + 1L)
        return v
    }

    private fun donation(
        rupees: Long, vararg split: Pair<Fund, Long>, method: Method = Method.CASH,
        party: String = "Ravi", ref: String = "", day: Long = today, uid: String = uid()
    ) = NewEntry(
        uid = uid, kind = Kind.DONATION, method = method, amountPaise = rupees * 100, epochDay = day,
        party = party, reference = ref, allocations = split.map { Allocation(it.first, it.second * 100) }
    )

    private fun expense(rupees: Long, fund: Fund, method: Method = Method.CASH, party: String = "Shop", ref: String = "") =
        NewEntry(
            uid = uid(), kind = Kind.EXPENSE, method = method, amountPaise = rupees * 100, epochDay = today,
            party = party, purpose = "Supplies", reference = ref, allocations = listOf(Allocation(fund, rupees * 100))
        )

    private fun transfer(rupees: Long, dir: Method) =
        NewEntry(uid = uid(), kind = Kind.TRANSFER, method = dir, amountPaise = rupees * 100, epochDay = today)

    private fun summary() = Ledger.summarize(books, today)

    @Test
    fun donationCanBeSplitBetweenFunds() {
        val v = save(donation(1000, Fund.SPECIAL_CARE to 500, Fund.POOR_STUDENTS to 300, Fund.CANCER_CARE to 200))
        assertEquals(Verdict.Ok, v)
        val s = summary()
        assertEquals(50_000L, s.funds[Fund.SPECIAL_CARE])
        assertEquals(30_000L, s.funds[Fund.POOR_STUDENTS])
        assertEquals(20_000L, s.funds[Fund.CANCER_CARE])
        assertEquals(0L, s.funds[Fund.ANNADHANAM])
        assertEquals(100_000L, s.totalBalancePaise)
        assertEquals(100_000L, s.cashPaise)
    }

    @Test
    fun splitMustMatchTheDonationExactly() {
        val v = save(donation(1000, Fund.SPECIAL_CARE to 500, Fund.POOR_STUDENTS to 400))
        assertTrue(v is Verdict.Invalid)
        assertTrue(books.isEmpty())
        assertTrue(save(donation(1000, Fund.SPECIAL_CARE to 600, Fund.POOR_STUDENTS to 600)) is Verdict.Invalid)
        assertTrue(save(donation(1000, Fund.SPECIAL_CARE to 500, Fund.SPECIAL_CARE to 500)) is Verdict.Invalid)
    }

    @Test
    fun receiptNumbersAreUniqueAndFollowTheFinancialYear() {
        save(donation(100, Fund.SPECIAL_CARE to 100, party = "A"))
        save(donation(200, Fund.SPECIAL_CARE to 200, party = "B"))
        assertEquals("DNT/2026-27/0001", books[0].receiptNo)
        assertEquals("DNT/2026-27/0002", books[1].receiptNo)
        // 31 March belongs to the previous financial year, 1 April starts a new one.
        assertEquals("2025-26", Ledger.financialYear(LocalDate.of(2026, 3, 31).toEpochDay()))
        assertEquals("2026-27", Ledger.financialYear(LocalDate.of(2026, 4, 1).toEpochDay()))
        save(donation(300, Fund.SPECIAL_CARE to 300, party = "C", day = LocalDate.of(2026, 3, 31).toEpochDay()))
        assertEquals("DNT/2025-26/0001", books[2].receiptNo)
    }

    @Test
    fun expenseCannotExceedTheFundBalance() {
        save(donation(1000, Fund.POOR_STUDENTS to 1000))
        assertEquals(Verdict.Ok, save(expense(400, Fund.POOR_STUDENTS)))
        val v = save(expense(700, Fund.POOR_STUDENTS))
        assertTrue(v is Verdict.InsufficientFund)
        assertEquals(60_000L, (v as Verdict.InsufficientFund).availablePaise)
        assertTrue(save(expense(1, Fund.SPECIAL_CARE)) is Verdict.InsufficientFund)
    }

    @Test
    fun cashAndBankAreTrackedSeparately() {
        save(donation(1000, Fund.SPECIAL_CARE to 1000, method = Method.CASH))
        save(donation(500, Fund.SPECIAL_CARE to 500, method = Method.UPI, party = "B", ref = "UPI1"))
        val s = summary()
        assertEquals(100_000L, s.cashPaise)
        assertEquals(50_000L, s.bankPaise)
        // Paying 800 in cash is fine (cash is 1000) but 1,200 in cash is refused even though the fund has 1,500.
        assertTrue(save(expense(1200, Fund.SPECIAL_CARE, Method.CASH)) is Verdict.InsufficientAccount)
        assertEquals(Verdict.Ok, save(expense(800, Fund.SPECIAL_CARE, Method.CASH)))
    }

    @Test
    fun transferMovesMoneyWithoutCreatingDonationOrExpense() {
        save(donation(1000, Fund.SPECIAL_CARE to 1000))
        assertEquals(Verdict.Ok, save(transfer(600, Method.TO_BANK)))
        var s = summary()
        assertEquals(40_000L, s.cashPaise)
        assertEquals(60_000L, s.bankPaise)
        assertEquals(100_000L, s.totalBalancePaise)
        assertEquals(100_000L, s.totalDonationsPaise)
        assertEquals(0L, s.totalExpensesPaise)
        assertTrue(save(transfer(500, Method.TO_BANK)) is Verdict.InsufficientAccount)
        assertEquals(Verdict.Ok, save(transfer(600, Method.TO_CASH)))
        s = summary()
        assertEquals(100_000L, s.cashPaise)
        assertEquals(0L, s.bankPaise)
    }

    @Test
    fun chequeCountsOnlyAfterItClears() {
        save(donation(2000, Fund.CANCER_CARE to 2000, method = Method.CHEQUE, ref = "000123"))
        var s = summary()
        assertEquals(0L, s.totalBalancePaise)
        assertEquals(0L, s.bankPaise)
        assertEquals(200_000L, s.pendingChequePaise)
        assertEquals(1, s.pendingChequeCount)
        // Pending money cannot be spent.
        assertTrue(save(expense(100, Fund.CANCER_CARE, Method.BANK)) is Verdict.InsufficientFund)

        val cheque = books[0]
        assertEquals(Verdict.Ok, Ledger.checkChequeChange(books, cheque, ChequeStatus.CLEARED))
        books[0] = cheque.copy(chequeStatus = ChequeStatus.CLEARED)
        s = summary()
        assertEquals(200_000L, s.funds[Fund.CANCER_CARE])
        assertEquals(200_000L, s.bankPaise)
        assertEquals(0L, s.pendingChequePaise)
        assertTrue(Ledger.checkChequeChange(books, books[0], ChequeStatus.REJECTED) is Verdict.Invalid)
    }

    @Test
    fun rejectedChequeNeverCounts() {
        save(donation(500, Fund.SPECIAL_CARE to 500, method = Method.CHEQUE, ref = "9"))
        books[0] = books[0].copy(chequeStatus = ChequeStatus.REJECTED)
        val s = summary()
        assertEquals(0L, s.totalBalancePaise)
        assertEquals(0L, s.pendingChequePaise)
        assertEquals(0L, s.totalDonationsPaise)
    }

    @Test
    fun chequeNeedsANumber() {
        assertTrue(save(donation(500, Fund.SPECIAL_CARE to 500, method = Method.CHEQUE)) is Verdict.Invalid)
    }

    @Test
    fun sameReferenceCannotBeRecordedTwice() {
        assertEquals(Verdict.Ok, save(donation(500, Fund.SPECIAL_CARE to 500, method = Method.UPI, ref = "UTR778", party = "A")))
        // Even with a different name, amount and "save anyway", the same UPI reference is refused.
        val v = save(donation(900, Fund.SPECIAL_CARE to 900, method = Method.UPI, ref = "utr778", party = "B"), allowDuplicate = true)
        assertTrue(v is Verdict.DuplicateReference)
        assertEquals(1, books.size)
    }

    @Test
    fun lookAlikeDonationAsksForConfirmation() {
        assertEquals(Verdict.Ok, save(donation(500, Fund.SPECIAL_CARE to 500, party = "Ramu")))
        val again = donation(500, Fund.SPECIAL_CARE to 500, party = " ramu ")
        assertTrue(Ledger.check(books, again, today, false) is Verdict.PossibleDuplicate)
        assertEquals(Verdict.Ok, save(again, allowDuplicate = true))
        assertEquals(2, books.size)
    }

    @Test
    fun doubleTapOfTheSameFormSavesOnce() {
        val form = donation(300, Fund.SPECIAL_CARE to 300, uid = "form-1")
        assertEquals(Verdict.Ok, save(form))
        val second = Ledger.check(books, form, today, true)
        assertTrue(second is Verdict.AlreadySaved)
        assertEquals(books[0].receiptNo, (second as Verdict.AlreadySaved).receiptNo)
    }

    @Test
    fun futureDatesAndBadPhonesAreRefused() {
        assertTrue(save(donation(100, Fund.SPECIAL_CARE to 100, day = today + 1)) is Verdict.Invalid)
        val badPhone = donation(100, Fund.SPECIAL_CARE to 100).copy(phone = "12345")
        assertTrue(save(badPhone) is Verdict.Invalid)
        val goodPhone = donation(100, Fund.SPECIAL_CARE to 100).copy(phone = "9876543210")
        assertEquals(Verdict.Ok, save(goodPhone))
    }

    @Test
    fun cancellingAddsAReversalAndRestoresTheBalances() {
        save(donation(1000, Fund.SPECIAL_CARE to 600, Fund.POOR_STUDENTS to 400))
        val original = books[0]
        assertTrue(Ledger.checkReversal(books, original, "  ", today) is Verdict.Invalid)
        assertEquals(Verdict.Ok, Ledger.checkReversal(books, original, "Entered twice by mistake", today))
        books += Ledger.reversalOf(original, "r1", "Entered twice by mistake", 0L).copy(id = 2)

        val s = summary()
        assertEquals(0L, s.totalBalancePaise)
        assertEquals(0L, s.cashPaise)
        assertEquals(0L, s.totalDonationsPaise)
        assertEquals(2, books.size) // the original line is still there
        assertEquals(setOf(1L), Ledger.reversedIds(books))
        assertTrue(Ledger.checkReversal(books, original, "again", today) is Verdict.Invalid)
        // The cancelled donation and its reversal are not treated as live entries for duplicate checks.
        assertEquals(Verdict.Ok, save(donation(1000, Fund.SPECIAL_CARE to 600, Fund.POOR_STUDENTS to 400)))
    }

    @Test
    fun cannotCancelMoneyThatIsAlreadySpent() {
        save(donation(1000, Fund.SPECIAL_CARE to 1000))
        save(expense(800, Fund.SPECIAL_CARE))
        val v = Ledger.checkReversal(books, books[0], "Wrong donor", today)
        assertTrue(v is Verdict.InsufficientFund)
        // Cancelling the expense first frees the money.
        assertEquals(Verdict.Ok, Ledger.checkReversal(books, books[1], "Wrong fund", today))
    }

    @Test
    fun cancellingAPendingChequeLeavesNothingPending() {
        save(donation(700, Fund.SPECIAL_CARE to 700, method = Method.CHEQUE, ref = "55"))
        books += Ledger.reversalOf(books[0], "r", "Cheque returned to donor", 0L).copy(id = 2)
        val s = summary()
        assertEquals(0L, s.pendingChequePaise)
        assertEquals(0, s.pendingChequeCount)
        assertTrue(Ledger.checkChequeChange(books, books[0], ChequeStatus.CLEARED) is Verdict.Invalid)
    }

    @Test
    fun todaysFiguresUseTheEntryDate() {
        save(donation(100, Fund.SPECIAL_CARE to 100, party = "A"))
        save(donation(250, Fund.SPECIAL_CARE to 250, party = "B", day = today - 3))
        save(expense(40, Fund.SPECIAL_CARE))
        val s = summary()
        assertEquals(10_000L, s.todayDonationsPaise)
        assertEquals(4_000L, s.todayExpensesPaise)
        assertEquals(35_000L, s.totalDonationsPaise)
    }
}
