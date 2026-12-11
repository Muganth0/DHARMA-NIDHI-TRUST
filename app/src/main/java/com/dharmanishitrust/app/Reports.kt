package com.dharmanishitrust.app

import java.time.LocalDate
import java.util.Locale

/** Money in and out for one slice of the books (a fund, a method, a donor or a month). */
data class Flow(val label: String, val inPaise: Long, val outPaise: Long, val count: Int) {
    val netPaise: Long get() = inPaise - outPaise
}

data class Report(
    val fromDay: Long,
    val toDay: Long,
    val donationsPaise: Long,
    val expensesPaise: Long,
    val byFund: List<Flow>,
    val byMethod: List<Flow>,
    val byDonor: List<Flow>,
    val byMonth: List<Flow>,
    val transfersInRangePaise: Long
) {
    val netPaise: Long get() = donationsPaise - expensesPaise
}

/**
 * Pure report maths. Uses the same rules as the dashboard: cheques count only when cleared, and a
 * cancelled entry cancels out because its reversal line (mult = -1) is added on the reversal's date.
 */
object Reports {
    fun build(entries: List<Entry>, fromDay: Long, toDay: Long): Report {
        val rows = entries.filter {
            it.epochDay in fromDay..toDay && it.kind != Kind.TRANSFER && Ledger.counted(it)
        }
        val transfers = entries.filter { it.epochDay in fromDay..toDay && it.kind == Kind.TRANSFER }
            .sumOf { it.mult.toLong() * it.amountPaise }

        fun sign(e: Entry) = e.mult.toLong() * e.amountPaise

        val donations = rows.filter { it.kind == Kind.DONATION }.sumOf { sign(it) }
        val expenses = rows.filter { it.kind == Kind.EXPENSE }.sumOf { sign(it) }

        val byFund = Fund.entries.map { f ->
            var i = 0L; var o = 0L; var c = 0
            for (e in rows) for (a in e.allocations) if (a.fund == f) {
                val v = e.mult.toLong() * a.paise
                if (e.kind == Kind.DONATION) i += v else o += v
                c += e.mult
            }
            Flow(f.title, i, o, c)
        }

        val byMethod = Method.payment.map { m ->
            val r = rows.filter { it.method == m }
            Flow(
                m.label,
                r.filter { it.kind == Kind.DONATION }.sumOf { sign(it) },
                r.filter { it.kind == Kind.EXPENSE }.sumOf { sign(it) },
                r.sumOf { it.mult }
            )
        }

        val byDonor = rows.filter { it.kind == Kind.DONATION }
            .groupBy { it.party.trim().lowercase(Locale.ROOT).ifEmpty { "(no name)" } }
            .map { (_, list) ->
                val name = list.first().party.trim().ifEmpty { "(no name)" }
                Flow(name, list.sumOf { sign(it) }, 0L, list.sumOf { it.mult })
            }
            .filter { it.count != 0 || it.inPaise != 0L }
            .sortedWith(compareByDescending<Flow> { it.inPaise }.thenBy { it.label.lowercase(Locale.ROOT) })

        val byMonth = rows.groupBy { LocalDate.ofEpochDay(it.epochDay).let { d -> d.year * 100 + d.monthValue } }
            .toSortedMap()
            .map { (ym, list) ->
                Flow(
                    monthLabel(ym),
                    list.filter { it.kind == Kind.DONATION }.sumOf { sign(it) },
                    list.filter { it.kind == Kind.EXPENSE }.sumOf { sign(it) },
                    list.sumOf { it.mult }
                )
            }

        return Report(fromDay, toDay, donations, expenses, byFund, byMethod, byDonor, byMonth, transfers)
    }

    private fun monthLabel(ym: Int): String {
        val names = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        return "${names[ym % 100 - 1]} ${ym / 100}"
    }

    /** First and last day of the financial year (April–March) containing [epochDay]. */
    fun financialYearRange(epochDay: Long): Pair<Long, Long> {
        val d = LocalDate.ofEpochDay(epochDay)
        val start = if (d.monthValue >= 4) d.year else d.year - 1
        return LocalDate.of(start, 4, 1).toEpochDay() to LocalDate.of(start + 1, 3, 31).toEpochDay()
    }

    fun monthRange(epochDay: Long): Pair<Long, Long> {
        val d = LocalDate.ofEpochDay(epochDay)
        val first = d.withDayOfMonth(1)
        return first.toEpochDay() to first.plusMonths(1).minusDays(1).toEpochDay()
    }

    // ───────────── CSV (opens in Excel / Google Sheets) ─────────────

    fun csvCell(s: String): String {
        // Cells starting with = + - @ would be run as formulas by Excel; prefix them.
        val safe = if (s.isNotEmpty() && s[0] in "=+-@") "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
            "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun rupees(paise: Long): String {
        val neg = paise < 0
        val a = Math.abs(paise)
        return String.format(Locale.ROOT, "%s%d.%02d", if (neg) "-" else "", a / 100, a % 100)
    }

    private fun day(epochDay: Long) = formatDate(LocalDate.ofEpochDay(epochDay))

    private fun line(vararg cells: String) = cells.joinToString(",") { csvCell(it) } + "\r\n"

    fun summaryCsv(r: Report): String {
        val sb = StringBuilder()
        sb.append(line("Dharma Nidhi Trust - Report"))
        sb.append(line("From", day(r.fromDay), "To", day(r.toDay)))
        sb.append(line("Financial year", Ledger.financialYear(r.fromDay)))
        sb.append("\r\n")
        sb.append(line("Total donations (Rs)", rupees(r.donationsPaise)))
        sb.append(line("Total expenses (Rs)", rupees(r.expensesPaise)))
        sb.append(line("Surplus / (deficit) (Rs)", rupees(r.netPaise)))
        sb.append("\r\n")
        fun section(title: String, first: String, rows: List<Flow>, showOut: Boolean) {
            sb.append(line(title))
            if (showOut) sb.append(line(first, "Received (Rs)", "Spent (Rs)", "Net (Rs)", "Entries"))
            else sb.append(line(first, "Donations (Rs)", "Entries"))
            for (f in rows) {
                if (showOut) sb.append(line(f.label, rupees(f.inPaise), rupees(f.outPaise), rupees(f.netPaise), f.count.toString()))
                else sb.append(line(f.label, rupees(f.inPaise), f.count.toString()))
            }
            sb.append("\r\n")
        }
        section("By fund", "Fund", r.byFund, true)
        section("By payment method", "Method", r.byMethod, true)
        section("By month", "Month", r.byMonth, true)
        section("By donor", "Donor", r.byDonor, false)
        return sb.toString()
    }

    /** Every entry in the range, one per row, for the auditor. */
    fun ledgerCsv(entries: List<Entry>, fromDay: Long, toDay: Long): String {
        val sb = StringBuilder()
        sb.append(line("Date", "Type", "Receipt No", "Party", "Phone", "Method", "Reference", "Purpose",
            "Funds", "Amount (Rs)", "Cheque status", "Cancelled?", "Remarks"))
        val reversed = Ledger.reversedIds(entries)
        entries.filter { it.epochDay in fromDay..toDay }
            .sortedWith(compareBy({ it.epochDay }, { it.id }))
            .forEach { e ->
                val funds = e.allocations.joinToString("; ") { "${it.fund.title}: ${rupees(it.paise)}" }
                val type = when {
                    e.reversalOf != null -> "Reversal"
                    else -> e.kind.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }
                }
                sb.append(line(
                    day(e.epochDay), type, e.receiptNo.orEmpty(), e.party, e.phone, e.method.label,
                    e.reference, e.purpose, funds, rupees(e.mult.toLong() * e.amountPaise),
                    e.chequeStatus?.name.orEmpty(), if (e.id in reversed) "Yes" else "", e.remarks
                ))
            }
        return sb.toString()
    }
}
