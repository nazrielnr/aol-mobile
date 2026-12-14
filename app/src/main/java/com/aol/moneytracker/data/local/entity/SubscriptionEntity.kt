package com.aol.moneytracker.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.aol.moneytracker.domain.model.BillingCycle
import com.aol.moneytracker.domain.model.Subscription
import java.time.LocalDate

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val amount: Long,
    val cycle: String,
    val firstDueDay: Long,
    val walletId: String?,
    val createdAt: Long
) {
    fun toDomain() = Subscription(
        id = id,
        name = name,
        amount = amount,
        cycle = BillingCycle.entries.firstOrNull { it.name == cycle } ?: BillingCycle.MONTHLY,
        firstDue = LocalDate.ofEpochDay(firstDueDay),
        walletId = walletId,
        createdAt = createdAt
    )
}

fun Subscription.toEntity() = SubscriptionEntity(
    id = id,
    name = name,
    amount = amount,
    cycle = cycle.name,
    firstDueDay = firstDue.toEpochDay(),
    walletId = walletId,
    createdAt = createdAt
)

/**
 * Ties a transaction to the subscription it paid. Kept apart from the transaction, so editing one
 * cannot drop the tie. A row whose transaction has been deleted simply matches nothing.
 */
@Entity(tableName = "subscription_payments")
data class SubscriptionPaymentEntity(
    @PrimaryKey val transactionId: Long,
    val subscriptionId: String
)
