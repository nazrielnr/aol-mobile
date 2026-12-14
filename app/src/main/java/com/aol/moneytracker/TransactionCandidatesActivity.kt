package com.aol.moneytracker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.aol.moneytracker.presentation.screens.notification.CandidateReviewScreen
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.ProvideAppLanguage
import com.aol.moneytracker.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Review queue for transaction candidates parsed from notifications.
 *
 * Opening this screen also backfills notifications that were captured before
 * Phase 3 existed, so no captured content is silently skipped.
 */
class TransactionCandidatesActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = applicationContext as MoneyTrackerApp
        app.applicationScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { app.notificationIngestUseCase.processBacklog() }
            }
        }

        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        CandidateReviewScreen(
                            onBackClick = { finish() },
                            initialCandidateId = intent
                                ?.getLongExtra(EXTRA_CANDIDATE_ID, 0L)
                                ?.takeIf { it > 0L }
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_CANDIDATE_ID = "extra_candidate_id"

        fun start(context: Context) {
            context.startActivity(Intent(context, TransactionCandidatesActivity::class.java))
        }

        /** Opens the queue with the confirm sheet of [candidateId] already shown. */
        fun intent(context: Context, candidateId: Long): Intent =
            Intent(context, TransactionCandidatesActivity::class.java)
                .putExtra(EXTRA_CANDIDATE_ID, candidateId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
