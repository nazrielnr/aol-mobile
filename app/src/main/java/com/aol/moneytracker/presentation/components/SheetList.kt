package com.aol.moneytracker.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A sheet is drawn with the same page and card colours as the entry screens, such as Catat. */
object SheetColors {
    val container: Color
        @Composable get() = MaterialTheme.colorScheme.background

    val card: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
}

/** A block of rows that nearly touch, with an optional name over it. */
@Composable
fun SheetGroup(
    label: String? = null,
    note: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (label != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (note != null) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content
        )
    }
}

/**
 * One row of a [SheetGroup]: a mark, what it is, a quieter line under it and something at the end.
 * A chosen row is tinted and ticked.
 */
@Composable
fun SheetRow(
    title: String,
    modifier: Modifier = Modifier,
    first: Boolean = true,
    last: Boolean = true,
    subtitle: String? = null,
    selected: Boolean = false,
    titleMaxLines: Int = 1,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val shape = listShape(first, last)
    val color = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f).compositeOver(SheetColors.card)
    } else {
        SheetColors.card
    }
    val body: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            leading?.invoke()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
    if (onClick == null) {
        Surface(
            shape = shape,
            color = color,
            border = softBorder(),
            modifier = modifier.fillMaxWidth(),
            content = body
        )
    } else {
        Surface(
            onClick = onClick,
            shape = shape,
            color = color,
            border = softBorder(),
            modifier = modifier
                .fillMaxWidth()
                .liquidTouch(shape, pull = false),
            content = body
        )
    }
}

/** The sum a sheet is about, set as the amount is on the entry screens: its name, then the figure. */
@Composable
fun SheetHero(
    label: String,
    amount: String?,
    amountColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = if (amount != null) {
                MaterialTheme.typography.labelMedium
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = if (amount != null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (amount != null) {
            val size = when {
                amount.length <= 15 -> 44.sp
                amount.length <= 18 -> 36.sp
                else -> 30.sp
            }
            Text(
                text = amount,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = size,
                    lineHeight = 52.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = amountColor,
                maxLines = 1
            )
        }
    }
}

/** The glass buttons at the foot of a sheet, as tall as the save button of the entry screens. */
@Composable
fun SheetButtons(vararg buttons: LiquidButton) {
    LiquidButtonRow(buttons = buttons.toList(), surfaceColor = SheetColors.container, buttonHeight = 52.dp)
}
