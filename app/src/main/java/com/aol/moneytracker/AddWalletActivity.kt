package com.aol.moneytracker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.aol.moneytracker.presentation.components.CardDesigns
import com.aol.moneytracker.presentation.screens.wallet.AddWalletScreen
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.screens.wallet.toDomainWallet
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ProvideAppLanguage
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AddWalletActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WalletStateHolder.requireLoaded(this)

        val editWalletId = intent.getStringExtra(EXTRA_WALLET_ID)
        val existingWallet = editWalletId?.let { id ->
            WalletStateHolder.wallets.firstOrNull { it.id == id }
        }

        val app = applicationContext as MoneyTrackerApp
        var isSaving = false
        var isDeleting = false

        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AddWalletScreen(
                            initialWallet = existingWallet,
                            canDelete = existingWallet != null && WalletStateHolder.wallets.size > 1,
                            onBackClick = { finish() },
                            onSaveWallet = { savedWallet ->
                                if (!isSaving) {
                                    isSaving = true
                                    app.applicationScope.launch {
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                val wallet = savedWallet.toDomainWallet()
                                                if (existingWallet != null) {
                                                    app.walletRepository.updateWallet(
                                                        wallet = wallet,
                                                        desiredCurrentBalance = savedWallet.balance
                                                    )
                                                } else {
                                                    app.walletRepository.insertWallet(wallet)
                                                }
                                            }
                                        }
                                        if (result.isSuccess) {
                                            pruneCardImages(app)
                                            finish()
                                        } else {
                                            isSaving = false
                                            Toast.makeText(
                                                this@AddWalletActivity,
                                                R.string.error_wallet_save_failed,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            },
                            onDeleteWallet = { walletId ->
                                if (!isDeleting) {
                                    isDeleting = true
                                    app.applicationScope.launch {
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                app.walletRepository.deleteWallet(walletId)
                                            }
                                        }
                                        if (result.getOrDefault(false)) {
                                            pruneCardImages(app)
                                            finish()
                                        } else {
                                            isDeleting = false
                                            Toast.makeText(
                                                this@AddWalletActivity,
                                                R.string.error_wallet_delete_failed,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private suspend fun pruneCardImages(app: MoneyTrackerApp) = withContext(Dispatchers.IO) {
        runCatching {
            val inUse = app.walletRepository.getWalletsWithBalance().map { it.wallet.cardDesign }
            CardDesigns.prune(app, inUse)
        }
    }

    companion object {
        private const val EXTRA_WALLET_ID = "extra_wallet_id"

        fun start(context: Context) {
            context.startActivity(Intent(context, AddWalletActivity::class.java))
        }

        fun startEdit(context: Context, walletId: String) {
            context.startActivity(
                Intent(context, AddWalletActivity::class.java).apply {
                    putExtra(EXTRA_WALLET_ID, walletId)
                }
            )
        }
    }
}
