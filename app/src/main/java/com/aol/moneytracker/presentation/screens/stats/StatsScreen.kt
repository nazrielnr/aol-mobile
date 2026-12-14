package com.aol.moneytracker.presentation.screens.stats

import com.aol.moneytracker.presentation.components.SmoothShape
import com.aol.moneytracker.presentation.components.HeaderHeight
import com.aol.moneytracker.presentation.components.ControlHeight
import androidx.compose.runtime.CompositionLocalProvider
import com.aol.moneytracker.presentation.components.LocalGlassBackdrop
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.liquidTouch
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.AppDropdownMenu
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.presentation.components.TopFadeScrim
import com.aol.moneytracker.presentation.components.getCategoryColor
import com.aol.moneytracker.presentation.components.getCategoryIcon
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.CurrencyFormatter
import com.aol.moneytracker.util.LanguageManager
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import com.aol.moneytracker.presentation.components.ButtonGroupGap
import com.aol.moneytracker.presentation.components.GroupEndShape
import com.aol.moneytracker.presentation.components.GroupStartShape
import com.aol.moneytracker.presentation.components.SummaryToggleCard
import com.aol.moneytracker.util.MonthPeriodOptions
import java.time.YearMonth
import kotlin.math.roundToInt
import com.aol.moneytracker.presentation.components.LiquidSwitcher

/**
 * The report: what went out and what came in for the chosen period, one of them broken down by
 * category as a chart and as a list.
 */
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    modifier: Modifier = Modifier,
    selectedMonth: String = "",
    months: List<String> = emptyList(),
    onMonthSelected: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()

    var selectedType by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var isDonutView by rememberSaveable { mutableStateOf(true) }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }

    // The pill carries the month's name; this is the month behind it, or null for all of them.
    val language by LanguageManager.currentLanguage.collectAsState()
    val period = remember(selectedMonth, language) {
        MonthPeriodOptions.recentMonths(YearMonth.now(), 12, language.locale)
            .firstOrNull { it.label == selectedMonth }
            ?.let { YearMonth.parse(it.key) }
    }
    LaunchedEffect(period) {
        selectedCategoryId = null
        viewModel.setPeriod(period)
    }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarHeight = HeaderHeight
    val topScrimHeight = statusBarHeight + topBarHeight + 48.dp
    val listState = rememberLazyListState()

    val isExpense = selectedType == TransactionType.EXPENSE
    val categories = if (isExpense) uiState.expenseCategories else uiState.incomeCategories
    val total = if (isExpense) uiState.summary.totalExpense else uiState.summary.totalIncome

    fun toggleCategory(id: String) {
        selectedCategoryId = id.takeIf { selectedCategoryId != id }
    }

    val pageBackdrop = rememberGlassBackdrop()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // A tap on the page itself lets go of the chosen category.
            .pointerInput(Unit) { detectTapGestures { selectedCategoryId = null } }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .glassBackdrop(pageBackdrop, MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = statusBarHeight + topBarHeight + 8.dp,
                bottom = 135.dp
            )
        ) {
            item(key = "summary") {
                // Shared, so the two halves stay the same size when a large amount has to shrink.
                val amountSize = remember(uiState.summary) { mutableFloatStateOf(17f) }
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupGap)) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { type ->
                        val expense = type == TransactionType.EXPENSE
                        SummaryToggleCard(
                            title = stringResource(type.labelRes),
                            amount = if (expense) uiState.summary.totalExpense
                            else uiState.summary.totalIncome,
                            amountSize = amountSize,
                            accentColor = if (expense) MaterialTheme.colorScheme.error
                            else MoneyTrackerTheme.colors.income,
                            shape = if (expense) GroupStartShape else GroupEndShape,
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                selectedCategoryId = null
                            },
                            modifier = Modifier.weight(1f),
                            // Both figures are part of the report, so neither fades far.
                            restingAlpha = 0.75f
                        )
                    }
                }
            }

            if (!uiState.isLoading && categories.isEmpty()) {
                item(key = "empty") {
                    Spacer(Modifier.height(32.dp))
                    EmptyStateView(
                        title = stringResource(
                            if (isExpense) R.string.empty_expense_title else R.string.empty_income_title
                        ),
                        message = stringResource(
                            if (isExpense) R.string.stats_empty_expense else R.string.stats_empty_income
                        )
                    )
                }
            } else if (categories.isNotEmpty()) {
                item(key = "chart") {
                    ChartCard(
                        categories = categories,
                        total = total,
                        isExpense = isExpense,
                        isDonutView = isDonutView,
                        onViewChange = { isDonutView = it },
                        selectedCategoryId = selectedCategoryId,
                        onCategorySelect = ::toggleCategory,
                        onDeselect = { selectedCategoryId = null },
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }

                // One list reads as one block, like the history: round outside, tight between rows.
                itemsIndexed(categories, key = { _, stat -> stat.categoryId }) { index, stat ->
                    CategoryRow(
                        stat = stat,
                        color = getCategoryColor(stat.categoryId),
                        isSelected = selectedCategoryId == stat.categoryId,
                        type = selectedType,
                        first = index == 0,
                        last = index == categories.lastIndex,
                        onClick = { toggleCategory(stat.categoryId) }
                    )
                }
            }
        }

        // Top Fade Scrim: Transparent gradient fade just like the bottom nav area
        TopFadeScrim(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .zIndex(5f),
            height = topScrimHeight,
            isScrolled = listState.canScrollBackward,
            backdrop = pageBackdrop
        )

        // Stats TopBar (slides together with StatsScreen during pager swipe)
        CompositionLocalProvider(LocalGlassBackdrop provides pageBackdrop) {
            StatsTopBar(
                months = months,
                selectedMonth = selectedMonth,
                onMonthSelected = onMonthSelected,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(10f)
            )
        }
    }
}

/**
 * Pinned TopBar for StatsScreen.
 * Slides naturally together with the screen during horizontal pager swiping.
 */
@Composable
fun StatsTopBar(
    months: List<String>,
    selectedMonth: String,
    onMonthSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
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
                .height(HeaderHeight)
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.stats_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        // The longest title and the period pill only both fit at full size on wider phones.
                        fontSize = if (LocalConfiguration.current.screenWidthDp < 400) 20.sp else 23.sp,
                        letterSpacing = (-0.3).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // The title gives way, never the period pill.
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (months.isNotEmpty()) {
                    AppDropdownMenu(
                        items = months,
                        selectedItem = selectedMonth,
                        onItemSelected = onMonthSelected,
                        dropdownName = "StatsMonthDropdown",
                        glassTrigger = true,
                        triggerShape = CircleShape,
                        triggerHeight = ControlHeight,
                        triggerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        triggerBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                    )
                }
            }
        }
    }
}

/** Bars or donut, chosen like a tab of the bottom navigation. */
@Composable
private fun ChartViewToggle(
    isDonutView: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val icons = listOf(Icons.Rounded.BarChart, Icons.Rounded.PieChart)
    LiquidSwitcher(
        descriptions = listOf(
            stringResource(R.string.cd_bar_chart),
            stringResource(R.string.cd_donut_chart)
        ),
        selectedIndex = if (isDonutView) 1 else 0,
        onSelect = { onToggle(it == 1) },
        surface = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.width(74.dp),
        height = 38.dp,
        round = true,
        dropColor = MaterialTheme.colorScheme.primary,
        onDropColor = MaterialTheme.colorScheme.onPrimary
    ) { index, color ->
        Icon(
            imageVector = icons[index],
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(19.dp)
        )
    }
}

private val ChartHeight = 224.dp

/** How many categories a chart can tell apart; beyond that the smallest are drawn as one. */
private const val MaxSlices = 8

/** The chart of the chosen type. Its header names what the figure below it stands for. */
@Composable
private fun ChartCard(
    categories: List<CategoryStat>,
    total: Long,
    isExpense: Boolean,
    isDonutView: Boolean,
    onViewChange: (Boolean) -> Unit,
    selectedCategoryId: String?,
    onCategorySelect: (String) -> Unit,
    onDeselect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val otherId = if (isExpense) "other_expense" else "other_income"
    val otherName = stringResource(Category.getCategoryNameRes(otherId))
    val slices = remember(categories, otherId, otherName) {
        if (categories.size <= MaxSlices) {
            categories
        } else {
            val top = categories.filter { it.categoryId != otherId }.take(MaxSlices - 1)
            val rest = categories - top.toSet()
            top + CategoryStat(
                categoryId = otherId,
                categoryName = otherName,
                totalAmount = rest.sumOf { it.totalAmount },
                count = rest.sumOf { it.count },
                percentageOfTotal = rest.sumOf { it.percentageOfTotal.toDouble() }.toFloat()
            )
        }
    }
    val selected = slices.firstOrNull { it.categoryId == selectedCategoryId }
        ?: categories.firstOrNull { it.categoryId == selectedCategoryId }

    // The chart draws itself in, and again when it is shown the other way or for another period.
    val reveal = remember(categories, isDonutView) { Animatable(0f) }
    LaunchedEffect(reveal) {
        reveal.animateTo(1f, tween(durationMillis = 700, easing = FastOutSlowInEasing))
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = SmoothShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.stats_by_category),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                ChartViewToggle(isDonutView = isDonutView, onToggle = onViewChange)
            }
            Spacer(Modifier.height(8.dp))
            if (isDonutView) {
                DonutChart(
                    slices = slices,
                    selected = selected,
                    total = total,
                    isExpense = isExpense,
                    reveal = { reveal.value },
                    onCategorySelect = onCategorySelect,
                    onDeselect = onDeselect
                )
            } else {
                BarChart(
                    slices = slices,
                    selected = selected,
                    total = total,
                    isExpense = isExpense,
                    reveal = { reveal.value },
                    onCategorySelect = onCategorySelect
                )
            }
        }
    }
}

/** What the chart is currently about: the chosen category, or the whole period. */
@Composable
private fun ChartFigure(selected: CategoryStat?, total: Long, isExpense: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (selected != null) {
                stringResource(Category.getCategoryNameRes(selected.categoryId)) +
                    " · " + formatPercent(selected.percentageOfTotal)
            } else {
                stringResource(
                    if (isExpense) R.string.stats_total_expenses else R.string.stats_total_income
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val value = CurrencyFormatter.formatRupiah(selected?.totalAmount ?: total)
        // A long amount steps down until it fits inside the ring.
        var size by remember(value) { mutableFloatStateOf(20f) }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = size.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { if (it.hasVisualOverflow && size > 12f) size -= 1f }
        )
    }
}

@Composable
private fun DonutChart(
    slices: List<CategoryStat>,
    selected: CategoryStat?,
    total: Long,
    isExpense: Boolean,
    reveal: () -> Float,
    onCategorySelect: (String) -> Unit,
    onDeselect: () -> Unit
) {
    val sum = slices.sumOf { it.totalAmount }.coerceAtLeast(1L)
    val colors = MoneyTrackerTheme.colors
    val select by rememberUpdatedState(onCategorySelect)
    val deselect by rememberUpdatedState(onDeselect)
    // How far each slice has swelled towards being the chosen one.
    val swell = slices.map { stat ->
        key(stat.categoryId) {
            animateFloatAsState(
                targetValue = if (stat.categoryId == selected?.categoryId) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "slice"
            )
        }
    }
    val fade by animateFloatAsState(if (selected == null) 1f else 0.35f, label = "slice_fade")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ChartHeight),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(ChartHeight)
                .pointerInput(slices) {
                    detectTapGestures { tap ->
                        val dx = tap.x - size.width / 2f
                        val dy = tap.y - size.height / 2f
                        val distance = sqrt(dx * dx + dy * dy)
                        val outer = minOf(size.width, size.height) / 2f
                        if (distance < outer - 36.dp.toPx() || distance > outer) {
                            deselect()
                            return@detectTapGestures
                        }
                        // Degrees clockwise from twelve o'clock, as the slices are laid out.
                        val at = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 450f) % 360f
                        var end = 0f
                        slices.firstOrNull { stat ->
                            end += stat.totalAmount.toFloat() / sum * 360f
                            at <= end
                        }?.let { select(it.categoryId) }
                    }
                }
        ) {
            val outer = size.minDimension / 2f - 6.dp.toPx()
            val inner = outer - 22.dp.toPx()
            val gap = if (slices.size > 1) 3f else 0f
            var angle = -90f

            slices.forEachIndexed { index, stat ->
                val sweep = stat.totalAmount.toFloat() / sum * 360f * reveal()
                val grown = swell[index].value
                val color = colors.categoryColor(stat.categoryId)
                drawPath(
                    path = buildRoundedSectorPath(
                        center = center,
                        innerR = inner - 2.dp.toPx() * grown,
                        outerR = outer + 5.dp.toPx() * grown,
                        startAngleDeg = angle + gap / 2f,
                        sweepAngleDeg = (sweep - gap).coerceAtLeast(0.5f),
                        cornerRadius = 5.dp.toPx()
                    ),
                    color = color.copy(alpha = (fade + (1f - fade) * grown).coerceIn(0f, 1f))
                )
                angle += sweep
            }
        }

        Box(Modifier.width(ChartHeight - 80.dp), contentAlignment = Alignment.Center) {
            ChartFigure(selected, total, isExpense)
        }
    }
}

/** The same figures as upright bars, side by side for comparing. */
@Composable
private fun BarChart(
    slices: List<CategoryStat>,
    selected: CategoryStat?,
    total: Long,
    isExpense: Boolean,
    reveal: () -> Float,
    onCategorySelect: (String) -> Unit
) {
    val largest = slices.maxOfOrNull { it.totalAmount }?.coerceAtLeast(1L) ?: 1L
    val type = if (isExpense) TransactionType.EXPENSE else TransactionType.INCOME

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(ChartHeight),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ChartFigure(selected, total, isExpense)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            slices.forEach { stat ->
                val color = getCategoryColor(stat.categoryId)
                val dimmed = selected != null && selected.categoryId != stat.categoryId
                val alpha by animateFloatAsState(if (dimmed) 0.35f else 1f, label = "bar_alpha")

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onCategorySelect(stat.categoryId) }
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .width(20.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .layout { measurable, constraints ->
                                    val ratio = (stat.totalAmount.toFloat() / largest).coerceAtLeast(0.04f)
                                    val height = (constraints.maxHeight * ratio * reveal()).roundToInt()
                                    val bar = measurable.measure(
                                        constraints.copy(minHeight = height, maxHeight = height)
                                    )
                                    layout(bar.width, height) { bar.place(0, 0) }
                                }
                                .graphicsLayer { this.alpha = alpha }
                                .background(color, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Icon(
                        imageVector = getCategoryIcon(Category.findCategory(stat.categoryId, type).iconKey),
                        contentDescription = stringResource(Category.getCategoryNameRes(stat.categoryId)),
                        tint = color,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { this.alpha = alpha }
                    )
                }
            }
        }
    }
}

private fun formatPercent(share: Float): String =
    if (share < 0.1f) {
        String.format(LanguageManager.getActiveLocale(), "%.1f%%", share * 100)
    } else {
        "${(share * 100).roundToInt()}%"
    }

/** One category: what it is, what it came to, and its share of the total. */
@Composable
private fun CategoryRow(
    stat: CategoryStat,
    color: Color,
    isSelected: Boolean,
    type: TransactionType,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit
) {
    val category = Category.findCategory(stat.categoryId, type)
    val top = if (first) 22.dp else 6.dp
    val bottom = if (last) 22.dp else 6.dp
    val shape = if (top == bottom) SmoothShape(top) else RoundedCornerShape(top, top, bottom, bottom)
    val share by animateFloatAsState(
        targetValue = stat.percentageOfTotal,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "share"
    )
    val container by animateColorAsState(
        targetValue = if (isSelected) {
            color.copy(alpha = 0.1f).compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)
        } else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "row_container"
    )

    Surface(
        onClick = onClick,
        shape = shape,
        color = container,
        border = BorderStroke(
            1.dp,
            if (isSelected) color else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .liquidTouch(shape)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color.copy(alpha = 0.16f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getCategoryIcon(category.iconKey),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Category.getCategoryNameRes(stat.categoryId)),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = CurrencyFormatter.formatRupiah(stat.totalAmount),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Spacer(Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(share)
                            .background(color, CircleShape)
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = formatPercent(stat.percentageOfTotal) + " · " +
                        pluralStringResource(R.plurals.stats_transaction_count, stat.count, stat.count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Mathematically builds a true circular annular sector with filleted rounded-rectangle corners.
 * Keeps outer and inner arcs as exact, true circle arcs while smoothing all 4 vertices with tangent quadratic curves.
 */
private fun buildRoundedSectorPath(
    center: Offset,
    innerR: Float,
    outerR: Float,
    startAngleDeg: Float,
    sweepAngleDeg: Float,
    cornerRadius: Float
): Path {
    val path = Path()
    if (sweepAngleDeg <= 0.1f) return path

    val thickness = outerR - innerR
    val sweepRad = Math.toRadians(sweepAngleDeg.toDouble()).toFloat()

    // Clamp cornerRadius so small slices don't collapse or invert
    val maxR = minOf(
        thickness / 2.5f,
        (innerR * sweepRad / 2.5f)
    )
    val r = minOf(cornerRadius, maxR).coerceAtLeast(0f)

    if (r <= 0.5f) {
        path.arcTo(
            rect = Rect(center.x - outerR, center.y - outerR, center.x + outerR, center.y + outerR),
            startAngleDegrees = startAngleDeg,
            sweepAngleDegrees = sweepAngleDeg,
            forceMoveTo = false
        )
        path.arcTo(
            rect = Rect(center.x - innerR, center.y - innerR, center.x + innerR, center.y + innerR),
            startAngleDegrees = startAngleDeg + sweepAngleDeg,
            sweepAngleDegrees = -sweepAngleDeg,
            forceMoveTo = false
        )
        path.close()
        return path
    }

    val alphaOutRad = Math.asin((r / (outerR - r)).coerceIn(0f, 0.99f).toDouble())
    val alphaOutDeg = Math.toDegrees(alphaOutRad).toFloat()

    val alphaInRad = Math.asin((r / (innerR + r)).coerceIn(0f, 0.99f).toDouble())
    val alphaInDeg = Math.toDegrees(alphaInRad).toFloat()

    val dOut = Math.sqrt(((outerR - r) * (outerR - r) - r * r).coerceAtLeast(0f).toDouble()).toFloat()
    val dIn = Math.sqrt(((innerR + r) * (innerR + r) - r * r).coerceAtLeast(0f).toDouble()).toFloat()

    val theta0Deg = startAngleDeg
    val theta1Deg = startAngleDeg + sweepAngleDeg

    val theta0Rad = Math.toRadians(theta0Deg.toDouble())
    val theta1Rad = Math.toRadians(theta1Deg.toDouble())

    val cos0 = Math.cos(theta0Rad).toFloat()
    val sin0 = Math.sin(theta0Rad).toFloat()
    val cos1 = Math.cos(theta1Rad).toFloat()
    val sin1 = Math.sin(theta1Rad).toFloat()

    // 1. Point on radial start line near inner corner
    val pStart = Offset(center.x + dIn * cos0, center.y + dIn * sin0)
    path.moveTo(pStart.x, pStart.y)

    // Straight line along radial start line to outer corner
    val pRadialOut = Offset(center.x + dOut * cos0, center.y + dOut * sin0)
    path.lineTo(pRadialOut.x, pRadialOut.y)

    // Corner 1: Outer Start (Quadratic curve tangent to radial line and outer circle)
    val cp1 = Offset(center.x + outerR * cos0, center.y + outerR * sin0)
    val radArcOutStart = Math.toRadians((theta0Deg + alphaOutDeg).toDouble())
    val pArcOutStart = Offset(
        (center.x + outerR * Math.cos(radArcOutStart)).toFloat(),
        (center.y + outerR * Math.sin(radArcOutStart)).toFloat()
    )
    path.quadraticTo(cp1.x, cp1.y, pArcOutStart.x, pArcOutStart.y)

    // 2. Outer Circular Arc (True circle!)
    val outerArcSweep = sweepAngleDeg - 2f * alphaOutDeg
    if (outerArcSweep > 0.05f) {
        path.arcTo(
            rect = Rect(center.x - outerR, center.y - outerR, center.x + outerR, center.y + outerR),
            startAngleDegrees = theta0Deg + alphaOutDeg,
            sweepAngleDegrees = outerArcSweep,
            forceMoveTo = false
        )
    }

    // Corner 2: Outer End (Quadratic curve tangent to outer circle and radial end line)
    val cp2 = Offset(center.x + outerR * cos1, center.y + outerR * sin1)
    val pRadialEndOut = Offset(center.x + dOut * cos1, center.y + dOut * sin1)
    path.quadraticTo(cp2.x, cp2.y, pRadialEndOut.x, pRadialEndOut.y)

    // 3. Straight line along radial end line down to inner corner
    val pRadialEndIn = Offset(center.x + dIn * cos1, center.y + dIn * sin1)
    path.lineTo(pRadialEndIn.x, pRadialEndIn.y)

    // Corner 3: Inner End (Quadratic curve tangent to radial line and inner circle)
    val cp3 = Offset(center.x + innerR * cos1, center.y + innerR * sin1)
    val radArcInEnd = Math.toRadians((theta1Deg - alphaInDeg).toDouble())
    val pArcInEnd = Offset(
        (center.x + innerR * Math.cos(radArcInEnd)).toFloat(),
        (center.y + innerR * Math.sin(radArcInEnd)).toFloat()
    )
    path.quadraticTo(cp3.x, cp3.y, pArcInEnd.x, pArcInEnd.y)

    // 4. Inner Circular Arc (True circle backwards!)
    val innerArcSweep = sweepAngleDeg - 2f * alphaInDeg
    if (innerArcSweep > 0.05f) {
        path.arcTo(
            rect = Rect(center.x - innerR, center.y - innerR, center.x + innerR, center.y + innerR),
            startAngleDegrees = theta1Deg - alphaInDeg,
            sweepAngleDegrees = -innerArcSweep,
            forceMoveTo = false
        )
    }

    // Corner 4: Inner Start (Quadratic curve back to pStart)
    val cp4 = Offset(center.x + innerR * cos0, center.y + innerR * sin0)
    path.quadraticTo(cp4.x, cp4.y, pStart.x, pStart.y)

    path.close()
    return path
}
