package com.aol.moneytracker.presentation.components

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.screens.notification.NotificationStateHolder
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme

/** Persistent top bar of the home screen: settings, period, notifications. */
@Composable
fun GlobalTopBar(
    months: List<String>,
    selectedMonth: String,
    onMonthSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    hasUnreadNotifications: Boolean = NotificationStateHolder.hasUnread,
    onSettingsClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {}
) {
    // Not a Surface, which would clip a tugged button. It still keeps touches off what lies under.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {}
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(HeaderHeight)
                .padding(horizontal = 20.dp)
        ) {
            // Left: Settings
            Surface(
                onClick = onSettingsClick,
                shape = CircleShape,
                color = Color.Transparent,
                border = null,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(ControlHeight)
                    .liquidTouch(
                        CircleShape,
                        glass = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Center: Month Selector Dropdown Pill (Matching Aktivitas pill style)
            Box(
                modifier = Modifier.align(Alignment.Center)
            ) {
                AppDropdownMenu(
                    items = months,
                    selectedItem = selectedMonth,
                    onItemSelected = onMonthSelected,
                    dropdownName = "HomeMonthDropdown",
                    glassTrigger = true,
                    triggerShape = CircleShape,
                    triggerHeight = ControlHeight,
                    triggerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    triggerBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    menuAlignment = Alignment.TopCenter,
                    menuWidth = 196.dp
                )
            }

            // Right: Notification Bell Button (Matching Aktivitas pill style)
            Surface(
                onClick = onNotificationClick,
                shape = CircleShape,
                color = Color.Transparent,
                border = null,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(ControlHeight)
                    .liquidTouch(
                        CircleShape,
                        glass = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f)
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier.size(21.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = stringResource(R.string.cd_notifications),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                        if (hasUnreadNotifications) {
                            Box(
                                modifier = Modifier
                                    .size(8.5.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MoneyTrackerTheme.colors.notificationBadge)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
