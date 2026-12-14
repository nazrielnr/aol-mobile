package com.aol.moneytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aol.moneytracker.data.local.entity.SubscriptionEntity
import com.aol.moneytracker.data.local.entity.SubscriptionPaymentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(subscription: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM subscription_payments")
    fun observePayments(): Flow<List<SubscriptionPaymentEntity>>

    @Insert
    suspend fun addPayment(payment: SubscriptionPaymentEntity)
}
