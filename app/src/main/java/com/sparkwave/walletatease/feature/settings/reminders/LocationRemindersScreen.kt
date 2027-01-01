package com.sparkwave.walletatease.feature.settings.reminders

import androidx.compose.runtime.Composable
import com.sparkwave.walletatease.feature.reminders.PlaceReminderPanel

@Composable
internal fun LocationRemindersScreen(categories: List<String>) {
    PlaceReminderPanel(categories)
}
