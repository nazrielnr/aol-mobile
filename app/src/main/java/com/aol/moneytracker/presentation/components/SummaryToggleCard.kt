package com.aol.moneytracker.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.util.CurrencyFormatter

/** Half of the income and expense pair, which also filters the list to its own type. */
@Composable
internal fun SummaryToggleCard(
    title: String,
    amount: Long,
    amountSize: MutableFloatState,
    accentColor: Color,
    shape: Shape,
    selected: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // How faint the other half turns while this one is not the chosen one.
    restingAlpha: Float = 0.45f
) {
    // null = no filter, false = the other half is the filter
    val container by animateColorAsState(
        targetValue = if (selected == true) {
            accentColor.copy(alpha = 0.2f).compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)
        } else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "summary_container"
    )
    val content by animateFloatAsState(
        targetValue = if (selected == false) restingAlpha else 1f,
        label = "summary_content"
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = container,
        border = BorderStroke(
            1.dp,
            if (selected == true) accentColor.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier.liquidTouch(shape)
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer { alpha = content }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val value = CurrencyFormatter.formatRupiah(amount)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = amountSize.floatValue.sp
                ),
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow && amountSize.floatValue > 11f) amountSize.floatValue -= 0.5f }
            )
        }
    }
}
