package com.aol.moneytracker.presentation.screens.notification

import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationStateHolderTest {
    @Test
    fun appNotificationFeedStartsEmptyWithoutDemoEntries() {
        NotificationStateHolder.ensureInitialized()

        assertTrue(NotificationStateHolder.notifications.isEmpty())
    }
}
