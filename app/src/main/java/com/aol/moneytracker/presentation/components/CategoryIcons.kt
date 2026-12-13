package com.aol.moneytracker.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme

fun getCategoryIcon(key: String): ImageVector {
    return when (key) {
        "restaurant" -> Icons.Default.Restaurant
        "directions_car" -> Icons.Default.DirectionsCar
        "shopping_bag" -> Icons.Default.ShoppingBag
        "receipt_long" -> Icons.AutoMirrored.Filled.ReceiptLong
        "sports_esports" -> Icons.Default.SportsEsports
        "medical_services" -> Icons.Default.MedicalServices
        "school" -> Icons.Default.School
        "account_balance_wallet" -> Icons.Default.AccountBalanceWallet
        "card_giftcard" -> Icons.Default.CardGiftcard
        "trending_up" -> Icons.AutoMirrored.Filled.TrendingUp
        "laptop_mac" -> Icons.Default.LaptopMac
        "storefront" -> Icons.Default.Storefront
        "savings" -> Icons.Default.Savings
        "swap_horiz" -> Icons.Default.SwapHoriz
        "more_horiz" -> Icons.Default.MoreHoriz
        else -> Icons.Default.AttachMoney
    }
}

@Composable
fun getCategoryColor(key: String): androidx.compose.ui.graphics.Color {
    if (key.equals("transfer", ignoreCase = true)) {
        return MaterialTheme.colorScheme.primary
    }
    return MoneyTrackerTheme.colors.categoryColor(key)
}
