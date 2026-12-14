package com.aol.moneytracker.domain.notification

/**
 * A supported banking / e-wallet application.
 *
 * Packages are matched exactly (case-insensitively) and never by display name,
 * so a third-party app cannot be captured just because it calls itself "BCA".
 *
 * [walletProviderKeys] are the wallet `providerKey` slugs (see `FinLogoMapping`)
 * that belong to this source, used to suggest the wallet a candidate hits.
 * [counterpartyAliases] are names other apps use for this institution in a
 * transfer ("DOMPET ANAK BANGSA" is GoPay's legal entity, "KROM" a bank).
 */
data class NotificationSource(
    val key: String,
    val displayName: String,
    val packageNames: Set<String>,
    val kind: SourceKind = SourceKind.BANK,
    val walletProviderKeys: Set<String> = setOf(key),
    val counterpartyAliases: Set<String> = emptySet(),
    /**
     * Apps that notify about the same payment as this one: paying a Shopee
     * order with ShopeePay notifies both Shopee and ShopeePay. Same amount and
     * direction from these within a short window is one event, not two.
     */
    val sameEventSourceKeys: Set<String> = emptySet()
)

enum class SourceKind {
    BANK,
    EWALLET,
    SHOPPING,
    PAYMENT_APP
}
