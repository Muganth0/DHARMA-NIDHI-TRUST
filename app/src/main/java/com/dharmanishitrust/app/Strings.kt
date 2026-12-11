package com.dharmanishitrust.app

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.core.content.edit

enum class AppLang(val code: String, val speechTag: String, val toggleLabel: String) {
    EN("en", "en-IN", "தமிழ்"),
    TA("ta", "ta-IN", "English")
}

internal object LangPrefs {
    private const val PREFS = "trust_ui_prefs"
    private const val KEY = "app_lang"

    fun get(context: Context): AppLang {
        val code = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, AppLang.EN.code)
        return AppLang.entries.firstOrNull { it.code == code } ?: AppLang.EN
    }

    fun set(context: Context, lang: AppLang) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY, lang.code)
        }
    }
}

internal val LocalAppLang = compositionLocalOf { AppLang.EN }
internal val LocalStrings = compositionLocalOf { TrustStrings(AppLang.EN) }
internal val LocalSetSuppressBackgroundLock = compositionLocalOf<(Boolean) -> Unit> { {} }

internal fun Fund.displayTitle(lang: AppLang): String = if (lang == AppLang.EN) title else when (this) {
    Fund.SPECIAL_CARE -> "சிறப்பு பராமரிப்பு நிதி"
    Fund.POOR_STUDENTS -> "ஏழை மாணவர் நல நிதி"
    Fund.DHARMA_NIDHI -> "தர்ம நிதி அறக்கட்டளை"
    Fund.CANCER_CARE -> "புற்றுநோய் நோயாளி பராமரிப்பு நிதி"
    Fund.ANNADHANAM -> "அருட்பெருஞ்ஜோதி அன்னதான நிதி"
}

internal fun Method.displayLabel(lang: AppLang): String = if (lang == AppLang.EN) label else when (this) {
    Method.CASH -> "ரொக்கம்"
    Method.UPI -> "கூகுள் பே / யூபிஐ"
    Method.BANK -> "வங்கிப் பரிமாற்றம்"
    Method.CHEQUE -> "காசோலை"
    Method.TO_BANK -> "வங்கியில் செலுத்திய ரொக்கம்"
    Method.TO_CASH -> "வங்கியிலிருந்து எடுத்த ரொக்கம்"
}

internal fun Account.displayLabel(lang: AppLang): String = if (lang == AppLang.EN) label else when (this) {
    Account.CASH -> "ரொக்கம்"
    Account.BANK -> "வங்கி"
}

internal fun Kind.displayLabel(lang: AppLang): String = if (lang == AppLang.EN) when (this) {
    Kind.DONATION -> "Donation"
    Kind.EXPENSE -> "Expense"
    Kind.TRANSFER -> "Transfer"
} else when (this) {
    Kind.DONATION -> "நன்கொடை"
    Kind.EXPENSE -> "செலவு"
    Kind.TRANSFER -> "பணமாற்றம்"
}

internal fun ChequeStatus.displayLabel(lang: AppLang): String = if (lang == AppLang.EN) {
    name.lowercase().replaceFirstChar(Char::uppercase)
} else when (this) {
    ChequeStatus.PENDING -> "நிலுவையில்"
    ChequeStatus.CLEARED -> "தீர்வு"
    ChequeStatus.REJECTED -> "நிராகரிப்பு"
}

internal class TrustStrings(val lang: AppLang) {
    private val ta get() = lang == AppLang.TA

    fun t(en: String, taText: String): String = if (ta) taText else en

    // Brand & Auth
    val appTitle get() = t("DHARMA NIDHI TRUST", "தர்ம நிதி அறக்கட்டளை")
    val trustTagline get() = t("Compassion in Action. Service for All.", "செயலில் கருணை. அனைவருக்கும் சேவை.")
    val createPinTitle get() = t("Create Administrator PIN", "நிர்வாகி PIN உருவாக்கவும்")
    val createPinSubtitle get() = t("Set a private PIN to protect trust records.", "அறக்கட்டளைப் பதிவுகளைப் பாதுகாக்க PIN அமைக்கவும்.")
    val createPinLabel get() = t("Create PIN (6 to 8 digits)", "PIN உருவாக்கவும் (6 முதல் 8 இலக்கங்கள்)")
    val confirmPinLabel get() = t("Confirm PIN", "PIN உறுதிப்படுத்தவும்")
    val savePinContinue get() = t("SAVE PIN & CONTINUE", "PIN சேமித்து தொடரவும்")
    val biometricHintAfterSetup get() = t(
        "Fingerprint unlock can be used after PIN setup if supported by this phone.",
        "இந்தத் தொலைபேசியில் ஆதரவு இருந்தால் PIN அமைத்த பிறகு கைரேகை திறப்பைப் பயன்படுத்தலாம்."
    )
    val pinTooShort get() = t("Create a PIN with at least 6 digits.", "குறைந்தது 6 இலக்க PIN உருவாக்கவும்.")
    val pinMismatch get() = t("The PIN entries do not match.", "உள்ளிட்ட PIN-கள் பொருந்தவில்லை.")
    val pinSaveFailed get() = t("Could not store the PIN securely on this device. Please try again.", "PIN-ஐ பாதுகாப்பாகச் சேமிக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும்.")

    val welcomeBack get() = t("Welcome Back", "நல்வரவு")
    val adminSignIn get() = t("Administrator sign-in", "நிர்வாகி உள்நுழைவு")
    val enterPinLabel get() = t("Enter administrator PIN", "நிர்வாகி PIN உள்ளிடவும்")
    val login get() = t("LOGIN", "உள்நுழை")
    val unlockWithBiometrics get() = t("UNLOCK WITH BIOMETRICS", "கைரேகை மூலம் திறக்கவும்")
    val fingerprintFallback get() = t("If fingerprint is unavailable, use your PIN.", "கைரேகை கிடைக்காவிட்டால் PIN-ஐப் பயன்படுத்தவும்.")
    val forgotPinReset get() = t("Forgot PIN? Reset", "PIN மறந்ததா? மீட்டமை")
    val resetDialogTitle get() = t("Reset administrator PIN?", "நிர்வாகி PIN-ஐ மீட்டமைக்கவா?")
    val resetDialogBody get() = t(
        "This removes the current PIN and lets you create a new one. " +
            "It will also PERMANENTLY ERASE all donation and expense records " +
            "stored on this phone. This cannot be undone. Backups already saved in " +
            "Google Drive are not deleted.",
        "இது தற்போதைய PIN-ஐ நீக்கி புதிய PIN உருவாக்க அனுமதிக்கும். " +
            "இந்தத் தொலைபேசியில் சேமிக்கப்பட்டுள்ள அனைத்து நன்கொடை மற்றும் செலவுப் பதிவுகளும் " +
            "நிரந்தரமாக அழிக்கப்படும். இதைத் திரும்பப் பெற முடியாது. Google Drive-இல் " +
            "ஏற்கனவே சேமிக்கப்பட்ட காப்புப்பிரதிகள் அழிக்கப்படாது."
    )
    val eraseAndReset get() = t("ERASE & RESET", "அழித்து மீட்டமை")
    val cancel get() = t("CANCEL", "ரத்து")
    val close get() = t("CLOSE", "மூடு")
    val back get() = t("BACK", "பின்செல்")
    val working get() = t("WORKING…", "செயல்படுகிறது…")
    val saving get() = t("SAVING…", "சேமிக்கிறது…")
    val save get() = t("SAVE", "சேமி")

    val lockedBackground get() = t(
        "App locked after leaving the foreground. Sign in again.",
        "செயலி பின்னணிக்குச் சென்றதால் பூட்டப்பட்டது. மீண்டும் உள்நுழையவும்."
    )
    val lockedIdle get() = t(
        "App locked after 5 minutes of inactivity. Sign in again.",
        "5 நிமிடங்கள் செயலற்றிருந்ததால் செயலி பூட்டப்பட்டது. மீண்டும் உள்நுழையவும்."
    )
    fun lockoutMessage(ms: Long): String {
        val s = (ms + 999) / 1000
        return if (ta) {
            val text = if (s >= 60) "${(s + 59) / 60} நிமிடம்" else "$s வினாடி"
            "தவறான முயற்சிகள் அதிகம். $text கழித்து மீண்டும் முயற்சிக்கவும்."
        } else {
            val text = if (s >= 60) "${(s + 59) / 60} minute(s)" else "$s second(s)"
            "Too many incorrect attempts. Try again in $text."
        }
    }
    fun wrongPinAttempts(left: Int): String = if (ta) {
        "தவறான PIN. தற்காலிகப் பூட்டுக்கு முன் இன்னும் $left முயற்சி(கள்)."
    } else {
        "Incorrect PIN. $left attempt(s) left before a temporary lock."
    }

    val biometricTitle get() = appTitle
    val biometricSubtitle get() = t("Authenticate to access trust records", "அறக்கட்டளைப் பதிவுகளை அணுக அங்கீகரிக்கவும்")
    val biometricNegative get() = t("Use PIN instead", "பதிலாக PIN பயன்படுத்து")
    val biometricFailed get() = t("Fingerprint not recognised. Try again or use your PIN.", "கைரேகை அடையாளம் காணப்படவில்லை. மீண்டும் முயற்சிக்கவும் அல்லது PIN பயன்படுத்தவும்.")

    // Dashboard
    val trustAdmin get() = t("Trust administration", "அறக்கட்டளை நிர்வாகம்")
    val lockApp get() = t("LOCK APP", "பூட்டு")
    val totalFundBalance get() = t("TOTAL FUND BALANCE", "மொத்த நிதி இருப்பு")
    val totalBalanceSubtitle get() = t(
        "Money received minus money spent, across all five funds",
        "ஐந்து நிதிகளிலும் பெற்ற தொகை கழித்தல் செலவுத் தொகை"
    )
    val dbLoadError get() = t(
        "Could not open the encrypted records on this phone.",
        "இந்தத் தொலைபேசியில் உள்ள மறைகுறியாக்கப்பட்ட பதிவுகளைத் திறக்க முடியவில்லை."
    )
    val todaysCollections get() = t("Today's collections", "இன்றைய வசூல்")
    val todaysExpenses get() = t("Today's expenses", "இன்றைய செலவுகள்")
    val cashAvailable get() = t("Cash available", "கையில் உள்ள ரொக்கம்")
    val bankBalance get() = t("Bank balance", "வங்கி இருப்பு")
    val pendingCheques get() = t("Pending cheques", "நிலுவைக் காசோலைகள்")
    val totalDonations get() = t("Total donations", "மொத்த நன்கொடைகள்")
    val totalExpenses get() = t("Total expenses", "மொத்த செலவுகள்")
    val quickActions get() = t("QUICK ACTIONS", "விரைவுச் செயல்கள்")
    val addDonation get() = t("Add Donation", "நன்கொடை சேர்")
    val addExpense get() = t("Add Expense", "செலவு சேர்")
    val voiceEntryAction get() = t("Voice Entry Draft (Tamil / English)", "குரல் பதிவு வரைவு (தமிழ் / English)")
    val transferAction get() = t("Move money between cash and bank", "ரொக்கம் மற்றும் வங்கி இடையே பணமாற்றம்")
    val fiveFunds get() = t("FIVE FUNDS", "ஐந்து நிதிகள்")
    val chequesAwaitingClearance get() = t("CHEQUES AWAITING CLEARANCE", "தீர்வுக்காகக் காத்திருக்கும் காசோலைகள்")
    val cleared get() = t("CLEARED", "தீர்வு")
    val rejected get() = t("REJECTED", "நிராகரிப்பு")
    val recentTransactions get() = t("RECENT TRANSACTIONS", "சமீபத்திய பரிவர்த்தனைகள்")
    val noTransactionsYet get() = t(
        "No transactions yet. Use Add Donation or Add Expense above.",
        "இன்னும் பரிவர்த்தனைகள் இல்லை. மேலே நன்கொடை அல்லது செலவு சேர்க்கவும்."
    )
    val seeAllActivity get() = t("See all activity (search & filters)", "அனைத்துப் பதிவுகளையும் பார் (தேடல் & வடிகட்டி)")
    val reportsExcelExport get() = t("Reports & Excel export", "அறிக்கைகள் & எக்செல் ஏற்றுமதி")
    val ledgerFooterNote get() = t(
        "Records are stored encrypted on this phone. Entries are never edited or deleted: a mistake is " +
            "cancelled with a reason, which leaves a permanent record.",
        "பதிவுகள் இந்தத் தொலைபேசியில் மறைகுறியாக்கப்பட்டு சேமிக்கப்படுகின்றன. பதிவுகள் திருத்தவோ அழிக்கவோ படாது: " +
            "தவறு இருந்தால் காரணத்துடன் ரத்து செய்யப்பட்டு நிரந்தரப் பதிவாக இருக்கும்."
    )
    val entryCancelledNotice get() = t(
        "Entry cancelled. A cancellation line was added to the books.",
        "பதிவு ரத்து செய்யப்பட்டது. கணக்குப் புத்தகத்தில் ரத்து வரி சேர்க்கப்பட்டது."
    )
    val cancelFailedNotice get() = t("Could not cancel. Please try again.", "ரத்து செய்ய முடியவில்லை. மீண்டும் முயற்சிக்கவும்.")
    val chequeUpdateFailed get() = t("Could not update the cheque.", "காசோலையைப் புதுப்பிக்க முடியவில்லை.")
    fun chequeMarkedNotice(ref: String, status: ChequeStatus): String = if (ta) {
        "காசோலை $ref '${status.displayLabel(lang)}' எனக் குறிக்கப்பட்டது."
    } else {
        "Cheque $ref marked ${status.name.lowercase()}."
    }
    fun chequeDialogTitle(cleared: Boolean) = if (cleared) {
        t("Mark cheque cleared?", "காசோலை தீர்வு ஆனதா?")
    } else {
        t("Mark cheque rejected?", "காசோலை நிராகரிக்கப்பட்டதா?")
    }
    fun chequeDialogBody(ref: String, party: String, amount: Long, cleared: Boolean): String = if (ta) {
        "$party வழங்கிய காசோலை $ref (${formatRupees(amount)}). " +
            if (cleared) "இந்தத் தொகை இப்போது நிதி இருப்பிலும் வங்கி இருப்பிலும் சேர்க்கப்படும்."
            else "இந்தத் தொகை நிதிகளில் கணக்கிடப்படாது."
    } else {
        "Cheque $ref from $party for ${formatRupees(amount)}. " +
            if (cleared) "The money will now be added to the fund balances and the bank balance."
            else "The money will never be counted in the funds."
    }
    val markCleared get() = t("MARK CLEARED", "தீர்வு எனக் குறி")
    val markRejected get() = t("MARK REJECTED", "நிராகரிப்பு எனக் குறி")

    // Forms & Entry Details
    fun formTitle(kind: Kind): String = when (kind) {
        Kind.DONATION -> t("Add Donation", "நன்கொடை சேர்க்கவும்")
        Kind.EXPENSE -> t("Add Expense", "செலவு சேர்க்கவும்")
        Kind.TRANSFER -> t("Cash / Bank Transfer", "ரொக்கம் / வங்கி பணமாற்றம்")
    }
    val directionLabel get() = t("Direction", "திசை")
    val cashToBankTitle get() = t("Cash deposited to bank", "வங்கியில் செலுத்திய ரொக்கம்")
    fun cashAvailSub(paise: Long) = t("Cash available ${formatRupees(paise)}", "கையில் உள்ள ரொக்கம் ${formatRupees(paise)}")
    val bankToCashTitle get() = t("Cash withdrawn from bank", "வங்கியிலிருந்து எடுத்த ரொக்கம்")
    fun bankAvailSub(paise: Long) = t("Bank balance ${formatRupees(paise)}", "வங்கி இருப்பு ${formatRupees(paise)}")
    val transferHint get() = t(
        "A transfer only moves money between cash and bank. It is not a donation or an expense.",
        "பணமாற்றம் என்பது ரொக்கத்திற்கும் வங்கிக்கும் இடையே பணத்தை நகர்த்துவது மட்டுமே. இது நன்கொடையோ செலவோ அல்ல."
    )
    val donorName get() = t("Donor name", "நன்கொடையாளர் பெயர்")
    val paidTo get() = t("Paid to", "பெறுநர் பெயர்")
    val donorMobile get() = t("Donor mobile (optional, 10 digits)", "கைபேசி எண் (விருப்பம், 10 இலக்கங்கள்)")
    val amountLabel get() = t("Amount (₹)", "தொகை (₹)")
    val dateLabel get() = t("Date (dd/MM/yyyy)", "தேதி (dd/MM/yyyy)")
    val paymentMethod get() = t("Payment method", "செலுத்தும் முறை")
    fun availSub(paise: Long) = t("Available ${formatRupees(paise)}", "இருப்பு ${formatRupees(paise)}")
    val chequeCountedHint get() = t(
        "Counted in the funds only after you mark it cleared",
        "காசோலை தீர்வு எனக் குறித்த பிறகே நிதியில் கணக்கிடப்படும்"
    )
    val chequeNumberLabel get() = t("Cheque number", "காசோலை எண்")
    val upiRefLabel get() = t("UPI transaction reference (optional)", "UPI பரிவர்த்தனை எண் (விருப்பம்)")
    val bankRefLabel get() = t("Bank reference (optional)", "வங்கி பரிவர்த்தனை எண் (விருப்பம்)")
    val fundLabel get() = t("Fund", "நிதி")
    val paidFromFundLabel get() = t("Paid from fund", "செலவிடப்படும் நிதி")
    val divideBetweenFunds get() = t("Divide between funds", "நிதிகளுக்கு இடையே பிரி")
    val purposeExpense get() = t("Purpose of expense", "செலவின் நோக்கம்")
    val purposeOptional get() = t("Purpose (optional)", "நோக்கம் (விருப்பம்)")
    val remarksOptional get() = t("Remarks (optional)", "குறிப்புகள் (விருப்பம்)")
    val enterAmountError get() = t("Enter an amount above zero with at most 2 decimals.", "பூஜ்ஜியத்திற்கு மேல் 2 தசம இலக்கங்களுக்குள் தொகையை உள்ளிடவும்.")
    val enterDateError get() = t("Enter the date as dd/MM/yyyy.", "தேதியை dd/MM/yyyy வடிவத்தில் உள்ளிடவும்.")
    val chooseExpenseFundError get() = t("Choose the fund this expense is paid from.", "செலவிடப்படும் நிதியைத் தேர்ந்தெடுக்கவும்.")
    val chooseDonationFundError get() = t("Choose a fund for this donation.", "இந்த நன்கொடைக்கான நிதியைத் தேர்ந்தெடுக்கவும்.")
    fun invalidSplitFundError(fund: Fund) = t(
        "The amount for ${fund.title} is not valid.",
        "${fund.displayTitle(lang)} தொகை சரியானதல்ல."
    )
    val saveFailedError get() = t("Could not save. Please try again.", "சேமிக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும்.")
    val possibleDuplicateTitle get() = t("Possible duplicate", "நகல் பதிவாக இருக்கலாம்")
    fun possibleDuplicateBody(note: String) = t(
        "$note\n\nDo you still want to save this as a new entry?",
        "$note\n\nஇதைப் புதிய பதிவாகச் சேமிக்க விரும்புகிறீர்களா?"
    )
    val saveAnyway get() = t("SAVE ANYWAY", "இருந்தாலும் சேமி")
    val goBack get() = t("GO BACK", "திரும்பச் செல்")
    val enterTotalForSplit get() = t(
        "Enter the total amount above to see what is left to allocate.",
        "பிரித்தளிக்க மீதமுள்ள தொகையைப் பார்க்க மேலே மொத்தத் தொகையை உள்ளிடவும்."
    )
    fun splitDiffText(allocated: Long, total: Long, diff: Long): String = if (ta) {
        when {
            diff == 0L -> "${formatRupees(total)}-இல் ${formatRupees(allocated)} ஒதுக்கப்பட்டது. பொருந்துகிறது."
            diff > 0 -> "${formatRupees(total)}-இல் ${formatRupees(allocated)} ஒதுக்கப்பட்டது. மீதி ${formatRupees(diff)}."
            else -> "${formatRupees(total)}-இல் ${formatRupees(allocated)} ஒதுக்கப்பட்டது. ${formatRupees(-diff)} அதிகம்."
        }
    } else {
        when {
            diff == 0L -> "Allocated ${formatRupees(allocated)} of ${formatRupees(total)}. Matches."
            diff > 0 -> "Allocated ${formatRupees(allocated)} of ${formatRupees(total)}. Remaining ${formatRupees(diff)}."
            else -> "Allocated ${formatRupees(allocated)} of ${formatRupees(total)}. Over by ${formatRupees(-diff)}."
        }
    }
    fun savedMessage(kind: Kind, receipt: String?, paise: Long): String = if (ta) {
        when (kind) {
            Kind.DONATION -> "${formatRupees(paise)} நன்கொடை சேமிக்கப்பட்டது. ரசீது எண் $receipt."
            Kind.EXPENSE -> "${formatRupees(paise)} செலவு சேமிக்கப்பட்டது."
            Kind.TRANSFER -> "${formatRupees(paise)} பணமாற்றம் சேமிக்கப்பட்டது."
        }
    } else {
        when (kind) {
            Kind.DONATION -> "Donation of ${formatRupees(paise)} saved. Receipt number $receipt."
            Kind.EXPENSE -> "Expense of ${formatRupees(paise)} saved."
            Kind.TRANSFER -> "Transfer of ${formatRupees(paise)} saved."
        }
    }

    fun verdictMessage(v: Verdict): String = when (v) {
        Verdict.Ok -> ""
        is Verdict.Invalid -> v.message
        is Verdict.InsufficientFund -> t(
            "This is more than the ${v.fund.title} balance (${formatRupees(v.availablePaise)}).",
            "இது ${v.fund.displayTitle(lang)} இருப்பை விட (${formatRupees(v.availablePaise)}) அதிகம்."
        )
        is Verdict.InsufficientAccount -> t(
            "Only ${formatRupees(v.availablePaise)} is available in ${v.account.label.lowercase()}.",
            "${v.account.displayLabel(lang)} இருப்பில் ${formatRupees(v.availablePaise)} மட்டுமே உள்ளது."
        )
        is Verdict.DuplicateReference -> t(
            "This payment reference is already recorded: ${v.existing}.",
            "இந்தப் பரிவர்த்தனை எண் ஏற்கனவே பதிவு செய்யப்பட்டுள்ளது: ${v.existing}."
        )
        is Verdict.PossibleDuplicate -> t(
            "This looks like an entry that is already recorded: ${v.existing}.",
            "இது ஏற்கனவே பதிவு செய்யப்பட்டதைப் போல் உள்ளது: ${v.existing}."
        )
        is Verdict.AlreadySaved -> t("Already saved.", "ஏற்கனவே சேமிக்கப்பட்டது.")
    }

    fun cancelOutcomeMessage(v: Verdict): String = when (v) {
        is Verdict.InsufficientFund -> t(
            "Cannot cancel: some of this money is already spent from ${v.fund.title} (balance ${formatRupees(v.availablePaise)}).",
            "ரத்து செய்ய முடியாது: ${v.fund.displayTitle(lang)} தொகையில் ஒரு பகுதி ஏற்கனவே செலவிடப்பட்டுள்ளது (இருப்பு ${formatRupees(v.availablePaise)})."
        )
        is Verdict.InsufficientAccount -> t(
            "Cannot cancel: the ${v.account.label.lowercase()} balance would go below zero.",
            "ரத்து செய்ய முடியாது: ${v.account.displayLabel(lang)} இருப்பு பூஜ்ஜியத்திற்குக் கீழ் செல்லும்."
        )
        else -> verdictMessage(v)
    }

    // Entry Detail Dialog
    fun detailTitle(e: Entry): String = when {
        e.mult == -1 -> t("Cancellation line", "ரத்து வரி")
        e.kind == Kind.DONATION -> t("Donation", "நன்கொடை")
        e.kind == Kind.EXPENSE -> t("Expense", "செலவு")
        else -> t("Transfer", "பணமாற்றம்")
    }
    val cancelledTag get() = t("CANCELLED", "ரத்து செய்யப்பட்டது")
    val cancellationTag get() = t("CANCELLATION", "ரத்து")
    val receiptNumberLabel get() = t("Receipt number", "ரசீது எண்")
    val mobileLabel get() = t("Mobile", "கைபேசி")
    val amountFieldLabel get() = t("Amount", "தொகை")
    val dateFieldLabel get() = t("Date", "தேதி")
    val referenceFieldLabel get() = t("Reference", "குறிப்பு எண்")
    val chequeStatusFieldLabel get() = t("Cheque status", "காசோலை நிலை")
    val fundsFieldLabel get() = t("Funds", "நிதிகள்")
    val purposeFieldLabel get() = t("Purpose", "நோக்கம்")
    val reasonForCancellingLabel get() = t("Reason for cancelling", "ரத்து செய்வதற்கான காரணம்")
    val remarksFieldLabel get() = t("Remarks", "குறிப்புகள்")
    val whatsappReceipt get() = t("WHATSAPP RECEIPT", "வாட்ஸ்அப் ரசீது")
    val shareText get() = t("SHARE TEXT", "உரையாகப் பகிர்")
    val whatsappNumberLabel get() = t("WhatsApp number (10 digits)", "வாட்ஸ்அப் எண் (10 இலக்கங்கள்)")
    val sendOnWhatsapp get() = t("SEND ON WHATSAPP", "வாட்ஸ்அப்பில் அனுப்பு")
    val enter10DigitPhone get() = t("Enter the 10-digit mobile number.", "10 இலக்க கைபேசி எண்ணை உள்ளிடவும்.")
    val cancelNoteHint get() = t(
        "The original line stays in the books. A cancellation line is added, and you can then enter the correct entry again.",
        "அசல் வரி கணக்கில் இருக்கும். ஒரு ரத்து வரி சேர்க்கப்படும்; பிறகு சரியான பதிவை மீண்டும் உள்ளிடலாம்."
    )
    val confirmCancel get() = t("CONFIRM CANCEL", "ரத்தை உறுதி செய்")
    val cancelThisEntry get() = t("CANCEL THIS ENTRY", "இந்தப் பதிவை ரத்து செய்")

    // Activity Screen
    val allActivity get() = t("ALL ACTIVITY", "அனைத்துப் பதிவுகளும்")
    val searchHint get() = t(
        "Search name, mobile, receipt, reference, purpose",
        "பெயர், கைபேசி, ரசீது, குறிப்பு எண், நோக்கம் தேடுக"
    )
    val filterAll get() = t("All", "அனைத்தும்")
    val filterDonations get() = t("Donations", "நன்கொடைகள்")
    val filterExpenses get() = t("Expenses", "செலவுகள்")
    val filterTransfers get() = t("Transfers", "பணமாற்றங்கள்")
    val fromDateLabel get() = t("From dd/MM/yyyy", "தொடக்கம் dd/MM/yyyy")
    val toDateLabel get() = t("To dd/MM/yyyy", "முடிவு dd/MM/yyyy")
    val badDateFormat get() = t("Dates must look like 31/03/2027.", "தேதி 31/03/2027 போல் இருக்க வேண்டும்.")
    fun entriesCount(shown: Int, total: Int) = t("$shown of $total entries", "$total-இல் $shown பதிவுகள்")
    val clearFilters get() = t("CLEAR FILTERS", "வடிகட்டியை அழி")

    // Reports Screen
    val reportsTitle get() = t("REPORTS", "அறிக்கைகள்")
    val thisMonth get() = t("This month", "இந்த மாதம்")
    val thisYear get() = t("This year", "இந்த ஆண்டு")
    val lastYear get() = t("Last year", "கடந்த ஆண்டு")
    val invalidRangeError get() = t(
        "Enter two valid dates like 01/04/2026, with the end not before the start.",
        "01/04/2026 போல் சரியான இரு தேதிகளை உள்ளிடவும்; முடிவுத் தேதி தொடக்கத் தேதிக்கு முன் இருக்கக்கூடாது."
    )
    val donationsReceived get() = t("Donations received", "பெற்ற நன்கொடைகள்")
    val expensesLabel get() = t("Expenses", "செலவுகள்")
    val surplusDeficit get() = t("Surplus / (deficit)", "உபரி / (பற்றாக்குறை)")
    val byFundTitle get() = t("BY FUND", "நிதி வாரியாக")
    val byMethodTitle get() = t("BY PAYMENT METHOD", "செலுத்தும் முறை வாரியாக")
    val byMonthTitle get() = t("BY MONTH", "மாத வாரியாக")
    val byDonorTitle get() = t("BY DONOR", "நன்கொடையாளர் வாரியாக")
    val noEntriesInPeriod get() = t("No entries in this period.", "இந்தக் காலத்தில் பதிவுகள் இல்லை.")
    val reportsNote get() = t(
        "Cheques count only once cleared. A cancelled entry is netted off on the date it was cancelled. " +
            "Cash/bank transfers are not income or expense, so they are left out.",
        "காசோலைகள் தீர்வு ஆன பிறகே கணக்கிடப்படும். ரத்து செய்யப்பட்ட பதிவு ரத்து செய்யப்பட்ட தேதியில் சமன் செய்யப்படும். " +
            "ரொக்கம்/வங்கி பணமாற்றங்கள் வருமானமோ செலவோ அல்ல என்பதால் அவை சேர்க்கப்படவில்லை."
    )
    val shareSummaryExcel get() = t("SHARE SUMMARY (EXCEL)", "சுருக்கத்தைப் பகிர் (எக்செல்)")
    val shareFullLedgerExcel get() = t("SHARE FULL LEDGER (EXCEL)", "முழுப் பேரேட்டைப் பகிர் (எக்செல்)")

    // Backup
    val backupSetupTitle get() = t("Back up to Google Drive", "Google Drive காப்புப்பிரதி")
    val backupSetupSubtitle get() = t(
        "Connect your Google account. The app checks that Drive works, then saves an " +
            "encrypted copy of all records every night. Only this app can see the file.",
        "உங்கள் Google கணக்கை இணைக்கவும். Drive வேலை செய்கிறதா எனச் சரிபார்த்து, தினமும் இரவு " +
            "மறைகுறியாக்கப்பட்ட நகலைச் சேமிக்கும். இந்தச் செயலியால் மட்டுமே கோப்பைப் பார்க்க முடியும்."
    )
    val connectGoogle get() = t("CONNECT GOOGLE ACCOUNT", "GOOGLE கணக்கை இணை")
    val connecting get() = t("CONNECTING…", "இணைக்கிறது…")
    val skipForNow get() = t("Skip for now", "இப்போது தவிர்")
    val driveConnected get() = t("Drive connected", "Drive இணைக்கப்பட்டது")
    val recoveryCodeWarning get() = t(
        "Save this recovery code somewhere safe. It is the only way to open your " +
            "backups on a new phone. It will not be shown on this screen again.",
        "இந்த மீட்புக் குறியீட்டைப் பாதுகாப்பான இடத்தில் சேமிக்கவும். புதிய தொலைபேசியில் உங்கள் " +
            "காப்புப்பிரதிகளைத் திறப்பதற்கான ஒரே வழி இதுவே. இது மீண்டும் இந்தத் திரையில் காட்டப்படாது."
    )
    val copyCode get() = t("COPY CODE", "குறியீட்டை நகலெடு")
    val savedCodeCheckbox get() = t("I have saved this code safely", "இந்தக் குறியீட்டைப் பாதுகாப்பாகச் சேமித்துவிட்டேன்")
    val finish get() = t("FINISH", "முடி")
    val googleDriveBackupCardTitle get() = t("GOOGLE DRIVE BACKUP", "GOOGLE DRIVE காப்புப்பிரதி")
    val backupNotSetup get() = t(
        "Not set up. Records exist only on this phone.",
        "அமைக்கப்படவில்லை. பதிவுகள் இந்தத் தொலைபேசியில் மட்டுமே உள்ளன."
    )
    val setupBackup get() = t("SET UP BACKUP", "காப்புப்பிரதி அமை")
    val backupNow get() = t("BACK UP NOW", "இப்போதே சேமி")
    val restore get() = t("RESTORE", "மீட்டெடு")
    val showRecoveryCode get() = t("Show recovery code", "மீட்புக் குறியீட்டைக் காட்டு")
    val turnOff get() = t("Turn off", "நிறுத்து")
    val restoreDialogTitle get() = t("Restore from Google Drive", "Google Drive-இலிருந்து மீட்டெடு")
    val restoreDialogBody get() = t(
        "Enter the recovery code you saved. Restore only works when this phone has no records yet.",
        "சேமித்த மீட்புக் குறியீட்டை உள்ளிடவும். இந்தத் தொலைபேசியில் பதிவுகள் இல்லாதபோது மட்டுமே மீட்டெடுக்க முடியும்."
    )
    val recoveryCodeLabel get() = t("Recovery code", "மீட்புக் குறியீடு")
    val recoveryCodeTitle get() = t("Recovery code", "மீட்புக் குறியீடு")
    val recoveryCodePrivateNote get() = t(
        "Keep this private. Anyone with this code and your Google account can read the backups.",
        "இதை ரகசியமாக வைத்திருக்கவும். இந்தக் குறியீடும் உங்கள் Google கணக்கும் உள்ள எவரும் காப்புப்பிரதிகளைப் படிக்க முடியும்."
    )
    val copy get() = t("COPY", "நகலெடு")

    // Voice Entry Drafts
    val voiceDraftTitle get() = t("VOICE ENTRY DRAFT", "குரல் பதிவு வரைவு")
    val voiceLanguageLabel get() = t("Speech language", "பேச்சு மொழி")
    val voiceTapToSpeak get() = t("TAP TO SPEAK", "பேசத் தட்டவும்")
    val voiceTranscriptLabel get() = t("Spoken or typed draft sentence", "பேசிய அல்லது தட்டச்சு செய்த வாக்கியம்")
    val voiceTranscriptHint get() = t(
        "Example: Donation from Ravi 5000 rupees GPay Special Care fund",
        "எ.கா: ரவி குமார் 5000 ரூபாய் கூகுள் பே புற்றுநோய் நிதி நன்கொடை"
    )
    val voiceParsedPreview get() = t("DETECTED DRAFT FIELDS", "கண்டறியப்பட்ட வரைவு விவரங்கள்")
    val voiceTypeLabel get() = t("Type", "வகை")
    val voiceNotDetected get() = t("Not detected (choose in form)", "கண்டறியப்படவில்லை (படிவத்தில் தேர்வு செய்க)")
    val voiceReviewNote get() = t(
        "Voice entry creates a draft only. Nothing is saved until you review and tap SAVE in the form.",
        "குரல் பதிவு ஒரு வரைவை மட்டுமே உருவாக்கும். படிவத்தில் சரிபார்த்து சேமிக்கும் வரை எதுவும் சேமிக்கப்படாது."
    )
    val openInFormReview get() = t("OPEN IN FORM & REVIEW", "படிவத்தில் திறந்து சரிபார்")
    val speechUnavailable get() = t(
        "Voice recognition service is not available on this device. You can type the sentence below.",
        "இந்தச் சாதனத்தில் குரல் அங்கீகாரச் சேவை இல்லை. கீழே வாக்கியத்தைத் தட்டச்சு செய்யலாம்."
    )
    val voiceDraftButton get() = t("Voice draft", "குரல் வரைவு")
}
