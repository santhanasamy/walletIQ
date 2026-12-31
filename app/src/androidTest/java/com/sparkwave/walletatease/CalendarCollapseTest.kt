package com.sparkwave.walletatease

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.calendar.CalendarScreen
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth

class CalendarCollapseTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun collapseAndExpandCalendar() {
        composeTestRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                CalendarScreen(
                    insets = PaddingValues(0.dp),
                    month = YearMonth.of(2026, 12),
                    selectedDay = "2026-12-08",
                    dayTotals = emptyMap(),
                    daily = emptyMap(),
                    onMonthChange = {},
                    onSelectDay = {},
                    onAddForDay = {},
                    onPreview = {},
                    onEdit = {},
                    onDelete = {}
                )
            }
        }

        // Initially expanded - day from a different week should be visible
        composeTestRule.onNodeWithTag("2026-12-22").assertIsDisplayed()

        // Collapse the calendar
        composeTestRule.onNodeWithContentDescription("Collapse calendar").performClick()

        // After collapse - day from different week should not be visible
        composeTestRule.onNodeWithTag("2026-12-22").assertIsNotDisplayed()
        // But day from same week (Dec 8-14) should be visible
        composeTestRule.onNodeWithTag("2026-12-10").assertIsDisplayed()

        // Expand the calendar again
        composeTestRule.onNodeWithContentDescription("Expand calendar").performClick()

        // After expand - day from different week should be visible again
        composeTestRule.onNodeWithTag("2026-12-22").assertIsDisplayed()
    }
}
