DHARMA NIDHI TRUST — ANDROID FOUNDATION v0.2
================================================

WHAT THE APP DOES
- Animated logo splash screen.
- First launch: create an administrator PIN (6 to 8 digits). Later launches: PIN login.
- Optional fingerprint/biometric unlock when the phone has enrolled biometrics.
- Wrong-PIN lockout: 5 free attempts, then a lock of 30 seconds that doubles
  with each further failure, up to 15 minutes. The lockout survives app restarts.
- "Forgot PIN? Reset": removes the PIN so a new one can be created. THIS ALSO
  PERMANENTLY ERASES ALL DONATION AND EXPENSE RECORDS on the phone. The user is
  warned and must confirm.
- Auto-lock: when the app goes to the background, and after 5 minutes without
  touch input. Screenshots/recents thumbnails are blocked in non-debug builds.
- Ledger for the five funds:
    Special Care Fund
    Poor Students Welfare Fund
    Dharma Nidhi Trust
    Cancer Patient Care Fund
    ARUTPERUNJOTHI ANNADHANAM FUND
  * Add Donation: donor name, optional mobile (10 digits), amount, date, payment
    method (cash, Google Pay/UPI, bank transfer, cheque), reference, purpose,
    remarks. The donation can go to one fund or be DIVIDED between any of the five
    funds; the fund amounts must add up exactly to the donation or it is refused.
    Every donation gets a unique receipt number like DNT/2026-27/0001 (the series
    restarts each financial year, 1 April to 31 March).
  * Add Expense: paid to, amount, date, payment method, fund, purpose (required),
    remarks. Refused if it is more than the fund's balance, or more than the cash
    (or bank) money available for the chosen payment method.
  * Cash / bank: cash payments use the cash balance; UPI, bank and cheque use the
    bank balance. "Move money between cash and bank" is a transfer, not a
    donation or expense.
  * Cheques: a cheque donation is shown as pending and is NOT counted in the funds
    until you mark it Cleared (a Rejected cheque never counts).
  * Duplicates: the same UPI/bank/cheque reference cannot be entered twice. A
    look-alike (same donor, amount, date and method) asks for confirmation. A
    double tap on Save saves only once.
  * Corrections: entries are never edited or deleted. Tap an entry and choose
    CANCEL THIS ENTRY with a reason: a cancellation line is added (the original
    stays, struck through) and you enter the correct entry again. Money that has
    already been spent cannot be cancelled until the expense is cancelled first.
  * Dashboard: total, today's collections and expenses, cash, bank, pending
    cheques, total donations and expenses, each fund's balance, cheques awaiting
    clearance, and the 20 most recent entries.
  * Money is stored as whole paise (no rounding errors) and shown in Indian
    grouping, e.g. Rs 1,23,456.78. Dates are dd/MM/yyyy; future dates are refused.
  * Records are stored in an SQLCipher-encrypted database; its key is protected
    by the Android Keystore. Cloud backup is disabled.
  * Not in this version yet: opening balances, receipt PDFs/sharing, search and
    filters, reports/Excel, bill photos, Tamil language, voice entry.

GOOGLE DRIVE BACKUP (nightly)
- After the PIN is created the app offers "Connect Google account". It checks that
  Google Drive works, then switches on a backup that runs every night at about
  2 AM when the phone is online and the battery is not low (Android may run it a
  little later to save battery).
- Backups go to the app's hidden Drive folder (scope drive.appdata): only this app
  can see them, and they do not use visible Drive storage. Files are encrypted on
  the phone with a random RECOVERY CODE shown once. Without that code a backup
  cannot be opened by anyone, including Google. SAVE THE CODE SAFELY. It can be
  shown again later from the dashboard (after PIN login).
- Only changed data is uploaded. The newest 7 backups from each phone are kept.
- Dashboard card: BACK UP NOW, RESTORE (new phone: sign in, enter the recovery
  code; only works while the ledger is empty), Show recovery code, Turn off.
- "Forgot PIN? Reset" stops backups and erases local records, but does NOT
  delete Drive backups, so they can be restored with the recovery code.
- The phone needs a Google account signed in (Settings > Accounts).

ONE-TIME GOOGLE CLOUD SETUP (required before Connect can succeed)
1. https://console.cloud.google.com : create a project (e.g. "Dharma Nidhi Trust").
2. APIs & Services > Library > enable "Google Drive API".
3. APIs & Services > OAuth consent screen: User type External; app name, support
   email; add scope .../auth/drive.appdata ; add the trust's Gmail as a Test user.
   Then click PUBLISH APP (status "In production"). While it is only "Testing",
   Google expires the permission every 7 days and nightly backups would stop.
   drive.appdata is a non-sensitive scope, so no Google verification review is needed.
4. APIs & Services > Credentials > Create credentials > OAuth client ID >
   Application type: Android
     Package name: com.dharmanishitrust.app
     SHA-1 (debug build on this PC): 71:0D:A5:3F:D8:30:30:8B:72:FB:D5:C4:17:A9:39:4A:29:05:B5:7E
   No client ID needs to be pasted into the code.
5. When you make a signed RELEASE build, add a second Android client with the
   release key's SHA-1 (keytool -list -v -keystore <release.jks>). A debug-key
   build and a release-key build cannot be installed over each other.

BUILD AND RUN
- Open the project in Android Studio (AGP 9.5.3, Gradle 9.6.0, compileSdk 36,
  minSdk 26, Java 17) and run the "app" configuration on a device or emulator.
- Command line: gradlew.bat :app:installDebug
- Unit tests:   gradlew.bat :app:testDebugUnitTest
- To start from scratch on a device: adb shell pm clear com.dharmanishitrust.app

TESTED ON
- Samsung SM-M317F, Android 12: PIN setup, login, wrong-PIN lockout, reset,
  donation save, expense save, over-balance expense refusal, balances,
  recent list, persistence across app restart, reset erasing records,
  rotation and keyboard layout.

NOT YET TESTED / KNOWN LIMITS
- Fingerprint unlock has not been tested (no fingerprint was enrolled on the
  test phone).
- The 5-minute idle lock was not timed on a device.
- Only one phone/Android version has been tried. Test other screen sizes and
  Android versions before wider use.
- Entries cannot be edited or deleted in this version (to keep the ledger
  trustworthy). A correction is made by adding an opposite entry.
- The Drive upload, sign-in consent and restore have NOT been run against a real
  Google account yet (needs the Google Cloud setup above). Test one full cycle
  (connect, back up now, then restore on a spare phone) before relying on it.
- There is no report, receipt export or sync. Without a working Drive backup,
  losing or resetting the phone loses the records. Backups only protect the data
  up to the last night's run.
- If the recovery code is lost the backups cannot be opened.
- The lockout timer uses the phone clock, so changing the date/time can shorten
  a lock. A person with a rooted phone could tamper with app data.
- Do not rely on this preview as the only record of real trust money.
