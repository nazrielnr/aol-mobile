package com.aol.moneytracker.presentation.screens.activity

import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.BorderStroke
import com.aol.moneytracker.presentation.components.groupNudge
import com.aol.moneytracker.presentation.components.HeaderHeight
import com.aol.moneytracker.presentation.components.ControlHeight
import com.aol.moneytracker.presentation.components.ButtonGroupGap
import com.aol.moneytracker.presentation.components.GroupEndShape
import com.aol.moneytracker.presentation.components.GroupStartShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.lerp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.spring
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.CompositionLocalProvider
import com.aol.moneytracker.presentation.components.DayNetAmount
import com.aol.moneytracker.presentation.components.LocalGlassBackdrop
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.liquidTouch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.AppDropdownMenu
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.presentation.components.ModernTransactionCard
import com.aol.moneytracker.presentation.components.TopFadeScrim
import com.aol.moneytracker.presentation.components.TransactionDetailBottomSheet
import com.aol.moneytracker.presentation.screens.home.HomeViewModel
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.util.DateFormatter
import com.aol.moneytracker.util.LanguageManager
import java.util.Calendar
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filter

private const val TailKey = "tail"

internal data class DayTransactionSummary(
    val hasIncome: Boolean,
    val hasExpense: Boolean,
    val totalExpense: Long,
    val totalIncome: Long,
    val count: Int
)

internal fun DayTransactionSummary.include(transaction: Transaction): DayTransactionSummary {
    val isTransfer = transaction.isTransfer
    return copy(
        hasIncome = hasIncome || (!isTransfer && transaction.type == TransactionType.INCOME),
        hasExpense = hasExpense || (!isTransfer && transaction.type == TransactionType.EXPENSE),
        totalExpense = totalExpense + if (!isTransfer && transaction.type == TransactionType.EXPENSE) {
            transaction.amount
        } else 0L,
        totalIncome = totalIncome + if (!isTransfer && transaction.type == TransactionType.INCOME) {
            transaction.amount
        } else 0L,
        count = count + 1
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    viewModel: HomeViewModel,
    modifier: Modifier = Modifier,
    selectedMonth: String = "",
    months: List<String> = emptyList(),
    onMonthSelected: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentLanguage by LanguageManager.currentLanguage.collectAsState()
    val context = LocalContext.current
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarHeight = HeaderHeight

    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) } // null = All
    // Saved, so that coming back to the tab keeps the scroll and only a new month resets it.
    var shownMonth by rememberSaveable { mutableStateOf(selectedMonth) }

    var selectedTransactionForDetail by remember { mutableStateOf<Transaction?>(null) }
    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }

    val allPeriodsText = stringResource(R.string.period_all)
    val currentYearMonth = YearMonth.now(ZoneId.systemDefault())
    val fallbackMonthName = currentYearMonth.month
        .getDisplayName(TextStyle.FULL, LanguageManager.getActiveLocale())
        .replaceFirstChar { it.titlecase(LanguageManager.getActiveLocale()) }

    // Close expanded search bar on back press; when collapsed, let Android OS Predictive Back API handle directly
    BackHandler(enabled = isSearchExpanded) {
        isSearchExpanded = false
        searchQuery = ""
    }

    // Parse Month and Year from selectedMonth (supports both Indonesian & English month names)
    val (daysInMonth, leadingEmptySlots, monthInt, yearVal, monthName) = remember(
        selectedMonth,
        fallbackMonthName,
        currentYearMonth
    ) {
        val parts = selectedMonth.split(" ")
        val parsedName = parts.getOrNull(0)?.lowercase()
        val mName = parsedName?.takeIf {
            it in setOf(
                "januari", "january", "februari", "february", "maret", "march", "april",
                "mei", "may", "juni", "june", "juli", "july", "agustus", "august",
                "september", "oktober", "october", "november", "desember", "december"
            )
        } ?: fallbackMonthName
        val yVal = parts.getOrNull(1)?.toIntOrNull() ?: currentYearMonth.year

        val mInt = when (mName.lowercase()) {
            "januari", "january" -> Calendar.JANUARY
            "februari", "february" -> Calendar.FEBRUARY
            "maret", "march" -> Calendar.MARCH
            "april" -> Calendar.APRIL
            "mei", "may" -> Calendar.MAY
            "juni", "june" -> Calendar.JUNE
            "juli", "july" -> Calendar.JULY
            "agustus", "august" -> Calendar.AUGUST
            "september" -> Calendar.SEPTEMBER
            "oktober", "october" -> Calendar.OCTOBER
            "november" -> Calendar.NOVEMBER
            "desember", "december" -> Calendar.DECEMBER
            else -> currentYearMonth.monthValue - 1
        }

        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, yVal)
            set(Calendar.MONTH, mInt)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        // Convert to Monday-first (Monday = 0, ..., Sunday = 6)
        val leading = (firstDayOfWeek - Calendar.MONDAY + 7) % 7
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        Quint(days, leading, mInt, yVal, mName)
    }

    val todayDay = remember(selectedMonth, yearVal, monthInt) {
        val today = Calendar.getInstance()
        if (today.get(Calendar.YEAR) == yearVal && today.get(Calendar.MONTH) == monthInt) {
            today.get(Calendar.DAY_OF_MONTH)
        } else -1
    }

    // A month opens on today when today is in it; null means all of its days.
    val defaultDay = todayDay.takeIf { it > 0 && selectedMonth != allPeriodsText }
    var selectedDay by rememberSaveable { mutableStateOf(defaultDay) }
    // A search looks through the whole period, not only the chosen day.
    val dayFilter = selectedDay.takeIf { searchQuery.isBlank() }

    // Map day to transaction summary (income/expense indicator dots on calendar)
    val dayTxSummaryMap = remember(uiState.allTransactions, selectedMonth, allPeriodsText, yearVal, monthInt) {
        if (selectedMonth == allPeriodsText) return@remember emptyMap()
        val map = mutableMapOf<Int, DayTransactionSummary>()
        val cal = Calendar.getInstance()
        uiState.allTransactions.forEach { tx ->
            cal.timeInMillis = tx.dateMillis
            val txYear = cal.get(Calendar.YEAR)
            val txMonth = cal.get(Calendar.MONTH)
            if (selectedMonth == allPeriodsText || (txYear == yearVal && txMonth == monthInt)) {
                val d = cal.get(Calendar.DAY_OF_MONTH)
                val existing = map[d] ?: DayTransactionSummary(false, false, 0L, 0L, 0)
                map[d] = existing.include(tx)
            }
        }
        map
    }

    // Base transactions filtered by search, month, and day (used for summary card totals so they never zero out)
    val baseTransactions = remember(
        uiState.allTransactions,
        searchQuery,
        dayFilter,
        selectedMonth,
        allPeriodsText,
        yearVal,
        monthInt,
        currentLanguage
    ) {
        val cal = Calendar.getInstance()
        uiState.allTransactions.filter { tx ->
            cal.timeInMillis = tx.dateMillis
            val txYear = cal.get(Calendar.YEAR)
            val txMonth = cal.get(Calendar.MONTH)

            val matchesMonth = if (selectedMonth == allPeriodsText) true else {
                txYear == yearVal && txMonth == monthInt
            }

            val matchesSearch = if (searchQuery.isBlank()) {
                true
            } else {
                val localizedCatName = context.getString(Category.getCategoryNameRes(tx.categoryId))
                tx.title.contains(searchQuery, ignoreCase = true) ||
                        tx.note.contains(searchQuery, ignoreCase = true) ||
                        tx.categoryName.contains(searchQuery, ignoreCase = true) ||
                        localizedCatName.contains(searchQuery, ignoreCase = true) ||
                        tx.amount.toString().contains(searchQuery)
            }

            val matchesDay = if (dayFilter == null) {
                true
            } else {
                cal.get(Calendar.DAY_OF_MONTH) == dayFilter
            }

            matchesMonth && matchesSearch && matchesDay
        }
    }

    val totalIncome = remember(baseTransactions) {
        baseTransactions.filter { it.type == TransactionType.INCOME && !it.isTransfer }.sumOf { it.amount }
    }
    val totalExpense = remember(baseTransactions) {
        baseTransactions.filter {
            it.type == TransactionType.EXPENSE && !it.categoryId.equals("transfer", ignoreCase = true)
        }.sumOf { it.amount }
    }

    // Filter transactions by selected type
    val filteredTransactions = remember(baseTransactions, selectedTypeFilter) {
        if (selectedTypeFilter == null) {
            baseTransactions
        } else if (selectedTypeFilter == TransactionType.EXPENSE) {
            baseTransactions.filter { it.type == TransactionType.EXPENSE && !it.isTransfer }
        } else {
            baseTransactions.filter { it.type == selectedTypeFilter && !it.isTransfer }
        }
    }

    // Grouping is based on transaction time in the device timezone and only
    // recomputes when the filtered ledger rows change.
    val groupedTransactions = remember(filteredTransactions) {
        ActivityTransactionGrouping.group(filteredTransactions)
    }

    val dayHeaders = listOf(
        stringResource(R.string.calendar_day_mon),
        stringResource(R.string.calendar_day_tue),
        stringResource(R.string.calendar_day_wed),
        stringResource(R.string.calendar_day_thu),
        stringResource(R.string.calendar_day_fri),
        stringResource(R.string.calendar_day_sat),
        stringResource(R.string.calendar_day_sun)
    )

    val listState = rememberLazyListState()
    LaunchedEffect(selectedMonth) {
        if (shownMonth != selectedMonth) {
            shownMonth = selectedMonth
            selectedDay = defaultDay
            listState.scrollToItem(0)
        }
    }

    val density = LocalDensity.current
    val showCalendar = selectedMonth != allPeriodsText
    val weeks = (leadingEmptySlots + daysInMonth + 6) / 7
    val calendarTop = statusBarHeight + topBarHeight + 4.dp
    val foldRange = with(density) { calendarFoldRange(weeks).toPx() }
    // The first item holds the calendar's place, so its scroll offset is exactly how far to fold.
    val foldPx by remember(listState, foldRange, showCalendar) {
        derivedStateOf {
            when {
                !showCalendar -> 0f
                listState.firstVisibleItemIndex > 0 -> foldRange
                else -> listState.firstVisibleItemScrollOffset.toFloat().coerceAtMost(foldRange)
            }
        }
    }
    // A short list could not scroll far enough to fold the calendar, so it is topped up at its end.
    var tailPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(listState, weeks, showCalendar) {
        if (!showCalendar) return@LaunchedEffect
        val kept = with(density) { (calendarHeight(1) + 8.dp).roundToPx() }
        snapshotFlow {
            val info = listState.layoutInfo
            val rows = info.visibleItemsInfo.filter { it.index > 0 && it.key != TailKey }
            val tailShown = info.visibleItemsInfo.any { it.key == TailKey }
            when {
                rows.firstOrNull()?.index != 1 -> null
                !tailShown -> 0
                else -> (info.viewportSize.height - info.beforeContentPadding -
                    info.afterContentPadding - kept - rows.sumOf { it.size }).coerceAtLeast(0)
            }
        }.collect { needed -> if (needed != null) tailPx = needed }
    }
    // Never rests half folded.
    LaunchedEffect(listState, foldRange, showCalendar) {
        if (!showCalendar) return@LaunchedEffect
        // Not collectLatest: settling scrolls the list too, so it would cancel itself again and again
        // and never give the main thread back.
        snapshotFlow { listState.isScrollInProgress }.filter { !it }.collect {
            val offset = listState.firstVisibleItemScrollOffset.toFloat()
            if (listState.firstVisibleItemIndex > 0 || offset <= 0f || offset >= foldRange) return@collect
            try {
                if (offset < foldRange / 2) listState.animateScrollBy(-offset)
                else if (listState.canScrollForward) listState.animateScrollBy(foldRange - offset)
            } catch (e: CancellationException) {
                // A finger took the list over; it is settled again when it next comes to rest.
                currentCoroutineContext().ensureActive()
            }
        }
    }

    val pageBackdrop = rememberGlassBackdrop()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .glassBackdrop(pageBackdrop, MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(top = calendarTop, bottom = 120.dp)
        ) {
            if (showCalendar) {
                item(key = "calendar_space") {
                    Spacer(modifier = Modifier.height(calendarHeight(weeks) + 8.dp))
                }
            }

            item(key = "summary") {
                // Shared, so the two halves stay the same size when a large amount has to shrink.
                val amountSize = remember(totalIncome, totalExpense) { mutableFloatStateOf(17f) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupGap)
                ) {
                    ActivitySummaryCard(
                        title = stringResource(R.string.type_expense),
                        amount = totalExpense,
                        amountSize = amountSize,
                        accentColor = MaterialTheme.colorScheme.error,
                        shape = GroupStartShape,
                        selected = selectedTypeFilter?.let { it == TransactionType.EXPENSE },
                        onClick = {
                            selectedTypeFilter = TransactionType.EXPENSE.takeIf { selectedTypeFilter != it }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ActivitySummaryCard(
                        title = stringResource(R.string.type_income),
                        amount = totalIncome,
                        amountSize = amountSize,
                        accentColor = MoneyTrackerTheme.colors.income,
                        shape = GroupEndShape,
                        selected = selectedTypeFilter?.let { it == TransactionType.INCOME },
                        onClick = {
                            selectedTypeFilter = TransactionType.INCOME.takeIf { selectedTypeFilter != it }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (uiState.isLoading) {
                item(key = "loading_state") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (filteredTransactions.isEmpty()) {
                item(key = "empty_state") {
                    val emptyMessage = when {
                        dayFilter != null -> stringResource(
                            R.string.activity_empty_date_format,
                            dayFilter,
                            monthName
                        )
                        searchQuery.isNotBlank() -> stringResource(
                            R.string.activity_empty_search_format,
                            searchQuery
                        )
                        else -> stringResource(R.string.activity_empty_period)
                    }
                    EmptyStateView(
                        title = stringResource(
                            if (searchQuery.isNotBlank()) R.string.empty_search_title
                            else R.string.empty_transactions_title
                        ),
                        message = emptyMessage
                    )
                    // A day with nothing on it has no header, so the way back sits here.
                    if (dayFilter != null) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            AllDaysChip(onClick = { selectedDay = null })
                        }
                    }
                }
            } else {
                groupedTransactions.forEach { group ->
                    val rows = group.transactions

                    item(key = "header_${group.date}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateFormatter.formatDateGroup(rows.first().dateMillis),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            // The way back to the whole month, on the header of the chosen day.
                            if (dayFilter != null) {
                                AllDaysChip(
                                    onClick = { selectedDay = null },
                                    modifier = Modifier.padding(start = 10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            DayNetAmount(group.totalIncome - group.totalExpense)
                        }
                    }

                    itemsIndexed(items = rows, key = { _, it -> it.id }) { index, transaction ->
                        ModernTransactionCard(
                            transaction = transaction,
                            onClick = { selectedTransactionForDetail = transaction },
                            first = index == 0,
                            last = index == rows.lastIndex
                        )
                    }
                }
            }

            if (showCalendar) {
                item(key = TailKey) {
                    Spacer(modifier = Modifier.height(with(density) { tailPx.toDp() }))
                }
            }
        }

        // Content passing under the pinned calendar, or under the bare header, melts into a blur.
        val calendarDepth = if (showCalendar) {
            calendarHeight(weeks) - with(density) { foldPx.toDp() } + 4.dp
        } else 0.dp
        val underHeader by remember(listState, showCalendar, foldRange) {
            derivedStateOf {
                if (!showCalendar) listState.canScrollBackward
                else listState.firstVisibleItemIndex > 0 ||
                    listState.firstVisibleItemScrollOffset > foldRange + 1f
            }
        }
        TopFadeScrim(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .zIndex(5f),
            height = statusBarHeight + topBarHeight + calendarDepth + 40.dp,
            isScrolled = underHeader,
            backdrop = pageBackdrop
        )

        if (showCalendar) {
            ActivityCalendar(
                weekdays = dayHeaders,
                leadingSlots = leadingEmptySlots,
                days = daysInMonth,
                selectedDay = selectedDay,
                today = todayDay,
                summaries = dayTxSummaryMap,
                focusWeek = (leadingEmptySlots + (selectedDay ?: todayDay.coerceAtLeast(1)) - 1) / 7,
                fold = if (foldRange > 0f) foldPx / foldRange else 0f,
                onDayClick = { day -> selectedDay = day.takeIf { selectedDay != it } },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = calendarTop)
                    .padding(horizontal = 20.dp)
                    // A drag that starts on the calendar scrolls the list just the same.
                    .scrollable(listState, Orientation.Vertical, reverseDirection = true)
                    .zIndex(6f)
            )
        }

        // Sticky TopBar with Expandable Search
        CompositionLocalProvider(LocalGlassBackdrop provides pageBackdrop) {
            ActivityTopBar(
                selectedMonth = selectedMonth,
                months = months,
                onMonthSelected = onMonthSelected,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                isSearchExpanded = isSearchExpanded,
                onSearchExpandToggle = { isSearchExpanded = it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(10f)
            )
        }
    }

    // Transaction Detail Modal Bottom Sheet
    selectedTransactionForDetail?.let { transaction ->
        TransactionDetailBottomSheet(
            transaction = transaction,
            onDismiss = { selectedTransactionForDetail = null },
            onDeleteClick = {
                selectedTransactionForDetail = null
                transactionToDelete = it
            }
        )
    }

    // Confirmation Dialog for Deletion
    transactionToDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            title = {
                Text(
                    text = stringResource(R.string.dialog_delete_transaction_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_delete_transaction_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.liquidTouch(CircleShape),
                    onClick = {
                        viewModel.deleteTransaction(tx.id)
                        transactionToDelete = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(modifier = Modifier.liquidTouch(CircleShape), onClick = { transactionToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

/**
 * Sticky TopBar for ActivityScreen with expandable search.
 */
@Composable
fun ActivityTopBar(
    selectedMonth: String,
    months: List<String>,
    onMonthSelected: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isSearchExpanded: Boolean,
    onSearchExpandToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            focusRequester.requestFocus()
        }
    }

    // Not a Surface, which would clip a tugged button. It still keeps touches off what lies under.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {}
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(HeaderHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            ActivitySearchHeader(
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                selectedMonth = selectedMonth,
                months = months,
                onMonthSelected = onMonthSelected,
                expanded = isSearchExpanded,
                onExpandedChange = onSearchExpandToggle,
                focusRequester = focusRequester
            )
        }
    }
}

/**
 * The title row whose search button is the search field, folded up. One piece of glass widens into
 * the field, carrying its magnifier to the left, and draws back in when the search is closed.
 */
@Composable
private fun ActivitySearchHeader(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedMonth: String,
    months: List<String>,
    onMonthSelected: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    focusRequester: FocusRequester
) {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val motion by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 340f, visibilityThreshold = 0.001f),
        label = "activity_search"
    )
    val shown = motion.coerceIn(0f, 1f)
    val hasMonths = months.isNotEmpty()
    var monthsWidth by remember { mutableStateOf(0.dp) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(ControlHeight)
    ) {
        val restingLeft = maxWidth - ControlHeight -
            if (hasMonths) monthsWidth + ButtonGroupGap else 0.dp
        val openLeft = ControlHeight + ButtonGroupGap

        if (shown < 1f) {
            Text(
                text = stringResource(R.string.activity_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    letterSpacing = (-0.4).sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer {
                        alpha = (1f - shown * 2.5f).coerceAtLeast(0f)
                        translationX = -24.dp.toPx() * shown
                    }
            )
            if (hasMonths) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .onSizeChanged { monthsWidth = with(density) { it.width.toDp() } }
                        .graphicsLayer {
                            alpha = (1f - shown * 2.5f).coerceAtLeast(0f)
                            translationX = 48.dp.toPx() * shown
                        }
                ) {
                    AppDropdownMenu(
                        items = months,
                        selectedItem = selectedMonth,
                        onItemSelected = onMonthSelected,
                        dropdownName = "ActivityMonthDropdown",
                        glassTrigger = true,
                        triggerShape = GroupEndShape
                    )
                }
            }
        }

        if (shown > 0f) {
            Surface(
                onClick = {
                    focusManager.clearFocus()
                    onExpandedChange(false)
                    onSearchQueryChange("")
                },
                shape = GroupStartShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(ControlHeight)
                    .graphicsLayer {
                        alpha = shown
                        translationX = -ControlHeight.toPx() * (1f - shown)
                    }
                    .liquidTouch(
                        GroupStartShape,
                        glass = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_close_search),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.offset(x = groupNudge(GroupStartShape)).size(18.dp)
                    )
                }
            }
        }

        // Folded it is the first half of the button pair; open it is the second half of [back | field].
        val outer = ControlHeight / 2
        val join = 8.dp
        val leftCorner = CornerSize(lerp(outer, join, shown))
        val rightCorner = CornerSize(lerp(if (hasMonths) join else outer, outer, shown))
        val bodyShape = RoundedCornerShape(leftCorner, rightCorner, rightCorner, leftCorner)
        val restingNudge = if (hasMonths) groupNudge(GroupStartShape) else 0.dp
        val searchLabel = stringResource(R.string.cd_search_transactions)

        Row(
            modifier = Modifier
                .offset(x = lerp(restingLeft, openLeft, motion))
                .width(lerp(ControlHeight, maxWidth - openLeft, motion))
                .height(ControlHeight)
                .liquidTouch(
                    bodyShape,
                    pull = !expanded,
                    glass = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
                )
                .clip(bodyShape)
                // No ripple: the field stops being clickable mid-press and the ripple would stay
                // behind as a circle. The glass already lights up under the finger.
                .clickable(
                    interactionSource = null,
                    indication = null,
                    enabled = !expanded,
                    onClickLabel = searchLabel
                ) { onExpandedChange(true) }
                .padding(start = lerp(13.dp + restingNudge, 14.dp, shown)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = if (expanded) null else searchLabel,
                tint = lerp(
                    MaterialTheme.colorScheme.onSurface,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    shown
                ),
                modifier = Modifier.size(18.dp)
            )
            if (expanded || shown > 0f) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp, end = 14.dp)
                        .graphicsLayer { alpha = ((shown - 0.45f) / 0.55f).coerceIn(0f, 1f) },
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.activity_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        enabled = expanded,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 14.dp)
                            .size(18.dp)
                            .liquidTouch(CircleShape)
                            .clip(CircleShape)
                            .clickable { onSearchQueryChange("") }
                    )
                }
            }
        }
    }
}

/** Lifts the day filter. */
@Composable
private fun AllDaysChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.activity_show_all_days),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp
        ),
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .liquidTouch(CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Half of the income and expense pair, which also filters the list to its own type. */
@Composable
private fun ActivitySummaryCard(
    title: String,
    amount: Long,
    amountSize: MutableFloatState,
    accentColor: Color,
    shape: Shape,
    selected: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // null = no filter, false = the other half is the filter
    val container by animateColorAsState(
        targetValue = if (selected == true) {
            accentColor.copy(alpha = 0.2f).compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)
        } else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "summary_container"
    )
    val content by animateFloatAsState(
        targetValue = if (selected == false) 0.45f else 1f,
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

private data class Quint<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
