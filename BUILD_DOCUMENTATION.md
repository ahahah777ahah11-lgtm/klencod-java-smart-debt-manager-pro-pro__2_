# Smart Debt Manager Pro SMS (مدير الديون الذكي برو SMS) — Build & Architecture Documentation

## Project Identity
- **Arabic Name:** مدير الديون الذكي برو SMS
- **English Name:** Smart Debt Manager Pro SMS
- **Application ID:** `com.smartdebt.app`
- **Minimum Android Version:** Android 8.0+ (configured compatible with Android 13–16)
- **Architecture:** Offline-first MVVM + Repository Pattern with Room/SQLite + Jetpack Compose (Material 3, RTL Arabic)

## Database Schema (Room / SQLite — 12 Tables)
1. `customers` — Customer accounts with unique `accountNumber`, status (`ACTIVE`/`ARCHIVED`), and indexed name/phone fields.
2. `transactions` — Single source of truth ledger (`DEBT`, `PAYMENT`, `OPENING_BALANCE`, `DEBIT_ADJUSTMENT`, `CREDIT_ADJUSTMENT`, `REVERSAL`) with `idempotencyKey` and `linkedTransferId` unique constraints.
3. `transfers` — Incoming transfers with composite unique index `(normalizedCompanyKey, normalizedReferenceKey)` and 1-to-1 `linkedPaymentTransactionId`.
4. `transfer_allocations` — Links posted transfer payments to individual debts (`AUTO_FIFO`, `MANUAL`, `UNALLOCATED`, `CUSTOMER_CREDIT`).
5. `transfer_companies` — Pre-seeded with Al Najm, Al Imtiyaz Express, Dadiah, Al Akoua Money, HP + user custom companies.
6. `reminders` — Scheduled customer follow-up reminders.
7. `sms_templates` — Editable Arabic SMS/WhatsApp templates supporting all 8 dynamic placeholders.
8. `sms_logs` — Audit trail of prepared/opened SMS and WhatsApp messages.
9. `import_history` — Audit trail of SQLite/CSV/XLSX/XLS/JSON/PDF imports.
10. `audit_logs` — Accounting & operational audit trail.
11. `app_settings` — Store info, accounting policies, appearance presets, and AI privacy controls.
12. `backup_history` — Record of JSON exports, pre-restore safety backups, and restores.

## Build & Test Commands
- Compile Debug APK: `gradle assembleDebug`
- Run Unit & Robolectric Tests: `gradle :app:testDebugUnitTest`
- APK Output Path: `app/build/outputs/apk/debug/app-debug.apk`
