package com.app.walletiq

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.feature.splash.SplashScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SplashScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsVersionAtBottomAndAppName() {
        val appName = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.app_name)
        compose.setContent {
            WalletIQTheme(palette = ExpensePalette.Emerald) {
                SplashScreen("1.2.3")
            }
        }
        compose.onNodeWithText("v1.2.3").assertIsDisplayed()
        compose.onNodeWithText(appName).assertIsDisplayed()

        val versionBounds = compose.onNodeWithText("v1.2.3").fetchSemanticsNode().boundsInRoot
        val appNameBounds = compose.onNodeWithText(appName).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Version should be below app name",
            versionBounds.top > appNameBounds.bottom
        )
    }

    @Test fun rendersInDarkTheme() {
        val appName = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.app_name)
        compose.setContent {
            WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
                SplashScreen("1.3-dev")
            }
        }
        compose.onNodeWithText("v1.3-dev").assertIsDisplayed()
        compose.onNodeWithText(appName).assertIsDisplayed()
    }
}
