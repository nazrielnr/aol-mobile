package com.aol.moneytracker.domain.notification

import com.aol.moneytracker.domain.model.CandidateKind
import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.model.Wallet
import com.aol.moneytracker.domain.notification.parsing.CandidateReconciler
import com.aol.moneytracker.domain.notification.parsing.NotificationParseResult
import com.aol.moneytracker.domain.notification.parsing.NotificationParserRegistry
import com.aol.moneytracker.domain.notification.parsing.TransactionCandidateFactory
import com.aol.moneytracker.domain.repository.NotificationCaptureRepository
import com.aol.moneytracker.domain.repository.TransactionCandidateRepository
import com.aol.moneytracker.domain.repository.WalletRepository
import java.util.Locale

sealed interface NotificationIngestResult {
    data class CandidateCreated(val candidateId: Long) : NotificationIngestResult
    data object DuplicateCapture : NotificationIngestResult
    data object Ignored : NotificationIngestResult
}

/**
 * Told when a candidate becomes worth asking the user about, or stops being so
 * (it turned out to be a duplicate or one leg of an own-account transfer).
 */
interface CandidateEventListener {
    fun onCandidateCreated(candidateId: Long)
    fun onCandidateWithdrawn(candidateId: Long)

    /** Money moved between two of the user's wallets: ask once, as a transfer. */
    fun onTransferPaired(outCandidateId: Long, inCandidateId: Long)

    /**
     * Money moved between the user's own accounts, but only [trackedCandidateId]'s
     * account has a wallet. Ask whether to record it as a transfer (creating the
     * missing wallet) or as a plain expense/income.
     */
    fun onUntrackedTransferPaired(trackedCandidateId: Long, untrackedCandidateId: Long)
}

/**
 * Application-level pipeline that stores a captured notification and derives a
 * reviewable candidate from it.
 *
 * The notification listener only calls [ingest]; parsing, wallet suggestion and
 * candidate storage stay outside the service and never touch the ledger.
 */
class NotificationIngestUseCase(
    private val captureRepository: NotificationCaptureRepository,
    private val candidateRepository: TransactionCandidateRepository,
    private val walletRepository: WalletRepository,
    private val eventListener: CandidateEventListener? = null,
    private val clock: () -> Long = System::currentTimeMillis
) {

    suspend fun ingest(notification: CapturedNotification): NotificationIngestResult {
        val captureId = captureRepository.capture(notification)
        if (captureId <= 0L) return NotificationIngestResult.DuplicateCapture
        return parseAndStore(notification, captureId, cachedWallets = null, live = true)
    }

    /**
     * Parses notifications captured before Phase 3 existed (or those whose
     * parsing previously failed). Returns how many rows were processed.
     */
    suspend fun processBacklog(limit: Int = 100): Int {
        val pending = captureRepository.getPendingParsing(limit)
        if (pending.isEmpty()) return 0

        val wallets = walletRepository.getWalletsWithBalance().map { it.wallet }
        var processed = 0
        pending.forEach { captured ->
            parseAndStore(captured, captured.id, cachedWallets = wallets, live = false)
            processed++
        }
        return processed
    }

    private suspend fun parseAndStore(
        notification: CapturedNotification,
        captureId: Long,
        cachedWallets: List<Wallet>?,
        live: Boolean
    ): NotificationIngestResult {
        val parsed = NotificationParserRegistry.parse(notification)
        val now = clock()

        return when (parsed) {
            is NotificationParseResult.Parsed -> {
                val wallets = cachedWallets ?: loadWallets()
                val candidate = TransactionCandidateFactory.fromParsed(
                    notification = notification,
                    capturedNotificationId = captureId,
                    parsed = parsed,
                    suggestedWalletId = resolveSuggestedWallet(notification.sourceKey, wallets),
                    createdAtMillis = now
                )
                val candidateId = candidateRepository.insert(candidate)
                captureRepository.markParsed(captureId)
                if (candidateId > 0L) {
                    reconcile(candidate.copy(id = candidateId), live)
                }
                NotificationIngestResult.CandidateCreated(candidateId)
            }

            is NotificationParseResult.Unparsed -> {
                val candidate = TransactionCandidateFactory.fromUnparsed(
                    notification = notification,
                    capturedNotificationId = captureId,
                    unparsed = parsed,
                    createdAtMillis = now
                )
                val candidateId = candidateRepository.insert(candidate)
                captureRepository.markParsed(captureId)
                NotificationIngestResult.CandidateCreated(candidateId)
            }

            is NotificationParseResult.Ignored -> {
                captureRepository.markIgnored(captureId)
                NotificationIngestResult.Ignored
            }
        }
    }

    /**
     * Folds duplicates and own-account transfers together before the user is
     * asked about them. Only touches pending candidates.
     */
    private suspend fun reconcile(
        candidate: com.aol.moneytracker.domain.model.TransactionCandidate,
        live: Boolean
    ) {
        // Backlog rows are only folded together; the user is not pinged for old events.
        val listener = eventListener?.takeIf { live }
        val amount = candidate.amount
        if (amount == null || amount <= 0L) {
            return
        }
        val recent = candidateRepository.findRecentPendingInAmountRange(
            minAmount = amount - CandidateReconciler.MAX_TRANSFER_FEE,
            maxAmount = amount + CandidateReconciler.MAX_TRANSFER_FEE,
            sinceMillis = candidate.occurredAtMillis - CandidateReconciler.CROSS_SOURCE_WINDOW_MILLIS,
            excludeId = candidate.id
        )
        when (val decision = CandidateReconciler.reconcile(candidate, recent)) {
            CandidateReconciler.Decision.Independent -> {
                listener?.onCandidateCreated(candidate.id)
            }

            is CandidateReconciler.Decision.DuplicateOf -> {
                candidateRepository.reject(candidate.id)
                decision.existingKind?.let { kind ->
                    candidateRepository.updateKind(decision.existingId, kind)
                    if (kind == CandidateKind.TRANSFER) {
                        listener?.onCandidateWithdrawn(decision.existingId)
                    }
                }
            }

            is CandidateReconciler.Decision.InternalTransfer -> {
                val counterpart = candidateRepository.getById(decision.counterpartId) ?: return
                handleOwnTransfer(candidate, counterpart, listener)
            }
        }
    }

    /**
     * Two notifications describe one money movement between the user's own
     * accounts. What to ask depends on which side is tracked as a wallet:
     * - both: one transfer between the two wallets;
     * - one: the user decides: a transfer (the missing wallet gets created) or a
     *   plain expense/income on the tracked wallet;
     * - neither: nothing to record.
     */
    private suspend fun handleOwnTransfer(
        newCandidate: com.aol.moneytracker.domain.model.TransactionCandidate,
        counterpart: com.aol.moneytracker.domain.model.TransactionCandidate,
        listener: CandidateEventListener?
    ) {
        val newOut = CandidateReconciler.isOutflowSide(newCandidate.kind, counterpart.kind)
        val outSide = if (newOut) newCandidate else counterpart
        val inSide = if (newOut) counterpart else newCandidate
        val outWallet = outSide.suggestedWalletId
        val inWallet = inSide.suggestedWalletId

        when {
            outWallet != null && inWallet != null && outWallet != inWallet -> {
                candidateRepository.updateKind(outSide.id, CandidateKind.TRANSFER)
                candidateRepository.updateKind(inSide.id, CandidateKind.TRANSFER)
                listener?.onCandidateWithdrawn(counterpart.id)
                listener?.onTransferPaired(outSide.id, inSide.id)
            }

            outWallet != null && inWallet == null -> {
                candidateRepository.updateKind(outSide.id, CandidateKind.EXPENSE)
                candidateRepository.updateKind(inSide.id, CandidateKind.TRANSFER)
                listener?.onCandidateWithdrawn(inSide.id)
                listener?.onUntrackedTransferPaired(outSide.id, inSide.id)
            }

            inWallet != null && outWallet == null -> {
                candidateRepository.updateKind(inSide.id, CandidateKind.INCOME)
                candidateRepository.updateKind(outSide.id, CandidateKind.TRANSFER)
                listener?.onCandidateWithdrawn(outSide.id)
                listener?.onUntrackedTransferPaired(inSide.id, outSide.id)
            }

            else -> {
                candidateRepository.updateKind(outSide.id, CandidateKind.TRANSFER)
                candidateRepository.updateKind(inSide.id, CandidateKind.TRANSFER)
                listener?.onCandidateWithdrawn(counterpart.id)
            }
        }
    }

    private suspend fun loadWallets(): List<Wallet> {
        return walletRepository.getWalletsWithBalance().map { it.wallet }
    }

    private fun resolveSuggestedWallet(sourceKey: String?, wallets: List<Wallet>): String? {
        val key = sourceKey?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
        val source = NotificationSourceRegistry.byKey(key)
        val providerKeys = (source?.walletProviderKeys.orEmpty() + key)
            .map { it.lowercase(Locale.ROOT) }
            .toSet()
        wallets.firstOrNull {
            it.providerKey.lowercase(Locale.ROOT) in providerKeys || it.id.lowercase(Locale.ROOT) in providerKeys
        }?.let { return it.id }

        // Custom wallets ("Krom", "Tabungan Jago") match by name.
        val names = (source?.counterpartyAliases.orEmpty() + key)
            .filter { it.length >= 3 }
            .map { it.lowercase(Locale.ROOT) }
        return wallets.firstOrNull { wallet ->
            val name = wallet.customName?.lowercase(Locale.ROOT).orEmpty()
            name.isNotBlank() && names.any { alias -> name.contains(alias) }
        }?.id
    }
}
