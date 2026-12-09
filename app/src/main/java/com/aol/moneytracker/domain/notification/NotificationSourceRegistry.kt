package com.aol.moneytracker.domain.notification

import java.util.Locale

/**
 * Package allowlist for notification capture.
 *
 * Only notifications posted by one of these packages are stored. Package names
 * are used instead of display names so look-alike apps cannot be captured.
 *
 * The list is intentionally data-only and easy to extend: add a new
 * [NotificationSource] entry (or another package to an existing one) and the
 * listener, database, and onboarding UI pick it up automatically.
 *
 * NOTE: package identifiers can change between app releases. Verify each entry
 * against the target app's Play Store / package metadata before shipping.
 */
object NotificationSourceRegistry {

    private val PACKAGE_MAP: Map<String, NotificationSource> by lazy {
        all
            .flatMap { source -> source.packageNames.map { it.trim().lowercase(Locale.ROOT) to source } }
            .toMap()
    }

    val all: List<NotificationSource> = listOf(
        NotificationSource(
            key = "bca",
            displayName = "Bank BCA",
            packageNames = setOf(
                "com.bca",
                "com.bca.mybca"
            )
        ),
        NotificationSource(
            key = "mandiri",
            displayName = "Bank Mandiri",
            packageNames = setOf(
                "id.bmri.livin",
                "com.bankmandiri.mandiri"
            )
        ),
        NotificationSource(
            key = "bri",
            displayName = "Bank BRI",
            packageNames = setOf(
                "id.co.bri.brimo"
            )
        ),
        NotificationSource(
            key = "bni",
            displayName = "Bank BNI",
            packageNames = setOf(
                "id.co.bni.mobilebanking"
            )
        ),
        NotificationSource(
            key = "bsi",
            displayName = "Bank BSI",
            packageNames = setOf(
                "id.co.bsi.mobile"
            )
        ),
        NotificationSource(
            key = "cimb",
            displayName = "CIMB Niaga",
            packageNames = setOf(
                "id.co.cimbniaga.mobile"
            )
        ),
        NotificationSource(
            key = "permata",
            displayName = "Bank Permata",
            packageNames = setOf(
                "id.co.permatabank.mobile"
            )
        ),
        NotificationSource(
            key = "jago",
            displayName = "Bank Jago",
            packageNames = setOf(
                "com.jago.digitalbanking"
            )
        ),
        NotificationSource(
            key = "seabank",
            displayName = "SeaBank",
            packageNames = setOf(
                "id.co.seabank"
            )
        ),
        NotificationSource(
            key = "gopay",
            displayName = "GoPay",
            packageNames = setOf(
                "com.gojek.gopay",
                "com.gojek.app"
            )
        ),
        NotificationSource(
            key = "ovo",
            displayName = "OVO",
            packageNames = setOf(
                "id.co.ovo.app",
                "ovo.id"
            )
        ),
        NotificationSource(
            key = "dana",
            displayName = "DANA",
            packageNames = setOf(
                "id.dana"
            )
        ),
        NotificationSource(
            key = "shopeepay",
            displayName = "ShopeePay",
            packageNames = setOf(
                "com.shopeepay.android"
            )
        ),
        NotificationSource(
            key = "linkaja",
            displayName = "LinkAja",
            packageNames = setOf(
                "com.linkaja.app"
            )
        ),
        NotificationSource(
            key = "astrapay",
            displayName = "AstraPay",
            packageNames = setOf(
                "id.co.astrapay"
            )
        ),
        NotificationSource(
            key = "jenius",
            displayName = "Jenius",
            packageNames = setOf(
                "id.co.btpn.jenius",
                "com.btpn.digital"
            )
        ),
        NotificationSource(
            key = "flip",
            displayName = "Flip",
            packageNames = setOf(
                "id.flip"
            )
        )
    )

    /** Returns the allowlist entry for [packageName], or `null` when unsupported. */
    fun find(packageName: String?): NotificationSource? {
        val normalized = packageName?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (normalized.isEmpty()) return null
        return PACKAGE_MAP[normalized]
    }

    fun isSupported(packageName: String?): Boolean = find(packageName) != null

    /** Every package currently allowlisted, useful for diagnostics and tests. */
    fun supportedPackages(): Set<String> = PACKAGE_MAP.keys
}
