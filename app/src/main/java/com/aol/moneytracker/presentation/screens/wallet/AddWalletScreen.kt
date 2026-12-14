package com.aol.moneytracker.presentation.screens.wallet

import com.aol.moneytracker.presentation.components.SmoothShape
import com.aol.moneytracker.presentation.components.cardTilt
import com.aol.moneytracker.presentation.components.WalletPassShape
import com.aol.moneytracker.presentation.components.WalletPass
import com.aol.moneytracker.presentation.components.liquidTouch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.components.FinCategory
import com.aol.moneytracker.presentation.components.FinInstitution
import com.aol.moneytracker.presentation.components.FinInstitutionSelectorSheet
import com.aol.moneytracker.presentation.components.FinLogoMapping
import com.aol.moneytracker.presentation.components.StandardModalBottomSheet
import com.aol.moneytracker.presentation.components.UniversalSubScreenScaffold
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.presentation.components.FormSubmitButton
import com.aol.moneytracker.presentation.components.QuickAmounts
import com.aol.moneytracker.presentation.components.LiquidSwitcher
import com.aol.moneytracker.presentation.components.FinLogoCircleBadge
import com.aol.moneytracker.presentation.components.SoftSurface
import com.aol.moneytracker.presentation.components.FormList
import com.aol.moneytracker.presentation.components.ListRow
import com.aol.moneytracker.presentation.components.ListTextRow
import com.aol.moneytracker.presentation.components.FormIcon
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Payments
import com.aol.moneytracker.presentation.components.SheetGroup
import com.aol.moneytracker.presentation.components.SheetRow

@Composable
fun AddWalletScreen(
    initialWallet: WalletItem? = null,
    canDelete: Boolean = false,
    onBackClick: () -> Unit,
    onSaveWallet: (WalletItem) -> Unit,
    onDeleteWallet: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val appColors = MoneyTrackerTheme.colors
    val isEditMode = initialWallet != null

    val presetCategories = remember {
        listOf(
            "Rekening Utama",
            "Tabungan",
            "Kebutuhan Harian",
            "Dana Darurat",
            "Gaji & Bisnis"
        )
    }

    val initialInstitution = remember(initialWallet) {
        if (initialWallet != null) {
            FinLogoMapping.resolveInstitution(initialWallet.providerKey)
        } else {
            FinLogoMapping.banks.first()
        }
    }

    var selectedInstitution by remember(initialWallet) { mutableStateOf(initialInstitution) }
    var activeCategoryTab by remember(initialWallet) { mutableStateOf(initialInstitution.category) }
    var isInstitutionSelectorOpen by remember { mutableStateOf(false) }
    var isAccountCategorySheetOpen by remember { mutableStateOf(false) }

    // Custom Wallet Name (Optional: when left blank, defaults to the official Bank/E-Wallet name)
    var walletName by remember(initialWallet) {
        mutableStateOf(initialWallet?.customLabelOrNull(context) ?: "")
    }

    val initialCategoryString = remember(initialWallet) {
        if (initialWallet != null) {
            initialWallet.customType ?: context.getString(initialWallet.typeRes)
        } else {
            presetCategories.first()
        }
    }

    var isCustomCategory by remember(initialWallet) {
        mutableStateOf(initialCategoryString !in presetCategories)
    }
    var selectedPresetCategory by remember(initialWallet) {
        mutableStateOf(
            if (initialCategoryString in presetCategories) initialCategoryString else presetCategories.first()
        )
    }
    var customCategoryText by remember(initialWallet) {
        mutableStateOf(
            if (initialCategoryString !in presetCategories) initialCategoryString else ""
        )
    }

    val customFallback = stringResource(R.string.wallet_custom_option)
    val resolvedCategory = if (isCustomCategory) {
        customCategoryText.trim().ifBlank { customFallback }
    } else {
        selectedPresetCategory
    }

    val officialBankName = resolveOfficialBankName(selectedInstitution.id, selectedInstitution.displayName)
    val customWalletName = walletName.trim().takeIf {
        it.isNotBlank() &&
            !it.equals(officialBankName, ignoreCase = true) &&
            !it.equals(selectedInstitution.displayName, ignoreCase = true)
    }

    var rawBalance by remember(initialWallet) {
        mutableStateOf(initialWallet?.balance?.toString() ?: "")
    }
    var showCategoryOnCard by remember(initialWallet) {
        mutableStateOf(initialWallet?.showCategoryOnCard ?: true)
    }

    var cardDesign by rememberSaveable(initialWallet?.id) { mutableStateOf(initialWallet?.cardDesign) }
    var isDesignSheetOpen by remember { mutableStateOf(false) }

    val parsedBalance = CurrencyFormatter.parseAmount(rawBalance)
    val listState = rememberLazyListState()

    UniversalSubScreenScaffold(
        title = if (isEditMode) {
            stringResource(R.string.wallet_edit_title)
        } else {
            stringResource(R.string.wallet_new_account_title)
        },
        onBackClick = onBackClick,
        isScrolledOverride = listState.canScrollBackward,
        bottomBar = { navigationBarHeight ->
            FormSubmitButton(
                text = stringResource(R.string.action_save),
                enabled = true,
                bottomInset = navigationBarHeight
            ) {
                val updatedGradient = FinLogoMapping.resolveCardGradient(
                    context,
                    selectedInstitution.id,
                    appColors.isDark
                )
                if (initialWallet != null) {
                    onSaveWallet(
                        initialWallet.copy(
                            providerKey = selectedInstitution.id,
                            typeRes = selectedInstitution.category.labelRes,
                            gradientColors = updatedGradient,
                            icon = selectedInstitution.fallbackIcon,
                            balance = parsedBalance,
                            customName = customWalletName,
                            customType = resolvedCategory,
                            showCategoryOnCard = showCategoryOnCard,
                            cardDesign = cardDesign
                        )
                    )
                } else {
                    onSaveWallet(
                        WalletItem(
                            id = "${selectedInstitution.id}_${System.currentTimeMillis()}",
                            providerKey = selectedInstitution.id,
                            nameRes = R.string.wallet_bca_name,
                            accountNumberRes = R.string.wallet_bca_number,
                            balance = parsedBalance,
                            typeRes = selectedInstitution.category.labelRes,
                            gradientColors = updatedGradient,
                            icon = selectedInstitution.fallbackIcon,
                            customName = customWalletName,
                            customType = resolvedCategory,
                            showCategoryOnCard = showCategoryOnCard,
                            cardDesign = cardDesign
                        )
                    )
                }
            }
        }
    ) { contentPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Live Wallet Card Preview at Top
            item {
                LiveWalletPreviewCard(
                    institution = selectedInstitution,
                    customWalletName = customWalletName,
                    bankName = officialBankName,
                    accountType = resolvedCategory,
                    balance = parsedBalance,
                    showCategoryOnCard = showCategoryOnCard,
                    design = cardDesign
                )
            }

            item {
                val types = listOf(
                    FinCategory.BANK, FinCategory.EWALLET, FinCategory.EMONEY, FinCategory.CASH
                )
                val labels = listOf(
                    stringResource(R.string.wallet_category_tab_bank),
                    stringResource(R.string.wallet_category_tab_ewallet),
                    stringResource(R.string.wallet_category_tab_emoney),
                    stringResource(R.string.wallet_category_tab_cash)
                )
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    LiquidSwitcher(
                        descriptions = labels,
                        selectedIndex = types.indexOf(activeCategoryTab).coerceAtLeast(0),
                        onSelect = { index ->
                            val category = types[index]
                            activeCategoryTab = category
                            if (category == FinCategory.CASH) {
                                selectedInstitution = FinLogoMapping.cashInstitution
                            } else if (selectedInstitution.category != category) {
                                FinLogoMapping.byCategory(category).firstOrNull()?.let { selectedInstitution = it }
                            }
                        },
                        surface = MaterialTheme.colorScheme.background,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { index, color ->
                        Text(
                            text = labels[index],
                            style = MaterialTheme.typography.labelLarge,
                            color = color,
                            // "Kartu Elektronik" needs a second line in its quarter of the switcher.
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            item {
                val balanceLabel = if (isEditMode) {
                    stringResource(R.string.wallet_config_balance_label)
                } else {
                    stringResource(R.string.wallet_new_account_initial_balance)
                }
                // Cash has no institution to choose.
                val hasInstitution = activeCategoryTab != FinCategory.CASH
                FormList {
                    if (hasInstitution) {
                        ListRow(
                            title = selectedInstitution.displayName,
                            subtitle = stringResource(
                                if (activeCategoryTab == FinCategory.EMONEY) R.string.wallet_emoney_type
                                else R.string.wallet_config_provider_label
                            ),
                            last = false,
                            leading = { FinLogoCircleBadge(idOrName = selectedInstitution.id, size = 44.dp) },
                            onClick = { isInstitutionSelectorOpen = true }
                        )
                    }
                    ListRow(
                        title = cardDesignName(cardDesign, selectedInstitution.id),
                        subtitle = stringResource(R.string.wallet_design_label),
                        first = !hasInstitution,
                        last = false,
                        leading = { FormIcon(Icons.Outlined.CreditCard) },
                        onClick = { isDesignSheetOpen = true }
                    )
                    ListTextRow(
                        value = walletName,
                        onValueChange = { walletName = it },
                        icon = Icons.Outlined.Edit,
                        first = false,
                        last = false,
                        placeholder = stringResource(R.string.wallet_name_optional)
                    )
                    ListTextRow(
                        value = rawBalance,
                        onValueChange = { rawBalance = it },
                        icon = Icons.Outlined.Payments,
                        first = false,
                        last = false,
                        placeholder = balanceLabel,
                        amount = true
                    )
                    ListRow(
                        title = resolvedCategory,
                        subtitle = stringResource(R.string.wallet_config_type_label),
                        first = false,
                        last = false,
                        leading = { FormIcon(Icons.Outlined.Sell) },
                        onClick = { isAccountCategorySheetOpen = true }
                    )
                    if (isCustomCategory) {
                        ListTextRow(
                            value = customCategoryText,
                            onValueChange = { customCategoryText = it },
                            icon = Icons.Outlined.Edit,
                            first = false,
                            last = false,
                            placeholder = stringResource(R.string.wallet_custom_category_hint)
                        )
                    }
                    SoftSurface(
                        shape = RoundedCornerShape(6.dp, 6.dp, 22.dp, 22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AddWalletSwitchRow(
                            title = stringResource(R.string.wallet_show_category),
                            checked = showCategoryOnCard,
                            onCheckedChange = { showCategoryOnCard = it }
                        )
                    }
                }
            }

            item {
                QuickAmounts(
                    listOf("+100rb" to 100_000L, "+500rb" to 500_000L, "+1jt" to 1_000_000L, "+5jt" to 5_000_000L)
                        .map { (label, delta) ->
                            label to {
                                rawBalance = (CurrencyFormatter.parseAmount(rawBalance) + delta)
                                    .coerceAtMost(999_999_999_999L).toString()
                            }
                        }
                )
            }

            // 4. Optional Delete Account Row in Edit Mode
            if (isEditMode && canDelete && initialWallet != null && onDeleteWallet != null) {
                item {
                    Surface(
                        onClick = { onDeleteWallet(initialWallet.id) },
                        shape = SmoothShape(20.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp).liquidTouch(SmoothShape(20.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.wallet_delete),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom Modal Selector for Bank or E-Wallet (built on Amaya's StandardModalBottomSheet)
    if (isInstitutionSelectorOpen && activeCategoryTab != FinCategory.CASH) {
        FinInstitutionSelectorSheet(
            category = activeCategoryTab,
            selectedInstitutionId = selectedInstitution.id,
            onSelect = { inst ->
                selectedInstitution = inst
            },
            onDismiss = { isInstitutionSelectorOpen = false }
        )
    }

    if (isDesignSheetOpen) {
        CardDesignSheet(
            selected = cardDesign,
            providerKey = selectedInstitution.id,
            onSelect = { cardDesign = it },
            onDismiss = { isDesignSheetOpen = false }
        )
    }

    // Bottom Modal Selector for Kategori Akun
    if (isAccountCategorySheetOpen) {
        StandardModalBottomSheet(
            onDismissRequest = { isAccountCategorySheetOpen = false },
            title = stringResource(R.string.wallet_config_type_label),
            scrollable = true
        ) {
            SheetGroup {
                val allCategoryChoices = presetCategories + stringResource(R.string.wallet_custom_option)
                allCategoryChoices.forEachIndexed { index, option ->
                    val isCustomOption = index == allCategoryChoices.lastIndex
                    SheetRow(
                        title = option,
                        first = index == 0,
                        last = index == allCategoryChoices.lastIndex,
                        selected = if (isCustomOption) {
                            isCustomCategory
                        } else {
                            !isCustomCategory && selectedPresetCategory == option
                        },
                        onClick = {
                            if (isCustomOption) {
                                isCustomCategory = true
                            } else {
                                isCustomCategory = false
                                selectedPresetCategory = option
                            }
                            dismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveWalletPreviewCard(
    institution: FinInstitution,
    customWalletName: String?,
    bankName: String,
    accountType: String,
    balance: Long,
    showCategoryOnCard: Boolean,
    design: String?
) {
    // The same card as in the wallet.
    WalletPass(
        providerKey = institution.id,
        title = customWalletName ?: bankName,
        balance = com.aol.moneytracker.util.BalanceVisibility.format(balance),
        footerEnd = accountType.takeIf { showCategoryOnCard && it.isNotBlank() },
        design = design,
        name = customWalletName,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .cardTilt()
            .liquidTouch(WalletPassShape, pull = false)
    )
}

@Composable
private fun AddWalletSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            modifier = Modifier.scale(0.85f)
        )
    }
}
