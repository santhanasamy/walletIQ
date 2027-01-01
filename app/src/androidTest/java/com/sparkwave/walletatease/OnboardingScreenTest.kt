package com.sparkwave.walletatease

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.onboarding.OnboardingScreen
import com.sparkwave.walletatease.feature.onboarding.OnboardingStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OnboardingScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private var finished = 0
    private val syncNote = "Sign in with Google, or sign up with an email and password."
    private val syncLink = "Settings › Data Management › Online sync"

    private fun show(style: OnboardingStyle = OnboardingStyle.Figma) {
        composeRule.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                OnboardingScreen(onFinish = { finished++ }, style = style)
            }
        }
    }

    @Test
    fun skipOnFirstPageFinishes() {
        show()
        composeRule.onNodeWithText("Welcome to Wallet@Ease").assertIsDisplayed()
        composeRule.onNodeWithText("Skip").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun nextWalksAllPagesToStart() {
        show()
        composeRule.onNodeWithContentDescription("Page 1 of 4").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText("Personal Ledger").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText("Shared Ledger").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText("Trip").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Page 4 of 4").assertIsDisplayed()
        assertEquals(0, finished)

        composeRule.onNodeWithText("Start").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun backReturnsToPreviousPage() {
        show()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText("Personal Ledger").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Welcome to Wallet@Ease").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Page 1 of 4").assertIsDisplayed()
    }

    @Test
    fun skipFromMiddlePageFinishes() {
        show()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText("Skip").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun sharedAndTripPagesSayWhereToEnableSync() {
        show()
        composeRule.onNodeWithText(syncNote).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText(syncNote).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText(syncNote).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText(syncNote).assertIsDisplayed()
    }

    @Test
    fun syncNoteIsTextOnly() {
        show()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.onNodeWithText(syncNote).assertIsDisplayed()
        composeRule.onNodeWithText("Turn on Online sync in Settings.").assertIsDisplayed()
        composeRule.onNodeWithText(syncLink).assertDoesNotExist()
        composeRule.onNodeWithText("Enable sync").assertDoesNotExist()
    }

    @Test
    fun appThemeStyleShowsTheSamePages() {
        show(OnboardingStyle.AppTheme)
        composeRule.onNodeWithText("Welcome to Wallet@Ease").assertIsDisplayed()
        composeRule.onNodeWithText("Skip").performClick()
        assertEquals(1, finished)
    }
}
