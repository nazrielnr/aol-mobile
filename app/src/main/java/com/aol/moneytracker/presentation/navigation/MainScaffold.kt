package com.aol.moneytracker.presentation.navigation

import androidx.compose.runtime.LaunchedEffect
import com.aol.moneytracker.presentation.components.LocalMenuBackdrop
import com.aol.moneytracker.presentation.components.LocalGlassBackdrop
import androidx.compose.runtime.CompositionLocalProvider
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognizerIntent
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aol.moneytracker.R
import com.aol.moneytracker.ReceiptCameraActivity
import com.aol.moneytracker.SettingsActivity
import com.aol.moneytracker.domain.model.Category
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.presentation.components.glassBackdrop
import com.aol.moneytracker.presentation.components.rememberGlassBackdrop
import com.aol.moneytracker.presentation.components.VoiceAssistantPopupOverlay
import com.aol.moneytracker.presentation.screens.activity.ActivityScreen
import com.aol.moneytracker.presentation.screens.home.HomeScreen
import com.aol.moneytracker.presentation.screens.home.HomeViewModel
import com.aol.moneytracker.presentation.screens.stats.StatsScreen
import com.aol.moneytracker.presentation.screens.stats.StatsViewModel
import com.aol.moneytracker.presentation.screens.wallet.TransactionWalletMeta
import com.aol.moneytracker.presentation.screens.mine.MineScreen
import com.aol.moneytracker.presentation.screens.wallet.WalletStateHolder
import com.aol.moneytracker.presentation.screens.wallet.bankWithCustomBracket
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import com.aol.moneytracker.util.AppLanguage
import com.aol.moneytracker.util.LanguageManager
import com.aol.moneytracker.util.MonthPeriodOption
import com.aol.moneytracker.util.MonthPeriodOptions
import com.aol.moneytracker.util.VoiceParser
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(
    homeViewModel: HomeViewModel,
    statsViewModel: StatsViewModel,
    isDarkMode: Boolean = false,
    onDarkModeChange: (Boolean) -> Unit = {},
    // False while the app's opening plays: the other tabs are built after it, not during it.
    preloadOthers: Boolean = true
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })

    // Mode 1: Normal Tap -> Vertical Pill Popup (Lead Icon + Text)
    var isTapMenuOpen by remember { mutableStateOf(false) }
    // Mode 2: Long-Press & Drag -> Curved Horizontal Radial Arc (Lead Icon only)
    var isHoldArcOpen by remember { mutableStateOf(false) }
    val isAnySpeedDialOpen = isTapMenuOpen || isHoldArcOpen

    // Google Assistant-style Voice Input Popup state
    var isVoicePopupOpen by remember { mutableStateOf(false) }

    // An open wallet card swipes between wallets, so the tabs stop swiping while it is up.
    var isWalletCardOpen by remember { mutableStateOf(false) }
    // Opening a card while the tabs are still gliding must not freeze them between two pages.
    LaunchedEffect(isWalletCardOpen) {
        if (isWalletCardOpen && pagerState.currentPageOffsetFraction != 0f) {
            pagerState.animateScrollToPage(pagerState.currentPage)
        }
    }

    // Currently hovered option index during press-hold-drag: 0 = Voice (Left), 1 = Camera (Center-Top), 2 = Manual (Right)
    var hoveredOptionIndex by remember { mutableStateOf<Int?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val backdrop = rememberGlassBackdrop()
    val coroutineScope = rememberCoroutineScope()

    val currentLanguage by LanguageManager.currentLanguage.collectAsState()
    val currentYearMonth = YearMonth.now(ZoneId.systemDefault())
    val monthOptions = remember(currentLanguage, currentYearMonth) {
        MonthPeriodOptions.recentMonths(
            current = currentYearMonth,
            count = 12,
            locale = currentLanguage.locale
        )
    }
    val allPeriodsOption = MonthPeriodOption(
        key = MonthPeriodOptions.ALL_PERIODS_KEY,
        label = stringResource(R.string.period_all)
    )
    val periodOptions = monthOptions + allPeriodsOption
    val months = periodOptions.map { it.label }
    var selectedMonthKey by remember { mutableStateOf(MonthPeriodOptions.ALL_PERIODS_KEY) }
    val selectedMonth = periodOptions.firstOrNull { it.key == selectedMonthKey }?.label
        ?: allPeriodsOption.label
    val onMonthSelected: (String) -> Unit = { chosen ->
        selectedMonthKey = periodOptions.firstOrNull { it.label == chosen }?.key
            ?: MonthPeriodOptions.ALL_PERIODS_KEY
    }

    fun triggerOption(index: Int) {
        when (index) {
            0 -> {
                isVoicePopupOpen = true
            }
            1 -> {
                if (WalletStateHolder.isLoaded && WalletStateHolder.wallets.isEmpty()) {
                    com.aol.moneytracker.AddWalletActivity.start(context)
                } else {
                    ReceiptCameraActivity.start(context)
                }
            }
            2 -> {
                if (WalletStateHolder.isLoaded && WalletStateHolder.wallets.isEmpty()) {
                    com.aol.moneytracker.AddWalletActivity.start(context)
                } else {
                    com.aol.moneytracker.AddTransactionActivity.startCreate(context = context)
                }
            }
        }
    }

    // Only intercept back when Speed Dial overlay is open; otherwise let Android OS handle Predictive Back directly via Android API
    BackHandler(enabled = isAnySpeedDialOpen) {
        isTapMenuOpen = false
        isHoldArcOpen = false
        hoveredOptionIndex = null
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0.dp)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 1. Horizontal Swipeable Pager
            val pageDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            // The other tabs are built one at a time after the first frame, so opening the app does
            // not stall on all four at once and switching tabs later is still instant.
            var preloadedPages by remember { mutableIntStateOf(0) }
            LaunchedEffect(preloadOthers) {
                if (!preloadOthers) return@LaunchedEffect
                while (preloadedPages < 3) {
                    withFrameNanos {}
                    withFrameNanos {}
                    preloadedPages++
                }
            }
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop, LocalMenuBackdrop provides backdrop) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .glassBackdrop(backdrop, MaterialTheme.colorScheme.background),
                    beyondViewportPageCount = preloadedPages,
                    userScrollEnabled = !(isWalletCardOpen && pagerState.currentPage == 1),
                    key = { page -> page }
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                val strokeWidthPx = 0.5.dp.toPx()
                                // Single hairline divider drawn once per seam (on the right edge of pages 0..2 when mid-transition)
                                if (page < 3 && pageOffset > 0.0005f && pageOffset < 0.9995f) {
                                    drawLine(
                                        color = pageDividerColor,
                                        start = Offset(size.width - strokeWidthPx / 2f, 0f),
                                        end = Offset(size.width - strokeWidthPx / 2f, size.height),
                                        strokeWidth = strokeWidthPx
                                    )
                                }
                            }
                    ) {
                        when (page) {
                            0 -> {
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    onAddTransactionClick = {
                                        isHoldArcOpen = false
                                        isTapMenuOpen = true
                                    },
                                    selectedMonth = selectedMonth,
                                    months = months,
                                    onMonthSelected = onMonthSelected,
                                    onSettingsClick = {
                                        SettingsActivity.start(context)
                                    },
                                    onNotificationClick = {
                                        com.aol.moneytracker.NotificationActivity.start(context)
                                    },
                                    onNavigateToReports = {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(3)
                                        }
                                    }
                                )
                            }
                            1 -> {
                                val walletData by homeViewModel.uiState.collectAsState()
                                MineScreen(
                                    transactions = walletData.allTransactions,
                                    isActive = pagerState.currentPage == 1,
                                    onCardOpenChange = { isWalletCardOpen = it },
                                    onDeleteTransaction = homeViewModel::deleteTransaction
                                )
                            }
                            2 -> {
                                ActivityScreen(
                                    viewModel = homeViewModel,
                                    selectedMonth = selectedMonth,
                                    months = months,
                                    onMonthSelected = onMonthSelected
                                )
                            }
                            3 -> {
                                StatsScreen(
                                    viewModel = statsViewModel,
                                    selectedMonth = selectedMonth,
                                    months = months,
                                    onMonthSelected = onMonthSelected
                                )
                            }
                        }
                    }
                }
            }

            // 4. Floating Backdrop Scrim (When either Speed Dial mode is open)
            AnimatedVisibility(
                visible = isAnySpeedDialOpen,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(130)),
                modifier = Modifier.zIndex(15f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MoneyTrackerTheme.colors.backdropScrim)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            isTapMenuOpen = false
                            isHoldArcOpen = false
                            hoveredOptionIndex = null
                        }
                )
            }

            // 6. Floating Rounded Navigation Bar with Dual-Mode (+) Button (Tap vs Hold & Drag)
            FloatingBottomBar(
                pagerState = pagerState,
                backdrop = backdrop,
                isMenuOpen = isTapMenuOpen && !isHoldArcOpen,
                isArcOpen = isHoldArcOpen,
                arcHovered = hoveredOptionIndex,
                menuItems = listOf(
                    FabMenuItem(
                        label = stringResource(R.string.speed_dial_voice),
                        icon = Icons.Default.Mic,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                        onClick = {
                            isTapMenuOpen = false
                            isHoldArcOpen = false
                            hoveredOptionIndex = null
                            triggerOption(0)
                        }
                    ),
                    FabMenuItem(
                        label = stringResource(R.string.speed_dial_camera),
                        icon = Icons.Outlined.PhotoCamera,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.secondary,
                        onClick = {
                            isTapMenuOpen = false
                            isHoldArcOpen = false
                            hoveredOptionIndex = null
                            triggerOption(1)
                        }
                    ),
                    FabMenuItem(
                        label = stringResource(R.string.speed_dial_manual),
                        icon = Icons.Outlined.EditNote,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.tertiary,
                        onClick = {
                            isTapMenuOpen = false
                            isHoldArcOpen = false
                            hoveredOptionIndex = null
                            triggerOption(2)
                        }
                    )
                ),
                onAddClick = {
                    // Read afresh: two quick taps can both land before the next recomposition.
                    if (isTapMenuOpen || isHoldArcOpen) {
                        isTapMenuOpen = false
                        isHoldArcOpen = false
                        hoveredOptionIndex = null
                    } else {
                        isTapMenuOpen = true
                        isHoldArcOpen = false
                    }
                },
                isExpanded = isAnySpeedDialOpen,
                onDragStart = {
                    isTapMenuOpen = false
                    if (!isHoldArcOpen) {
                        isHoldArcOpen = true
                        triggerHapticPulse(context, view, isConfirm = false)
                    }
                    hoveredOptionIndex = null
                },
                onDragMove = { pointerOffsetFromButtonCenter ->
                    val newHover = with(density) { arcOptionAt(pointerOffsetFromButtonCenter) }

                    if (newHover != hoveredOptionIndex) {
                        hoveredOptionIndex = newHover
                        if (newHover != null) {
                            triggerHapticPulse(context, view, isConfirm = false)
                        }
                    }
                },
                onDragEnd = { wasDragged ->
                    val chosen = hoveredOptionIndex
                    hoveredOptionIndex = null
                    if (chosen != null) {
                        triggerHapticPulse(context, view, isConfirm = true)
                        isHoldArcOpen = false
                        isTapMenuOpen = false
                        triggerOption(chosen)
                    } else if (wasDragged) {
                        isHoldArcOpen = false
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(25f)
            )

            // 7. Google Assistant-Style Voice Input Popup (Catat Suara AI with TopBar Wave & Equalizer)
            VoiceAssistantPopupOverlay(
                visible = isVoicePopupOpen,
                backdrop = backdrop,
                onDismiss = { isVoicePopupOpen = false },
                onConfirmVoiceResult = { confirmedTx, openEditor ->
                    isVoicePopupOpen = false
                    if (openEditor || confirmedTx.amount <= 0L) {
                        com.aol.moneytracker.AddTransactionActivity.startCreate(
                            context = context,
                            initialTitle = confirmedTx.title,
                            initialAmount = confirmedTx.amount,
                            initialType = confirmedTx.type,
                            initialCategoryId = confirmedTx.categoryId,
                            initialNote = confirmedTx.note
                        )
                    } else {
                        homeViewModel.addTransaction(confirmedTx) { success ->
                            if (success) {
                                WalletStateHolder.applyTransactionEffect(context, confirmedTx)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.snackbar_transaction_saved, confirmedTx.title)
                                    )
                                }
                            } else {
                                Toast.makeText(
                                    context,
                                    R.string.error_transaction_save_failed,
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

/**
 * Tactile haptic vibration feedback on swipe/hover change and release selection.
 */
@Suppress("DEPRECATION")
private fun triggerHapticPulse(
    context: Context,
    view: View,
    isConfirm: Boolean
) {
    view.performHapticFeedback(
        if (isConfirm) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK
    )
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(
                    VibrationEffect.createPredefined(
                        if (isConfirm) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        if (isConfirm) 26L else 14L,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                vibrator.vibrate(if (isConfirm) 26L else 14L)
            }
        }
    } catch (_: Exception) {
    }
}

