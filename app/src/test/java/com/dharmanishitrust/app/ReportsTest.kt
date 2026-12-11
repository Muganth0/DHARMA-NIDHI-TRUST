package com.dharmanishitrust.app

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsTest {
    private fun e(
        id: Long, kind: Kind, method: Method, paise: Long, day: LocalDate, party: String = "",
        funds: List<Allocation>, mult: Int = 1, reversalOf: Long? = null, cheque: ChequeStatus? = null
    ) = Entry(
        id, "u$id", kind, method, paise, day.toEpochDay(), party, "", "", "", "", null, cheque, mult,
        reversalOf, 0L, funds
    )

    private val apr = LocalDate.of(2026, 4, 10)
    private val may = LocalDate.of(2026, 5, 5)
    private val from = LocalDate.of(2026, 4, 1).toEpochDay()
    private val to = LocalDate.of(2027, 3, 31).toEpochDay()

    @Test fun totalsAndFundSplit() {
        val list = listOf(
            e(1, Kind.DONATION, Method.CASH, 100_000, apr, "Ravi", listOf(Allocation(Fund.SPECIAL_CARE, 60_000), Allocation(Fund.CANCER_CARE, 40_000))),
            e(2, Kind.EXPENSE, Method.CASH, 10_000, may, "Shop", listOf(Allocation(Fund.SPECIAL_CARE, 10_000)))
        )
        val r = Reports.build(list, from, to)
        assertEquals(100_000, r.donationsPaise)
        assertEquals(10_000, r.expensesPaise)
        assertEquals(90_000, r.netPaise)
        assertEquals(50_000, r.byFund.first { it.label == Fund.SPECIAL_CARE.title }.netPaise)
        assertEquals(40_000, r.byFund.first { it.label == Fund.CANCER_CARE.title }.inPaise)
        assertEquals(2, r.byMonth.size)
    }

    @Test fun cancelledEntryNetsToZero() {
        val a = listOf(Allocation(Fund.DHARMA_NIDHI, 50_000))
        val list = listOf(
            e(1, Kind.DONATION, Method.UPI, 50_000, apr, "Ravi", a),
            e(2, Kind.DONATION, Method.UPI, 50_000, apr, "Ravi", a, mult = -1, reversalOf = 1)
        )
        val r = Reports.build(list, from, to)
        assertEquals(0, r.donationsPaise)
        assertEquals(0, r.byDonor.size)
    }

    @Test fun pendingChequeNotCounted() {
        val a = listOf(Allocation(Fund.DHARMA_NIDHI, 50_000))
        val list = listOf(
            e(1, Kind.DONATION, Method.CHEQUE, 50_000, apr, "A", a, cheque = ChequeStatus.PENDING),
            e(2, Kind.DONATION, Method.CHEQUE, 20_000, apr, "B", a, cheque = ChequeStatus.CLEARED)
        )
        assertEquals(20_000, Reports.build(list, from, to).donationsPaise)
    }

    @Test fun donorsGroupedIgnoringCaseAndSortedByTotal() {
        val a = listOf(Allocation(Fund.DHARMA_NIDHI, 1))
        fun d(id: Long, name: String, p: Long) =
            e(id, Kind.DONATION, Method.CASH, p, apr, name, listOf(Allocation(Fund.DHARMA_NIDHI, p)))
        val r = Reports.build(listOf(d(1, "Ravi", 100), d(2, "ravi ", 200), d(3, "Zed", 250)), from, to)
        assertEquals(listOf("Ravi", "Zed"), r.byDonor.map { it.label })
        assertEquals(300, r.byDonor[0].inPaise)
        assertTrue(a.isNotEmpty())
    }

    @Test fun rangeIsInclusiveAndTransfersExcluded() {
        val a = listOf(Allocation(Fund.DHARMA_NIDHI, 100))
        val list = listOf(
            e(1, Kind.DONATION, Method.CASH, 100, LocalDate.ofEpochDay(from), "A", a),
            e(2, Kind.DONATION, Method.CASH, 100, LocalDate.ofEpochDay(to), "B", a),
            e(3, Kind.DONATION, Method.CASH, 100, LocalDate.ofEpochDay(to + 1), "C", a),
            e(4, Kind.TRANSFER, Method.TO_BANK, 9_999, apr, "", emptyList())
        )
        assertEquals(200, Reports.build(list, from, to).donationsPaise)
    }

    @Test fun financialYearRanges() {
        val (s, t) = Reports.financialYearRange(LocalDate.of(2027, 2, 14).toEpochDay())
        assertEquals(LocalDate.of(2026, 4, 1).toEpochDay(), s)
        assertEquals(LocalDate.of(2027, 3, 31).toEpochDay(), t)
        val (ms, mt) = Reports.monthRange(LocalDate.of(2028, 2, 10).toEpochDay())
        assertEquals(LocalDate.of(2028, 2, 1).toEpochDay(), ms)
        assertEquals(LocalDate.of(2028, 2, 29).toEpochDay(), mt)
    }

    @Test fun csvQuotingAndFormulaGuard() {
        assertEquals("\"a,b\"", Reports.csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Reports.csvCell("say \"hi\""))
        assertEquals("'=SUM(A1)", Reports.csvCell("=SUM(A1)"))
        assertEquals("1234.50", Reports.rupees(123_450))
        assertEquals("-0.05", Reports.rupees(-5))
    }

    @Test fun summaryCsvHasTotals() {
        val list = listOf(e(1, Kind.DONATION, Method.CASH, 150_000, apr, "Ravi", listOf(Allocation(Fund.DHARMA_NIDHI, 150_000))))
        val csv = Reports.summaryCsv(Reports.build(list, from, to))
        assertTrue(csv.contains("Total donations (Rs),1500.00"))
        assertTrue(csv.contains("Ravi,1500.00,1"))
    }
}
