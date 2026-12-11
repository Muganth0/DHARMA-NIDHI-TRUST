package com.dharmanishitrust.app

import java.time.LocalDate
import java.util.Locale

// ───────────────────────────── Vocabulary ─────────────────────────────

enum class Fund(val key: String, val title: String) {
    SPECIAL_CARE("SPECIAL_CARE", "Special Care Fund"),
    POOR_STUDENTS("POOR_STUDENTS", "Poor Students Welfare Fund"),
    DHARMA_NIDHI("DHARMA_NIDHI", "Dharma Nidhi Trust"),
    CANCER_CARE("CANCER_CARE", "Cancer Patient Care Fund"),
    ANNADHANAM("ANNADHANAM", "ARUTPERUNJOTHI ANNADHANAM FUND");

    companion object {
        fun fromKey(key: String): Fund? = entries.firstOrNull { it.key == key }
    }
}

enum class Kind { DONATION, EXPENSE, TRANSFER }

enum class Account(val label: String) { CASH("Cash"), BANK("Bank") }

/** How money moved. TO_BANK / TO_CASH are the two directions of a cash <-> bank transfer. */
enum class Method(val label: String, val account: Account?) {
    CASH("Cash", Account.CASH),
    UPI("Google Pay / UPI", Account.BANK),
    BANK("Bank transfer", Account.BANK),
    CHEQUE("Cheque", Account.BANK),
    TO_BANK("Cash deposited to bank", null),
    TO_CASH("Cash withdrawn from bank", null);

    companion object {
        val payment = listOf(CASH, UPI, BANK, CHEQUE)
    }
}

enum class ChequeStatus { PENDING, CLEARED, REJECTED }

data class Allocation(val fund: Fund, val paise: Long)

/** An entry as typed by the administrator, before it is saved. */
data class NewEntry(
    val uid: String,
    val kind: Kind,
    val method: Method,
    val amountPaise: Long,
    val epochDay: Long,
    val party: String = "",
    val phone: String = "",
    val reference: String = "",
    val purpose: String = "",
    val remarks: String = "",
    val allocations: List<Allocation> = emptyList()
)

/**
 * One saved line of the books. Entries are never edited or deleted. A mistake is fixed by adding a
 * reversal (mult = -1, reversalOf = the original) and then entering the correct entry again.
 */
data class Entry(
    val id: Long,
    val uid: String,
    val kind: Kind,
    val method: Method,
    val amountPaise: Long,
    val epochDay: Long,
    val party: String,
    val phone: String,
    val reference: String,
    val purpose: String,
    val remarks: String,
    val receiptNo: String?,
    val chequeStatus: ChequeStatus?,
    val mult: Int,
    val reversalOf: Long?,
    val createdAt: Long,
    val allocations: List<Allocation>
)

data class Summary(
    val funds: Map<Fund, Long>,
    val cashPaise: Long,
    val bankPaise: Long,
    val pendingChequePaise: Long,
    val pendingChequeCount: Int,
    val totalDonationsPaise: Long,
    val totalExpensesPaise: Long,
    val todayDonationsPaise: Long,
    val todayExpensesPaise: Long
) {
    val totalBalancePaise: Long get() = funds.values.sum()
}

sealed interface Verdict {
    data object Ok : Verdict
    data class Invalid(val message: String) : Verdict
    data class InsufficientFund(val fund: Fund, val availablePaise: Long) : Verdict
    data class InsufficientAccount(val account: Account, val availablePaise: Long) : Verdict

    /** Same method + reference already recorded: refused, cannot be overridden. */
    data class DuplicateReference(val existing: String) : Verdict

    /** Looks like an entry already recorded: the administrator may confirm and save anyway. */
    data class PossibleDuplicate(val existing: String) : Verdict

    /** The very same form was submitted twice (double tap): nothing new is saved. */
    data class AlreadySaved(val receiptNo: String?) : Verdict
}

// ───────────────────────────── The accounting rules ─────────────────────────────

object Ledger {
    private val EARLIEST_DAY = LocalDate.of(2000, 1, 1).toEpochDay()
    private val Receipt = Regex("""DNT/(\d{4}-\d{2})/(\d+)""")

    /**
     * Money only counts once it is really received. A cheque donation is NOT counted (and cannot be
     * spent) until it is marked cleared; a rejected cheque never counts.
     */
    fun counted(e: Entry): Boolean =
        !(e.kind == Kind.DONATION && e.method == Method.CHEQUE && e.chequeStatus != ChequeStatus.CLEARED)

    fun reversedIds(entries: List<Entry>): Set<Long> = entries.mapNotNull { it.reversalOf }.toSet()

    /** Originals that have not been cancelled. */
    fun active(entries: List<Entry>): List<Entry> {
        val reversed = reversedIds(entries)
        return entries.filter { it.reversalOf == null && it.id !in reversed }
    }

    fun summarize(entries: List<Entry>, todayEpochDay: Long): Summary {
        val funds = Fund.entries.associateWith { 0L }.toMutableMap()
        var cash = 0L
        var bank = 0L
        var pendingPaise = 0L
        var pendingCount = 0
        var donations = 0L
        var expenses = 0L
        var todayDonations = 0L
        var todayExpenses = 0L

        fun addAccount(account: Account?, delta: Long) {
            when (account) {
                Account.CASH -> cash += delta
                Account.BANK -> bank += delta
                null -> Unit
            }
        }

        for (e in entries) {
            val m = e.mult.toLong()
            when (e.kind) {
                Kind.TRANSFER -> {
                    val amount = m * e.amountPaise
                    if (e.method == Method.TO_BANK) { cash -= amount; bank += amount }
                    else { cash += amount; bank -= amount }
                }
                Kind.DONATION, Kind.EXPENSE -> {
                    if (e.kind == Kind.DONATION && e.method == Method.CHEQUE && e.chequeStatus == ChequeStatus.PENDING) {
                        pendingPaise += m * e.amountPaise
                        pendingCount += e.mult
                    }
                    if (!counted(e)) continue
                    val sign = if (e.kind == Kind.DONATION) 1L else -1L
                    for (a in e.allocations) funds[a.fund] = (funds[a.fund] ?: 0L) + sign * m * a.paise
                    addAccount(e.method.account, sign * m * e.amountPaise)
                    if (e.kind == Kind.DONATION) {
                        donations += m * e.amountPaise
                        if (e.epochDay == todayEpochDay) todayDonations += m * e.amountPaise
                    } else {
                        expenses += m * e.amountPaise
                        if (e.epochDay == todayEpochDay) todayExpenses += m * e.amountPaise
                    }
                }
            }
        }
        return Summary(funds, cash, bank, pendingPaise, pendingCount, donations, expenses, todayDonations, todayExpenses)
    }

    /** "2026-27" for any date from 1 April 2026 to 31 March 2027. */
    fun financialYear(epochDay: Long): String {
        val d = LocalDate.ofEpochDay(epochDay)
        val start = if (d.monthValue >= 4) d.year else d.year - 1
        return String.format(Locale.ROOT, "%d-%02d", start, (start + 1) % 100)
    }

    fun nextReceiptNo(entries: List<Entry>, epochDay: Long): String {
        val fy = financialYear(epochDay)
        val highest = entries.mapNotNull { it.receiptNo }
            .mapNotNull { Receipt.matchEntire(it) }
            .filter { it.groupValues[1] == fy }
            .maxOfOrNull { it.groupValues[2].toLong() } ?: 0L
        return String.format(Locale.ROOT, "DNT/%s/%04d", fy, highest + 1)
    }

    private fun describe(e: Entry): String {
        val what = when (e.kind) {
            Kind.DONATION -> "donation"
            Kind.EXPENSE -> "expense"
            Kind.TRANSFER -> "transfer"
        }
        val ref = e.receiptNo?.let { " (receipt $it)" } ?: ""
        return "$what from/to ${e.party.ifBlank { "-" }} of ${formatRupees(e.amountPaise)} on " +
            formatDate(LocalDate.ofEpochDay(e.epochDay)) + ref
    }

    private fun prospective(new: NewEntry, receiptNo: String?, createdAt: Long): Entry = Entry(
        id = -1, uid = new.uid, kind = new.kind, method = new.method, amountPaise = new.amountPaise,
        epochDay = new.epochDay, party = new.party, phone = new.phone, reference = new.reference,
        purpose = new.purpose, remarks = new.remarks, receiptNo = receiptNo,
        chequeStatus = if (new.kind == Kind.DONATION && new.method == Method.CHEQUE) ChequeStatus.PENDING else null,
        mult = 1, reversalOf = null, createdAt = createdAt, allocations = new.allocations
    )

    /** Builds the entry that will be stored (id is filled in by the database). */
    fun build(existing: List<Entry>, new: NewEntry, createdAt: Long): Entry {
        val receipt = if (new.kind == Kind.DONATION) nextReceiptNo(existing, new.epochDay) else null
        return prospective(new, receipt, createdAt)
    }

    /** Checks a new entry against the rules and the current books. Pure: no database needed. */
    fun check(existing: List<Entry>, new: NewEntry, todayEpochDay: Long, allowDuplicate: Boolean): Verdict {
        existing.firstOrNull { it.uid == new.uid }?.let { return Verdict.AlreadySaved(it.receiptNo) }

        if (new.amountPaise !in 1..MAX_PAISE) return Verdict.Invalid("Enter an amount above zero.")
        if (new.epochDay > todayEpochDay) return Verdict.Invalid("The date cannot be in the future.")
        if (new.epochDay < EARLIEST_DAY) return Verdict.Invalid("The date is too far in the past.")
        val phone = new.phone.trim()
        if (phone.isNotEmpty() && !Regex("""\d{10}""").matches(phone)) {
            return Verdict.Invalid("The mobile number must be 10 digits.")
        }

        when (new.kind) {
            Kind.DONATION -> {
                if (new.method !in Method.payment) return Verdict.Invalid("Choose how the donation was received.")
                if (new.party.isBlank()) return Verdict.Invalid("Enter the donor's name.")
                if (new.method == Method.CHEQUE && new.reference.isBlank()) {
                    return Verdict.Invalid("Enter the cheque number.")
                }
                val split = new.allocations
                if (split.isEmpty()) return Verdict.Invalid("Choose a fund for this donation.")
                if (split.any { it.paise <= 0 }) return Verdict.Invalid("Every fund amount must be above zero.")
                if (split.map { it.fund }.toSet().size != split.size) return Verdict.Invalid("A fund is listed twice.")
                val sum = split.sumOf { it.paise }
                if (sum != new.amountPaise) {
                    return Verdict.Invalid(
                        "The fund amounts add up to ${formatRupees(sum)} but the donation is " +
                            "${formatRupees(new.amountPaise)}."
                    )
                }
            }
            Kind.EXPENSE -> {
                if (new.method !in Method.payment) return Verdict.Invalid("Choose how the expense was paid.")
                if (new.party.isBlank()) return Verdict.Invalid("Enter who was paid.")
                if (new.purpose.isBlank()) return Verdict.Invalid("Enter the purpose of the expense.")
                if (new.allocations.size != 1 || new.allocations[0].paise != new.amountPaise) {
                    return Verdict.Invalid("Choose the fund this expense is paid from.")
                }
            }
            Kind.TRANSFER -> {
                if (new.method != Method.TO_BANK && new.method != Method.TO_CASH) {
                    return Verdict.Invalid("Choose the direction of the transfer.")
                }
                if (new.allocations.isNotEmpty()) return Verdict.Invalid("A transfer does not belong to a fund.")
            }
        }

        val active = active(existing)

        // The same bank/UPI/cheque reference can only ever be one real payment.
        val ref = new.reference.trim()
        if (new.kind != Kind.TRANSFER && new.method != Method.CASH && ref.isNotEmpty()) {
            active.firstOrNull {
                it.kind == new.kind && it.method == new.method && it.reference.trim().equals(ref, ignoreCase = true)
            }?.let { return Verdict.DuplicateReference(describe(it)) }
        }

        val before = summarize(existing, todayEpochDay)
        val after = summarize(existing + prospective(new, null, 0L), todayEpochDay)
        if (new.kind == Kind.EXPENSE) {
            val fund = new.allocations[0].fund
            if ((after.funds[fund] ?: 0L) < 0) return Verdict.InsufficientFund(fund, before.funds[fund] ?: 0L)
        }
        if (new.kind == Kind.EXPENSE || new.kind == Kind.TRANSFER) {
            if (after.cashPaise < 0) return Verdict.InsufficientAccount(Account.CASH, before.cashPaise)
            if (after.bankPaise < 0) return Verdict.InsufficientAccount(Account.BANK, before.bankPaise)
        }

        if (!allowDuplicate && new.kind != Kind.TRANSFER) {
            active.firstOrNull {
                it.kind == new.kind && it.amountPaise == new.amountPaise && it.epochDay == new.epochDay &&
                    it.method == new.method && it.party.trim().equals(new.party.trim(), ignoreCase = true)
            }?.let { return Verdict.PossibleDuplicate(describe(it)) }
        }
        return Verdict.Ok
    }

    /** The reversal row that cancels [target]. */
    fun reversalOf(target: Entry, uid: String, reason: String, createdAt: Long): Entry = target.copy(
        id = -1, uid = uid, receiptNo = null, remarks = reason.trim(), mult = -1,
        reversalOf = target.id, createdAt = createdAt
    )

    fun checkReversal(existing: List<Entry>, target: Entry, reason: String, todayEpochDay: Long): Verdict {
        if (reason.isBlank()) return Verdict.Invalid("Enter the reason for cancelling this entry.")
        if (target.reversalOf != null || target.mult != 1) return Verdict.Invalid("This line cannot be cancelled.")
        if (target.id in reversedIds(existing)) return Verdict.Invalid("This entry is already cancelled.")
        val before = summarize(existing, todayEpochDay)
        val after = summarize(existing + reversalOf(target, "", reason, 0L), todayEpochDay)
        for (fund in Fund.entries) {
            if ((after.funds[fund] ?: 0L) < 0) return Verdict.InsufficientFund(fund, before.funds[fund] ?: 0L)
        }
        if (after.cashPaise < 0) return Verdict.InsufficientAccount(Account.CASH, before.cashPaise)
        if (after.bankPaise < 0) return Verdict.InsufficientAccount(Account.BANK, before.bankPaise)
        return Verdict.Ok
    }

    fun checkChequeChange(existing: List<Entry>, target: Entry, status: ChequeStatus): Verdict {
        if (status == ChequeStatus.PENDING) return Verdict.Invalid("Choose cleared or rejected.")
        if (target.kind != Kind.DONATION || target.method != Method.CHEQUE || target.mult != 1 || target.reversalOf != null) {
            return Verdict.Invalid("This is not a cheque donation.")
        }
        if (target.id in reversedIds(existing)) return Verdict.Invalid("This entry was cancelled.")
        if (target.chequeStatus != ChequeStatus.PENDING) return Verdict.Invalid("This cheque is already marked.")
        return Verdict.Ok
    }
}
