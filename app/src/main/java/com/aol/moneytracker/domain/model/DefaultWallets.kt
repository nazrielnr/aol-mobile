package com.aol.moneytracker.domain.model

/**
 * Default wallets used when a database is first created and when migrating an
 * existing database that previously kept wallets only in memory.
 *
 * New wallets start at zero. Existing wallet balances are preserved by database
 * migrations and are never rewritten when this onboarding configuration changes.
 */
object DefaultWallets {

    data class Spec(
        val id: String,
        val providerKey: String,
        val customType: String,
        val openingBalance: Long,
        val sortOrder: Int
    )

    val all: List<Spec> = listOf(
        Spec(
            id = "bca",
            providerKey = "bca",
            customType = "Rekening Utama",
            openingBalance = 0L,
            sortOrder = 0
        ),
        Spec(
            id = "mandiri",
            providerKey = "mandiri",
            customType = "Tabungan",
            openingBalance = 0L,
            sortOrder = 1
        ),
        Spec(
            id = "gopay",
            providerKey = "gopay",
            customType = "Kebutuhan Harian",
            openingBalance = 0L,
            sortOrder = 2
        ),
        Spec(
            id = "cash",
            providerKey = "cash",
            customType = "Pegangan Harian",
            openingBalance = 0L,
            sortOrder = 3
        )
    )

    /** Legacy in-memory balances kept only so upgrades preserve what users saw before Room wallets. */
    fun legacyDisplayedBalance(walletId: String): Long? = when (walletId) {
        "bca" -> 14_500_000L
        "mandiri" -> 8_250_000L
        "gopay" -> 1_450_000L
        "cash" -> 650_000L
        else -> null
    }

    fun toWallet(spec: Spec): Wallet = Wallet(
        id = spec.id,
        providerKey = spec.providerKey,
        customType = spec.customType,
        openingBalance = spec.openingBalance,
        sortOrder = spec.sortOrder
    )
}
