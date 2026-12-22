package com.aol.moneytracker.presentation.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.ai.ChangePreview
import com.aol.moneytracker.ai.PendingChange
import com.aol.moneytracker.domain.model.BillingCycle
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * One change the assistant proposes, drawn as the thing it is about (the wallet's card, the
 * subscription, the category, the transactions) with what differs under it. Same surfaces and
 * type as the rest of the app, so a confirmation reads like a page of it.
 */
@Composable
fun ChangeCard(change: PendingChange, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val danger = change.destructive
    val kind = when {
        danger -> Icons.Outlined.DeleteOutline
        change.preview is ChangePreview.Setting || change.lines.isNotEmpty() -> Icons.Outlined.EditNote
        else -> Icons.Outlined.Add
    }
    val tint = if (danger) scheme.error else scheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(32.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f))
            ) { Icon(kind, null, tint = tint, modifier = Modifier.size(18.dp)) }
            Text(
                text = change.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (danger) scheme.error else scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        change.preview?.let { PreviewOf(it, danger) }
        val diffs = change.lines.map(::parseRow)
        if (diffs.isNotEmpty()) DiffTable(diffs)
        change.note?.let { Note(it) }
    }
}

private class Row3(val label: String?, val before: String?, val after: String)

private fun parseRow(line: String): Row3 {
    val colon = line.indexOf(": ")
    val label = if (colon in 1..28) line.substring(0, colon) else null
    val rest = if (label != null) line.substring(colon + 2) else line
    val arrow = rest.indexOf(" → ")
    return if (arrow > 0) Row3(label, rest.substring(0, arrow), rest.substring(arrow + 3)) else Row3(label, null, rest)
}

@Composable
private fun DiffTable(rows: List<Row3>) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), color = SheetColors.card, border = softBorder(), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            rows.forEachIndexed { i, row ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.label?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    }
                    if (row.before != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                row.before,
                                style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough),
                                color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                            Text(
                                row.after,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    } else {
                        Text(row.after, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface)
                    }
                }
                if (i < rows.lastIndex) Box(Modifier.fillMaxWidth().size(width = 0.dp, height = 1.dp).background(scheme.outlineVariant.copy(alpha = 0.5f)))
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
        Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PreviewOf(preview: ChangePreview, danger: Boolean) {
    when (preview) {
        is ChangePreview.WalletCard -> WalletPreview(preview, danger)
        is ChangePreview.SubscriptionCard -> SubscriptionPreview(preview, danger)
        is ChangePreview.CategoryTag -> CategoryPreview(preview, danger)
        is ChangePreview.Transactions -> TransactionsPreview(preview)
        is ChangePreview.Setting -> SettingPreview(preview)
    }
}

@Composable
private fun WalletPreview(p: ChangePreview.WalletCard, danger: Boolean) {
    val w = p.wallet
    val institution = remember(w.providerKey) { FinLogoMapping.resolveInstitution(w.providerKey) }
    WalletPass(
        providerKey = w.providerKey,
        title = w.customName ?: institution.displayName,
        balance = if (w.isBalanceHidden) "Rp ••••••" else CurrencyFormatter.formatRupiah(p.balance),
        footerStart = w.customAccountNumber?.takeIf { w.showAccountNumberOnCard },
        footerEnd = w.customType?.takeIf { w.showCategoryOnCard },
        design = w.cardDesign,
        name = w.customName,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).alpha(if (danger) 0.55f else 1f)
    )
}

@Composable
private fun Tile(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = SheetColors.card, border = softBorder(), modifier = modifier.fillMaxWidth()) { content() }
}

@Composable
private fun Mark(tint: Color, size: Int = 44, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f))
    ) { content() }
}

@Composable
private fun SubscriptionPreview(p: ChangePreview.SubscriptionCard, danger: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val perUnit = when (p.cycle) { BillingCycle.WEEKLY -> "minggu"; BillingCycle.MONTHLY -> "bulan"; BillingCycle.YEARLY -> "tahun" }
    val cycle = when (p.cycle) { BillingCycle.WEEKLY -> "Mingguan"; BillingCycle.MONTHLY -> "Bulanan"; BillingCycle.YEARLY -> "Tahunan" }
    val due = remember(p.firstDue) { p.firstDue.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id", "ID"))) }
    Tile(modifier = Modifier.alpha(if (danger) 0.7f else 1f)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Mark(scheme.primary, 48) {
                    Text(
                        p.name.trim().take(1).uppercase().ifBlank { "?" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = scheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$cycle · mulai $due", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    CurrencyFormatter.formatRupiah(p.amount),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = scheme.onSurface
                )
                Text(" / $perUnit", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
            }
            if (p.walletName != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FinLogoCircleBadge(p.walletProviderKey, size = 22.dp)
                    Text("Dibayar dari ${p.walletName}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CategoryPreview(p: ChangePreview.CategoryTag, danger: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val color = if (danger) scheme.error else getCategoryColor(p.categoryId)
    Tile(modifier = Modifier.alpha(if (danger) 0.8f else 1f)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Mark(color, 52) { Icon(getCategoryIcon(p.iconKey), null, tint = color, modifier = Modifier.size(26.dp)) }
            Column {
                Text(p.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = scheme.onSurface)
                Text(if (p.income) "Kategori pemasukan" else "Kategori pengeluaran", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

private val whenFormat = SimpleDateFormat("d MMM · HH:mm", Locale("id", "ID"))

@Composable
private fun TransactionsPreview(p: ChangePreview.Transactions) {
    val scheme = MaterialTheme.colorScheme
    val shown = p.items.take(5)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.animateContentSize()) {
        shown.forEachIndexed { i, t ->
            val first = i == 0
            val last = i == shown.lastIndex && p.items.size <= 5
            val color = getCategoryColor(t.categoryId)
            val amountColor = when {
                t.isTransfer -> scheme.primary
                t.type == com.aol.moneytracker.domain.model.TransactionType.INCOME -> MoneyTrackerTheme.colors.income
                else -> scheme.error
            }
            val prefix = when {
                t.isTransfer -> "⇄ "
                t.type == com.aol.moneytracker.domain.model.TransactionType.INCOME -> "+ "
                else -> "- "
            }
            SheetRow(
                title = t.title,
                first = first,
                last = last,
                subtitle = categoryLabel(t.categoryId) + " · " + whenFormat.format(Date(t.dateMillis)),
                leading = { Mark(color, 44) { Icon(getCategoryIcon(com.aol.moneytracker.domain.model.Category.find(t.categoryId)?.iconKey ?: t.categoryId), null, tint = color, modifier = Modifier.size(22.dp)) } },
                trailing = {
                    Text(
                        prefix + CurrencyFormatter.formatRupiah(t.amount),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                        color = amountColor
                    )
                }
            )
        }
        if (p.items.size > 5) {
            Text(
                "+${p.items.size - 5} transaksi lainnya",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, top = 8.dp)
            )
        }
    }
}

@Composable
private fun SettingPreview(p: ChangePreview.Setting) {
    val scheme = MaterialTheme.colorScheme
    val icon: ImageVector = when (p.key) {
        "dark_mode" -> Icons.Outlined.DarkMode
        "language" -> Icons.Outlined.Language
        else -> Icons.Outlined.NotificationsActive
    }
    Tile {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Mark(scheme.primary, 44) { Icon(icon, null, tint = scheme.primary, modifier = Modifier.size(22.dp)) }
            Column(modifier = Modifier.weight(1f)) {
                Text(p.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface)
                Text(p.value, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
            if (p.on != null) Switch(checked = p.on, onCheckedChange = null)
            else Text(p.value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = scheme.primary)
        }
    }
}
