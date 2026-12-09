package com.aol.moneytracker.domain.notification

/**
 * A supported banking / e-wallet application.
 *
 * Packages are matched exactly (case-insensitively) and never by display name,
 * so a third-party app cannot be captured just because it calls itself "BCA".
 */
data class NotificationSource(
    val key: String,
    val displayName: String,
    val packageNames: Set<String>
)
