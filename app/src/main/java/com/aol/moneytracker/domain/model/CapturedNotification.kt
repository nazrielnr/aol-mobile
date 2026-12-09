package com.aol.moneytracker.domain.model

/**
 * Raw notification captured from a supported banking / e-wallet application.
 *
 * This model is intentionally **separate** from [Transaction]. Phase 2 only
 * captures notification content so later phases can decide whether and how to
 * turn it into a ledger entry. Nothing here may change wallet balances or the
 * transaction table.
 *
 * Only a minimal set of human-readable fields is stored. Full notification
 * extras, icons, and action payloads are deliberately discarded.
 */
data class CapturedNotification(
    val id: Long = 0L,
    val packageName: String,
    /** Stable key of the matching entry in `NotificationSourceRegistry`, if any. */
    val sourceKey: String? = null,
    /** Friendly app name resolved from the allowlist (never guessed from content). */
    val appLabel: String? = null,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null,
    /** Android `Notification.category` (for example `msg` or `promo`). */
    val notificationCategory: String? = null,
    val channelId: String? = null,
    val postedAtMillis: Long,
    val capturedAtMillis: Long,
    /**
     * Stable digest used to ignore exact duplicate callbacks. See
     * `NotificationContentExtractor.buildContentSignature`.
     */
    val contentSignature: String
)
