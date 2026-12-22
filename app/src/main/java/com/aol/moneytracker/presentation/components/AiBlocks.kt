package com.aol.moneytracker.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.ai.ChartBlock
import com.aol.moneytracker.ai.ChartKind
import com.aol.moneytracker.ai.ChartSlice
import com.aol.moneytracker.ai.StatBlock
import com.aol.moneytracker.ai.TransactionsBlock
import com.aol.moneytracker.ai.UiBlock
import com.aol.moneytracker.ai.WalletsBlock
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private val Palette = listOf(
    Color(0xFF6C8CFF), Color(0xFF3FD0A0), Color(0xFFFFB454), Color(0xFFFF6F91), Color(0xFFB07CFF),
    Color(0xFF4FC3F7), Color(0xFF9AA5B8)
)

/** The visual blocks of an answer: they rise in one after the other, and a tap on a slice asks to dig in. */
@Composable
fun AiBlocks(blocks: List<UiBlock>, onAsk: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEachIndexed { index, block ->
            val appear = remember(blocks, index) { Animatable(0f) }
            LaunchedEffect(blocks, index) {
                delay(index * 110L)
                appear.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
            }
            BlockCard(
                title = block.title,
                modifier = Modifier.graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * 24.dp.toPx()
                    val s = 0.96f + 0.04f * appear.value
                    scaleX = s; scaleY = s
                }
            ) {
                when (block) {
                    is StatBlock -> StatContent(block)
                    is ChartBlock -> ChartContent(block, onAsk)
                    is TransactionsBlock -> TransactionsContent(block)
                    is WalletsBlock -> WalletsContent(block)
                }
            }
        }
    }
}

@Composable
private fun BlockCard(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .glassEdge(RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun StatContent(b: StatBlock) {
    val colors = MoneyTrackerTheme.colors
    Column {
        Text(
            if (b.isCount) "${b.value} transaksi" else CurrencyFormatter.formatRupiah(b.value),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            b.deltaPercent?.let { d ->
                val good = if (b.risingIsGood) d >= 0 else d <= 0
                val tone = if (good) colors.income else colors.expense
                Text(
                    (if (d >= 0) "▲ " else "▼ ") + "${kotlin.math.abs(d)}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = tone,
                    modifier = Modifier.clip(CircleShape).padding(end = 2.dp)
                )
            }
            if (b.caption.isNotBlank()) {
                Text(b.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ChartContent(b: ChartBlock, onAsk: (String) -> Unit) {
    if (b.slices.isEmpty()) {
        Text("Belum ada data untuk ditampilkan.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val progress = remember(b) { Animatable(0f) }
    LaunchedEffect(b) {
        delay(160)
        progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    when (b.kind) {
        ChartKind.DONUT -> DonutChart(b, { progress.value }, onAsk)
        ChartKind.BAR -> BarChart(b, { progress.value }, onAsk)
        ChartKind.LINE -> LineChart(b, { progress.value })
    }
}

private fun Modifier.tappable(ask: String?, onAsk: (String) -> Unit): Modifier =
    if (ask == null) this else clickable(
        interactionSource = MutableInteractionSource(), indication = null
    ) { onAsk(ask) }

@Composable
private fun DonutChart(b: ChartBlock, progress: () -> Float, onAsk: (String) -> Unit) {
    val total = b.total.coerceAtLeast(1L).toFloat()
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(112.dp)) {
                val stroke = 16.dp.toPx()
                val inset = stroke / 2
                val arc = Size(size.width - stroke, size.height - stroke)
                drawCircle(track, radius = arc.width / 2, style = Stroke(stroke))
                var start = -90f
                val gap = if (b.slices.size > 1) 3f else 0f
                b.slices.forEachIndexed { i, s ->
                    val sweep = s.value / total * 360f * progress()
                    if (sweep > gap) {
                        drawArc(
                            Palette[i % Palette.size], start + gap / 2, sweep - gap, false,
                            Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Butt)
                        )
                    }
                    start += sweep
                }
            }
            Text(
                compact(b.total),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            b.slices.forEachIndexed { i, s ->
                Row(
                    Modifier.fillMaxWidth().tappable(s.ask, onAsk),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Palette[i % Palette.size]))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        s.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${(s.value * 100f / total).toInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun BarChart(b: ChartBlock, progress: () -> Float, onAsk: (String) -> Unit) {
    val max = b.slices.maxOf { it.value }.coerceAtLeast(1L).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        b.slices.forEachIndexed { i, s ->
            Column(Modifier.fillMaxWidth().tappable(s.ask, onAsk)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        CurrencyFormatter.formatRupiah(s.value),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    drawRoundRect(
                        Color.Gray.copy(alpha = 0.16f), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                    )
                    val w = size.width * (s.value / max) * progress()
                    if (w > 0f) {
                        drawRoundRect(
                            Palette[i % Palette.size], size = Size(w.coerceAtLeast(size.height), size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun LineChart(b: ChartBlock, progress: () -> Float) {
    val tone = if (b.isIncome) MoneyTrackerTheme.colors.income else Palette[0]
    val max = b.slices.maxOf { it.value }.coerceAtLeast(1L).toFloat()
    val peak = b.slices.maxByOrNull { it.value }!!
    Column {
        Text(
            "Tertinggi ${peak.label}: ${CurrencyFormatter.formatRupiah(peak.value)}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val n = b.slices.size
            val pad = 6.dp.toPx()
            fun x(i: Int) = if (n == 1) size.width / 2 else pad + (size.width - 2 * pad) * i / (n - 1)
            fun y(v: Long) = size.height - pad - (size.height - 2 * pad) * (v / max)
            val line = Path()
            b.slices.forEachIndexed { i, s -> if (i == 0) line.moveTo(x(i), y(s.value)) else line.lineTo(x(i), y(s.value)) }
            val reveal = progress()
            // The line is uncovered from the left as it appears.
            clipRect(right = size.width * reveal) {
                val fill = Path().apply {
                    addPath(line)
                    lineTo(x(n - 1), size.height); lineTo(x(0), size.height); close()
                }
                drawPath(fill, Brush.verticalGradient(listOf(tone.copy(alpha = 0.32f), Color.Transparent)))
                drawPath(line, tone, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                b.slices.forEachIndexed { i, s -> drawCircle(tone, 3.5.dp.toPx(), Offset(x(i), y(s.value))) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(b.slices.first().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (b.slices.size > 1) {
                Text(b.slices.last().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TransactionsContent(b: TransactionsBlock) {
    val colors = MoneyTrackerTheme.colors
    val day = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }
    if (b.items.isEmpty()) {
        Text("Tidak ada transaksi yang cocok.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        b.items.forEach { t ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${t.categoryName} · ${day.format(Date(t.dateMillis))}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                val income = t.type == TransactionType.INCOME
                Text(
                    (if (income) "+" else "-") + CurrencyFormatter.formatRupiah(t.amount),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (income) colors.income else colors.expense
                )
            }
        }
    }
}

@Composable
private fun WalletsContent(b: WalletsBlock) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        b.wallets.take(8).forEach { w ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    w.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    CurrencyFormatter.formatRupiah(w.balance),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** 1.250.000 -> "1,3 jt": short enough for the middle of a donut. */
private fun compact(v: Long): String = when {
    v >= 1_000_000_000 -> String.format(Locale("in", "ID"), "%.1f M", v / 1e9)
    v >= 1_000_000 -> String.format(Locale("in", "ID"), "%.1f jt", v / 1e6)
    v >= 1_000 -> "${v / 1000} rb"
    else -> v.toString()
}
