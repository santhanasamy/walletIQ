package com.app.walletiq.feature.settings.reminders

import androidx.compose.runtime.Composable
import com.app.walletiq.feature.reminders.PlaceReminderPanel

@Composable
internal fun LocationRemindersScreen(categories: List<String>) {
    PlaceReminderPanel(categories)
}
