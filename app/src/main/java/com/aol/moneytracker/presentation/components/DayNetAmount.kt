package com.aol.moneytracker.presentation.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import kotlin.math.abs

/** Signed net of one day (income minus expense), shown at the right of a date header. */
@Composable
fun DayNetAmount(net: Long) {
    val sign = when {
        net > 0 -> "+ "
        net < 0 -> "- "
        else -> ""
    }
    Text(
        text = sign + CurrencyFormatter.formatRupiah(abs(net)),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
        color = if (net > 0) MoneyTrackerTheme.colors.income else MaterialTheme.colorScheme.onSurfaceVariant
    )
}
