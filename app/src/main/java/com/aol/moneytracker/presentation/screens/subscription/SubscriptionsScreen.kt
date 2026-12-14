package com.aol.moneytracker.presentation.screens.subscription

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import com.aol.moneytracker.presentation.components.TopFadeScrim
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.MoneyTrackerApp
import com.aol.moneytracker.R
import com.aol.moneytracker.domain.model.BillingCycle
import com.aol.moneytracker.domain.model.Subscription
import com.aol.moneytracker.presentation.components.EmptyStateView
import com.aol.moneytracker.presentation.components.SheetRow
import com.aol.moneytracker.presentation.components.liquidTouch
import com.aol.moneytracker.presentation.screens.wallet.RoundButton
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import com.aol.moneytracker.util.BalanceVisibility
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Room kept under the list for the navigation bar. */
private val ListFootroom = 120.dp

internal val CardShape = RoundedCornerShape(18.dp)
private val TitleHeight = 36.dp

/** The subscriptions, the next bill first. Null until they have been read. */
@Composable
internal fun rememberSubscriptions(): List<Subscription>? {
    val app = LocalContext.current.applicationContext as MoneyTrackerApp
    val flow = remember {
        app.database.subscriptionDao().observeAll().map { list -> list.map { it.toDomain() } }
    }
    val subscriptions by flow.collectAsState(initial = null)
    val today = LocalDate.now()
    return subscriptions?.sortedBy { it.nextDue(today) }
}

/** A card grows with the system's text size, or its three lines would not fit. */
@Composable
internal fun subscriptionCardHeight(): Dp = 94.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)

/** What the block above the deck takes: its title, the cards and the title of the cards below. */
@Composable
internal fun subscriptionSectionHeight(): Dp = TitleHeight * 2 + subscriptionCardHeight() + 20.dp

/** The subscriptions as small cards side by side, above the deck of wallet cards. */
@Composable
internal fun SubscriptionSection(
    items: List<Subscription>?,
    row: LazyListState,
    /** Where each card sits, for the open one to set off from. */
    places: MutableMap<String, Rect>,
    /** The card that is open, or on its way, is not drawn here as well. */
    hiddenId: String?,
    onOpenList: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit
) {
    val cardHeight = subscriptionCardHeight()
    val today = LocalDate.now()

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TitleHeight)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(stringResource(R.string.subs_title), Modifier.weight(1f))
            if (!items.isNullOrEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onOpenList)
                        .padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.subs_per_month,
                            BalanceVisibility.format(items.sumOf { it.monthlyAmount })
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        LazyRow(
            state = row,
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items.orEmpty(), key = { it.id }) { item ->
                SubscriptionCard(
                    item = item,
                    today = today,
                    onClick = { onOpen(item.id) },
                    modifier = Modifier
                        .onGloballyPositioned {
                            places[item.id] = Rect(it.positionInRoot(), it.size.toSize())
                        }
                        .graphicsLayer { alpha = if (item.id == hiddenId) 0f else 1f }
                )
            }
            if (items != null && items.isEmpty()) {
                item {
                    AddCard(Modifier.fillParentMaxWidth(), onAdd)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .height(TitleHeight)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            SectionTitle(stringResource(R.string.mine_section_cards))
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
private fun SubscriptionCard(
    item: Subscription,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CardShape,
        color = markColor(item.name),
        contentColor = Color.White,
        modifier = modifier
            .width(148.dp)
            .fillMaxHeight()
            .liquidTouch(CardShape, pull = false)
    ) {
        SubscriptionCardFace(item, today)
    }
}

/** What a small card says. The open card starts out saying the same. */
@Composable
internal fun SubscriptionCardFace(
    item: Subscription,
    today: LocalDate,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Column {
            Text(
                text = BalanceVisibility.format(item.amount),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
            Text(
                text = dueLabel(item.nextDue(today), today),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}

/** Stands where the cards would be while there are none. */
@Composable
private fun AddCard(modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxHeight()
            .liquidTouch(CardShape, pull = false)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.subs_add),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** Every subscription on a page of its own. */
@Composable
internal fun SubscriptionsPage(
    items: List<Subscription>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit
) {
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val today = LocalDate.now()

    // The list runs on under the header, which blurs it.
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    val backdrop = rememberGlassBackdrop()
    val barHeight = statusBarHeight + 64.dp

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                .glassBackdrop(backdrop, MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(
                start = 20.dp,
                top = barHeight,
                end = 20.dp,
                bottom = ListFootroom
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "total") {
                Column(Modifier.padding(top = 10.dp, bottom = 16.dp)) {
                    Text(
                        text = stringResource(R.string.subs_total_monthly),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = BalanceVisibility.format(items.sumOf { it.monthlyAmount }),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
            if (items.isEmpty()) {
                item(key = "none") {
                    EmptyStateView(
                        title = stringResource(R.string.subs_empty_title),
                        message = stringResource(R.string.subs_empty_message),
                        icon = Icons.Outlined.Autorenew,
                        actionLabel = stringResource(R.string.subs_add),
                        onAction = onAdd
                    )
                }
            }
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                SubscriptionRow(
                    item = item,
                    today = today,
                    first = index == 0,
                    last = index == items.lastIndex,
                    onClick = { onOpen(item.id) }
                )
            }
        }

        TopFadeScrim(height = barHeight + 48.dp, isScrolled = scrolled, backdrop = backdrop)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = statusBarHeight + 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = stringResource(R.string.action_close),
                onClick = onBack
            )
            Text(
                text = stringResource(R.string.subs_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp)
            )
            RoundButton(
                icon = Icons.Default.Add,
                label = stringResource(R.string.subs_add),
                onClick = onAdd
            )
        }
    }
}

internal val BillingCycle.labelRes: Int
    get() = when (this) {
        BillingCycle.WEEKLY -> R.string.subs_weekly
        BillingCycle.MONTHLY -> R.string.subs_monthly
        BillingCycle.YEARLY -> R.string.subs_yearly
    }

/** How far off a bill is: in words while it is close, by its date after that. */
@Composable
internal fun dueLabel(due: LocalDate, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val days = ChronoUnit.DAYS.between(today, due).toInt()
    return when {
        days == 0 -> stringResource(R.string.subs_today)
        days == 1 -> stringResource(R.string.subs_tomorrow)
        days <= 7 -> stringResource(R.string.subs_in_days, days)
        else -> due.format(DateTimeFormatter.ofPattern("d MMM", locale))
    }
}

@Composable
private fun SubscriptionRow(
    item: Subscription,
    today: LocalDate,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val wallet = WalletStateHolder.wallets.firstOrNull { it.id == item.walletId }
    val due = item.nextDue(today)
    val soon = ChronoUnit.DAYS.between(today, due) <= 3
    val cycle = stringResource(item.cycle.labelRes)

    SheetRow(
        title = item.name,
        subtitle = listOfNotNull(cycle, wallet?.bankWithCustomBracket(context)).joinToString(" • "),
        first = first,
        last = last,
        onClick = onClick,
        leading = { SubscriptionMark(item.name) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = BalanceVisibility.format(item.amount),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = dueLabel(due, today),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (soon) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    )
}

private val MarkColors = listOf(
    Color(0xFF4655D4), Color(0xFF00796B), Color(0xFFC62F35),
    Color(0xFFB45309), Color(0xFF7A3BAE), Color(0xFF0369A1)
)

/** The colours the common ones are known by, so they are told apart at a glance. */
private val KnownColors = mapOf(
    "netflix" to Color(0xFFB20710),
    "spotify" to Color(0xFF0F7A37),
    "youtube premium" to Color(0xFFCC1F1F),
    "icloud+" to Color(0xFF0369A1),
    "disney+" to Color(0xFF17337A),
    "chatgpt" to Color(0xFF0E7C66)
)

/** A subscription's own colour, the same one every time. */
internal fun markColor(name: String): Color {
    val key = name.trim().lowercase()
    return KnownColors[key] ?: MarkColors[key.hashCode().mod(MarkColors.size)]
}

/** A subscription's first letter on its colour. */
@Composable
private fun SubscriptionMark(name: String) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .background(markColor(name), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.trim().take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
    }
}
