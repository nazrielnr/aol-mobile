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
        // Packages marked "verified" were read from a real device with
        // `pm list packages`; the rest follow the Play Store ids known at the
        // time of writing and should be re-checked when an app is renamed.
        NotificationSource(
            key = "bca",
            displayName = "Bank BCA",
            packageNames = setOf(
                "com.bca", // BCA mobile (older app, still in use)
                "com.bca.mybca.omni.android" // myBCA (newer app)
            ),
            counterpartyAliases = setOf("bca", "bank central asia")
        ),
        NotificationSource(
            key = "blu",
            displayName = "blu by BCA Digital",
            packageNames = setOf(
                "com.bcadigital.blu" // verified
            ),
            walletProviderKeys = setOf("blu-bca", "blu"),
            counterpartyAliases = setOf("blu", "bca digital")
        ),
        NotificationSource(
            key = "mandiri",
            displayName = "Bank Mandiri",
            packageNames = setOf(
                "id.bmri.livin", // Livin' by Mandiri
                "com.bankmandiri.mandirionline" // Mandiri Online (retired predecessor)
            ),
            counterpartyAliases = setOf("mandiri")
        ),
        NotificationSource(
            key = "bri",
            displayName = "Bank BRI",
            packageNames = setOf(
                "id.co.bri.brimo" // BRImo
            ),
            counterpartyAliases = setOf("bri", "bank rakyat indonesia")
        ),
        NotificationSource(
            key = "bni",
            displayName = "Bank BNI",
            packageNames = setOf(
                "id.bni.wondr", // wondr by BNI (newer app), verified on device
                "src.com.bni" // BNI Mobile Banking (older app)
            ),
            counterpartyAliases = setOf("bni", "bank negara indonesia")
        ),
        NotificationSource(
            key = "bsi",
            displayName = "Bank BSI",
            packageNames = setOf(
                "com.bsm.activity2", // BSI Mobile
                "id.co.bsi.mobile"
            ),
            counterpartyAliases = setOf("bsi", "bank syariah indonesia")
        ),
        NotificationSource(
            key = "cimb",
            displayName = "CIMB Niaga",
            packageNames = setOf(
                "id.co.cimbniaga.mobile",
                "id.co.cimbniaga.mobile.android"
            ),
            walletProviderKeys = setOf("cimb-niaga", "cimb"),
            counterpartyAliases = setOf("cimb niaga", "cimb")
        ),
        NotificationSource(
            key = "permata",
            displayName = "Bank Permata",
            packageNames = setOf(
                "id.co.permatabank.mobile",
                "net.myinfosys.permatamobilex"
            ),
            counterpartyAliases = setOf("permata")
        ),
        NotificationSource(
            key = "jago",
            displayName = "Bank Jago",
            packageNames = setOf(
                "com.jago.digitalbanking" // verified (com.jago.digitalBanking)
            ),
            counterpartyAliases = setOf("jago", "tabungan by jago")
        ),
        NotificationSource(
            key = "seabank",
            displayName = "SeaBank",
            packageNames = setOf(
                "id.co.bankbkemobile.digitalbank", // verified
                "id.co.seabank"
            ),
            counterpartyAliases = setOf("seabank", "bank seabank")
        ),
        NotificationSource(
            key = "krom",
            displayName = "Krom Bank",
            packageNames = setOf(
                "com.krom.android" // verified
            ),
            counterpartyAliases = setOf("krom")
        ),
        NotificationSource(
            key = "jenius",
            displayName = "Jenius",
            packageNames = setOf(
                "id.co.btpn.jenius",
                "com.btpn.digital",
                "com.btpn.dc"
            ),
            counterpartyAliases = setOf("jenius", "btpn", "smbc indonesia")
        ),
        NotificationSource(
            key = "bnc",
            displayName = "Neo Bank",
            packageNames = setOf(
                "com.bnc.finance"
            ),
            counterpartyAliases = setOf("neo bank", "neobank", "bank neo commerce")
        ),
        NotificationSource(
            key = "allo",
            displayName = "Allo Bank",
            packageNames = setOf(
                "com.allo.bank",
                "id.co.allobank.android"
            ),
            counterpartyAliases = setOf("allo bank")
        ),
        NotificationSource(
            key = "gopay",
            displayName = "GoPay",
            packageNames = setOf(
                "com.gojek.gopay", // verified
                "com.gojek.app"
            ),
            kind = SourceKind.EWALLET,
            counterpartyAliases = setOf("gopay", "dompet anak bangsa", "gojek")
        ),
        NotificationSource(
            key = "ovo",
            displayName = "OVO",
            packageNames = setOf(
                "id.co.ovo.app",
                "ovo.id"
            ),
            kind = SourceKind.EWALLET,
            counterpartyAliases = setOf("ovo", "visionet")
        ),
        NotificationSource(
            key = "dana",
            displayName = "DANA",
            packageNames = setOf(
                "id.dana"
            ),
            kind = SourceKind.EWALLET,
            counterpartyAliases = setOf("dana", "espay debit indonesia")
        ),
        NotificationSource(
            key = "shopeepay",
            displayName = "ShopeePay",
            packageNames = setOf(
                "com.shopeepay.id" // the standalone ShopeePay app
            ),
            kind = SourceKind.EWALLET,
            walletProviderKeys = setOf("shopee-pay", "shopeepay"),
            counterpartyAliases = setOf("shopeepay", "airpay"),
            sameEventSourceKeys = setOf("shopee")
        ),
        NotificationSource(
            key = "shopee",
            displayName = "Shopee",
            packageNames = setOf(
                "com.shopee.id" // verified: the Shopee shopping app
            ),
            kind = SourceKind.SHOPPING,
            // An order can be paid with any method, so no wallet is assumed.
            walletProviderKeys = emptySet(),
            counterpartyAliases = setOf("shopee"),
            sameEventSourceKeys = setOf("shopeepay")
        ),
        NotificationSource(
            key = "linkaja",
            displayName = "LinkAja",
            packageNames = setOf(
                "com.telkom.mwallet",
                "com.linkaja.app"
            ),
            kind = SourceKind.EWALLET,
            counterpartyAliases = setOf("linkaja", "fintek karya nusantara")
        ),
        NotificationSource(
            key = "astrapay",
            displayName = "AstraPay",
            packageNames = setOf(
                "id.co.astrapay",
                "com.astrapay"
            ),
            kind = SourceKind.EWALLET,
            walletProviderKeys = setOf("astra-pay", "astrapay"),
            counterpartyAliases = setOf("astrapay")
        ),
        NotificationSource(
            key = "flip",
            displayName = "Flip",
            packageNames = setOf(
                "id.flip"
            ),
            kind = SourceKind.PAYMENT_APP,
            counterpartyAliases = setOf("flip", "fliptech")
        )
    )

    /** Returns the allowlist entry for [packageName], or `null` when unsupported. */
    fun find(packageName: String?): NotificationSource? {
        val normalized = packageName?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (normalized.isEmpty()) return null
        return PACKAGE_MAP[normalized]
    }

    fun isSupported(packageName: String?): Boolean = find(packageName) != null

    fun byKey(key: String?): NotificationSource? {
        val normalized = key?.trim()?.lowercase(Locale.ROOT) ?: return null
        return all.firstOrNull { it.key == normalized }
    }

    /** Every package currently allowlisted, useful for diagnostics and tests. */
    fun supportedPackages(): Set<String> = PACKAGE_MAP.keys
}
