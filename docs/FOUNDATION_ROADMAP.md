# DHARMA NIDHI TRUST — Implementation roadmap

## Completed in v0.2 source foundation
- Animated trust-logo splash screen
- First-run administrator PIN setup
- PIN login and encrypted local PIN record
- Android BiometricPrompt with PIN fallback
- Lock app action
- Five fund dashboard cards with zero opening balances
- Confirmed fifth fund name: ARUTPERUNJOTHI ANNADHANAM FUND

## Next implementation
1. Add inactivity timeout and background lock.
2. Add admin recovery/reset flow.
3. Add Room database, fund master table, audit log and opening balance setup.
4. Add donation workflow with custom fund allocations and sum validation.
5. Add expenses, cashbook, bankbook, cheque tracking and reversals.
6. Add receipts, Excel/PDF exports and Tamil/English voice drafts.
7. Add Supabase sync and encrypted backup/restore.
8. Validate adaptive layouts and biometrics across real phones/tablets.

## Production controls
- Do not silently edit posted transactions; use reversal/adjustment records.
- Never store a Supabase service-role secret in the Android APK.
- Biometric availability is device-dependent; always retain PIN fallback.
- Test keystore behaviour after app reinstall, device migration and backup restore.
