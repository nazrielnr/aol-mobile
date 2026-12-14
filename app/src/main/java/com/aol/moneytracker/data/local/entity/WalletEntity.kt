package com.aol.moneytracker.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.aol.moneytracker.domain.model.Wallet

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey
    val id: String,
    val providerKey: String,
    val customName: String? = null,
    val customType: String? = null,
    val customAccountNumber: String? = null,
    val openingBalance: Long = 0L,
    val showCategoryOnCard: Boolean = true,
    val showAccountNumberOnCard: Boolean = true,
    val isBalanceHidden: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    val cardDesign: String? = null
) {
    fun toDomain(): Wallet = Wallet(
        id = id,
        providerKey = providerKey,
        customName = customName,
        customType = customType,
        customAccountNumber = customAccountNumber,
        openingBalance = openingBalance,
        showCategoryOnCard = showCategoryOnCard,
        showAccountNumberOnCard = showAccountNumberOnCard,
        isBalanceHidden = isBalanceHidden,
        sortOrder = sortOrder,
        createdAt = createdAt,
        cardDesign = cardDesign
    )

    companion object {
        fun fromDomain(domain: Wallet): WalletEntity = WalletEntity(
            id = domain.id,
            providerKey = domain.providerKey,
            customName = domain.customName,
            customType = domain.customType,
            customAccountNumber = domain.customAccountNumber,
            openingBalance = domain.openingBalance,
            showCategoryOnCard = domain.showCategoryOnCard,
            showAccountNumberOnCard = domain.showAccountNumberOnCard,
            isBalanceHidden = domain.isBalanceHidden,
            sortOrder = domain.sortOrder,
            createdAt = domain.createdAt,
            cardDesign = domain.cardDesign
        )
    }
}
