# Phase 4: Transaction lifecycle reliability audit

## Scope and evidence

This audit reviews the local notification capture, parsing, candidate, confirmation, Room ledger, wallet balance, and transaction editing/deletion paths. Unit tests exercise pure parsing, mapping, dedupe, and balance logic. Room atomicity and Android listener lifecycle are assessed from code; they are not device verification.

## Findings

### Notification capture and parsing

- The listener filters against the source allowlist and the persisted capture switch, extracts a bounded text snapshot, then dispatches ingest on IO. It does not write transactions.
- A unique index on `contentSignature` makes capture insertion idempotent. A candidate insert is also protected by unique `capturedNotificationId` and `fingerprint` indices.
- Capture and candidate insertion are separate database operations. If the process dies after capture, the `PENDING` capture is replayed when the review screen calls `processBacklog()`. If it dies after candidate insertion but before marking the capture parsed, the unique candidate indices make replay idempotent.
- The listener catches ingest failures without logging notification text. A failed capture write itself cannot be recovered from the local backlog because no row exists.
- Notification signatures with a stable Android notification key intentionally ignore post time when text is identical. This collapses repeated callbacks, but a provider that reuses the same key and identical wording for a later real transaction can produce a false duplicate. Including post time would reduce that case but would increase repost duplicates; the second candidate fingerprint is not enough to remove the tradeoff for all providers. No signature/fingerprint change was made.
- Candidate fingerprints use a transaction reference when available; otherwise they use source, kind, amount, normalized description, and a five-minute time bucket. Two genuinely separate same-value transactions sharing a bucket can collide. A repost crossing a bucket boundary can be admitted twice. Keeping this algorithm avoids a broader, unvalidated identity change.

### Candidate review and confirmation

- Candidates are persisted separately and are not ledger rows until confirmation.
- Review initializes the wallet selector from `suggestedWalletId` only if that wallet still exists; otherwise no wallet is selected. The user can select any existing wallet manually.
- `TransactionCandidate.isConfirmable` requires a pending candidate, positive amount, and an income/expense/refund kind. Transfer and unknown candidates cannot be confirmed through the income/expense mapper.
- Confirmation checks pending status, confirmability, and wallet existence inside `RoomDatabase.withTransaction`. It conditionally marks the candidate confirmed, inserts the transaction, and attaches the transaction id in the same transaction. A failed insert rolls back the status update; a concurrent/repeated confirmation sees a non-pending candidate and cannot insert a second row.
- The selected wallet id is written to the transaction row. Wallet balance is then derived from that wallet reference and the ledger.

### Ledger and balances

- Income adds to the selected wallet; expense subtracts; transfer category rows subtract from source and add to destination. The transfer check is case-insensitive in the balance calculator.
- Wallet balance flows combine Room wallet and transaction rows. Updating or deleting a ledger row therefore recalculates the affected balance without a separate cached balance write.
- Existing unit tests cover income/expense/transfer arithmetic and were extended for income amount edit/delete, income wallet reassignment, and transfer edit/delete effects.
- Expense and transfer insufficient-balance checks exist in the UI. They use a currently observed balance and are not enforced atomically in the database; two simultaneous writes from separate screens could both pass against a stale balance. This remains a concurrency risk.
- The transfer editor had an edge case where one remaining wallet could resolve as both source and destination. That route is now rejected by the shared route policy.
- The Activity calendar’s daily totals treated any EXPENSE-typed transfer as expense. This is now corrected and covered by a regression test. Other summary paths already exclude transfer rows from expense totals.

### Persistence and lifecycle

- Wallets, candidates, and transactions are stored in Room. The database migration from v4 to v5 adds capture parse state and candidate storage; no destructive migration or data deletion is configured.
- Capture preference is written to SharedPreferences and loaded in `Application.onCreate`. Android Notification Access is read from the OS on app start and listener connect/disconnect; screen resume also refreshes the state.
- Listener reconnect handling refreshes access state. The code does not explicitly request active notifications on reconnect, so delivery of notifications posted while the listener was disconnected depends on Android/OEM behavior and needs a device check.
- Raw captures are bounded to 500 rows and 30 days. Candidate preview and parsed fields survive raw capture pruning. Decided candidates are retained for 90 days; pending candidates are not pruned by this code.

## Verification status

### Verified by unit tests

- Amount parsing and ambiguity handling; expense, income, refund, transfer, and unknown classification.
- Candidate confirmability and ledger mapping, including transfer rejection from the regular transaction mapper.
- Candidate fingerprint identity rules and notification content signature behavior.
- Income, expense, and transfer balance arithmetic; edit/delete effects; wallet reassignment.
- Same-wallet transfer route rejection and Activity daily totals excluding transfers from income/expense.

### Verified by code inspection

- Duplicate confirmation protection and atomic candidate status/transaction insertion via Room transaction and conditional update.
- Candidate manual wallet selection and persistence of the selected wallet on the ledger transaction.
- Room-backed persistence, additive v4-to-v5 migration, listener source allowlist, capture preference loading, and permission-state refresh hooks.
- UI-level insufficient-balance checks; these are not transactionally guarded against concurrent writes.

### Verified on real device

- Previous project testing reported that OVO notifications are captured on the target phone. This audit did not repeat that test or test transaction edits, deletion, balances, duplicate confirmation, force-stop, reboot, or permission revocation/regrant.

### Not yet verified

- All cases in [the Phase 4 real-device checklist](phase-4-real-device-validation.md), including persistence and listener recovery after force-stop/reboot/revocation.
- Concurrent expense/transfer attempts and actual provider duplicate/repost behavior.

## Real-device checklist

Use [phase-4-real-device-validation.md](phase-4-real-device-validation.md) for the execution log and step-by-step matrix. Run with small test amounts and record balances before and after each action. Do not clear storage or uninstall while checking persistence.
