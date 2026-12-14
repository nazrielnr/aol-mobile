package com.aol.moneytracker.presentation.screens.mine

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import com.aol.moneytracker.AddWalletActivity
import com.aol.moneytracker.R
import com.aol.moneytracker.SubscriptionsActivity
import com.aol.moneytracker.presentation.screens.subscription.SubscriptionForms
import com.aol.moneytracker.presentation.screens.subscription.rememberSubscriptionHost
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.presentation.components.FormIcon
import com.aol.moneytracker.presentation.components.LocalGlassBackdrop
import com.aol.moneytracker.presentation.components.SheetGroup
import com.aol.moneytracker.presentation.components.SheetRow
import com.aol.moneytracker.presentation.components.StandardModalBottomSheet
import com.aol.moneytracker.presentation.screens.subscription.OpenSubscription
import com.aol.moneytracker.presentation.screens.subscription.rememberSubscriptionPayments
import com.aol.moneytracker.presentation.screens.subscription.SubscriptionSection
import com.aol.moneytracker.presentation.screens.subscription.rememberSubscriptions
import com.aol.moneytracker.presentation.screens.subscription.subscriptionSectionHeight
import com.aol.moneytracker.presentation.screens.wallet.DeckSection
import com.aol.moneytracker.presentation.screens.wallet.WalletScreen
import kotlinx.coroutines.launch

/**
 * Everything the user has on one page: the subscriptions above, the cards below. Each kind has a
 * block of its own, so another kind is another block.
 */
@Composable
fun MineScreen(
    modifier: Modifier = Modifier,
    transactions: List<Transaction> = emptyList(),
    isActive: Boolean = true,
    onCardOpenChange: (Boolean) -> Unit = {},
    onDeleteTransaction: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val subscriptions = rememberSubscriptions()

    var cardOpen by remember { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }

    val host = rememberSubscriptionHost(subscriptions, isActive)
    val row = rememberLazyListState()
    val places = remember { mutableStateMapOf<String, Rect>() }
    val scope = rememberCoroutineScope()
    val payments = rememberSubscriptionPayments(transactions)

    // The page holds the focus while a form is up. Left without it, the screen hands the focus
    // back to the first control of the first tab once something was typed, and jumps there.
    val page = remember { FocusRequester() }
    host.beforeOpening = { page.requestFocus() }

    // An open card keeps the tabs from swiping.
    val report by rememberUpdatedState(onCardOpenChange)
    LaunchedEffect(cardOpen, host.openId) { report(cardOpen || host.openId != null) }

    // Nothing of what lies under the open page is seen once it has arrived.
    val covered by remember { derivedStateOf { host.lift.value >= 0.999f } }
    // Then the deck goes back to its top unseen, so that the card has a clear place to return to
    // rather than one under the header.
    val deck = rememberScrollState()
    LaunchedEffect(covered) {
        if (covered) deck.scrollTo(0)
    }
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(
        modifier
            .fillMaxSize()
            .focusRequester(page)
            .focusable()
    ) {
        WalletScreen(
            modifier = if (!covered) Modifier
            else Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { },
            transactions = transactions,
            isActive = isActive && host.openId == null,
            section = DeckSection(subscriptionSectionHeight()) {
                SubscriptionSection(
                    items = subscriptions,
                    row = row,
                    places = places,
                    hiddenId = host.openId,
                    onOpenList = { SubscriptionsActivity.start(context) },
                    onAdd = { host.edit(null) },
                    onOpen = { host.open(it) }
                )
            },
            onAdd = { choosing = true },
            scroll = deck,
            onCardOpenChange = { cardOpen = it },
            onDeleteTransaction = onDeleteTransaction
        )
        val openId = host.openId
        if (openId != null && subscriptions.orEmpty().any { it.id == openId }) {
            // Flat buttons: this page is part of what the navigation glass captures, and glass
            // here would sample a capture that contains itself, which crashes.
            CompositionLocalProvider(LocalGlassBackdrop provides null) {
                OpenSubscription(
                    items = subscriptions.orEmpty(),
                    openId = openId,
                    // The card comes out from under the header, not over it.
                    headerEdge = statusBarHeight + 88.dp,
                    onOpenId = { id ->
                        host.openId = id
                        // The small card to go back to has to be in the row.
                        val index = subscriptions.orEmpty().indexOfFirst { it.id == id }
                        if (index >= 0) scope.launch { row.scrollToItem(index) }
                    },
                    lift = host.lift,
                    origin = { id -> places[id] },
                    histories = host.histories,
                    payments = payments,
                    onClose = { host.close() },
                    onLiftBack = { host.liftBack() },
                    onEdit = { host.edit(it) },
                    onDeleteTransaction = onDeleteTransaction
                )
            }
        }
    }

    if (choosing) {
        StandardModalBottomSheet(
            onDismissRequest = { choosing = false },
            title = stringResource(R.string.mine_add_title)
        ) {
            SheetGroup {
                SheetRow(
                    title = stringResource(R.string.mine_add_card),
                    subtitle = stringResource(R.string.mine_add_card_hint),
                    last = false,
                    leading = { FormIcon(Icons.Outlined.CreditCard) },
                    trailing = { Box(Modifier.size(0.dp)) },
                    onClick = { dismiss { AddWalletActivity.start(context) } }
                )
                SheetRow(
                    title = stringResource(R.string.mine_add_subscription),
                    subtitle = stringResource(R.string.mine_add_subscription_hint),
                    first = false,
                    leading = { FormIcon(Icons.Outlined.Autorenew) },
                    trailing = { Box(Modifier.size(0.dp)) },
                    onClick = { dismiss { host.edit(null) } }
                )
            }
        }
    }

    SubscriptionForms(host, subscriptions)
}
