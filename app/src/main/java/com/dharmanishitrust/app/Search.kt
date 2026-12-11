package com.dharmanishitrust.app

/** What the administrator typed/selected on the Activity screen. Null / blank means "no restriction". */
data class EntryFilter(
    val text: String = "",
    val kind: Kind? = null,
    val fund: Fund? = null,
    val method: Method? = null,
    val fromDay: Long? = null,
    val toDay: Long? = null
) {
    val isEmpty: Boolean
        get() = text.isBlank() && kind == null && fund == null && method == null && fromDay == null && toDay == null
}

object Search {
    /** Keeps the order of [entries] (newest first). Every word typed must appear somewhere in the entry. */
    fun apply(entries: List<Entry>, f: EntryFilter): List<Entry> {
        val words = f.text.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return entries.filter { e ->
            (f.kind == null || e.kind == f.kind) &&
                (f.method == null || e.method == f.method) &&
                (f.fund == null || e.allocations.any { it.fund == f.fund }) &&
                (f.fromDay == null || e.epochDay >= f.fromDay) &&
                (f.toDay == null || e.epochDay <= f.toDay) &&
                (words.isEmpty() || haystack(e).let { h -> words.all { it in h } })
        }
    }

    private fun haystack(e: Entry): String = listOf(
        e.party, e.phone, e.reference, e.purpose, e.remarks, e.receiptNo.orEmpty(), e.method.label,
        e.allocations.joinToString(" ") { it.fund.title }
    ).joinToString(" ").lowercase()
}

/** Amount in words in the Indian system (lakh / crore), as printed on receipts. */
fun amountInWords(paise: Long): String {
    if (paise <= 0) return "Zero"
    val rupees = paise / 100
    val ps = (paise % 100).toInt()
    val parts = mutableListOf<String>()
    if (rupees > 0) parts += "Rupees " + wordsBelowArab(rupees)
    if (ps > 0) parts += (if (rupees > 0) "and " else "") + twoDigits(ps) + " Paise"
    return parts.joinToString(" ") + " Only"
}

private val Ones = listOf(
    "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve",
    "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
)
private val Tens = listOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")

private fun twoDigits(n: Int): String =
    if (n < 20) Ones[n] else Tens[n / 10] + if (n % 10 != 0) " " + Ones[n % 10] else ""

private fun threeDigits(n: Int): String {
    val h = n / 100
    val rest = n % 100
    return listOfNotNull(
        if (h > 0) Ones[h] + " Hundred" else null,
        if (rest > 0) twoDigits(rest) else null
    ).joinToString(" ")
}

private fun wordsBelowArab(n: Long): String {
    var rest = n
    val crore = (rest / 10_000_000).toInt(); rest %= 10_000_000
    val lakh = (rest / 100_000).toInt(); rest %= 100_000
    val thousand = (rest / 1_000).toInt(); rest %= 1_000
    return listOfNotNull(
        if (crore > 0) twoDigitsOrMore(crore) + " Crore" else null,
        if (lakh > 0) twoDigits(lakh) + " Lakh" else null,
        if (thousand > 0) twoDigits(thousand) + " Thousand" else null,
        if (rest > 0) threeDigits(rest.toInt()) else null
    ).joinToString(" ")
}

/** Crore part can exceed 99 only above Rs 100 crore (not possible: MAX_PAISE is under 1000 crore). */
private fun twoDigitsOrMore(n: Int): String = if (n < 100) twoDigits(n) else threeDigits(n)
