package com.aol.moneytracker.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.domain.model.TransactionType

@Composable
fun SegmentedTypeSwitch(
    selectedType: TransactionType,
    onTypeSelected: (TransactionType) -> Unit,
    modifier: Modifier = Modifier
) {
    val types = listOf(TransactionType.EXPENSE, TransactionType.INCOME)
    val labels = types.map { stringResource(it.labelRes) }

    LiquidSwitcher(
        descriptions = labels,
        selectedIndex = types.indexOf(selectedType),
        onSelect = { onTypeSelected(types[it]) },
        surface = MaterialTheme.colorScheme.background,
        height = 48.dp,
        modifier = modifier.fillMaxWidth()
    ) { index, color ->
        Text(
            text = labels[index],
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1
        )
    }
}
