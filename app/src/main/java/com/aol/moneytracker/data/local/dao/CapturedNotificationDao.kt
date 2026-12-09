package com.aol.moneytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aol.moneytracker.data.local.entity.CapturedNotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CapturedNotificationDao {

    @Query(
        "SELECT * FROM captured_notifications " +
            "ORDER BY postedAtMillis DESC, id DESC LIMIT :limit"
    )
    fun observeRecent(limit: Int): Flow<List<CapturedNotificationEntity>>

    @Query("SELECT COUNT(*) FROM captured_notifications")
    fun observeCount(): Flow<Int>

    /**
     * Raw notifications that have not been through the parser yet. This includes
     * notifications captured in Phase 2 before parsing existed.
     */
    @Query(
        "SELECT * FROM captured_notifications WHERE parseState = 'PENDING' " +
            "ORDER BY postedAtMillis ASC LIMIT :limit"
    )
    suspend fun getPendingParsing(limit: Int): List<CapturedNotificationEntity>

    @Query("UPDATE captured_notifications SET parseState = :state WHERE id = :id")
    suspend fun setParseState(id: Long, state: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(notification: CapturedNotificationEntity): Long

    @Query("DELETE FROM captured_notifications")
    suspend fun deleteAll()

    @Query("DELETE FROM captured_notifications WHERE postedAtMillis < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query(
        "DELETE FROM captured_notifications WHERE id NOT IN " +
            "(SELECT id FROM captured_notifications " +
            "ORDER BY postedAtMillis DESC, id DESC LIMIT :maxRows)"
    )
    suspend fun pruneToMaxRows(maxRows: Int)
}
