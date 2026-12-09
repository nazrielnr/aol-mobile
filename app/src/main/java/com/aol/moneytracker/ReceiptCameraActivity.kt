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
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.presentation.screens.camera.ReceiptCameraScreen
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ProvideAppLanguage
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReceiptCameraActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WalletStateHolder.ensureInitialized(this)
        val app = applicationContext as MoneyTrackerApp
        var isSavingReceipt = false

        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        ReceiptCameraScreen(
                            onBackClick = { finish() },
                            onSaveReceipt = { title, amount, type, categoryId, note, dateMillis ->
                                if (isSavingReceipt) return@ReceiptCameraScreen
                                isSavingReceipt = true

                                val primaryWallet = WalletStateHolder.wallets.firstOrNull()
                                val catObj = Category.findCategory(categoryId, type)
                                val newTx = Transaction(
                                    title = title,
                                    amount = amount,
                                    type = type,
                                    categoryId = categoryId,
                                    categoryName = getString(catObj.nameRes),
                                    dateMillis = dateMillis,
                                    note = note,
                                    walletId = primaryWallet?.id
                                )
                                app.applicationScope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            app.repository.insertTransaction(newTx)
                                        }
                                    }
                                    val insertedId = result.getOrNull()
                                    if (insertedId != null) {
                                        WalletStateHolder.applyTransactionEffect(
                                            this@ReceiptCameraActivity,
                                            newTx.copy(id = insertedId)
                                        )
                                        Toast.makeText(
                                            this@ReceiptCameraActivity,
                                            getString(R.string.snackbar_transaction_saved, newTx.title),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        finish()
                                    } else {
                                        isSavingReceipt = false
                                        Toast.makeText(
                                            this@ReceiptCameraActivity,
                                            R.string.error_transaction_save_failed,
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
            context.startActivity(Intent(context, ReceiptCameraActivity::class.java))
        }
    }
}
