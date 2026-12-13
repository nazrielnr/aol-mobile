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
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.screens.notification.NotificationStateHolder
import com.aol.moneytracker.presentation.screens.wallet.TransferWalletScreen
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ProvideAppLanguage
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TransferWalletActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WalletStateHolder.ensureInitialized(this)

        val wallets = WalletStateHolder.wallets
        if (wallets.size < 2) {
            finish()
            return
        }

        val app = applicationContext as MoneyTrackerApp
        var isSubmitting = false

        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        TransferWalletScreen(
                            wallets = wallets,
                            onBackClick = { finish() },
                            onConfirmTransfer = { fromWallet, toWallet, amount, note ->
                                if (isSubmitting) return@TransferWalletScreen
                                isSubmitting = true

                                val toName = toWallet.bankWithCustomBracket(this@TransferWalletActivity)

                                // Validate against the ledger-derived balance before
                                // writing anything. No balances are mutated directly.
                                if (!WalletStateHolder.canTransfer(fromWallet.id, toWallet.id, amount)) {
                                    isSubmitting = false
                                    Toast.makeText(
                                        this@TransferWalletActivity,
                                        R.string.error_transfer_insufficient_balance,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    return@TransferWalletScreen
                                }

                                val transferTitle = if (note.isNotBlank()) {
                                    getString(R.string.transfer_to_title, toName) + " ($note)"
                                } else {
                                    getString(R.string.transfer_to_title, toName)
                                }

                                val transferTx = Transaction(
                                    title = transferTitle,
                                    amount = amount,
                                    type = TransactionType.EXPENSE,
                                    categoryId = "transfer",
                                    categoryName = getString(R.string.wallet_action_transfer),
                                    dateMillis = System.currentTimeMillis(),
                                    note = note,
                                    walletId = fromWallet.id,
                                    toWalletId = toWallet.id
                                )

                                // Inserting the transfer row atomically updates the
                                // derived balances. If the write fails, nothing moved.
                                app.applicationScope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            app.repository.insertTransaction(transferTx)
                                        }
                                    }
                                    if (result.isSuccess) {
                                        NotificationStateHolder.onTransactionRecorded(
                                            context = this@TransferWalletActivity,
                                            transaction = transferTx
                                        )
                                        Toast.makeText(
                                            this@TransferWalletActivity,
                                            getString(R.string.snackbar_transaction_saved, transferTx.title),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        finish()
                                    } else {
                                        isSubmitting = false
                                        Toast.makeText(
                                            this@TransferWalletActivity,
                                            R.string.error_transfer_save_failed,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, TransferWalletActivity::class.java))
        }
    }
}
