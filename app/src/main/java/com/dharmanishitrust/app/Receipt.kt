package com.dharmanishitrust.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.time.LocalDate

/** A receipt exists only for a real donation line (never a cancellation line) that has a receipt number. */
internal fun hasReceipt(e: Entry): Boolean =
    e.kind == Kind.DONATION && e.mult == 1 && e.reversalOf == null && e.receiptNo != null

/** The plain-text receipt sent to the donor (works in WhatsApp, SMS, e-mail). */
internal fun receiptText(e: Entry, cancelled: Boolean, lang: AppLang = AppLang.EN): String = buildString {
    val ta = lang == AppLang.TA
    appendLine(if (ta) "*தர்ம நிதி அறக்கட்டளை*" else "*DHARMA NIDHI TRUST*")
    appendLine(if (ta) "நன்கொடை ரசீது" else "Donation Receipt")
    if (cancelled) appendLine(if (ta) "*** ரத்து செய்யப்பட்டது ***" else "*** CANCELLED ***")
    appendLine("--------------------")
    appendLine((if (ta) "ரசீது எண்: " else "Receipt No: ") + "${e.receiptNo}")
    appendLine((if (ta) "தேதி: " else "Date: ") + formatDate(LocalDate.ofEpochDay(e.epochDay)))
    appendLine((if (ta) "பெற்றவர்: " else "Received from: ") + e.party)
    appendLine((if (ta) "தொகை: " else "Amount: ") + formatRupees(e.amountPaise))
    appendLine("(${amountInWords(e.amountPaise)})")
    append((if (ta) "செலுத்தும் முறை: " else "Payment: ") + e.method.displayLabel(lang))
    if (e.reference.isNotBlank()) append(" (${e.reference})")
    appendLine()
    if (e.allocations.isNotEmpty()) {
        appendLine(
            if (e.allocations.size == 1) (if (ta) "நிதி: " else "Fund: ") + e.allocations[0].fund.displayTitle(lang)
            else if (ta) "நிதிகள்:" else "Funds:"
        )
        if (e.allocations.size > 1) e.allocations.forEach { appendLine("  ${it.fund.displayTitle(lang)}: ${formatRupees(it.paise)}") }
    }
    if (e.purpose.isNotBlank()) appendLine((if (ta) "நோக்கம்: " else "Purpose: ") + e.purpose)
    if (e.method == Method.CHEQUE && e.chequeStatus != ChequeStatus.CLEARED) {
        appendLine(if (ta) "காசோலை தீர்வுக்கு உட்பட்டது." else "Subject to realisation of the cheque.")
    }
    appendLine("--------------------")
    append(if (ta) "உங்கள் தாராள ஆதரவுக்கு நன்றி." else "Thank you for your generous support.")
}

/**
 * Sends the text receipt. With whatsApp = true it opens the donor's WhatsApp chat directly when a 10-digit
 * mobile is saved, otherwise WhatsApp's contact picker. Returns a note for the user, or null when all is fine.
 */
internal fun shareReceipt(
    context: Context,
    e: Entry,
    cancelled: Boolean,
    whatsApp: Boolean,
    phone: String?,
    lang: AppLang = AppLang.EN
): String? {
    val text = receiptText(e, cancelled, lang)
    if (whatsApp) {
        val number = phone.orEmpty().filter { it.isDigit() }.takeLast(10)
        val intent = if (number.length == 10) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$number?text=" + Uri.encode(text)))
        } else {
            Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text); setPackage("com.whatsapp") }
        }
        try {
            context.startActivity(intent)
            return null
        } catch (_: ActivityNotFoundException) {
            // fall through to the normal share list
        }
    }
    return try {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Receipt ${e.receiptNo}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, if (lang == AppLang.TA) "ரசீதைப் பகிர்" else "Share receipt"))
        if (whatsApp) {
            if (lang == AppLang.TA) "இந்தத் தொலைபேசியில் WhatsApp இல்லை; வழக்கமான பகிர்வு பட்டியல் காட்டப்படுகிறது."
            else "WhatsApp was not found on this phone, so the normal share list is shown."
        } else null
    } catch (_: Exception) {
        if (lang == AppLang.TA) "பகிர்வுப் பட்டியலைத் திறக்க முடியவில்லை." else "Could not open the share list."
    }
}
