# Phase 4: Real-device transaction reliability checklist

Run this checklist on the target Android phone with the same app build that is being evaluated. Use small test amounts and note the starting balance of each wallet. Keep screenshots or notes of the candidate, ledger row, and balances after each case. Do not clear app storage or uninstall the app during persistence checks.

## Transaction lifecycle

- [ ] Enable Notification Access and the in-app notification capture switch.
- [ ] Generate one supported transaction notification. Confirm one captured item and one pending candidate appear.
- [ ] Open candidate review, confirm the displayed amount, source, description, and suggested wallet.
- [ ] Confirm the candidate once. Confirm one ledger transaction appears and the selected wallet balance changes by exactly the amount.
- [ ] Reopen/retry the same candidate if still accessible. Confirm it is already processed and no second ledger row or balance change occurs.
- [ ] Reject a separate candidate. Confirm it disappears from pending review and does not change any wallet balance.
- [ ] Close and relaunch the app. Confirm the decision and ledger row persist.

## Income

- [ ] Create an income notification or manual income for a known wallet. Confirming it adds the amount to that wallet only.
- [ ] Edit the income amount. Confirm the balance changes by the difference, not by adding the full edited amount again.
- [ ] Edit the income wallet. Confirm the old wallet loses the income effect and the newly selected wallet gains it.
- [ ] Delete the income. Confirm the income effect is removed.
- [ ] Attempt a second confirmation of the same notification candidate. Confirm no duplicate transaction is created.

## Expense and insufficient balance

- [ ] Add an expense below the selected wallet balance. Confirm the balance decreases by the amount.
- [ ] Edit the expense amount and wallet. Confirm only the new expense effect is reflected.
- [ ] Delete the expense. Confirm the expense effect is removed.
- [ ] Try an expense greater than the available balance. Confirm the UI prevents saving and balances do not change.
- [ ] Repeat the insufficient-balance check while editing an existing expense on the same wallet; the existing expense amount should be accounted for during validation.

## Transfer

- [ ] Transfer a small amount between two different wallets. Confirm source decreases and destination increases by the same amount.
- [ ] Transfer the exact source balance. Confirm it succeeds and the source becomes zero.
- [ ] Try to select the same wallet as source and destination. Confirm the route cannot be saved.
- [ ] Try a transfer greater than source balance. Confirm it cannot be saved and neither wallet changes.
- [ ] Edit the amount, source, or destination of a transfer. Confirm both wallet balances are recomputed from the edited ledger row.
- [ ] Delete a transfer. Confirm both wallet effects are removed.
- [ ] Confirm the transfer does not increase expense totals or expense category charts.
- [ ] Review a transfer notification candidate with no complete source/destination route. Confirm it cannot create a ledger transfer.

## Duplicate notification behavior

- [ ] Allow one transaction notification to update/repost with the same notification key and same content. Confirm it does not create a duplicate candidate.
- [ ] Trigger two genuinely separate transactions with the same amount and merchant close together. Record whether both candidates appear; references and five-minute fingerprint buckets can affect this result.
- [ ] Trigger two separate same-value transactions more than five minutes apart. Confirm both can be reviewed.
- [ ] If the provider displays a reference number, compare reposts with the same reference and separate references.
- [ ] Record any case where a distinct payment is suppressed or a repost appears twice, including source, time, amount, description, and whether a reference was shown.

## Persistence and listener lifecycle

- [ ] Turn capture off in Money Tracker, post a supported notification, then confirm no new capture/candidate is added.
- [ ] Force stop the app from Android App Info, then reopen it. Confirm the capture switch setting and pending candidates persist.
- [ ] Restart the phone. Confirm wallets, ledger rows, candidate decisions, and capture switch persist.
- [ ] After restart, post a new supported notification and confirm listener capture resumes.
- [ ] Revoke Notification Access in Android settings. Confirm the app reports access unavailable and no notifications are captured while revoked.
- [ ] Grant access again. Confirm the listener reconnects and captures a subsequent notification.
- [ ] Disable and re-enable the in-app capture switch. Confirm it persists after force stop and restart.

## Result log

For each case, record: date/device/Android version, app build, starting wallet balances, action and notification text (redact personal details), candidate kind/status, transaction count, ending balances, and pass/fail/notes.

Unit tests and `assembleDebug` do not complete these checks; mark each box only after observing it on the phone.
