package com.aol.moneytracker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.presentation.screens.subscription.OpenSubscription
import com.aol.moneytracker.presentation.screens.subscription.SubscriptionForms
import com.aol.moneytracker.presentation.screens.subscription.SubscriptionsPage
import com.aol.moneytracker.presentation.screens.subscription.rememberSubscriptionHost
import com.aol.moneytracker.presentation.screens.subscription.rememberSubscriptionPayments
import com.aol.moneytracker.presentation.screens.subscription.rememberSubscriptions
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ProvideAppLanguage
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Every subscription, on a screen of its own so that the system's predictive back carries it. */
class SubscriptionsActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WalletStateHolder.requireLoaded(this)
        val app = applicationContext as MoneyTrackerApp

        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        val subscriptions = rememberSubscriptions()
                        val flow = remember { app.repository.getAllTransactions() }
                        val transactions by flow.collectAsState(initial = emptyList())
                        val payments = rememberSubscriptionPayments(transactions)
                        val host = rememberSubscriptionHost(subscriptions, isActive = true)
                        val covered by remember { derivedStateOf { host.lift.value >= 0.999f } }

                        Box(Modifier.fillMaxSize()) {
                            Box(
                                if (!covered) Modifier
                                else Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { }
                            ) {
                                SubscriptionsPage(
                                    items = subscriptions.orEmpty(),
                                    onBack = { finish() },
                                    onAdd = { host.edit(null) },
                                    onOpen = { host.open(it) }
                                )
                            }
                            val openId = host.openId
                            if (openId != null && subscriptions.orEmpty().any { it.id == openId }) {
                                OpenSubscription(
                                    items = subscriptions.orEmpty(),
                                    openId = openId,
                                    headerEdge = 0.dp,
                                    onOpenId = { host.openId = it },
                                    lift = host.lift,
                                    // There is no small card here to grow out of.
                                    origin = { null },
                                    histories = host.histories,
                                    payments = payments,
                                    onClose = { host.close() },
                                    onLiftBack = { host.liftBack() },
                                    onEdit = { host.edit(it) },
                                    onDeleteTransaction = { id ->
                                        app.applicationScope.launch(Dispatchers.IO) {
                                            app.repository.deleteTransaction(id)
                                        }
                                    }
                                )
                            }
                        }
                        SubscriptionForms(host, subscriptions)
                    }
                }
            }
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, SubscriptionsActivity::class.java))
        }
    }
}
