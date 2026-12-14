package com.aol.moneytracker.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Wallet
import com.aol.moneytracker.domain.notification.NotificationSourceRegistry
import com.aol.moneytracker.domain.repository.CandidateTransferRequest
import com.aol.moneytracker.presentation.screens.wallet.resolveOfficialBankName
import com.aol.moneytracker.domain.notification.parsing.CandidateLedgerMapper
import com.aol.moneytracker.domain.repository.CandidateConfirmationRequest
import com.aol.moneytracker.domain.repository.CandidateConfirmationResult
import com.aol.moneytracker.util.CurrencyFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles the Confirm and Decline buttons of [CandidateNotifier]'s notification.
 * Not exported: only this app's own PendingIntents can reach it.
 */
class CandidateActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val candidateId = intent.getLongExtra(EXTRA_CANDIDATE_ID, 0L)
        if (candidateId <= 0L) return
        val partnerId = intent.getLongExtra(EXTRA_PARTNER_ID, 0L)
        val app = context.applicationContext as? MoneyTrackerApp ?: return
        val strings = com.aol.moneytracker.util.LanguageManager.wrapContext(app)
        val action = intent.action ?: return

        CandidateNotifier.cancel(app, candidateId)
        val pending = goAsync()
        receiverScope.launch {
            try {
                when (action) {
                    ACTION_CONFIRM -> confirm(app, strings, candidateId)
                    ACTION_DECLINE -> app.transactionCandidateRepository.reject(candidateId)
                    ACTION_CONFIRM_TRANSFER -> confirmTransfer(app, strings, candidateId, partnerId)
                    ACTION_TRANSFER_TO_NEW_WALLET -> transferToNewWallet(app, strings, candidateId, partnerId)
                    ACTION_TRANSFER_WITH_WALLET -> transferWithWallet(
                        app,
                        strings,
                        candidateId,
                        intent.getStringExtra(EXTRA_FROM_WALLET),
                        intent.getStringExtra(EXTRA_TO_WALLET)
                    )
                    ACTION_CONFIRM_TRACKED_ONLY -> {
                        confirm(app, strings, candidateId)
                        app.transactionCandidateRepository.reject(partnerId)
                    }
                    ACTION_DECLINE_TRANSFER -> {
                        app.transactionCandidateRepository.reject(candidateId)
                        app.transactionCandidateRepository.reject(partnerId)
                    }
                }
            } catch (_: Exception) {
                // The candidate stays pending and can still be handled in the review queue.
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun confirm(app: MoneyTrackerApp, strings: Context, candidateId: Long) {
        val repository = app.transactionCandidateRepository
        val candidate = repository.getById(candidateId) ?: return
        val wallets = app.walletRepository.getWalletsWithBalance().map { it.wallet }
        val wallet = CandidateNotifier.walletForQuickConfirm(candidate, wallets) ?: return

        val categoryId = CandidateLedgerMapper.suggestedCategoryId(candidate.kind, candidate.description)
        val result = repository.confirm(
            CandidateConfirmationRequest(
                candidateId = candidateId,
                walletId = wallet.id,
                categoryId = categoryId,
                categoryName = strings.getString(Category.getCategoryNameRes(categoryId))
            )
        )
        if (result is CandidateConfirmationResult.Confirmed) {
            val amount = candidate.amount ?: return
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    strings.getString(R.string.candidate_notify_recorded, CurrencyFormatter.formatRupiah(amount)),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private suspend fun confirmTransfer(app: MoneyTrackerApp, strings: Context, outId: Long, inId: Long) {
        val repository = app.transactionCandidateRepository
        val outSide = repository.getById(outId) ?: return
        val inSide = repository.getById(inId) ?: return
        val fromWalletId = outSide.suggestedWalletId ?: return
        val toWalletId = inSide.suggestedWalletId ?: return
        val wallets = app.walletRepository.getWalletsWithBalance().map { it.wallet }
        val toWallet = wallets.firstOrNull { it.id == toWalletId } ?: return
        val toName = com.aol.moneytracker.presentation.screens.wallet.resolveOfficialBankName(
            toWallet.providerKey,
            toWallet.customName
        )
        val result = repository.confirmTransfer(
            com.aol.moneytracker.domain.repository.CandidateTransferRequest(
                outCandidateId = outId,
                inCandidateId = inId,
                fromWalletId = fromWalletId,
                toWalletId = toWalletId,
                title = strings.getString(R.string.transfer_to_title, toName),
                categoryName = strings.getString(R.string.wallet_action_transfer),
                feeTitle = strings.getString(R.string.candidate_fee_title),
                feeCategoryName = strings.getString(R.string.category_other)
            )
        )
        val amount = outSide.amount
        if (result is CandidateConfirmationResult.Confirmed && amount != null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    strings.getString(R.string.candidate_notify_recorded, CurrencyFormatter.formatRupiah(amount)),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    /**
     * The user's own account at [untrackedId]'s institution has no wallet yet:
     * create it (opening balance 0, the user can set it later) and record the
     * movement as a transfer between the two wallets.
     */
    private suspend fun transferToNewWallet(
        app: MoneyTrackerApp,
        strings: Context,
        trackedId: Long,
        untrackedId: Long
    ) {
        val repository = app.transactionCandidateRepository
        val tracked = repository.getById(trackedId) ?: return
        val untracked = repository.getById(untrackedId) ?: return
        val source = NotificationSourceRegistry.byKey(untracked.sourceKey) ?: return
        val wallets = app.walletRepository.getWalletsWithBalance().map { it.wallet }
        val trackedWallet = CandidateNotifier.walletForQuickConfirm(tracked, wallets) ?: return

        val providerKey = source.walletProviderKeys.firstOrNull() ?: source.key
        val providerKeys = source.walletProviderKeys + source.key
        val newWallet = wallets.firstOrNull { it.providerKey.lowercase() in providerKeys } ?: run {
            val now = System.currentTimeMillis()
            Wallet(
                id = "${providerKey}_$now",
                providerKey = providerKey,
                customName = source.displayName,
                openingBalance = 0L,
                sortOrder = (wallets.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                createdAt = now
            ).also { app.walletRepository.insertWallet(it) }
        }

        val isOut = tracked.kind == CandidateKind.EXPENSE
        val fromWallet = if (isOut) trackedWallet else newWallet
        val toWallet = if (isOut) newWallet else trackedWallet
        val toName = resolveOfficialBankName(toWallet.providerKey, toWallet.customName)
        val result = repository.confirmTransfer(
            CandidateTransferRequest(
                outCandidateId = if (isOut) tracked.id else untracked.id,
                inCandidateId = if (isOut) untracked.id else tracked.id,
                fromWalletId = fromWallet.id,
                toWalletId = toWallet.id,
                title = strings.getString(R.string.transfer_to_title, toName),
                categoryName = strings.getString(R.string.wallet_action_transfer),
                feeTitle = strings.getString(R.string.candidate_fee_title),
                feeCategoryName = strings.getString(R.string.category_other)
            )
        )
        val amount = tracked.amount
        if (result is CandidateConfirmationResult.Confirmed && amount != null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    strings.getString(R.string.candidate_notify_recorded, CurrencyFormatter.formatRupiah(amount)),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private suspend fun transferWithWallet(
        app: MoneyTrackerApp,
        strings: Context,
        candidateId: Long,
        fromWalletId: String?,
        toWalletId: String?
    ) {
        if (fromWalletId == null || toWalletId == null) return
        val candidate = app.transactionCandidateRepository.getById(candidateId) ?: return
        val toWallet = app.walletRepository.getWalletsWithBalance().map { it.wallet }
            .firstOrNull { it.id == toWalletId } ?: return
        val result = app.transactionCandidateRepository.confirmAsTransfer(
            candidateId = candidateId,
            fromWalletId = fromWalletId,
            toWalletId = toWalletId,
            title = strings.getString(
                R.string.transfer_to_title,
                resolveOfficialBankName(toWallet.providerKey, toWallet.customName)
            ),
            categoryName = strings.getString(R.string.wallet_action_transfer)
        )
        val amount = candidate.amount
        if (result is CandidateConfirmationResult.Confirmed && amount != null) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    strings.getString(R.string.candidate_notify_recorded, CurrencyFormatter.formatRupiah(amount)),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    companion object {
        const val ACTION_TRANSFER_WITH_WALLET = "com.aol.moneytracker.action.TRANSFER_WITH_WALLET"
        const val EXTRA_FROM_WALLET = "extra_from_wallet"
        const val EXTRA_TO_WALLET = "extra_to_wallet"
        const val ACTION_TRANSFER_TO_NEW_WALLET = "com.aol.moneytracker.action.TRANSFER_TO_NEW_WALLET"
        const val ACTION_CONFIRM_TRACKED_ONLY = "com.aol.moneytracker.action.CONFIRM_TRACKED_ONLY"
        const val ACTION_CONFIRM_TRANSFER = "com.aol.moneytracker.action.CONFIRM_TRANSFER"
        const val ACTION_DECLINE_TRANSFER = "com.aol.moneytracker.action.DECLINE_TRANSFER"
        private const val EXTRA_PARTNER_ID = "extra_partner_id"

        fun transferIntent(context: Context, action: String, outId: Long, inId: Long): Intent =
            intent(context, action, outId).putExtra(EXTRA_PARTNER_ID, inId)

        const val ACTION_CONFIRM = "com.aol.moneytracker.action.CONFIRM_CANDIDATE"
        const val ACTION_DECLINE = "com.aol.moneytracker.action.DECLINE_CANDIDATE"
        private const val EXTRA_CANDIDATE_ID = "extra_candidate_id"

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun intent(context: Context, action: String, candidateId: Long): Intent =
            Intent(context, CandidateActionReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_CANDIDATE_ID, candidateId)
    }
}
