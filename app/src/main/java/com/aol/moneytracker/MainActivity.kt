package com.aol.moneytracker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.aol.moneytracker.presentation.screens.intro.IntroGate
import com.aol.moneytracker.presentation.screens.intro.IntroScreen
import com.aol.moneytracker.presentation.screens.intro.SplashOverlay
import com.aol.moneytracker.presentation.screens.intro.splashLift
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import com.aol.moneytracker.util.IntroPreferences
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.aol.moneytracker.notification.NotificationCapturePreferences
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.lifecycle.lifecycleScope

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

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /**
     * Payment confirmations are posted as notifications, which Android 13+
     * only shows once the user allows it. Asked only while capture is on.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (!NotificationCapturePreferences.isEnabled()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) requestNotificationPermissionIfNeeded()
        // Home's data is read now, while the opening plays, rather than once Home is built: then
        // Home is built with it, in one go, instead of building again when it arrives mid-opening.
        lifecycleScope.launch { homeViewModel.uiState.first { !it.isLoading } }
        // The app's own opening waits for the system splash to leave, then takes over at once.
        val systemSplashGone = mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { view ->
                view.remove()
                systemSplashGone.value = true
            }
        }
        setContent {
            val isDarkMode by ThemeManager.isDarkMode.collectAsState()

            ProvideAppLanguage {
                MoneyTrackerTheme(darkTheme = isDarkMode) {
                    var introSeen by remember { mutableStateOf(IntroPreferences.isSeen(this@MainActivity)) }
                    // Played on a fresh start only, not when the screen is rebuilt.
                    var splashing by rememberSaveable { mutableStateOf(true) }
                    val splashClock = remember { mutableFloatStateOf(0f) }
                    // Built once the opening's glow is up, not under its first frames: building it
                    // holds up a frame or two, which a still screen does not show.
                    var appBuilt by remember { mutableStateOf(!splashing) }

                    // The card pictures are read ahead, off the main thread, so that a slow phone
                    // does not stall on all of them the first time the wallet tab is opened. Not
                    // during the opening: reading them locks the app's resources, which Home is
                    // being built from then, and it would wait on every one of them.
                    val wallets = WalletStateHolder.wallets.toList()
                    LaunchedEffect(splashing, wallets.map { it.providerKey to it.cardDesign }) {
                        if (splashing) return@LaunchedEffect
                        withContext(Dispatchers.Default) {
                            wallets.forEach {
                                CardDesigns.face(this@MainActivity, it.cardDesign, it.providerKey)
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        // The app is pulled forward as the opening clears off it.
                        Box(
                            modifier = Modifier.graphicsLayer {
                                val lift = if (splashing) splashLift(splashClock.floatValue) else 1f
                                scaleX = lift
                                scaleY = lift
                            }
                        ) {
                            if (appBuilt) IntroGate(
                                introSeen = introSeen,
                                onIntroDone = {
                                    IntroPreferences.markSeen(this@MainActivity)
                                    introSeen = true
                                },
                                intro = { onStart, loading ->
                                    IntroScreen(
                                        darkTheme = isDarkMode,
                                        started = true,
                                        onDone = onStart,
                                        loading = loading
                                    )
                                },
                                home = {
                                    MainScaffold(
                                        homeViewModel = homeViewModel,
                                        statsViewModel = statsViewModel,
                                        isDarkMode = isDarkMode,
                                        onDarkModeChange = { enabled ->
                                            ThemeManager.setDarkMode(this@MainActivity, enabled)
                                        },
                                        preloadOthers = !splashing
                                    )
                                }
                            )
                        }
                        if (splashing) {
                            SplashOverlay(
                                darkTheme = isDarkMode,
                                systemSplashGone = systemSplashGone.value,
                                clock = splashClock,
                                onBuildApp = { appBuilt = true },
                                onFinished = { splashing = false })
                        }
                    }
                }
            }
        }
    }
}
