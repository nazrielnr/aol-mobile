package com.aol.moneytracker

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.aol.moneytracker.presentation.components.CardDesigns
import com.aol.moneytracker.presentation.navigation.MainScaffold
import com.aol.moneytracker.presentation.screens.home.HomeViewModel
import com.aol.moneytracker.presentation.screens.stats.StatsViewModel
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ProvideAppLanguage
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    private val homeViewModel: HomeViewModel by viewModels {
        val app = application as MoneyTrackerApp
        HomeViewModel.provideFactory(app.repository)
    }

    private val statsViewModel: StatsViewModel by viewModels {
        val app = application as MoneyTrackerApp
        StatsViewModel.provideFactory(app.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            // The card pictures are read ahead, off the main thread, so that a slow phone does not
            // stall on all of them the first time the wallet tab is opened.
            val wallets = WalletStateHolder.wallets.toList()
            LaunchedEffect(wallets.map { it.providerKey to it.cardDesign }) {
                withContext(Dispatchers.Default) {
                    wallets.forEach {
                        CardDesigns.face(this@MainActivity, it.cardDesign, it.providerKey)
                    }
                }
            }

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    MainScaffold(
                        homeViewModel = homeViewModel,
                        statsViewModel = statsViewModel,
                        isDarkMode = isDarkMode,
                        onDarkModeChange = { enabled ->
                            ThemeManager.setDarkMode(this@MainActivity, enabled)
                        }
                    )
                }
            }
        }
    }
}
