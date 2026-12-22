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
import com.aol.moneytracker.notification.CandidateNotifier
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.screens.add.AddTransactionScreen
import com.aol.moneytracker.presentation.screens.wallet.TransactionWalletMeta
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ProvideAppLanguage
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AddTransactionActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WalletStateHolder.requireLoaded(this)
        // The form needs an account to book against, so with none it asks for one first.
        if (WalletStateHolder.wallets.isEmpty()) {
            AddWalletActivity.start(this)
            finish()
            return
        }

        val isEditMode = intent?.getBooleanExtra(EXTRA_IS_EDIT, false) == true
        val txId = intent?.getLongExtra(EXTRA_TX_ID, 0L) ?: 0L
        val initialTitle = intent?.getStringExtra(EXTRA_TITLE).orEmpty()
        val initialAmount = intent?.getLongExtra(EXTRA_AMOUNT, 0L) ?: 0L
        val typeName = intent?.getStringExtra(EXTRA_TYPE) ?: TransactionType.EXPENSE.name
        val initialType = runCatching { TransactionType.valueOf(typeName) }.getOrDefault(TransactionType.EXPENSE)
        val initialCategoryId = intent?.getStringExtra(EXTRA_CATEGORY_ID)
        val initialCategoryName = intent?.getStringExtra(EXTRA_CATEGORY_NAME).orEmpty()
        val initialDateMillis = intent?.getLongExtra(EXTRA_DATE_MILLIS, System.currentTimeMillis())
            ?: System.currentTimeMillis()
        val initialNote = intent?.getStringExtra(EXTRA_NOTE).orEmpty()
        val providedWalletId = intent?.getStringExtra(EXTRA_WALLET_ID)
        val providedToWalletId = intent?.getStringExtra(EXTRA_TO_WALLET_ID)
        // Set when opened from a payment confirmation notification's Edit button.
        val candidateId = intent?.getLongExtra(EXTRA_CANDIDATE_ID, 0L) ?: 0L

        val oldTransaction = if (isEditMode) {
            Transaction(
                id = txId,
                title = initialTitle,
                amount = initialAmount,
                type = initialType,
                categoryId = initialCategoryId.orEmpty(),
                categoryName = initialCategoryName,
                dateMillis = initialDateMillis,
                note = initialNote,
                walletId = providedWalletId,
                toWalletId = providedToWalletId
            )
        } else null

        val isTransfer = initialCategoryId.equals("transfer", ignoreCase = true)
        val resolvedWalletId = providedWalletId ?: if (oldTransaction != null) {
            if (isTransfer) {
                TransactionWalletMeta.resolveTransfer(this, oldTransaction).fromWalletId
            } else {
                TransactionWalletMeta.resolveNormal(this, oldTransaction).walletId
            }
        } else null

        val resolvedToWalletId = providedToWalletId ?: if (oldTransaction != null && isTransfer) {
            TransactionWalletMeta.resolveTransfer(this, oldTransaction).toWalletId
        } else null

        val app = applicationContext as MoneyTrackerApp
        var isSaving = false

        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AddTransactionScreen(
                            wallets = WalletStateHolder.wallets,
                            isEditMode = isEditMode,
                            editingTransactionId = txId,
                            initialTitle = initialTitle,
                            initialAmount = initialAmount,
                            initialType = initialType,
                            initialCategoryId = initialCategoryId,
                            initialWalletId = resolvedWalletId,
                            initialToWalletId = resolvedToWalletId,
                            initialDateMillis = initialDateMillis,
                            initialNote = initialNote,
                            onBackClick = { finish() },
                            onSave = { savedTransaction ->
                                if (!isSaving) {
                                    isSaving = true
                                    if (isEditMode && oldTransaction != null) {
                                        app.applicationScope.launch {
                                            val result = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    app.repository.updateTransaction(savedTransaction)
                                                }
                                            }
                                            if (result.isSuccess) {
                                                // Balances are ledger-derived; only the
                                                // notification feed needs to observe it.
                                                WalletStateHolder.applyTransactionEffect(
                                                    context = this@AddTransactionActivity,
                                                    transaction = savedTransaction
                                                )
                                                setResult(RESULT_OK)
                                                finish()
                                            } else {
                                                isSaving = false
                                                Toast.makeText(
                                                    this@AddTransactionActivity,
                                                    R.string.error_transaction_save_failed,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    } else {
                                        app.applicationScope.launch {
                                            val result = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    app.repository.insertTransaction(savedTransaction)
                                                }
                                            }
                                            val insertedId = result.getOrNull()
                                            if (insertedId != null && candidateId > 0L) {
                                                withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        app.transactionCandidateRepository
                                                            .markConfirmedWithTransaction(candidateId, insertedId)
                                                    }
                                                }
                                                CandidateNotifier.cancel(this@AddTransactionActivity, candidateId)
                                            }
                                            if (insertedId != null) {
                                                WalletStateHolder.applyTransactionEffect(
                                                    context = this@AddTransactionActivity,
                                                    transaction = savedTransaction.copy(id = insertedId)
                                                )
                                                setResult(RESULT_OK)
                                                finish()
                                            } else {
                                                isSaving = false
                                                Toast.makeText(
                                                    this@AddTransactionActivity,
                                                    R.string.error_transaction_save_failed,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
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

    companion object {
        private const val EXTRA_IS_EDIT = "extra_is_edit"
        private const val EXTRA_TX_ID = "extra_tx_id"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_AMOUNT = "extra_amount"
        private const val EXTRA_TYPE = "extra_type"
        private const val EXTRA_CATEGORY_ID = "extra_category_id"
        private const val EXTRA_CATEGORY_NAME = "extra_category_name"
        private const val EXTRA_DATE_MILLIS = "extra_date_millis"
        private const val EXTRA_NOTE = "extra_note"
        private const val EXTRA_WALLET_ID = "extra_wallet_id"
        private const val EXTRA_TO_WALLET_ID = "extra_to_wallet_id"
        private const val EXTRA_CANDIDATE_ID = "extra_candidate_id"

        /**
         * A prefilled "new transaction" form. With [candidateId], saving it also
         * marks that notification candidate as confirmed by the saved row.
         */
        fun createIntent(
            context: Context,
            initialTitle: String = "",
            initialAmount: Long = 0L,
            initialType: TransactionType = TransactionType.EXPENSE,
            initialCategoryId: String? = null,
            initialCategoryName: String = "",
            initialNote: String = "",
            initialDateMillis: Long = System.currentTimeMillis(),
            initialWalletId: String? = null,
            candidateId: Long = 0L
        ): Intent = Intent(context, AddTransactionActivity::class.java).apply {
            putExtra(EXTRA_IS_EDIT, false)
            putExtra(EXTRA_TITLE, initialTitle)
            putExtra(EXTRA_AMOUNT, initialAmount)
            putExtra(EXTRA_TYPE, initialType.name)
            putExtra(EXTRA_CATEGORY_ID, initialCategoryId)
            putExtra(EXTRA_CATEGORY_NAME, initialCategoryName)
            putExtra(EXTRA_DATE_MILLIS, initialDateMillis)
            putExtra(EXTRA_NOTE, initialNote)
            initialWalletId?.let { putExtra(EXTRA_WALLET_ID, it) }
            if (candidateId > 0L) putExtra(EXTRA_CANDIDATE_ID, candidateId)
        }

        /** A new-transaction form filled from a draft, keeping its wallets and date. */
        fun startCreateFrom(context: Context, transaction: Transaction) {
            context.startActivity(intentFrom(context, transaction))
        }

        /** The same form as an intent, for a caller that waits for RESULT_OK once it is saved. */
        fun intentFrom(context: Context, transaction: Transaction): Intent = createIntent(
            context = context,
            initialTitle = transaction.title,
            initialAmount = transaction.amount,
            initialType = transaction.type,
            initialCategoryId = transaction.categoryId,
            initialCategoryName = transaction.categoryName,
            initialNote = transaction.note,
            initialDateMillis = transaction.dateMillis,
            initialWalletId = transaction.walletId
        ).apply { transaction.toWalletId?.let { putExtra(EXTRA_TO_WALLET_ID, it) } }

        fun startCreate(
            context: Context,
            initialTitle: String = "",
            initialAmount: Long = 0L,
            initialType: TransactionType = TransactionType.EXPENSE,
            initialCategoryId: String? = null,
            initialNote: String = ""
        ) {
            val intent = Intent(context, AddTransactionActivity::class.java).apply {
                putExtra(EXTRA_IS_EDIT, false)
                putExtra(EXTRA_TITLE, initialTitle)
                putExtra(EXTRA_AMOUNT, initialAmount)
                putExtra(EXTRA_TYPE, initialType.name)
                putExtra(EXTRA_CATEGORY_ID, initialCategoryId)
                putExtra(EXTRA_DATE_MILLIS, System.currentTimeMillis())
                putExtra(EXTRA_NOTE, initialNote)
            }
            context.startActivity(intent)
        }

        fun startEdit(context: Context, transaction: Transaction) {
            val intent = Intent(context, AddTransactionActivity::class.java).apply {
                putExtra(EXTRA_IS_EDIT, true)
                putExtra(EXTRA_TX_ID, transaction.id)
                putExtra(EXTRA_TITLE, transaction.title)
                putExtra(EXTRA_AMOUNT, transaction.amount)
                putExtra(EXTRA_TYPE, transaction.type.name)
                putExtra(EXTRA_CATEGORY_ID, transaction.categoryId)
                putExtra(EXTRA_CATEGORY_NAME, transaction.categoryName)
                putExtra(EXTRA_DATE_MILLIS, transaction.dateMillis)
                putExtra(EXTRA_NOTE, transaction.note)
                putExtra(EXTRA_WALLET_ID, transaction.walletId)
                putExtra(EXTRA_TO_WALLET_ID, transaction.toWalletId)
            }
            context.startActivity(intent)
        }
    }
}
