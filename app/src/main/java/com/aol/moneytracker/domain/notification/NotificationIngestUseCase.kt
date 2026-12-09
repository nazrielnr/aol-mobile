package com.aol.moneytracker.domain.notification

import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.model.Wallet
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
 * Application-level pipeline that stores a captured notification and derives a
 * reviewable candidate from it.
 *
 * The notification listener only calls [ingest]; parsing, wallet suggestion and
 * candidate storage stay outside the service and never touch the ledger.
 */
class NotificationIngestUseCase(
    private val captureRepository: NotificationCaptureRepository,
    private val candidateRepository: TransactionCandidateRepository,
    private val walletRepository: WalletRepository
) {

    suspend fun ingest(notification: CapturedNotification): NotificationIngestResult {
        val captureId = captureRepository.capture(notification)
        if (captureId <= 0L) return NotificationIngestResult.DuplicateCapture
        return parseAndStore(notification, captureId, cachedWallets = null)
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
            parseAndStore(captured, captured.id, cachedWallets = wallets)
            processed++
        }
        return processed
    }

    private suspend fun parseAndStore(
        notification: CapturedNotification,
        captureId: Long,
        cachedWallets: List<Wallet>?
    ): NotificationIngestResult {
        val parsed = NotificationParserRegistry.parse(notification)
        val now = System.currentTimeMillis()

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

    private suspend fun loadWallets(): List<Wallet> {
        return walletRepository.getWalletsWithBalance().map { it.wallet }
    }

    private fun resolveSuggestedWallet(sourceKey: String?, wallets: List<Wallet>): String? {
        val key = sourceKey?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
        return wallets.firstOrNull {
            it.providerKey.lowercase(Locale.ROOT) == key || it.id.lowercase(Locale.ROOT) == key
        }?.id
    }
}
