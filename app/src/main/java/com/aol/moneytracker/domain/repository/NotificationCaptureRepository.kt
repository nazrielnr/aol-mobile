package com.aol.moneytracker.domain.repository

import com.aol.moneytracker.domain.model.CapturedNotification
import kotlinx.coroutines.flow.Flow

/**
 * Read/write access to locally captured notifications.
 *
 * Capture is intentionally independent from [TransactionRepository]: Phase 2
 * never creates ledger rows from notifications.
 */
interface NotificationCaptureRepository {

    fun observeCaptured(limit: Int = 200): Flow<List<CapturedNotification>>

    fun observeCount(): Flow<Int>

    /**
     * Stores a captured notification. Exact duplicates (same content signature)
     * are ignored and return `-1`.
     */
    suspend fun capture(notification: CapturedNotification): Long

    /**
     * Raw notifications that still need parsing, oldest first. Used to backfill
     * notifications captured before Phase 3 shipped.
     */
    suspend fun getPendingParsing(limit: Int = 100): List<CapturedNotification>

    suspend fun markParsed(notificationId: Long)

    suspend fun markIgnored(notificationId: Long)

    suspend fun clearAll()
}
