package com.dharmanishitrust.app

import java.math.BigDecimal
import java.util.Locale

/** Parsed draft produced from Tamil or English voice dictation before administrator review. */
data class VoiceDraft(
    val rawText: String,
    val kind: Kind = Kind.DONATION,
    val method: Method = Method.CASH,
    val amountPaise: Long? = null,
    val epochDay: Long,
    val party: String = "",
    val phone: String = "",
    val reference: String = "",
    val purpose: String = "",
    val remarks: String = "",
    val fund: Fund? = null
) {
    fun amountInputText(): String {
        val p = amountPaise ?: return ""
        val rupees = p / 100
        val rem = p % 100
        return if (rem == 0L) rupees.toString() else String.format(Locale.ROOT, "%d.%02d", rupees, rem)
    }
}

/**
 * Pure parser for English, Tamil, and mixed Tanglish spoken sentences.
 * Always produces an unpersisted [VoiceDraft] for review in [EntryForm]; never writes to the ledger.
 */
object VoiceDraftParser {

    private val LABELED_PHONE = Regex("""(?:mobile|phone|ph|cell|மொபைல்|போன்|கைபேசி)\s*(?:no|number|எண்)?\s*[:#-]?\s*(?:\+91[\s-]?)?(\d{10})(?!\d)""", RegexOption.IGNORE_CASE)
    private val INDIAN_MOBILE = Regex("""(?<!\d)(?:\+91[\s-]?)?([6-9]\d{4}[\s-]?\d{5})(?!\d)""")
    private val DATE_LITERAL = Regex("""\b(\d{2}/\d{2}/\d{4})\b""")

    private val REF_WITH_PREFIX = Regex(
        """(?:cheque\s*(?:no|number|#)?|chq\s*(?:no|number|#)?|ref(?:erence)?\s*(?:no|number|#)?|utr\s*(?:no|number|#)?|காசோலை\s*(?:எண்)?|குறிப்பு\s*எண்)\s*(?:is|:|#|-)?\s*([A-Za-z0-9-]{3,20})(?!\s*(?:rupees?|rs\.?|inr|ரூபாய்|ரூ)\b)""",
        RegexOption.IGNORE_CASE
    )

    private val SCALED_NUMBER = Regex(
        """(?:₹|rs\.?|inr)?\s*(\d[\d,]*(?:\.\d{1,2})?)\s*(crores?|crore|lakhs?|lacs?|lakh|lac|thousands?|thousand|hundreds?|hundred|கோடி|லட்சம்|ஆயிரம்|நூறு)\b""",
        RegexOption.IGNORE_CASE
    )
    private val CURRENCY_NUMBER = Regex(
        """(?:₹|rs\.?|inr)\s*(\d[\d,]*(?:\.\d{1,2})?)|(\d[\d,]*(?:\.\d{1,2})?)\s*(?:rupees?|rs\.?|inr|ரூபாய்|ரூ(?:\s|$))""",
        RegexOption.IGNORE_CASE
    )
    private val PLAIN_NUMBER = Regex("""(?<!\d)(\d[\d,]*(?:\.\d{1,2})?)(?!\d)""")

    private val FUND_KEYWORDS: List<Pair<String, Fund>> = listOf(
        // Annadhanam
        "arutperunjothi annadhanam fund" to Fund.ANNADHANAM,
        "arutperunjothi annadhanam" to Fund.ANNADHANAM,
        "arutperunjothi" to Fund.ANNADHANAM,
        "annadhanam fund" to Fund.ANNADHANAM,
        "annadanam fund" to Fund.ANNADHANAM,
        "annadhanam" to Fund.ANNADHANAM,
        "annadanam" to Fund.ANNADHANAM,
        "அருட்பெருஞ்ஜோதி அன்னதான நிதி" to Fund.ANNADHANAM,
        "அருட்பெருஞ்ஜோதி" to Fund.ANNADHANAM,
        "அன்னதானம் நிதி" to Fund.ANNADHANAM,
        "அன்னதான நிதி" to Fund.ANNADHANAM,
        "அன்னதானம்" to Fund.ANNADHANAM,
        "அன்னதான" to Fund.ANNADHANAM,
        // Poor Students
        "poor students welfare fund" to Fund.POOR_STUDENTS,
        "poor students welfare" to Fund.POOR_STUDENTS,
        "poor student welfare" to Fund.POOR_STUDENTS,
        "poor students fund" to Fund.POOR_STUDENTS,
        "poor students" to Fund.POOR_STUDENTS,
        "poor student" to Fund.POOR_STUDENTS,
        "students welfare" to Fund.POOR_STUDENTS,
        "student welfare" to Fund.POOR_STUDENTS,
        "ஏழை மாணவர் நல நிதி" to Fund.POOR_STUDENTS,
        "ஏழை மாணவர்கள் நிதி" to Fund.POOR_STUDENTS,
        "ஏழை மாணவர்" to Fund.POOR_STUDENTS,
        "மாணவர் நல நிதி" to Fund.POOR_STUDENTS,
        "மாணவர் நிதி" to Fund.POOR_STUDENTS,
        // Cancer Care
        "cancer patient care fund" to Fund.CANCER_CARE,
        "cancer patient care" to Fund.CANCER_CARE,
        "cancer care fund" to Fund.CANCER_CARE,
        "cancer care" to Fund.CANCER_CARE,
        "cancer fund" to Fund.CANCER_CARE,
        "cancer" to Fund.CANCER_CARE,
        "புற்றுநோய் நோயாளி பராமரிப்பு நிதி" to Fund.CANCER_CARE,
        "புற்றுநோய் பராமரிப்பு நிதி" to Fund.CANCER_CARE,
        "புற்றுநோய் நிதி" to Fund.CANCER_CARE,
        "புற்றுநோய்" to Fund.CANCER_CARE,
        "கேன்சர் நிதி" to Fund.CANCER_CARE,
        "கேன்சர்" to Fund.CANCER_CARE,
        // Special Care
        "special care fund" to Fund.SPECIAL_CARE,
        "special care" to Fund.SPECIAL_CARE,
        "சிறப்பு பராமரிப்பு நிதி" to Fund.SPECIAL_CARE,
        "சிறப்பு பராமரிப்பு" to Fund.SPECIAL_CARE,
        "சிறப்பு நிதி" to Fund.SPECIAL_CARE,
        // Dharma Nidhi Trust
        "dharma nidhi trust" to Fund.DHARMA_NIDHI,
        "dharma nidhi fund" to Fund.DHARMA_NIDHI,
        "dharma nidhi" to Fund.DHARMA_NIDHI,
        "general fund" to Fund.DHARMA_NIDHI,
        "trust fund" to Fund.DHARMA_NIDHI,
        "தர்ம நிதி அறக்கட்டளை" to Fund.DHARMA_NIDHI,
        "தர்ம நிதி" to Fund.DHARMA_NIDHI,
        "பொது நிதி" to Fund.DHARMA_NIDHI
    ).sortedByDescending { it.first.length }

    private val METHOD_KEYWORDS: List<Pair<String, Method>> = listOf(
        "google pay" to Method.UPI,
        "gpay" to Method.UPI,
        "g pay" to Method.UPI,
        "phonepe" to Method.UPI,
        "phone pe" to Method.UPI,
        "paytm" to Method.UPI,
        "bhim" to Method.UPI,
        "upi" to Method.UPI,
        "கூகுள் பே" to Method.UPI,
        "ஜிபே" to Method.UPI,
        "ஜி பே" to Method.UPI,
        "போன்பே" to Method.UPI,
        "யூபிஐ" to Method.UPI,
        "cheque" to Method.CHEQUE,
        "check" to Method.CHEQUE,
        "chq" to Method.CHEQUE,
        "காசோலை" to Method.CHEQUE,
        "செக்" to Method.CHEQUE,
        "bank transfer" to Method.BANK,
        "net banking" to Method.BANK,
        "neft" to Method.BANK,
        "rtgs" to Method.BANK,
        "imps" to Method.BANK,
        "bank" to Method.BANK,
        "வங்கிப் பரிமாற்றம்" to Method.BANK,
        "வங்கி பரிமாற்றம்" to Method.BANK,
        "வங்கி" to Method.BANK,
        "பேங்க்" to Method.BANK,
        "cash" to Method.CASH,
        "ரொக்கம்" to Method.CASH,
        "கைப்பணம்" to Method.CASH
    ).sortedByDescending { it.first.length }

    private val TO_BANK_PHRASES = listOf(
        "cash deposited to bank", "deposited to bank", "deposit to bank", "cash to bank",
        "deposit cash", "வங்கியில் செலுத்திய", "வங்கியில் செலுத்த", "வங்கியில் போட்ட", "வங்கியில் டெபாசிட்"
    )
    private val TO_CASH_PHRASES = listOf(
        "cash withdrawn from bank", "withdrawn from bank", "withdraw from bank", "bank to cash",
        "withdraw cash", "வங்கியிலிருந்து எடுத்த", "வங்கியில் இருந்து எடுத்த", "வங்கியிலிருந்து எடு"
    )
    private val TRANSFER_PHRASES = listOf("transfer", "பணமாற்றம்")

    private val EXPENSE_PHRASES = listOf(
        "expense", "expenses", "spent", "paid to", "pay to", "payment to", "bought", "purchase",
        "செலவு", "செலவுகள்", "கொடுத்தது", "கொடுத்தேன்", "வாங்கியது"
    )
    private val DONATION_PHRASES = listOf(
        "donation", "donated", "donor", "received from", "contribution",
        "நன்கொடை", "வரவு", "நன்கொடையாளர்"
    )

    fun parse(text: String, todayEpochDay: Long): VoiceDraft {
        val raw = text.trim()
        if (raw.isEmpty()) return VoiceDraft(rawText = "", epochDay = todayEpochDay)

        var work = raw

        // 1. Phone number
        var phone = ""
        LABELED_PHONE.find(work)?.let { m ->
            phone = m.groupValues[1]
            work = work.removeRange(m.range)
        }
        if (phone.isEmpty()) {
            INDIAN_MOBILE.find(work)?.let { m ->
                val digits = m.groupValues[1].filter(Char::isDigit)
                if (digits.length == 10) {
                    phone = digits
                    work = work.removeRange(m.range)
                }
            }
        }

        // 2. Date
        var epochDay = todayEpochDay
        DATE_LITERAL.find(work)?.let { m ->
            val parsed = parseDate(m.groupValues[1])
            if (parsed != null && parsed.toEpochDay() <= todayEpochDay) {
                epochDay = parsed.toEpochDay()
                work = work.removeRange(m.range)
            }
        }
        if (containsWordOrTamil(work, "yesterday") || "நேற்று" in work) {
            epochDay = todayEpochDay - 1
            work = work.replace(Regex("""\byesterday\b""", RegexOption.IGNORE_CASE), " ")
                .replace("நேற்று", " ")
        } else if (containsWordOrTamil(work, "today") || "இன்று" in work) {
            epochDay = todayEpochDay
            work = work.replace(Regex("""\btoday\b""", RegexOption.IGNORE_CASE), " ")
                .replace("இன்று", " ")
        }

        // 3. Kind & Transfer direction
        val lower = work.lowercase(Locale.ROOT)
        val isToBank = TO_BANK_PHRASES.any { it in lower }
        val isToCash = TO_CASH_PHRASES.any { it in lower }
        val hasBankTransferMethod = containsKeyword(lower, "bank transfer") ||
            "வங்கிப் பரிமாற்றம்" in lower || "வங்கி பரிமாற்றம்" in lower
        val isExpense = !(isToBank || isToCash) && EXPENSE_PHRASES.any { containsKeyword(lower, it) }
        val isDonation = !(isToBank || isToCash) && DONATION_PHRASES.any { containsKeyword(lower, it) }
        val isTransfer = isToBank || isToCash ||
            (!isExpense && !isDonation && !hasBankTransferMethod && TRANSFER_PHRASES.any { containsKeyword(lower, it) })
        val kind = when {
            isTransfer -> Kind.TRANSFER
            isExpense -> Kind.EXPENSE
            else -> Kind.DONATION
        }

        // 4. Reference number (only strip the captured token so method keyword "cheque" stays for step 5)
        var reference = ""
        if (kind != Kind.TRANSFER) {
            REF_WITH_PREFIX.find(work)?.let { m ->
                val tokenGroup = m.groups[1]
                val token = tokenGroup?.value?.trim().orEmpty()
                if (tokenGroup != null && token.any(Char::isDigit)) {
                    reference = token
                    work = work.removeRange(tokenGroup.range)
                        .replace(Regex("""\b(?:ref(?:erence)?|utr)\b""", RegexOption.IGNORE_CASE), " ")
                        .replace("குறிப்பு எண்", " ")
                        .replace("எண்", " ")
                }
            }
        }

        // 5. Method
        var method: Method = when {
            kind == Kind.TRANSFER -> if (isToCash) Method.TO_CASH else Method.TO_BANK
            else -> Method.CASH
        }
        if (kind == Kind.TRANSFER) {
            for (phrase in TO_BANK_PHRASES + TO_CASH_PHRASES + TRANSFER_PHRASES) {
                work = removePhrase(work, phrase)
            }
        } else {
            for ((kw, m) in METHOD_KEYWORDS) {
                if (containsKeyword(work.lowercase(Locale.ROOT), kw)) {
                    method = m
                    work = removePhrase(work, kw)
                    break
                }
            }
        }

        // 6. Fund
        var fund: Fund? = null
        if (kind != Kind.TRANSFER) {
            for ((kw, f) in FUND_KEYWORDS) {
                if (containsKeyword(work.lowercase(Locale.ROOT), kw)) {
                    fund = f
                    work = removePhrase(work, kw)
                    // Strip trailing "fund" / "நிதிக்கு" / "நிதி" left adjacent to the matched keyword
                    work = work.replace(Regex("""\bfunds?\b""", RegexOption.IGNORE_CASE), " ")
                        .replace("நிதிக்கு", " ")
                        .replace("நிதியில்", " ")
                        .replace("நிதி", " ")
                    break
                }
            }
        }

        // 7. Amount (digits with scale -> currency digits -> plain digits -> spoken English/Tamil words)
        var amountPaise: Long? = null
        SCALED_NUMBER.find(work)?.let { m ->
            val base = m.groupValues[1].replace(",", "").toBigDecimalOrNull()
            val scale = scaleMultiplier(m.groupValues[2])
            if (base != null && scale != null) {
                val paise = base.multiply(BigDecimal(scale * 100L)).toLong()
                if (paise in 1..MAX_PAISE) {
                    amountPaise = paise
                    work = work.removeRange(m.range)
                }
            }
        }
        if (amountPaise == null) {
            CURRENCY_NUMBER.find(work)?.let { m ->
                val num = m.groupValues[1].ifEmpty { m.groupValues[2] }
                val p = parseRupeesToPaise(num)
                if (p != null) {
                    amountPaise = p
                    work = work.removeRange(m.range)
                }
            }
        }
        if (amountPaise == null) {
            PLAIN_NUMBER.find(work)?.let { m ->
                val p = parseRupeesToPaise(m.groupValues[1])
                if (p != null) {
                    amountPaise = p
                    work = work.removeRange(m.range)
                }
            }
        }
        if (amountPaise == null) {
            val (wordRupees, cleaned) = extractWordNumber(work)
            if (wordRupees != null && wordRupees > 0) {
                val paise = wordRupees * 100L
                if (paise in 1..MAX_PAISE) {
                    amountPaise = paise
                    work = cleaned
                }
            }
        }

        // 8. Strip kind words & currency noise
        for (phrase in EXPENSE_PHRASES + DONATION_PHRASES) {
            if (phrase != "paid to" && phrase != "pay to" && phrase != "payment to" && phrase != "received from") {
                work = removePhrase(work, phrase)
            }
        }
        work = work
            .replace(Regex("""\b(?:rupees?|rs\.?|inr)\b""", RegexOption.IGNORE_CASE), " ")
            .replace("₹", " ")
            .replace("ரூபாய்", " ")
            .replace(Regex("""(?:^|\s)ரூ(?=\s|$)"""), " ")

        // 9. Purpose extraction ("purpose ...", "towards ...", "நோக்கம் ...", or trailing "for ...")
        var purpose = ""
        if (kind != Kind.TRANSFER) {
            val explicitPurpose = Regex(
                """(?:^|\s)(?:purpose(?:\s+is)?|towards|reason|நோக்கம்)\s*[:,-]?\s*(.+)$""",
                RegexOption.IGNORE_CASE
            ).find(work)
            if (explicitPurpose != null) {
                purpose = cleanExtractedText(explicitPurpose.groupValues[1])
                work = work.removeRange(explicitPurpose.range)
            } else {
                val forMatch = Regex("""(?:^|\s)(?:for|க்காக)\s+(.+)$""", RegexOption.IGNORE_CASE).find(work)
                if (forMatch != null) {
                    val candidate = cleanExtractedText(forMatch.groupValues[1])
                    if (candidate.isNotBlank()) {
                        purpose = candidate
                        work = work.removeRange(forMatch.range)
                    }
                }
            }
        }

        // 10. Party extraction
        val party = if (kind == Kind.TRANSFER) "" else extractParty(work)

        return VoiceDraft(
            rawText = raw,
            kind = kind,
            method = method,
            amountPaise = amountPaise,
            epochDay = epochDay,
            party = party,
            phone = phone,
            reference = reference,
            purpose = purpose,
            fund = fund
        )
    }

    private fun extractParty(work: String): String {
        var s = work.trim()
        // Explicit English markers
        val explicit = Regex(
            """(?:received\s+from|paid\s+to|pay\s+to|payment\s+to|from|to)\s+(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(s)
        if (explicit != null) {
            s = explicit.groupValues[1]
        }
        // Strip Tamil relational suffixes & common filler words
        s = s.replace("இடமிருந்து", " ")
            .replace("விடமிருந்து", " ")
            .replace("மூலம்", " ")
            .replace("வழியாக", " ")
            .replace("பெறுநர்", " ")
            .replace(Regex("""\b(?:by|via|through|with|from|to|for|of|the|a|an|in|on|number|no)\b""", RegexOption.IGNORE_CASE), " ")
        return cleanExtractedText(s)
    }

    private fun cleanExtractedText(s: String): String =
        s.replace(Regex("""[,.:;!?-]+$"""), "")
            .replace(Regex("""^[,.:;!?-]+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun containsWordOrTamil(text: String, word: String): Boolean =
        Regex("""\b${Regex.escape(word)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)

    private fun containsKeyword(lowerText: String, keyword: String): Boolean {
        val isAscii = keyword.all { it.code < 128 }
        return if (isAscii) {
            Regex("""\b${Regex.escape(keyword)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerText)
        } else {
            keyword in lowerText
        }
    }

    private fun removePhrase(text: String, phrase: String): String {
        val isAscii = phrase.all { it.code < 128 }
        return if (isAscii) {
            text.replace(Regex("""\b${Regex.escape(phrase)}\b""", RegexOption.IGNORE_CASE), " ")
        } else {
            // Also clean common Tamil dative/locative endings attached directly to the phrase
            text.replace(Regex("""${Regex.escape(phrase)}(?:க்கு|இல்|உக்கு)?"""), " ")
        }
    }

    private fun scaleMultiplier(unit: String): Long? = when (unit.lowercase(Locale.ROOT)) {
        "crore", "crores", "கோடி" -> 10_000_000L
        "lakh", "lakhs", "lac", "lacs", "லட்சம்" -> 100_000L
        "thousand", "thousands", "ஆயிரம்" -> 1_000L
        "hundred", "hundreds", "நூறு" -> 100L
        else -> null
    }

    // ───────────── Spoken number words (English & Tamil) ─────────────

    private val EN_NUMBERS = mapOf(
        "zero" to 0L, "one" to 1L, "two" to 2L, "three" to 3L, "four" to 4L, "five" to 5L,
        "six" to 6L, "seven" to 7L, "eight" to 8L, "nine" to 9L, "ten" to 10L,
        "eleven" to 11L, "twelve" to 12L, "thirteen" to 13L, "fourteen" to 14L, "fifteen" to 15L,
        "sixteen" to 16L, "seventeen" to 17L, "eighteen" to 18L, "nineteen" to 19L,
        "twenty" to 20L, "thirty" to 30L, "forty" to 40L, "fifty" to 50L,
        "sixty" to 60L, "seventy" to 70L, "eighty" to 80L, "ninety" to 90L
    )
    private val EN_SCALES = mapOf(
        "hundred" to 100L, "thousand" to 1_000L, "lakh" to 100_000L, "lac" to 100_000L, "crore" to 10_000_000L
    )

    private val TA_DIRECT = mapOf(
        "ஒன்று" to 1L, "ஒரு" to 1L, "இரண்டு" to 2L, "இரு" to 2L, "மூன்று" to 3L, "மு" to 3L,
        "நான்கு" to 4L, "நால்" to 4L, "ஐந்து" to 5L, "ஆறு" to 6L, "ஏழு" to 7L,
        "எட்டு" to 8L, "ஒன்பது" to 9L, "பத்து" to 10L,
        "இருபது" to 20L, "முப்பது" to 30L, "நாற்பது" to 40L, "ஐம்பது" to 50L,
        "அறுபது" to 60L, "எழுபது" to 70L, "எண்பது" to 80L, "தொண்ணூறு" to 90L,
        "நூறு" to 100L, "இருநூறு" to 200L, "முந்நூறு" to 300L, "நானூறு" to 400L,
        "ஐநூறு" to 500L, "ஐந்நூறு" to 500L, "அறுநூறு" to 600L, "எழுநூறு" to 700L,
        "எண்ணூறு" to 800L, "தொள்ளாயிரம்" to 900L,
        "ஆயிரம்" to 1_000L, "இரண்டாயிரம்" to 2_000L, "மூவாயிரம்" to 3_000L,
        "நான்காயிரம்" to 4_000L, "ஐயாயிரம்" to 5_000L, "ஆறாயிரம்" to 6_000L,
        "ஏழாயிரம்" to 7_000L, "எட்டாயிரம்" to 8_000L, "ஒன்பதாயிரம்" to 9_000L,
        "பத்தாயிரம்" to 10_000L, "இருபதாயிரம்" to 20_000L, "முப்பதாயிரம்" to 30_000L,
        "நாற்பதாயிரம்" to 40_000L, "ஐம்பதாயிரம்" to 50_000L,
        "லட்சம்" to 100_000L, "இலட்சம்" to 100_000L, "கோடி" to 10_000_000L
    )
    private val TA_CONJUNCTIONS = mapOf(
        "நூற்று" to 100L, "இருநூற்று" to 200L, "முந்நூற்று" to 300L, "நானூற்று" to 400L,
        "ஐநூற்று" to 500L, "ஐந்நூற்று" to 500L, "அறுநூற்று" to 600L, "எழுநூற்று" to 700L,
        "எண்ணூற்று" to 800L, "தொள்ளாயிரத்து" to 900L,
        "ஆயிரத்து" to 1_000L, "இரண்டாயிரத்து" to 2_000L, "மூவாயிரத்து" to 3_000L,
        "நான்காயிரத்து" to 4_000L, "ஐயாயிரத்து" to 5_000L, "ஆறாயிரத்து" to 6_000L,
        "ஏழாயிரத்து" to 7_000L, "எட்டாயிரத்து" to 8_000L, "ஒன்பதாயிரத்து" to 9_000L,
        "பத்தாயிரத்து" to 10_000L, "லட்சத்து" to 100_000L, "இலட்சத்து" to 100_000L
    )

    private fun extractWordNumber(text: String): Pair<Long?, String> {
        val tokens = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        // Try English word run first
        extractEnglishWordNumber(tokens)?.let { return it }
        // Try Tamil word run
        extractTamilWordNumber(tokens)?.let { return it }
        return null to text
    }

    private fun extractEnglishWordNumber(tokens: List<String>): Pair<Long, String>? {
        var bestStart = -1
        var bestEnd = -1
        var i = 0
        while (i < tokens.size) {
            val clean = tokens[i].lowercase(Locale.ROOT).trim(',', '.', ';')
            if (clean in EN_NUMBERS || clean in EN_SCALES) {
                var j = i
                while (j < tokens.size) {
                    val w = tokens[j].lowercase(Locale.ROOT).trim(',', '.', ';')
                    if (w in EN_NUMBERS || w in EN_SCALES || w == "and") j++ else break
                }
                if (j - i > bestEnd - bestStart) {
                    bestStart = i; bestEnd = j
                }
                i = j
            } else {
                i++
            }
        }
        if (bestStart < 0) return null
        var total = 0L
        var current = 0L
        for (k in bestStart until bestEnd) {
            val w = tokens[k].lowercase(Locale.ROOT).trim(',', '.', ';')
            when {
                w == "and" -> Unit
                w in EN_NUMBERS -> current += EN_NUMBERS.getValue(w)
                w == "hundred" -> current = (if (current == 0L) 1L else current) * 100L
                w in EN_SCALES -> {
                    val scale = EN_SCALES.getValue(w)
                    total += (if (current == 0L) 1L else current) * scale
                    current = 0L
                }
            }
        }
        val value = total + current
        if (value <= 0L) return null
        val remaining = tokens.filterIndexed { idx, _ -> idx !in bestStart until bestEnd }.joinToString(" ")
        return value to remaining
    }

    private fun extractTamilWordNumber(tokens: List<String>): Pair<Long, String>? {
        var bestStart = -1
        var bestEnd = -1
        var i = 0
        while (i < tokens.size) {
            val w = tokens[i].trim(',', '.', ';')
            if (w in TA_DIRECT || w in TA_CONJUNCTIONS) {
                var j = i
                while (j < tokens.size) {
                    val t = tokens[j].trim(',', '.', ';')
                    if (t in TA_DIRECT || t in TA_CONJUNCTIONS) j++ else break
                }
                if (j - i > bestEnd - bestStart) {
                    bestStart = i; bestEnd = j
                }
                i = j
            } else {
                i++
            }
        }
        if (bestStart < 0) return null
        var total = 0L
        var current = 0L
        for (k in bestStart until bestEnd) {
            val w = tokens[k].trim(',', '.', ';')
            when (w) {
                "லட்சம்", "இலட்சம்", "கோடி", "ஆயிரம்", "நூறு" -> {
                    val scale = TA_DIRECT.getValue(w)
                    total += (if (current == 0L) 1L else current) * scale
                    current = 0L
                }
                in TA_CONJUNCTIONS -> {
                    val v = TA_CONJUNCTIONS.getValue(w)
                    if (v >= 1000L && current in 1..99) {
                        total += current * 1_000L
                        current = 0L
                    } else {
                        total += if (current == 0L) v else current * v
                        current = 0L
                    }
                }
                in TA_DIRECT -> current += TA_DIRECT.getValue(w)
            }
        }
        val value = total + current
        if (value <= 0L) return null
        val remaining = tokens.filterIndexed { idx, _ -> idx !in bestStart until bestEnd }.joinToString(" ")
        return value to remaining
    }
}
