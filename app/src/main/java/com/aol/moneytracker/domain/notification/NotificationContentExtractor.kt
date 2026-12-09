package com.aol.moneytracker.domain.notification

import com.aol.moneytracker.domain.model.CapturedNotification
import java.security.MessageDigest
import java.util.Locale

/**
 * Plain, Android-free snapshot of the notification fields we are interested in.
 * Keeping this separate from `StatusBarNotification` makes extraction testable
 * on the JVM and prevents Android types from leaking into the domain layer.
 */
data class NotificationCaptureInput(
    val packageName: String,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null,
    val notificationCategory: String? = null,
    val channelId: String? = null,
    val postedAtMillis: Long = 0L,
    val notificationKey: String? = null
)

/**
 * Normalises raw notification text into the fields we persist.
 *
 * Privacy rules:
 * - only title/text/bigText/subText are kept,
 * - each field is whitespace-collapsed and length-limited,
 * - an item with no usable text is dropped instead of storing empty rows.
 *
 * This deliberately does **not** parse amounts, merchants, or transactions.
 * Classification is a later phase; a notification from a supported package is
 * still just a notification here.
 */
object NotificationContentExtractor {

    const val MAX_FIELD_LENGTH = 1024

    private val WHITESPACE = Regex("\\s+")

    fun createDraft(
        input: NotificationCaptureInput,
        source: NotificationSource,
        capturedAtMillis: Long
    ): CapturedNotification? {
        val packageName = input.packageName.trim()
        if (packageName.isEmpty()) return null

        val title = sanitize(input.title)
        val text = sanitize(input.text)
        val bigText = sanitize(input.bigText)
        val subText = sanitize(input.subText)

        if (title == null && text == null && bigText == null && subText == null) {
            return null
        }

        val postedAt = input.postedAtMillis.takeIf { it > 0L } ?: capturedAtMillis

        return CapturedNotification(
            packageName = packageName,
            sourceKey = source.key,
            appLabel = source.displayName,
            title = title,
            text = text,
            bigText = bigText,
            subText = subText,
            notificationCategory = input.notificationCategory?.trim()?.takeIf { it.isNotEmpty() },
            channelId = input.channelId?.trim()?.takeIf { it.isNotEmpty() },
            postedAtMillis = postedAt,
            capturedAtMillis = capturedAtMillis,
            contentSignature = buildContentSignature(
                packageName = packageName,
                notificationKey = input.notificationKey,
                postedAtMillis = postedAt,
                title = title,
                text = text,
                bigText = bigText,
                subText = subText
            )
        )
    }

    /**
     * Collapses whitespace, trims, truncates, and treats blank values as absent.
     */
    fun sanitize(value: String?): String? {
        val normalized = value
            ?.replace(WHITESPACE, " ")
            ?.trim()
            ?.take(MAX_FIELD_LENGTH)
            ?.takeIf { it.isNotEmpty() }
        return normalized
    }

    /**
     * Builds a deterministic digest for duplicate suppression.
     *
     * The notification key is included when available. When it is absent (some
     * apps post without a stable key), the post time is added so two genuinely
     * different notifications with identical text are not collapsed.
     */
    fun buildContentSignature(
        packageName: String,
        notificationKey: String?,
        postedAtMillis: Long,
        title: String?,
        text: String?,
        bigText: String?,
        subText: String?
    ): String {
        val key = notificationKey?.trim().orEmpty()
        val material = buildString {
            append(packageName.trim().lowercase(Locale.ROOT))
            append('|')
            append(key)
            append('|')
            append(title.orEmpty())
            append('|')
            append(text.orEmpty())
            append('|')
            append(bigText.orEmpty())
            append('|')
            append(subText.orEmpty())
            if (key.isEmpty()) {
                append('|')
                append(postedAtMillis)
            }
        }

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

    private const val HEX = "0123456789abcdef"
}
