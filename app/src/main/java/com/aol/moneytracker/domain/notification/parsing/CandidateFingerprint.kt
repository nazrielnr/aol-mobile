package com.aol.moneytracker.domain.notification.parsing

import com.aol.moneytracker.domain.model.CandidateKind
import java.security.MessageDigest
import java.util.Locale

/**
 * Builds the digest used to stop the same notification from producing multiple
 * candidates, including when a bank reposts an updated version.
 *
 * Rules:
 * - when the notification exposes a transaction reference, the reference is the
 *   identity, so reposts with a different timestamp still collapse;
 * - without a reference, the exact event time is part of the identity. A
 *   five-minute bucket used to stand in for it, but it merged two real
 *   payments of the same amount to the same person a few minutes apart (the
 *   second one was silently dropped). Reposts with a shifted time are folded
 *   by `CandidateReconciler` instead, which sees the pending original.
 *
 * The digest never contains raw notification text; only a normalised merchant
 * token is included in the hashed material.
 */
object CandidateFingerprint {

    fun compute(
        sourceKey: String?,
        kind: CandidateKind,
        amount: Long?,
        description: String?,
        reference: String?,
        occurredAtMillis: Long
    ): String {
        val normalizedReference = reference?.trim()?.lowercase(Locale.ROOT).orEmpty()

        val material = buildString {
            append(sourceKey?.trim()?.lowercase(Locale.ROOT).orEmpty())
            append('|')
            append(kind.name)
            append('|')
            append(amount ?: 0L)
            append('|')
            append(normalizeDescription(description))
            append('|')
            append(normalizedReference)
            if (normalizedReference.isEmpty()) {
                append('|')
                append(occurredAtMillis)
            }
        }

        return sha256Hex(material)
    }

    internal fun normalizeDescription(description: String?): String {
        if (description.isNullOrBlank()) return ""
        return description
            .lowercase(Locale.ROOT)
            .replace(NON_ALPHANUMERIC, " ")
            .trim()
            .take(60)
    }

    private fun sha256Hex(material: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            digest.forEach { byte ->
                val value = byte.toInt() and 0xFF
                append(HEX[value ushr 4])
                append(HEX[value and 0x0F])
            }
        }
    }

    private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")
    private const val HEX = "0123456789abcdef"
}
