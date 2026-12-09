package com.aol.moneytracker.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aol.moneytracker.domain.model.CapturedNotification

/**
 * Local-only storage for raw notification content.
 *
 * The unique `contentSignature` index lets Room ignore repeated callbacks for
 * the same notification without the listener having to keep state in memory.
 */
@Entity(
    tableName = "captured_notifications",
    indices = [
        Index(value = ["contentSignature"], unique = true),
        Index(value = ["postedAtMillis"])
    ]
)
data class CapturedNotificationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val sourceKey: String? = null,
    val appLabel: String? = null,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null,
    val notificationCategory: String? = null,
    val channelId: String? = null,
    val postedAtMillis: Long,
    val capturedAtMillis: Long,
    val contentSignature: String,
    /**
     * Phase 3 bookkeeping: PENDING until the parser has handled the row, then
     * PARSED or IGNORED. Kept on the raw row so ignored notifications are not
     * re-analysed on every backlog run.
     */
    @ColumnInfo(defaultValue = "PENDING")
    val parseState: String = PARSE_PENDING
) {
    fun toDomain(): CapturedNotification = CapturedNotification(
        id = id,
        packageName = packageName,
        sourceKey = sourceKey,
        appLabel = appLabel,
        title = title,
        text = text,
        bigText = bigText,
        subText = subText,
        notificationCategory = notificationCategory,
        channelId = channelId,
        postedAtMillis = postedAtMillis,
        capturedAtMillis = capturedAtMillis,
        contentSignature = contentSignature
    )

    companion object {
        const val PARSE_PENDING = "PENDING"
        const val PARSE_PARSED = "PARSED"
        const val PARSE_IGNORED = "IGNORED"

        fun fromDomain(domain: CapturedNotification): CapturedNotificationEntity =
            CapturedNotificationEntity(
                id = domain.id,
                packageName = domain.packageName,
                sourceKey = domain.sourceKey,
                appLabel = domain.appLabel,
                title = domain.title,
                text = domain.text,
                bigText = domain.bigText,
                subText = domain.subText,
                notificationCategory = domain.notificationCategory,
                channelId = domain.channelId,
                postedAtMillis = domain.postedAtMillis,
                capturedAtMillis = domain.capturedAtMillis,
                contentSignature = domain.contentSignature
            )
    }
}
