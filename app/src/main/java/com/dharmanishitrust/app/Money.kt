package com.dharmanishitrust.app

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

/** Largest single amount accepted: Rs 99,99,99,999.99 (stored as paise). */
const val MAX_PAISE = 99_999_999_999L

private val Digits = Regex("""\d{1,9}(\.\d{1,2})?""")

/**
 * Parses a rupee amount typed by a person ("1500", "1,500.5", "0.25") into paise.
 * Returns null for blank, zero, negative, over-precise (3+ decimals), non-numeric or too-large input.
 * Money is always handled as integer paise, never floating point.
 */
fun parseRupeesToPaise(input: String): Long? {
    val s = input.trim().replace(",", "")
    if (!Digits.matches(s)) return null
    val parts = s.split('.')
    val rupees = parts[0].toLong()
    val fraction = if (parts.size == 2) parts[1].padEnd(2, '0').toLong() else 0L
    val paise = rupees * 100 + fraction
    return if (paise in 1..MAX_PAISE) paise else null
}

/** Formats paise using Indian digit grouping, e.g. 12345678 -> "₹1,23,456.78". */
fun formatRupees(paise: Long, decimals: Boolean = true): String {
    val negative = paise < 0
    val abs = Math.abs(paise)
    val digits = (abs / 100).toString()
    val grouped = if (digits.length <= 3) {
        digits
    } else {
        digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
    }
    val fraction = if (decimals) String.format(Locale.US, ".%02d", abs % 100) else ""
    return (if (negative) "-" else "") + "₹" + grouped + fraction
}

private val DateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.US).withResolverStyle(ResolverStyle.STRICT)

/** Parses "dd/MM/yyyy"; returns null if malformed or not a real calendar date. */
fun parseDate(input: String): LocalDate? =
    try { LocalDate.parse(input.trim(), DateFormat) } catch (_: Exception) { null }

fun formatDate(date: LocalDate): String = date.format(DateFormat)
