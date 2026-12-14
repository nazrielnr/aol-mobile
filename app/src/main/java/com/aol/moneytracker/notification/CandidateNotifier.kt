package com.aol.moneytracker.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aol.moneytracker.AddTransactionActivity
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.R
import com.aol.moneytracker.TransactionCandidatesActivity
import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.TransactionCandidate
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.domain.model.Wallet
import com.aol.moneytracker.domain.notification.CandidateEventListener
import com.aol.moneytracker.domain.notification.NotificationSourceRegistry
import com.aol.moneytracker.domain.notification.parsing.CandidateLedgerMapper
import com.aol.moneytracker.domain.notification.parsing.CandidateReconciler
import com.aol.moneytracker.presentation.screens.wallet.resolveOfficialBankName
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.util.LanguageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Posts this app's own "is this a real payment?" notification for a parsed
 * candidate, with Confirm, Decline and Edit actions.
 *
 * Posting waits [SETTLE_DELAY_MILLIS] so that the other notifications of the
 * same money movement (the receiving bank, a second notification from the same
 * app) can arrive first: if they turn the candidate into a duplicate or an
 * own-account transfer, the user is never asked about it.
 */
class CandidateNotifier(
    private val app: MoneyTrackerApp,
    private val scope: CoroutineScope
) : CandidateEventListener {

    override fun onCandidateCreated(candidateId: Long) {
        scope.launch(Dispatchers.IO) {
            delay(SETTLE_DELAY_MILLIS)
            val candidate = runCatching {
                app.transactionCandidateRepository.getById(candidateId)
            }.getOrNull() ?: return@launch
            val ready = settleUnpairedTopUp(candidate) ?: return@launch
            if (!ready.isConfirmable) return@launch
            // Paired with the user's own untracked account meanwhile: that prompt wins.
            if (hasUntrackedTransferPartner(ready)) return@launch
            val wallets = runCatching {
                app.walletRepository.getWalletsWithBalance().map { it.wallet }
            }.getOrDefault(emptyList())
            // Only one side notified, but the other side is one of the user's
            // wallets ("Top up via BCA" while a BCA wallet exists): ask as a transfer.
            val tracked = walletForQuickConfirm(ready, wallets)
            val other = ownWalletForCounterparty(ready, wallets, exclude = tracked?.id)
            if (tracked != null && other != null) {
                postOwnWalletTransfer(app, ready, tracked, other)
            } else {
                post(app, ready, wallets)
            }
        }
    }

    override fun onCandidateWithdrawn(candidateId: Long) {
        cancel(app, candidateId)
    }

    override fun onTransferPaired(outCandidateId: Long, inCandidateId: Long) {
        scope.launch(Dispatchers.IO) {
            val repository = app.transactionCandidateRepository
            val outSide = runCatching { repository.getById(outCandidateId) }.getOrNull() ?: return@launch
            val inSide = runCatching { repository.getById(inCandidateId) }.getOrNull() ?: return@launch
            val wallets = runCatching {
                app.walletRepository.getWalletsWithBalance().map { it.wallet }
            }.getOrDefault(emptyList())
            postTransfer(app, outSide, inSide, wallets)
        }
    }

    override fun onUntrackedTransferPaired(trackedCandidateId: Long, untrackedCandidateId: Long) {
        scope.launch(Dispatchers.IO) {
            val repository = app.transactionCandidateRepository
            val tracked = runCatching { repository.getById(trackedCandidateId) }.getOrNull() ?: return@launch
            val untracked = runCatching { repository.getById(untrackedCandidateId) }.getOrNull() ?: return@launch
            val wallets = runCatching {
                app.walletRepository.getWalletsWithBalance().map { it.wallet }
            }.getOrDefault(emptyList())
            postUntrackedTransfer(app, tracked, untracked, wallets)
        }
    }

    private suspend fun hasUntrackedTransferPartner(candidate: TransactionCandidate): Boolean {
        val amount = candidate.amount ?: return false
        return runCatching {
            app.transactionCandidateRepository.findRecentPendingWithAmount(
                amount = amount,
                sinceMillis = candidate.occurredAtMillis - CandidateReconciler.CROSS_SOURCE_WINDOW_MILLIS,
                excludeId = candidate.id
            )
        }.getOrDefault(emptyList()).any {
            it.kind == CandidateKind.TRANSFER &&
                it.sourceKey != candidate.sourceKey &&
                it.suggestedWalletId == null
        }
    }

    /**
     * A top-up ("Top up Rp10.000 via KROM udah masuk") is parsed as a transfer.
     * If no notification from the paying account turned up while settling, the
     * money came from an account the app does not track: for the wallets it is
     * income. Returns `null` when the candidate is one leg of a paired transfer.
     */
    private suspend fun settleUnpairedTopUp(candidate: TransactionCandidate): TransactionCandidate? {
        if (candidate.kind != CandidateKind.TRANSFER) return candidate
        val amount = candidate.amount ?: return null
        if (candidate.suggestedWalletId == null) return null
        val repository = app.transactionCandidateRepository
        val partner = runCatching {
            repository.findRecentPendingWithAmount(
                amount = amount,
                sinceMillis = candidate.occurredAtMillis - CandidateReconciler.CROSS_SOURCE_WINDOW_MILLIS,
                excludeId = candidate.id
            )
        }.getOrDefault(emptyList()).any {
            it.kind == CandidateKind.TRANSFER && it.sourceKey != candidate.sourceKey
        }
        if (partner) return null
        if (!runCatching { repository.updateKind(candidate.id, CandidateKind.INCOME) }.getOrDefault(false)) {
            return null
        }
        return candidate.copy(kind = CandidateKind.INCOME)
    }

    companion object {
        const val CHANNEL_ID = "candidate_confirmations"
        const val SETTLE_DELAY_MILLIS = 15_000L

        private const val NOTIFICATION_ID_BASE = 40_000

        fun notificationId(candidateId: Long): Int =
            NOTIFICATION_ID_BASE + (candidateId % 1_000_000L).toInt()

        /**
         * Notifications are built from the application context, which follows the
         * phone's language; the app has its own language setting, so use that.
         */
        private fun localized(context: Context): Context = LanguageManager.wrapContext(context)

        fun ensureChannel(base: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val context = localized(base)
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            // Re-registering only updates name and description (kept in step with
            // the app language); the user's own channel settings are preserved.
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.candidate_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.candidate_channel_description)
            }
            manager.createNotificationChannel(channel)
        }

        fun canPost(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            return NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

        /**
         * The wallet a one-tap confirm writes to: the one matched to the source
         * app, or the only wallet there is. `null` means the user has to pick.
         */
        fun walletForQuickConfirm(candidate: TransactionCandidate, wallets: List<Wallet>): Wallet? {
            candidate.suggestedWalletId?.let { id ->
                wallets.firstOrNull { it.id == id }?.let { return it }
            }
            return wallets.singleOrNull()
        }

        fun post(base: Context, candidate: TransactionCandidate, wallets: List<Wallet>) {
            if (!canPost(base)) return
            val context = localized(base)
            val amount = candidate.amount ?: return
            ensureChannel(context)

            val formatted = CurrencyFormatter.formatRupiah(amount)
            val title = context.getString(
                if (candidate.kind == CandidateKind.EXPENSE) {
                    R.string.candidate_notify_expense_title
                } else {
                    R.string.candidate_notify_income_title
                },
                formatted
            )

            val source = candidate.sourceLabel ?: candidate.sourceKey.orEmpty()
            val wallet = walletForQuickConfirm(candidate, wallets)
            val lines = buildList {
                // "GoPay > KROM NAZRIEL" for money out, "DOMPET ANAK BANGSA > Krom" for money in.
                val counterparty = candidate.description?.takeIf { it.isNotBlank() }
                add(
                    when {
                        counterparty == null ->
                            context.getString(R.string.candidate_notify_body_source, source)
                        candidate.kind == CandidateKind.EXPENSE ->
                            context.getString(R.string.candidate_notify_body_flow, source, counterparty)
                        else ->
                            context.getString(R.string.candidate_notify_body_flow, counterparty, source)
                    }
                )
                CandidateReconciler.counterpartyInstitution(candidate)?.let {
                    add(context.getString(R.string.candidate_notify_maybe_transfer, it))
                }
                add(
                    wallet?.let {
                        context.getString(
                            R.string.candidate_notify_wallet,
                            resolveOfficialBankName(it.providerKey, it.customName)
                        )
                    } ?: context.getString(R.string.candidate_notify_choose_wallet)
                )
            }

            val id = candidate.id
            val confirmIntent = if (wallet != null) {
                PendingIntent.getBroadcast(
                    context,
                    requestCode(id, 1),
                    CandidateActionReceiver.intent(context, CandidateActionReceiver.ACTION_CONFIRM, id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                reviewIntent(context, id)
            }
            val declineIntent = PendingIntent.getBroadcast(
                context,
                requestCode(id, 2),
                CandidateActionReceiver.intent(context, CandidateActionReceiver.ACTION_DECLINE, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val editIntent = PendingIntent.getActivity(
                context,
                requestCode(id, 3),
                editIntent(context, candidate, wallet),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_candidate)
                .setContentTitle(title)
                .setContentText(lines.first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(candidate.occurredAtMillis)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(reviewIntent(context, id))
                .addAction(0, context.getString(R.string.candidate_action_confirm), confirmIntent)
                .addAction(0, context.getString(R.string.candidate_action_decline), declineIntent)
                .addAction(0, context.getString(R.string.candidate_action_edit), editIntent)
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(notificationId(id), notification)
            }
        }

        fun postTransfer(
            base: Context,
            outSide: TransactionCandidate,
            inSide: TransactionCandidate,
            wallets: List<Wallet>
        ) {
            if (!canPost(base)) return
            val context = localized(base)
            val amount = outSide.amount ?: return
            val fromWallet = wallets.firstOrNull { it.id == outSide.suggestedWalletId } ?: return
            val toWallet = wallets.firstOrNull { it.id == inSide.suggestedWalletId } ?: return
            ensureChannel(context)

            val fromName = resolveOfficialBankName(fromWallet.providerKey, fromWallet.customName)
            val toName = resolveOfficialBankName(toWallet.providerKey, toWallet.customName)
            val title = context.getString(
                R.string.candidate_notify_transfer_title,
                CurrencyFormatter.formatRupiah(amount)
            )
            val fee = (outSide.amount ?: 0L) - (inSide.amount ?: 0L)
            val body = listOfNotNull(
                context.getString(R.string.candidate_notify_transfer_body, fromName, toName),
                fee.takeIf { it > 0L }?.let {
                    context.getString(R.string.candidate_notify_fee_line, CurrencyFormatter.formatRupiah(it))
                }
            ).joinToString("\n")

            val id = outSide.id
            val confirm = PendingIntent.getBroadcast(
                context,
                requestCode(id, 4),
                CandidateActionReceiver.transferIntent(
                    context, CandidateActionReceiver.ACTION_CONFIRM_TRANSFER, outSide.id, inSide.id
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val decline = PendingIntent.getBroadcast(
                context,
                requestCode(id, 5),
                CandidateActionReceiver.transferIntent(
                    context, CandidateActionReceiver.ACTION_DECLINE_TRANSFER, outSide.id, inSide.id
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_candidate)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(outSide.occurredAtMillis)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(reviewIntent(context, id))
                .addAction(0, context.getString(R.string.candidate_action_confirm), confirm)
                .addAction(0, context.getString(R.string.candidate_action_decline), decline)
                .addAction(0, context.getString(R.string.candidate_action_edit), reviewIntent(context, id))
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(notificationId(id), notification)
            }
        }

        fun postUntrackedTransfer(
            base: Context,
            tracked: TransactionCandidate,
            untracked: TransactionCandidate,
            wallets: List<Wallet>
        ) {
            if (!canPost(base)) return
            val context = localized(base)
            val amount = tracked.amount ?: return
            val wallet = walletForQuickConfirm(tracked, wallets) ?: return
            ensureChannel(context)

            val trackedName = resolveOfficialBankName(wallet.providerKey, wallet.customName)
            val untrackedName = NotificationSourceRegistry.byKey(untracked.sourceKey)?.displayName
                ?: untracked.sourceLabel
                ?: return
            val isOut = tracked.kind == CandidateKind.EXPENSE
            val formatted = CurrencyFormatter.formatRupiah(amount)
            val title = context.getString(
                if (isOut) R.string.candidate_notify_own_transfer_out_title else R.string.candidate_notify_own_transfer_in_title,
                formatted,
                untrackedName
            )
            val flow = context.getString(
                R.string.candidate_notify_body_flow,
                if (isOut) trackedName else untrackedName,
                if (isOut) untrackedName else trackedName
            )
            val fee = abs((tracked.amount ?: 0L) - (untracked.amount ?: 0L))
            val body = listOfNotNull(
                flow,
                fee.takeIf { it > 0L }?.let {
                    context.getString(R.string.candidate_notify_fee_line, CurrencyFormatter.formatRupiah(it))
                },
                context.getString(R.string.candidate_notify_no_wallet_yet, untrackedName)
            ).joinToString("\n")

            val id = tracked.id
            fun action(action: String, code: Int) = PendingIntent.getBroadcast(
                context,
                requestCode(id, code),
                CandidateActionReceiver.transferIntent(context, action, tracked.id, untracked.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_candidate)
                .setContentTitle(title)
                .setContentText(flow)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(tracked.occurredAtMillis)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(reviewIntent(context, id))
                .addAction(
                    0,
                    context.getString(R.string.candidate_action_record_transfer),
                    action(CandidateActionReceiver.ACTION_TRANSFER_TO_NEW_WALLET, 6)
                )
                .addAction(
                    0,
                    context.getString(if (isOut) R.string.candidate_action_as_expense else R.string.candidate_action_as_income),
                    action(CandidateActionReceiver.ACTION_CONFIRM_TRACKED_ONLY, 7)
                )
                .addAction(
                    0,
                    context.getString(R.string.candidate_action_decline),
                    action(CandidateActionReceiver.ACTION_DECLINE_TRANSFER, 8)
                )
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(notificationId(id), notification)
            }
        }

        /** The user's wallet at the institution [candidate]'s counterparty names. */
        fun ownWalletForCounterparty(
            candidate: TransactionCandidate,
            wallets: List<Wallet>,
            exclude: String?
        ): Wallet? {
            val source = CandidateReconciler.counterpartySource(candidate) ?: return null
            val keys = (source.walletProviderKeys + source.key).map { it.lowercase() }.toSet()
            return wallets
                .filter { it.id != exclude }
                .sortedBy { it.sortOrder }
                .firstOrNull { wallet ->
                    wallet.providerKey.lowercase() in keys ||
                        source.counterpartyAliases.any { alias ->
                            alias.length >= 3 && wallet.customName?.lowercase()?.contains(alias) == true
                        }
                }
        }

        fun postOwnWalletTransfer(
            base: Context,
            candidate: TransactionCandidate,
            trackedWallet: Wallet,
            otherWallet: Wallet
        ) {
            if (!canPost(base)) return
            val context = localized(base)
            val amount = candidate.amount ?: return
            ensureChannel(context)

            val isOut = candidate.kind == CandidateKind.EXPENSE
            val trackedName = resolveOfficialBankName(trackedWallet.providerKey, trackedWallet.customName)
            val otherName = resolveOfficialBankName(otherWallet.providerKey, otherWallet.customName)
            val title = context.getString(
                if (isOut) R.string.candidate_notify_own_transfer_out_title else R.string.candidate_notify_own_transfer_in_title,
                CurrencyFormatter.formatRupiah(amount),
                otherName
            )
            val flow = context.getString(
                R.string.candidate_notify_body_flow,
                if (isOut) trackedName else otherName,
                if (isOut) otherName else trackedName
            )

            val id = candidate.id
            val recordTransfer = PendingIntent.getBroadcast(
                context,
                requestCode(id, 9),
                CandidateActionReceiver.intent(context, CandidateActionReceiver.ACTION_TRANSFER_WITH_WALLET, id)
                    .putExtra(CandidateActionReceiver.EXTRA_FROM_WALLET, if (isOut) trackedWallet.id else otherWallet.id)
                    .putExtra(CandidateActionReceiver.EXTRA_TO_WALLET, if (isOut) otherWallet.id else trackedWallet.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val plain = PendingIntent.getBroadcast(
                context,
                requestCode(id, 1),
                CandidateActionReceiver.intent(context, CandidateActionReceiver.ACTION_CONFIRM, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val decline = PendingIntent.getBroadcast(
                context,
                requestCode(id, 2),
                CandidateActionReceiver.intent(context, CandidateActionReceiver.ACTION_DECLINE, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_candidate)
                .setContentTitle(title)
                .setContentText(flow)
                .setStyle(NotificationCompat.BigTextStyle().bigText(flow))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(candidate.occurredAtMillis)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(reviewIntent(context, id))
                .addAction(0, context.getString(R.string.candidate_action_record_transfer), recordTransfer)
                .addAction(
                    0,
                    context.getString(if (isOut) R.string.candidate_action_as_expense else R.string.candidate_action_as_income),
                    plain
                )
                .addAction(0, context.getString(R.string.candidate_action_decline), decline)
                .build()

            runCatching {
                NotificationManagerCompat.from(context).notify(notificationId(id), notification)
            }
        }

        fun cancel(context: Context, candidateId: Long) {
            NotificationManagerCompat.from(context).cancel(notificationId(candidateId))
        }

        private fun reviewIntent(context: Context, candidateId: Long): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode(candidateId, 0),
                TransactionCandidatesActivity.intent(context, candidateId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun editIntent(
            context: Context,
            candidate: TransactionCandidate,
            wallet: Wallet?
        ): Intent {
            val categoryId = CandidateLedgerMapper.suggestedCategoryId(candidate.kind, candidate.description)
            val type = if (candidate.kind == CandidateKind.EXPENSE) {
                TransactionType.EXPENSE
            } else {
                TransactionType.INCOME
            }
            return AddTransactionActivity.createIntent(
                context = context,
                initialTitle = candidate.description ?: candidate.sourceLabel.orEmpty(),
                initialAmount = candidate.amount ?: 0L,
                initialType = type,
                initialCategoryId = categoryId,
                initialCategoryName = context.getString(Category.getCategoryNameRes(categoryId)),
                initialNote = candidate.sourceLabel.orEmpty(),
                initialDateMillis = candidate.occurredAtMillis,
                initialWalletId = wallet?.id,
                candidateId = candidate.id
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        private fun requestCode(candidateId: Long, action: Int): Int =
            (candidateId % 100_000L).toInt() * 10 + action
    }
}
