package com.aol.moneytracker.presentation.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.AddTransactionActivity
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.screens.wallet.TransactionWalletMeta
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.util.DateFormatter
import java.util.Locale
import kotlin.math.abs
import com.aol.moneytracker.presentation.components.PickTile
import com.aol.moneytracker.presentation.components.SegmentedTypeSwitch

/**
 * Represents a single purchased item or ordered menu entry in a transaction.
 */
data class PurchasedItem(
    val name: String,
    val qty: Int = 1,
    val unitPrice: Long = 0L
) {
    val subtotal: Long
        get() = qty.coerceAtLeast(1).toLong() * unitPrice.coerceAtLeast(0L)
}

/**
 * Represents the payment location and Google Maps coordinates for a transaction.
 */
data class TransactionLocationData(
    val placeName: String,
    val address: String,
    val latitude: Double,
    val longitude: Double
) {
    val formattedCoordinates: String
        get() = String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
}

/**
 * Unified rich metadata for a Transaction (Items + Payment Location Maps + Plain Note).
 */
data class TransactionRichMeta(
    val items: List<PurchasedItem>,
    val location: TransactionLocationData?,
    val plainNote: String
)

/**
 * Encodes and decodes `TransactionRichMeta` inside `Transaction.note` so that:
 * 1. Camera Scan, Voice Input, Full-Screen Add/Edit Transaction, and Transaction Detail
 *    all share the exact same structured items & Maps location data.
 * 2. Existing transactions without rich metadata remain unchanged and show no invented details.
 */
object TransactionRichMetaCodec {
    private const val META_PREFIX = "@meta2:"
    private const val SECTION_SEP = "||"
    private const val ITEM_SEP = ";;"
    private const val FIELD_SEP = "::"

    private fun sanitize(input: String): String {
        return input
            .replace(SECTION_SEP, " ")
            .replace(ITEM_SEP, ",")
            .replace(FIELD_SEP, " - ")
            .trim()
    }

    fun encode(
        items: List<PurchasedItem>,
        location: TransactionLocationData?,
        plainNote: String
    ): String {
        val cleanItems = items.filter { it.name.isNotBlank() }
        val cleanNote = sanitize(plainNote)
        if (cleanItems.isEmpty() && location == null) {
            return cleanNote
        }

        val locPart = if (location != null && location.placeName.isNotBlank()) {
            listOf(
                sanitize(location.placeName),
                sanitize(location.address),
                location.latitude.toString(),
                location.longitude.toString()
            ).joinToString(FIELD_SEP)
        } else {
            ""
        }

        val itemsPart = cleanItems.joinToString(ITEM_SEP) { item ->
            listOf(
                sanitize(item.name),
                item.qty.coerceAtLeast(1).toString(),
                item.unitPrice.coerceAtLeast(0L).toString()
            ).joinToString(FIELD_SEP)
        }

        return "$META_PREFIX$locPart$SECTION_SEP$itemsPart$SECTION_SEP$cleanNote"
    }

    fun resolve(transaction: Transaction): TransactionRichMeta {
        return decodeOrDefault(
            rawNote = transaction.note,
            title = transaction.title,
            amount = transaction.amount,
            categoryId = transaction.categoryId,
            type = transaction.type
        )
    }

    fun decodeOrDefault(
        rawNote: String,
        title: String,
        amount: Long,
        categoryId: String?,
        type: TransactionType
    ): TransactionRichMeta {
        val isTransfer = categoryId.equals("transfer", ignoreCase = true)
        if (rawNote.startsWith(META_PREFIX)) {
            val payload = rawNote.removePrefix(META_PREFIX)
            val sections = payload.split(SECTION_SEP)
            val locRaw = sections.getOrNull(0).orEmpty()
            val itemsRaw = sections.getOrNull(1).orEmpty()
            val plainNote = sections.getOrNull(2).orEmpty()

            val location = if (locRaw.isNotBlank()) {
                val lp = locRaw.split(FIELD_SEP)
                val pName = lp.getOrNull(0).orEmpty()
                val addr = lp.getOrNull(1).orEmpty()
                val lat = lp.getOrNull(2)?.toDoubleOrNull()
                val lng = lp.getOrNull(3)?.toDoubleOrNull()
                if (pName.isNotBlank() && lat != null && lng != null) {
                    TransactionLocationData(pName, addr, lat, lng)
                } else null
            } else null

            val items = if (itemsRaw.isNotBlank()) {
                itemsRaw.split(ITEM_SEP).mapNotNull { entry ->
                    val ip = entry.split(FIELD_SEP)
                    val name = ip.getOrNull(0).orEmpty().trim()
                    val qty = ip.getOrNull(1)?.toIntOrNull() ?: 1
                    val price = ip.getOrNull(2)?.toLongOrNull() ?: 0L
                    if (name.isNotBlank()) PurchasedItem(name, qty, price) else null
                }
            } else emptyList()

            return TransactionRichMeta(
                items = items,
                location = if (isTransfer) null else location,
                plainNote = plainNote
            )
        }

        if (isTransfer) {
            return TransactionRichMeta(
                items = emptyList(),
                location = null,
                plainNote = rawNote
            )
        }

        return TransactionRichMeta(
            items = emptyList(),
            location = null,
            plainNote = rawNote
        )
    }

}

/**
 * TransactionDetailBottomSheet:
 * Single unified component used for BOTH viewing Transaction Details and Confirming
 * newly detected Transactions (from Voice or Receipt Camera):
 * - Single clean Pill badge for Pengeluaran / Pemasukan (consistent across Detail & Confirmation).
 * - Zero-overlap 2-column rows for Kategori, Sumber Dana, and Waktu Transaksi.
 * - Universal Itemized Breakdown (`Rincian Barang / Pesanan`) showing purchased items/menu in straight aligned rows.
 * - Payment Location (`Lokasi Pembayaran`) with interactive Maps preview canvas, address, and Google Maps link.
 * - Full-width Note container (`Catatan`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailBottomSheet(
    transaction: Transaction,
    onDismiss: () -> Unit,
    onDeleteClick: (Transaction) -> Unit = {},
    onEditClick: ((Transaction) -> Unit)? = null,
    isConfirmationMode: Boolean = false,
    sheetTitle: String? = null,
    onConfirmClick: ((Transaction) -> Unit)? = null,
    onRetryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTransfer = transaction.categoryId.equals("transfer", ignoreCase = true)

    var activeType by remember(transaction.type) { mutableStateOf(transaction.type) }
    val activeCategoryId = remember(transaction.categoryId, activeType) {
        if (isTransfer) {
            "transfer"
        } else {
            val found = Category.findCategory(transaction.categoryId, activeType)
            found.id
        }
    }
    val effectiveTransaction = remember(transaction, activeType, activeCategoryId) {
        transaction.copy(
            type = activeType,
            categoryId = activeCategoryId
        )
    }

    val isIncome = effectiveTransaction.type == TransactionType.INCOME
    val incomeColor = MoneyTrackerTheme.colors.income
    val category = Category.findCategory(effectiveTransaction.categoryId, effectiveTransaction.type)
    val richMeta = remember(effectiveTransaction) {
        TransactionRichMetaCodec.resolve(effectiveTransaction)
    }

    val transferInfo = if (isTransfer) {
        TransactionWalletMeta.resolveTransfer(context, effectiveTransaction)
    } else null

    val walletInfo = if (!isTransfer) {
        TransactionWalletMeta.resolveNormal(context, effectiveTransaction)
    } else null

    val accentColor = when {
        isTransfer -> MaterialTheme.colorScheme.primary
        isIncome -> incomeColor
        else -> MaterialTheme.colorScheme.error
    }

    val resolvedTitle = sheetTitle ?: if (isConfirmationMode) {
        "Konfirmasi Transaksi"
    } else {
        stringResource(R.string.action_detail)
    }

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = resolvedTitle,
        actions = {
            if (onRetryClick != null) {
                ModalTopBarButton(
                    icon = Icons.Outlined.Refresh,
                    onClick = { closeFor(onRetryClick) },
                    contentDescription = stringResource(R.string.voice_action_retry)
                )
            }
        },
        footer = {
            val colors = MaterialTheme.colorScheme
            val edit: () -> Unit = {
                dismiss {
                    if (onEditClick != null) {
                        onEditClick(effectiveTransaction)
                    } else {
                        AddTransactionActivity.startEdit(context, effectiveTransaction)
                    }
                }
            }
            if (isConfirmationMode && onConfirmClick != null) {
                SlideToConfirm(
                    toRight = SlideAction(stringResource(R.string.action_save)) {
                        dismiss { onConfirmClick(effectiveTransaction) }
                    },
                    toLeft = SlideAction("Edit", onCommit = edit),
                    description = stringResource(R.string.slide_confirm_hint),
                    surface = SheetColors.container,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            } else {
                SheetButtons(
                    LiquidButton(
                        label = "Edit",
                        icon = Icons.Outlined.Edit,
                        containerColor = SheetColors.card,
                        contentColor = colors.onSurface,
                        onClick = edit
                    ),
                    LiquidButton(
                        label = stringResource(R.string.action_delete),
                        icon = Icons.Outlined.DeleteOutline,
                        containerColor = colors.errorContainer,
                        contentColor = colors.onErrorContainer,
                        onClick = { dismiss { onDeleteClick(effectiveTransaction) } }
                    )
                )
            }
        }
    ) {
        TransactionSheetBody(
            effectiveTransaction = effectiveTransaction,
            isConfirmationMode = isConfirmationMode,
            onTypeSelected = { newType -> activeType = newType }
        )
    }
}

/**
 * What a transaction sheet shows for one transaction: the hero, the account and category tiles, the time,
 * the note, the items and the place. Shared by the single sheet and the pages of the several-at-once one.
 */
@Composable
fun TransactionSheetBody(
    effectiveTransaction: Transaction,
    isConfirmationMode: Boolean,
    onTypeSelected: (TransactionType) -> Unit = {}
) {
    val context = LocalContext.current
    val isTransfer = effectiveTransaction.categoryId.equals("transfer", ignoreCase = true)
    val isIncome = effectiveTransaction.type == TransactionType.INCOME
    val incomeColor = MoneyTrackerTheme.colors.income
    val category = Category.findCategory(effectiveTransaction.categoryId, effectiveTransaction.type)
    val richMeta = remember(effectiveTransaction) { TransactionRichMetaCodec.resolve(effectiveTransaction) }
    val transferInfo = if (isTransfer) TransactionWalletMeta.resolveTransfer(context, effectiveTransaction) else null
    val walletInfo = if (!isTransfer) TransactionWalletMeta.resolveNormal(context, effectiveTransaction) else null
    val accentColor = when {
        isTransfer -> MaterialTheme.colorScheme.primary
        isIncome -> incomeColor
        else -> MaterialTheme.colorScheme.error
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val openMaps: (TransactionLocationData) -> Unit = { loc ->
            val uri = Uri.parse("geo:${loc.latitude},${loc.longitude}?q=${Uri.encode(loc.placeName)}")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        }
        val prefix = when {
            isTransfer -> ""
            isIncome -> "+ "
            else -> "- "
        }

        // Only a detected transaction can still change direction.
        if (isConfirmationMode && !isTransfer) {
            SegmentedTypeSwitch(
                selectedType = effectiveTransaction.type,
                onTypeSelected = onTypeSelected
            )
        }

        SheetHero(
            label = effectiveTransaction.title,
            amount = prefix + CurrencyFormatter.formatRupiah(effectiveTransaction.amount),
            amountColor = accentColor
        )

        // The same two tiles the entry screen picks the account and category with.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val tile = Modifier.weight(1f)
            if (isTransfer && transferInfo != null) {
                PickTile(
                    title = transferInfo.fromBankWithCustom,
                    subtitle = transferInfo.fromTopWalletInfo,
                    role = stringResource(R.string.transfer_from_label),
                    leading = { FinLogoCircleBadge(idOrName = transferInfo.fromProviderKey, size = 36.dp) },
                    onClick = null,
                    modifier = tile
                )
                PickTile(
                    title = transferInfo.toBankWithCustom,
                    subtitle = transferInfo.toTopWalletInfo,
                    role = stringResource(R.string.transfer_to_label),
                    leading = { FinLogoCircleBadge(idOrName = transferInfo.toProviderKey, size = 36.dp) },
                    onClick = null,
                    modifier = tile
                )
            } else {
                if (walletInfo != null) {
                    PickTile(
                        title = walletInfo.bankWithCustomLabel,
                        subtitle = stringResource(
                            if (isIncome) R.string.detail_dest_account else R.string.detail_label_payment_source
                        ),
                        leading = { FinLogoCircleBadge(idOrName = walletInfo.providerKey, size = 36.dp) },
                        onClick = null,
                        modifier = tile
                    )
                }
                val categoryColor = getCategoryColor(category.id)
                PickTile(
                    title = category.label(),
                    subtitle = stringResource(R.string.detail_label_category),
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(categoryColor.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = getCategoryIcon(category.iconKey),
                                contentDescription = null,
                                tint = categoryColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    onClick = null,
                    modifier = tile
                )
            }
        }

        SheetGroup {
            SheetRow(
                title = DateFormatter.formatDateOnly(effectiveTransaction.dateMillis) +
                    " • " + DateFormatter.formatTime(effectiveTransaction.dateMillis),
                subtitle = stringResource(R.string.detail_label_timestamp),
                last = richMeta.plainNote.isBlank(),
                leading = { FormIcon(Icons.Outlined.CalendarToday) }
            )
            if (richMeta.plainNote.isNotBlank()) {
                SheetRow(
                    title = richMeta.plainNote,
                    titleMaxLines = 6,
                    subtitle = stringResource(R.string.detail_label_note),
                    first = false,
                    leading = { FormIcon(Icons.Outlined.Description) }
                )
            }
        }

        if (richMeta.items.isNotEmpty() && !isTransfer) {
            SheetGroup(
                label = stringResource(R.string.add_tx_items_label),
                note = "${richMeta.items.sumOf { it.qty.coerceAtLeast(1) }} Item"
            ) {
                richMeta.items.forEachIndexed { index, item ->
                    SheetRow(
                        title = item.name,
                        subtitle = if (item.unitPrice > 0L) {
                            "${item.qty} × ${CurrencyFormatter.formatRupiah(item.unitPrice)}"
                        } else {
                            "${item.qty}×"
                        },
                        first = index == 0,
                        last = index == richMeta.items.lastIndex,
                        trailing = {
                            if (item.subtotal > 0L) {
                                Text(
                                    text = CurrencyFormatter.formatRupiah(item.subtotal),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    )
                }
            }
        }

        val location = richMeta.location
        if (location != null && !isTransfer) {
            SheetGroup(label = stringResource(R.string.add_tx_location_label)) {
                TransactionLocationMapCard(location = location, onClick = { openMaps(location) })
            }
        }
    }
}

/**
 * Single Clean Pill Badge (1 pill only, without outer container background)
 * used consistently in both Detail and Confirmation modals.
 */
@Composable
fun TransactionTypePillBar(
    selectedType: TransactionType,
    interactive: Boolean = false,
    onSelectType: ((TransactionType) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isIncome = selectedType == TransactionType.INCOME
    val activeColor = if (isIncome) MoneyTrackerTheme.colors.income else MaterialTheme.colorScheme.error
    val icon = if (isIncome) {
        Icons.AutoMirrored.Filled.TrendingUp
    } else {
        Icons.AutoMirrored.Filled.TrendingDown
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(activeColor.copy(alpha = 0.14f))
            .border(1.dp, activeColor.copy(alpha = 0.34f), CircleShape)
            .let { base ->
                if (interactive && onSelectType != null) {
                    base.liquidTouch(CircleShape).clickable {
                        val nextType = if (isIncome) TransactionType.EXPENSE else TransactionType.INCOME
                        onSelectType(nextType)
                    }
                } else {
                    base
                }
            }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = activeColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(selectedType.labelRes),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                ),
                color = activeColor
            )
        }
    }
}

/**
 * Reusable Payment Location & Maps Card (Visual Mini-Map Canvas + Place Name + Street Address + Coordinates).
 * Shared between `TransactionDetailBottomSheet` and full-screen `AddTransactionScreen`.
 */
@Composable
fun TransactionLocationMapCard(
    location: TransactionLocationData,
    onClick: (() -> Unit)? = null,
    mapHeight: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
    val isDark = MoneyTrackerTheme.colors.isDark
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error

    val corner = 22.dp
    Surface(
        shape = SmoothShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = softBorder(),
        modifier = modifier
            .fillMaxWidth()
            .let { base ->
                if (onClick != null) base.clickable { onClick() } else base
            }.liquidTouch(SmoothShape(corner))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Visual Vector Mini-Map Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mapHeight)
                    .clip(RoundedCornerShape(topStart = corner, topEnd = corner))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    val mapBg = if (isDark) Color(0xFF161F30) else Color(0xFFEAEFF7)
                    val blockColor = if (isDark) Color(0xFF1E293B) else Color(0xFFDDE5F0)
                    val parkColor = if (isDark) Color(0xFF15322B) else Color(0xFFD1FAE5)
                    val waterColor = if (isDark) Color(0xFF132A4A) else Color(0xFFBAE6FD)
                    val minorRoadColor = if (isDark) Color(0xFF2B3950) else Color(0xFFFFFFFF)
                    val majorRoadColor = if (isDark) Color(0xFF3B4F6B) else Color(0xFFFDE68A)

                    drawRect(color = mapBg)

                    // Deterministic layout shift based on lat/lng so each place has a unique map look
                    val seed = ((abs(location.latitude * 1000) + abs(location.longitude * 1000)).toInt() % 20) / 20f

                    // Park zone
                    drawRoundRect(
                        color = parkColor,
                        topLeft = Offset(w * (0.06f + seed * 0.05f), h * 0.12f),
                        size = Size(w * 0.28f, h * 0.46f),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )

                    // Water / canal feature
                    val riverPath = Path().apply {
                        moveTo(w * 0.72f, 0f)
                        cubicTo(
                            w * 0.66f, h * 0.35f,
                            w * 0.84f, h * 0.65f,
                            w * 0.76f, h
                        )
                    }
                    drawPath(
                        path = riverPath,
                        color = waterColor,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // City blocks
                    drawRoundRect(
                        color = blockColor,
                        topLeft = Offset(w * 0.40f, h * 0.10f),
                        size = Size(w * 0.24f, h * 0.30f),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawRoundRect(
                        color = blockColor,
                        topLeft = Offset(w * 0.12f, h * 0.66f),
                        size = Size(w * 0.36f, h * 0.24f),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )

                    // Minor street grid
                    val minorW = 3.5.dp.toPx()
                    drawLine(minorRoadColor, Offset(0f, h * 0.32f), Offset(w, h * 0.28f), minorW)
                    drawLine(minorRoadColor, Offset(0f, h * 0.74f), Offset(w, h * 0.78f), minorW)
                    drawLine(minorRoadColor, Offset(w * 0.26f, 0f), Offset(w * 0.22f, h), minorW)
                    drawLine(minorRoadColor, Offset(w * 0.58f, 0f), Offset(w * 0.62f, h), minorW)

                    // Major arterial road passing near center
                    val majorW = 6.dp.toPx()
                    drawLine(majorRoadColor, Offset(0f, h * 0.54f), Offset(w, h * 0.46f), majorW)
                    drawLine(majorRoadColor, Offset(w * 0.44f, 0f), Offset(w * 0.50f, h), majorW)

                    // Center GPS accuracy halo
                    val center = Offset(w * 0.5f, h * 0.5f)
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.20f),
                        radius = 22.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = errorColor.copy(alpha = 0.25f),
                        radius = 11.dp.toPx(),
                        center = center
                    )
                }

                // Center Map Pin Icon
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = errorColor,
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.Center)
                        .padding(bottom = 6.dp)
                )

                // Coordinates Badge in bottom-right of map
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = location.formattedCoordinates,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // 2. Place Name & Street Address (Multi-line safe, zero overlap)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = location.placeName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (location.address.isNotBlank()) {
                    Text(
                        text = location.address,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Convenience wrapper around `TransactionDetailBottomSheet` for confirming a newly detected
 * transaction (Voice or Receipt Camera) using the exact same layout, Pillbar, Itemized Breakdown, and Maps Card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionConfirmationBottomSheet(
    title: String,
    amount: Long,
    type: TransactionType,
    categoryId: String,
    note: String = "",
    walletId: String? = null,
    toWalletId: String? = null,
    dateMillis: Long? = null,
    sheetTitle: String? = null,
    onDismiss: () -> Unit,
    onRetryClick: (() -> Unit)? = null,
    onEditDetails: (Transaction) -> Unit,
    onConfirmSave: (Transaction) -> Unit
) {
    val context = LocalContext.current
    WalletStateHolder.ensureInitialized(context)
    val chosenWallet = WalletStateHolder.wallets.firstOrNull { it.id == walletId }
        ?: WalletStateHolder.wallets.firstOrNull()
    val category = Category.findCategory(categoryId, type)
    val localizedCatName = category.label()
    val shownAt = remember(dateMillis) { dateMillis ?: System.currentTimeMillis() }

    val previewTransaction = remember(title, amount, type, categoryId, note, chosenWallet, toWalletId, shownAt, localizedCatName) {
        Transaction(
            id = 0L,
            title = title,
            amount = amount,
            type = type,
            categoryId = categoryId,
            categoryName = localizedCatName,
            dateMillis = shownAt,
            note = note,
            walletId = chosenWallet?.id,
            toWalletId = if (categoryId.equals("transfer", true)) toWalletId else null
        )
    }

    TransactionDetailBottomSheet(
        transaction = previewTransaction,
        onDismiss = onDismiss,
        isConfirmationMode = true,
        sheetTitle = sheetTitle,
        onRetryClick = onRetryClick,
        onEditClick = { updatedTx -> onEditDetails(updatedTx) },
        onConfirmClick = { updatedTx -> onConfirmSave(updatedTx) }
    )
}
