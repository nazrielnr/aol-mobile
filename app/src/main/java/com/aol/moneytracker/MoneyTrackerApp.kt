package com.aol.moneytracker

import android.app.Application
import com.aol.moneytracker.data.local.database.AppDatabase
import com.aol.moneytracker.data.repository.NotificationCaptureRepositoryImpl
import com.aol.moneytracker.data.repository.TransactionCandidateRepositoryImpl
import com.aol.moneytracker.data.repository.TransactionRepositoryImpl
import com.aol.moneytracker.data.repository.WalletRepositoryImpl
import com.aol.moneytracker.domain.notification.NotificationIngestUseCase
import com.aol.moneytracker.domain.repository.NotificationCaptureRepository
import com.aol.moneytracker.domain.repository.TransactionCandidateRepository
import com.aol.moneytracker.domain.repository.TransactionRepository
import com.aol.moneytracker.domain.repository.WalletRepository
import com.aol.moneytracker.notification.CandidateNotifier
import com.aol.moneytracker.notification.NotificationAccessManager
import com.aol.moneytracker.notification.NotificationCapturePreferences
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MoneyTrackerApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        LanguageManager.init(this)
        ThemeManager.init(this)
        com.aol.moneytracker.ai.AiSettings.init(this)
        com.aol.moneytracker.domain.model.CategoryStore.init(this)
        com.aol.moneytracker.util.BalanceVisibility.init(this)
        NotificationCapturePreferences.init(this)
        NotificationAccessManager.refresh(this)
        CandidateNotifier.ensureChannel(this)
        // Read in the background, ahead of the first screen.
        WalletStateHolder.ensureInitialized(this)
    }

    val database by lazy {
        AppDatabase.getInstance(this)
    }

    val repository: TransactionRepository by lazy {
        TransactionRepositoryImpl(database.transactionDao())
    }

    val walletRepository: WalletRepository by lazy {
        WalletRepositoryImpl(
            database = database,
            walletDao = database.walletDao(),
            transactionDao = database.transactionDao()
        )
    }

    val capturedNotificationRepository: NotificationCaptureRepository by lazy {
        NotificationCaptureRepositoryImpl(database.capturedNotificationDao())
    }

    val transactionCandidateRepository: TransactionCandidateRepository by lazy {
        TransactionCandidateRepositoryImpl(
            database = database,
            candidateDao = database.transactionCandidateDao(),
            transactionDao = database.transactionDao(),
            walletDao = database.walletDao()
        )
    }

    val notificationIngestUseCase: NotificationIngestUseCase by lazy {
        NotificationIngestUseCase(
            captureRepository = capturedNotificationRepository,
            candidateRepository = transactionCandidateRepository,
            walletRepository = walletRepository,
            eventListener = candidateNotifier
        )
    }

    val candidateNotifier: CandidateNotifier by lazy {
        CandidateNotifier(app = this, scope = applicationScope)
    }
}
