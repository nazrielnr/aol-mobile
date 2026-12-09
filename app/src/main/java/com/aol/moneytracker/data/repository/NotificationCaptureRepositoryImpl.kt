package com.aol.moneytracker.data.repository

import com.aol.moneytracker.data.local.dao.CapturedNotificationDao
import com.aol.moneytracker.data.local.entity.CapturedNotificationEntity
import com.aol.moneytracker.domain.model.CapturedNotification
import com.aol.moneytracker.domain.repository.NotificationCaptureRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NotificationCaptureRepositoryImpl(
    private val dao: CapturedNotificationDao
) : NotificationCaptureRepository {

    override fun observeCaptured(limit: Int): Flow<List<CapturedNotification>> {
        return dao.observeRecent(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeCount(): Flow<Int> = dao.observeCount()

    override suspend fun capture(notification: CapturedNotification): Long {
        val id = dao.insertIgnore(CapturedNotificationEntity.fromDomain(notification))
        // Keep the local store small and time-bounded. Pruning runs on the IO
        // dispatcher used by the listener, never on the notification callback.
        dao.deleteOlderThan(System.currentTimeMillis() - RETENTION_MILLIS)
        dao.pruneToMaxRows(MAX_STORED)
        return id
    }

    override suspend fun getPendingParsing(limit: Int): List<CapturedNotification> {
        return dao.getPendingParsing(limit).map { it.toDomain() }
    }

    override suspend fun markParsed(notificationId: Long) {
        dao.setParseState(notificationId, CapturedNotificationEntity.PARSE_PARSED)
    }

    override suspend fun markIgnored(notificationId: Long) {
        dao.setParseState(notificationId, CapturedNotificationEntity.PARSE_IGNORED)
    }

    override suspend fun clearAll() {
        dao.deleteAll()
    }

    companion object {
        /** Raw notification content is kept for 30 days at most. */
        const val RETENTION_MILLIS = 30L * 24L * 60L * 60L * 1000L

        /** Hard cap so a chatty app cannot grow the store indefinitely. */
        const val MAX_STORED = 500
    }
}
