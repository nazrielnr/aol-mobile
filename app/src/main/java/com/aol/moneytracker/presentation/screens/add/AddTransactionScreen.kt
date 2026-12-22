package com.aol.moneytracker.presentation.screens.add

import com.aol.moneytracker.presentation.components.label
import androidx.compose.material.icons.outlined.CalendarToday
import com.aol.moneytracker.presentation.components.SmoothShape
import com.aol.moneytracker.presentation.components.ControlHeight
import com.aol.moneytracker.util.LanguageManager
import java.util.Date
import java.text.SimpleDateFormat
import java.text.DateFormatSymbols
import com.aol.moneytracker.presentation.components.liquidTouch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.PurchasedItem
import com.aol.moneytracker.presentation.components.SegmentedTypeSwitch
import com.aol.moneytracker.presentation.components.StandardModalBottomSheet
import com.aol.moneytracker.presentation.components.TransactionLocationData
import com.aol.moneytracker.presentation.components.TransactionLocationMapCard
import com.aol.moneytracker.presentation.components.TransactionRichMetaCodec
import com.aol.moneytracker.presentation.components.UniversalSubScreenScaffold
import com.aol.moneytracker.presentation.components.getCategoryColor
import com.aol.moneytracker.presentation.components.getCategoryIcon
import com.aol.moneytracker.presentation.screens.wallet.WalletItem
import com.aol.moneytracker.presentation.screens.wallet.WalletTransferPolicy
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.util.DateFormatter
import java.util.Calendar
import com.aol.moneytracker.presentation.components.AmountHero
import com.aol.moneytracker.presentation.components.QuickAmounts
import com.aol.moneytracker.presentation.components.FormChip
import com.aol.moneytracker.presentation.components.WalletPickerSheet
import com.aol.moneytracker.presentation.components.FormSubmitButton
import com.aol.moneytracker.presentation.components.PickTile
import com.aol.moneytracker.presentation.components.WalletTiles
import com.aol.moneytracker.presentation.components.WalletTile
import com.aol.moneytracker.presentation.components.FormList
import com.aol.moneytracker.presentation.components.ListRow
import com.aol.moneytracker.presentation.components.ListTextRow
import com.aol.moneytracker.presentation.components.FormIcon
import androidx.compose.material.icons.outlined.Edit
import com.aol.moneytracker.presentation.components.SheetButtons
import com.aol.moneytracker.presentation.components.SheetColors
import com.aol.moneytracker.presentation.components.SheetGroup
import com.aol.moneytracker.presentation.components.SheetRow
import com.aol.moneytracker.presentation.components.LiquidButton
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Map
import androidx.compose.ui.text.input.ImeAction
import com.aol.moneytracker.presentation.components.ModalTopBarButton
import com.aol.moneytracker.presentation.components.SoftSurface

@Composable
fun AddTransactionScreen(
    wallets: List<WalletItem>,
    isEditMode: Boolean = false,
    editingTransactionId: Long = 0L,
    initialTitle: String = "",
    initialAmount: Long = 0L,
    initialType: TransactionType = TransactionType.EXPENSE,
    initialCategoryId: String? = null,
    initialWalletId: String? = null,
    initialToWalletId: String? = null,
    initialDateMillis: Long = System.currentTimeMillis(),
    initialNote: String = "",
    onBackClick: () -> Unit,
    onSave: (Transaction) -> Unit
) {
    val context = LocalContext.current
    val appColors = MoneyTrackerTheme.colors

    val isTransferMode = initialCategoryId.equals("transfer", ignoreCase = true)

    val initialRichMeta = remember(initialNote, initialTitle, initialAmount, initialCategoryId, initialType) {
        if (initialNote.isNotBlank() || isEditMode || initialTitle.isNotBlank()) {
            TransactionRichMetaCodec.decodeOrDefault(
                rawNote = initialNote,
                title = initialTitle,
                amount = initialAmount,
                categoryId = initialCategoryId,
                type = initialType
            )
        } else {
            com.aol.moneytracker.presentation.components.TransactionRichMeta(
                items = emptyList(),
                location = null,
                plainNote = ""
            )
        }
    }

    var type by remember { mutableStateOf(initialType) }
    var rawAmount by remember { mutableStateOf(if (initialAmount > 0L) initialAmount.toString() else "") }
    var title by remember { mutableStateOf(initialTitle) }
    var note by remember { mutableStateOf(initialRichMeta.plainNote) }
    var dateMillis by remember { mutableLongStateOf(initialDateMillis) }

    val purchasedItems = remember {
        mutableStateListOf<PurchasedItem>().apply {
            addAll(initialRichMeta.items)
        }
    }
    var selectedLocation by remember {
        mutableStateOf(
            if (isTransferMode) null
            else initialRichMeta.location
        )
    }
    var showNote by rememberSaveable { mutableStateOf(note.isNotBlank()) }

    var selectedCategoryId by remember {
        mutableStateOf(
            when {
                isTransferMode -> "transfer"
                !initialCategoryId.isNullOrBlank() -> initialCategoryId
                type == TransactionType.EXPENSE -> Category.expense().first().id
                else -> Category.income().first().id
            }
        )
    }

    var selectedWalletId by remember(wallets) {
        mutableStateOf(
            initialWalletId?.takeIf { id -> wallets.any { it.id == id } }
                ?: wallets.firstOrNull()?.id.orEmpty()
        )
    }

    var selectedToWalletId by remember(wallets) {
        mutableStateOf(
            initialToWalletId?.takeIf { id -> wallets.any { it.id == id } }
                ?: wallets.getOrNull(1)?.id
                ?: wallets.firstOrNull()?.id.orEmpty()
        )
    }

    val selectedWallet = wallets.firstOrNull { it.id == selectedWalletId } ?: wallets.first()
    val selectedToWallet = wallets.firstOrNull { it.id == selectedToWalletId }
        ?: wallets.firstOrNull { it.id != selectedWallet.id }
        ?: wallets.first()

    var isCategorySheetOpen by remember { mutableStateOf(false) }
    var isWalletSheetOpen by remember { mutableStateOf(false) }
    var isToWalletSheetOpen by remember { mutableStateOf(false) }
    var isDateSheetOpen by remember { mutableStateOf(false) }
    var dateTimeSheetInitialTab by remember { mutableIntStateOf(0) }
    var isItemSheetOpen by remember { mutableStateOf(false) }
    var editingItemIndex by remember { mutableIntStateOf(-1) }
    var isLocationSheetOpen by remember { mutableStateOf(false) }

    val parsedAmount = CurrencyFormatter.parseAmount(rawAmount)

    // In Edit mode on the same wallet, account for existing balance if needed, or validate cleanly
    val effectiveAvailableBalance = remember(selectedWallet, isEditMode, initialWalletId, initialAmount, initialType, type) {
        if (isEditMode && selectedWallet.id == initialWalletId && initialType == TransactionType.EXPENSE) {
            selectedWallet.balance + initialAmount
        } else {
            selectedWallet.balance
        }
    }

    val isExpenseOrTransfer = isTransferMode || type == TransactionType.EXPENSE
    val isInsufficientBalance = isExpenseOrTransfer && parsedAmount > 0L && parsedAmount > effectiveAvailableBalance
    val isValid = parsedAmount > 0L &&
        (isTransferMode || title.isNotBlank()) &&
        (!isTransferMode || WalletTransferPolicy.hasDistinctWallets(selectedWallet.id, selectedToWallet.id)) &&
        !isInsufficientBalance

    val selectedCategory = Category.findCategory(selectedCategoryId, type)
    val listState = rememberLazyListState()

    UniversalSubScreenScaffold(
        title = if (isEditMode) stringResource(R.string.add_tx_edit_title) else stringResource(R.string.add_tx_title),
        onBackClick = onBackClick,
        isScrolledOverride = listState.canScrollBackward,
        bottomBar = { bottomInset ->
            FormSubmitButton(
                text = stringResource(
                    when {
                        parsedAmount <= 0L -> R.string.form_need_amount
                        isInsufficientBalance -> R.string.form_need_balance
                        !isTransferMode && title.isBlank() -> R.string.form_need_title
                        !isValid -> R.string.form_need_accounts
                        else -> R.string.action_save
                    }
                ),
                enabled = isValid,
                bottomInset = bottomInset
            ) {
                val toName = selectedToWallet.bankWithCustomBracket(context)

                val plainCategoryName = if (isTransferMode) {
                    context.getString(R.string.wallet_action_transfer)
                } else {
                    selectedCategory.customName ?: context.getString(selectedCategory.nameRes)
                }

                val finalTitle = if (isTransferMode && title.isBlank()) {
                    context.getString(R.string.transfer_to_title, toName)
                } else {
                    title.trim()
                }

                val encodedNote = if (isTransferMode) {
                    note.trim()
                } else {
                    TransactionRichMetaCodec.encode(
                        items = purchasedItems.toList(),
                        location = selectedLocation,
                        plainNote = note.trim()
                    )
                }

                onSave(
                    Transaction(
                        id = editingTransactionId,
                        title = finalTitle,
                        amount = parsedAmount,
                        type = if (isTransferMode) TransactionType.EXPENSE else type,
                        categoryId = if (isTransferMode) "transfer" else selectedCategoryId,
                        categoryName = plainCategoryName,
                        dateMillis = dateMillis,
                        note = encodedNote,
                        walletId = selectedWallet.id,
                        toWalletId = if (isTransferMode) selectedToWallet.id else null
                    )
                )
            }
        }
    ) { contentPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isTransferMode) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        SegmentedTypeSwitch(
                            selectedType = type,
                            onTypeSelected = { newType ->
                                type = newType
                                val defaultCat = if (newType == TransactionType.INCOME) {
                                    Category.income().first()
                                } else {
                                    Category.expense().first()
                                }
                                selectedCategoryId = defaultCat.id
                            }
                        )
                    }
                }
            }

            item {
                AmountHero(
                    raw = rawAmount,
                    onRawChange = { rawAmount = it },
                    label = stringResource(
                        when {
                            isTransferMode -> R.string.wallet_transfer_amount_label
                            type == TransactionType.EXPENSE -> R.string.form_amount_expense
                            else -> R.string.form_amount_income
                        }
                    ),
                    color = when {
                        isTransferMode -> MaterialTheme.colorScheme.onSurface
                        type == TransactionType.EXPENSE -> appColors.expense
                        else -> appColors.income
                    },
                    error = if (isInsufficientBalance) {
                        stringResource(
                            R.string.error_insufficient_balance,
                            selectedWallet.bankWithCustomBracket(context),
                            CurrencyFormatter.formatRupiah(parsedAmount - effectiveAvailableBalance)
                        )
                    } else null,
                    autoFocus = !isEditMode && initialAmount == 0L,
                )
            }

            item {
                QuickAmounts(
                    listOf("+10rb" to 10_000L, "+20rb" to 20_000L, "+50rb" to 50_000L, "+100rb" to 100_000L)
                        .map { (label, delta) ->
                            label to {
                                rawAmount = (CurrencyFormatter.parseAmount(rawAmount) + delta)
                                    .coerceAtMost(999_999_999_999L).toString()
                            }
                        }
                )
            }

            val balanceAfter = if (parsedAmount > 0L) {
                if (isExpenseOrTransfer) {
                    (effectiveAvailableBalance - parsedAmount).coerceAtLeast(0L)
                } else {
                    effectiveAvailableBalance + parsedAmount
                }
            } else null

            if (isTransferMode) {
                item {
                    // When editing, the destination already holds this transfer.
                    val toBalance = if (isEditMode && selectedToWallet.id == initialToWalletId) {
                        selectedToWallet.balance - initialAmount
                    } else {
                        selectedToWallet.balance
                    }
                    WalletTiles(
                        onSwap = {
                            val temp = selectedWalletId
                            selectedWalletId = selectedToWalletId
                            selectedToWalletId = temp
                        },
                        from = { tile ->
                            WalletTile(
                                role = stringResource(R.string.transfer_from_label),
                                wallet = selectedWallet,
                                balance = effectiveAvailableBalance,
                                projected = balanceAfter,
                                projectedColor = appColors.expense,
                                onClick = { isWalletSheetOpen = true },
                                modifier = tile
                            )
                        },
                        to = { tile ->
                            WalletTile(
                                role = stringResource(R.string.transfer_to_label),
                                wallet = selectedToWallet,
                                balance = toBalance,
                                projected = if (parsedAmount > 0L) toBalance + parsedAmount else null,
                                projectedColor = appColors.income,
                                onClick = { isToWalletSheetOpen = true },
                                modifier = tile
                            )
                        }
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WalletTile(
                            wallet = selectedWallet,
                            balance = effectiveAvailableBalance,
                            projected = balanceAfter,
                            projectedColor = if (isExpenseOrTransfer) appColors.expense else appColors.income,
                            onClick = { isWalletSheetOpen = true },
                            modifier = Modifier.weight(1f)
                        )
                        val categoryColor = getCategoryColor(selectedCategory.id)
                        PickTile(
                            title = selectedCategory.label(),
                            subtitle = stringResource(R.string.add_tx_category_label),
                            leading = {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(categoryColor.copy(alpha = 0.16f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = getCategoryIcon(selectedCategory.iconKey),
                                        contentDescription = null,
                                        tint = categoryColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            onClick = { isCategorySheetOpen = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // What it was and when, as one block like a day in the history.
            item {
                FormList {
                    ListTextRow(
                        value = title,
                        onValueChange = { title = it },
                        icon = Icons.Outlined.Edit,
                        last = false,
                        placeholder = if (isTransferMode) {
                            stringResource(R.string.transfer_to_title, selectedToWallet.bankWithCustomBracket(context))
                        } else {
                            stringResource(R.string.form_title_required)
                        }
                    )
                    ListRow(
                        title = remember(dateMillis) { formatFullDayDate(dateMillis) },
                        subtitle = stringResource(R.string.add_tx_time_label),
                        first = false,
                        last = !showNote,
                        leading = { FormIcon(Icons.Outlined.CalendarToday) },
                        onClick = {
                            dateTimeSheetInitialTab = 0
                            isDateSheetOpen = true
                        },
                        trailing = {
                            FormChip(
                                label = DateFormatter.formatTime(dateMillis),
                                onClick = {
                                    dateTimeSheetInitialTab = 1
                                    isDateSheetOpen = true
                                },
                                modifier = Modifier.width(68.dp)
                            )
                        }
                    )
                    if (showNote) {
                        ListTextRow(
                            value = note,
                            onValueChange = { note = it },
                            icon = Icons.Outlined.Description,
                            first = false,
                            placeholder = stringResource(R.string.add_tx_note_placeholder)
                        )
                    }
                }
            }

            // The extras: items already added, then what can still be added.
            val extras = buildList<Triple<Int, ImageVector, () -> Unit>> {
                if (!isTransferMode) {
                    add(Triple(R.string.form_add_item, Icons.Outlined.ShoppingBag) {
                        editingItemIndex = -1
                        isItemSheetOpen = true
                    })
                }
                if (!isTransferMode && selectedLocation == null) {
                    add(Triple(R.string.form_add_location, Icons.Outlined.LocationOn) {
                        isLocationSheetOpen = true
                    })
                }
                if (!showNote) {
                    add(Triple(R.string.form_add_note, Icons.Outlined.Description) { showNote = true })
                }
            }
            val items = if (isTransferMode) emptyList<PurchasedItem>() else purchasedItems.toList()
            if (items.isNotEmpty() || extras.isNotEmpty()) {
                // The items are a named list of their own, apart from what can still be added.
                if (items.isNotEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            SheetGroup(
                                label = stringResource(R.string.add_tx_items_label),
                                note = "${items.sumOf { it.qty.coerceAtLeast(1) }} Item"
                            ) {
                                items.forEachIndexed { index, item ->
                                    TxItemRow(
                                        item = item,
                                        first = index == 0,
                                        last = index == items.lastIndex,
                                        onClick = {
                                            editingItemIndex = index
                                            isItemSheetOpen = true
                                        },
                                        onRemove = {
                                            purchasedItems.removeAt(index)
                                            val newSum = purchasedItems.sumOf { it.subtotal }
                                            if (newSum > 0L) rawAmount = newSum.toString()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                if (extras.isNotEmpty()) {
                    item {
                        FormList {
                            extras.forEachIndexed { index, (label, icon, onClick) ->
                                ListRow(
                                    title = stringResource(label),
                                    first = index == 0,
                                    last = index == extras.lastIndex,
                                    leading = { FormIcon(icon) },
                                    onClick = onClick,
                                    trailing = {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (!isTransferMode) {
                selectedLocation?.let { location ->
                    item {
                        TransactionLocationMapCard(
                            location = location,
                            onClick = { isLocationSheetOpen = true },
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                }
            }
        }
    }

    // Modal 1: Pilih Kategori (Clean List inside StandardModalBottomSheet)
    if (isCategorySheetOpen) {
        val categories = if (type == TransactionType.INCOME) {
            Category.income()
        } else {
            Category.expense()
        }

        StandardModalBottomSheet(
            onDismissRequest = { isCategorySheetOpen = false },
            title = stringResource(R.string.pick_category),
            scrollable = true
        ) {
            SheetGroup {
                categories.forEachIndexed { index, cat ->
                    SheetRow(
                        title = cat.label(),
                        first = index == 0,
                        last = index == categories.lastIndex,
                        selected = cat.id == selectedCategoryId,
                        onClick = {
                            selectedCategoryId = cat.id
                            dismiss()
                        },
                        leading = { FormIcon(getCategoryIcon(cat.iconKey), getCategoryColor(cat.id)) }
                    )
                }
            }
        }
    }

    // Modal 2: Pilih Rekening / Wallet
    if (isWalletSheetOpen) {
        WalletPickerSheet(
            title = stringResource(R.string.pick_account),
            wallets = wallets,
            selectedWalletId = selectedWallet.id,
            onSelect = { picked ->
                if (isTransferMode && picked.id == selectedToWalletId) {
                    selectedToWalletId = selectedWalletId
                }
                selectedWalletId = picked.id
            },
            onDismiss = { isWalletSheetOpen = false }
        )
    }

    // Modal 2B: Pilih Rekening Tujuan (when editing Transfer)
    if (isToWalletSheetOpen) {
        WalletPickerSheet(
            title = stringResource(R.string.pick_account_to),
            wallets = wallets,
            selectedWalletId = selectedToWallet.id,
            onSelect = { picked ->
                if (picked.id == selectedWalletId) {
                    selectedWalletId = selectedToWalletId
                }
                selectedToWalletId = picked.id
            },
            onDismiss = { isToWalletSheetOpen = false }
        )
    }

    // Modal 3: Pilih Tanggal & Waktu Transaksi (Native In-Sheet Calendar & Time Picker)
    if (isDateSheetOpen) {
        TxDateTimePickerSheet(
            initialMillis = dateMillis,
            initialTab = dateTimeSheetInitialTab,
            onConfirm = { updatedMillis ->
                dateMillis = updatedMillis
            },
            onDismiss = { isDateSheetOpen = false }
        )
    }

    // Modal 4: Tambah / Ubah Item Barang atau Pesanan
    if (isItemSheetOpen) {
        val existingItem = purchasedItems.getOrNull(editingItemIndex)
        TxPurchasedItemEditorSheet(
            initialItem = existingItem,
            onSaveItem = { savedItem ->
                if (editingItemIndex in purchasedItems.indices) {
                    purchasedItems[editingItemIndex] = savedItem
                } else {
                    purchasedItems.add(savedItem)
                }
                val totalItemsAmount = purchasedItems.sumOf { it.subtotal }
                if (totalItemsAmount > 0L) {
                    rawAmount = totalItemsAmount.toString()
                }
                if (title.isBlank()) {
                    title = savedItem.name
                }
                isItemSheetOpen = false
            },
            onDismiss = { isItemSheetOpen = false }
        )
    }

    // Modal 5: Pilih / Ubah Lokasi Pembayaran (Maps)
    if (isLocationSheetOpen) {
        TxLocationPickerSheet(
            currentLocation = selectedLocation,
            onSelectLocation = { newLoc ->
                selectedLocation = newLoc
                isLocationSheetOpen = false
            },
            onDismiss = { isLocationSheetOpen = false }
        )
    }
}

private fun isSameCalendarDay(millisA: Long, millisB: Long): Boolean {
    val calA = Calendar.getInstance().apply { timeInMillis = millisA }
    val calB = Calendar.getInstance().apply { timeInMillis = millisB }
    return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
        calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}

private fun getDayOffsetFromToday(targetMillis: Long): Int? {
    val today = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = targetMillis }
    for (offset in 0 downTo -2) {
        val check = (today.clone() as Calendar).apply {
            if (offset != 0) add(Calendar.DAY_OF_YEAR, offset)
        }
        if (check.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            check.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        ) {
            return offset
        }
    }
    return null
}

private fun formatFullDayDate(millis: Long): String =
    SimpleDateFormat("EEEE, d MMM yyyy", LanguageManager.getActiveLocale()).format(Date(millis))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TxDateTimePickerSheet(
    initialMillis: Long,
    initialTab: Int,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val initialCal = remember(initialMillis) {
        Calendar.getInstance().apply { timeInMillis = initialMillis }
    }

    var displayedYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }

    val timePickerState = rememberTimePickerState(
        initialHour = initialCal.get(Calendar.HOUR_OF_DAY),
        initialMinute = initialCal.get(Calendar.MINUTE),
        is24Hour = true
    )

    val monthNames = remember { DateFormatSymbols(LanguageManager.getActiveLocale()).months }

    fun buildMillisWithTime(hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            timeInMillis = initialMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }.timeInMillis
    }

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialTab == 0) stringResource(R.string.pick_date) else stringResource(R.string.pick_time),
        scrollable = true,
        footer = if (initialTab == 1) {
            {
                SheetButtons(
                    LiquidButton(
                        label = stringResource(R.string.action_cancel),
                        icon = Icons.Default.Close,
                        containerColor = SheetColors.card,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = { dismiss() }
                    ),
                    LiquidButton(
                        label = stringResource(R.string.action_save),
                        icon = Icons.Default.Check,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        prominent = true,
                        onClick = {
                            onConfirm(buildMillisWithTime(timePickerState.hour, timePickerState.minute))
                            dismiss()
                        }
                    )
                )
            }
        } else null
    ) {
        if (initialTab == 0) {
            // MODE 0: 1-TAP CALENDAR DATE PICKER (tapping any chip or day immediately selects & closes)
            val currentDayOffset = getDayOffsetFromToday(initialMillis)
            val datePresets = listOf(
                stringResource(R.string.date_today) to 0,
                stringResource(R.string.date_yesterday) to -1,
                stringResource(R.string.date_two_days_ago) to -2
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                datePresets.forEach { (label, offset) ->
                    FormChip(
                        label = label,
                        selected = currentDayOffset == offset,
                        onClick = {
                            val target = Calendar.getInstance().apply {
                                if (offset != 0) add(Calendar.DAY_OF_YEAR, offset)
                                set(Calendar.HOUR_OF_DAY, initialCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, initialCal.get(Calendar.MINUTE))
                            }
                            onConfirm(target.timeInMillis)
                            dismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Month Calendar Grid Card
            SoftSurface(shape = SmoothShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    // Month Navigation Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                if (displayedMonth == 0) {
                                    displayedMonth = 11
                                    displayedYear -= 1
                                } else {
                                    displayedMonth -= 1
                                }
                            },
                            modifier = Modifier.size(ControlHeight).liquidTouch(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_prev_month),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "${monthNames[displayedMonth]} $displayedYear",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        IconButton(
                            onClick = {
                                if (displayedMonth == 11) {
                                    displayedMonth = 0
                                    displayedYear += 1
                                } else {
                                    displayedMonth += 1
                                }
                            },
                            modifier = Modifier.size(ControlHeight).liquidTouch(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_month),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Day-of-week Headers (Sen..Min)
                    // Monday first: java.util numbers the week from Sunday = 1.
                    val weekdays = DateFormatSymbols(LanguageManager.getActiveLocale()).shortWeekdays
                    val dayHeaders = listOf(2, 3, 4, 5, 6, 7, 1).map { weekdays[it] }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        dayHeaders.forEach { d ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = d,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val monthCal = remember(displayedYear, displayedMonth) {
                        Calendar.getInstance().apply {
                            set(Calendar.YEAR, displayedYear)
                            set(Calendar.MONTH, displayedMonth)
                            set(Calendar.DAY_OF_MONTH, 1)
                        }
                    }
                    val firstDayOfWeekMondayZero =
                        ((monthCal.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY) + 7) % 7
                    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    val totalCells = ((firstDayOfWeekMondayZero + daysInMonth + 6) / 7) * 7
                    val todayCal = remember { Calendar.getInstance() }

                    val rows = totalCells / 7
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                        ) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val dayNum = cellIndex - firstDayOfWeekMondayZero + 1
                                if (dayNum in 1..daysInMonth) {
                                    val isSelectedDay =
                                        initialCal.get(Calendar.YEAR) == displayedYear &&
                                            initialCal.get(Calendar.MONTH) == displayedMonth &&
                                            initialCal.get(Calendar.DAY_OF_MONTH) == dayNum

                                    val isToday =
                                        todayCal.get(Calendar.YEAR) == displayedYear &&
                                            todayCal.get(Calendar.MONTH) == displayedMonth &&
                                            todayCal.get(Calendar.DAY_OF_MONTH) == dayNum

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            onClick = {
                                                val updated = Calendar.getInstance().apply {
                                                    timeInMillis = initialMillis
                                                    set(Calendar.YEAR, displayedYear)
                                                    set(Calendar.MONTH, displayedMonth)
                                                    set(Calendar.DAY_OF_MONTH, dayNum)
                                                }
                                                onConfirm(updated.timeInMillis)
                                                dismiss()
                                            },
                                            shape = CircleShape,
                                            color = if (isSelectedDay) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Transparent
                                            },
                                            border = if (isToday && !isSelectedDay) {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.88f))
                                            } else null,
                                            modifier = Modifier.size(38.dp).liquidTouch(CircleShape)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (isSelectedDay || isToday) FontWeight.Bold else FontWeight.Medium,
                                                        fontSize = 14.sp
                                                    ),
                                                    color = when {
                                                        isSelectedDay -> MaterialTheme.colorScheme.onPrimary
                                                        isToday -> MaterialTheme.colorScheme.primary
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // MODE 1: NATIVE M3 ANALOG DIAL + DIGITAL HEADER TIME PICKER + QUICK PRESETS
            val quickTimes = listOf(
                Triple("Sekarang", -1, -1),
                Triple("08:00", 8, 0),
                Triple("12:30", 12, 30),
                Triple("19:00", 19, 0)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickTimes.forEach { (label, h, m) ->
                    FormChip(
                        label = label,
                        selected = h >= 0 && timePickerState.hour == h && timePickerState.minute == m,
                        onClick = {
                            val now = Calendar.getInstance()
                            val targetH = if (h < 0) now.get(Calendar.HOUR_OF_DAY) else h
                            val targetM = if (h < 0) now.get(Calendar.MINUTE) else m
                            onConfirm(buildMillisWithTime(targetH, targetM))
                            dismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Native Material 3 TimePicker (24-Hour Digital Header + Circular Clock Dial)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                        clockDialSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
                        clockDialUnselectedContentColor = MaterialTheme.colorScheme.onSurface,
                        selectorColor = MaterialTheme.colorScheme.primary,
                        timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        timeSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                        timeSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        }
    }
}

@Composable
private fun TxItemRow(
    item: PurchasedItem,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    ListRow(
        title = if (item.qty > 1) "${item.qty}× ${item.name}" else item.name,
        subtitle = if (item.subtotal > 0L) CurrencyFormatter.formatRupiah(item.subtotal) else null,
        first = first,
        last = last,
        leading = { FormIcon(Icons.Outlined.ShoppingBag) },
        onClick = onClick,
        trailing = {
            IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    )
}

@Composable
private fun TxPurchasedItemEditorSheet(
    initialItem: PurchasedItem?,
    onSaveItem: (PurchasedItem) -> Unit,
    onDismiss: () -> Unit
) {
    var itemName by remember(initialItem) { mutableStateOf(initialItem?.name.orEmpty()) }
    var itemQty by remember(initialItem) { mutableIntStateOf(initialItem?.qty ?: 1) }
    var itemPriceRaw by remember(initialItem) {
        mutableStateOf(
            if ((initialItem?.unitPrice ?: 0L) > 0L) initialItem!!.unitPrice.toString() else ""
        )
    }
    val parsedUnitPrice = CurrencyFormatter.parseAmount(itemPriceRaw)
    val canSave = itemName.isNotBlank() && parsedUnitPrice > 0L

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = if (initialItem != null) stringResource(R.string.item_edit_title) else stringResource(R.string.item_add_title),
        footer = {
            SheetButtons(
                LiquidButton(
                    label = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    containerColor = SheetColors.card,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = { dismiss() }
                ),
                LiquidButton(
                    label = stringResource(R.string.action_save),
                    icon = Icons.Default.Check,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    enabled = canSave,
                    prominent = true,
                    onClick = {
                        dismiss {
                            onSaveItem(
                                PurchasedItem(
                                    name = itemName.trim(),
                                    qty = itemQty,
                                    unitPrice = parsedUnitPrice
                                )
                            )
                        }
                    }
                )
            )
        }
    ) {
        SheetGroup {
            ListTextRow(
                value = itemName,
                onValueChange = { itemName = it },
                placeholder = stringResource(R.string.item_name_label),
                icon = Icons.Outlined.ShoppingBag,
                last = false,
                imeAction = ImeAction.Next
            )
            ListTextRow(
                value = itemPriceRaw,
                onValueChange = { itemPriceRaw = it },
                placeholder = stringResource(R.string.item_price_label),
                icon = Icons.Outlined.Payments,
                first = false,
                last = false,
                amount = true
            )
            SheetRow(
                title = stringResource(R.string.item_qty_label),
                subtitle = if (parsedUnitPrice > 0L) {
                    CurrencyFormatter.formatRupiah(parsedUnitPrice * itemQty)
                } else {
                    null
                },
                first = false,
                leading = { FormIcon(Icons.Outlined.Tag) },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModalTopBarButton(icon = Icons.Default.Remove, onClick = { if (itemQty > 1) itemQty-- })
                        Text(
                            text = "${itemQty}x",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ModalTopBarButton(icon = Icons.Default.Add, onClick = { itemQty++ })
                    }
                }
            )
        }
    }
}

@Composable
private fun TxLocationPickerSheet(
    currentLocation: TransactionLocationData?,
    onSelectLocation: (TransactionLocationData) -> Unit,
    onDismiss: () -> Unit
) {
    var placeName by remember(currentLocation) { mutableStateOf(currentLocation?.placeName.orEmpty()) }
    var address by remember(currentLocation) { mutableStateOf(currentLocation?.address.orEmpty()) }
    var lat by remember(currentLocation) { mutableStateOf(currentLocation?.latitude ?: 0.0) }
    var lng by remember(currentLocation) { mutableStateOf(currentLocation?.longitude ?: 0.0) }

    val previewLoc = remember(placeName, address, lat, lng) {
        TransactionLocationData(
            placeName = placeName,
            address = address,
            latitude = lat,
            longitude = lng
        )
    }

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.add_tx_location_label),
        scrollable = true,
        footer = {
            SheetButtons(
                LiquidButton(
                    label = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    containerColor = SheetColors.card,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = { dismiss() }
                ),
                LiquidButton(
                    label = stringResource(R.string.action_apply),
                    icon = Icons.Default.Check,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    prominent = true,
                    onClick = { dismiss { onSelectLocation(previewLoc) } }
                )
            )
        }
    ) {
        if (lat != 0.0 || lng != 0.0) {
            TransactionLocationMapCard(location = previewLoc, mapHeight = 110.dp)
        }
        SheetGroup {
            ListTextRow(
                value = placeName,
                onValueChange = { placeName = it },
                placeholder = stringResource(R.string.location_name_label),
                icon = Icons.Outlined.LocationOn,
                last = false,
                imeAction = ImeAction.Next
            )
            ListTextRow(
                value = address,
                onValueChange = { address = it },
                placeholder = stringResource(R.string.location_address_label),
                icon = Icons.Outlined.Map,
                first = false
            )
        }
    }
}
