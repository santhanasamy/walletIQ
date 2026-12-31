package com.sparkwave.walletatease

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.feature.authentication.GoogleProfile
import com.sparkwave.walletatease.feature.settings.sections.ProfileHeader
import com.sparkwave.walletatease.feature.settings.sections.SelectionDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class SettingsProfileTest {
    @get:Rule val compose = createComposeRule()

    private fun header(name: String, profile: GoogleProfile? = null, onSave: (String) -> Unit = {}) {
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                Surface { ProfileHeader(name = name, profile = profile, photo = null, onSaveName = onSave) }
            }
        }
    }

    @Test fun emptyNameShowsPlaceholderAndAddButton() {
        header("")
        compose.onNodeWithText("Add your name").assertIsDisplayed()
        compose.onNodeWithTag("profile_add_name").assertIsDisplayed()
    }

    @Test fun addButtonOpensDialogAndSavesName() {
        var saved: String? = null
        header("") { saved = it }
        compose.onNodeWithTag("profile_add_name").performClick()
        compose.onNodeWithTag("profile_name_field").performTextReplacement("Sam")
        compose.onNodeWithText("Save").performClick()
        assertEquals("Sam", saved)
    }

    @Test fun cancelDoesNotSave() {
        var saved: String? = null
        header("") { saved = it }
        compose.onNodeWithTag("profile_add_name").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertNull(saved)
    }

    @Test fun googleNameAndEmailShowWhenNoLocalName() {
        header("", GoogleProfile("Alex Morgan", "alex@example.com", null))
        compose.onNodeWithText("Alex Morgan").assertIsDisplayed()
        compose.onNodeWithText("alex@example.com").assertIsDisplayed()
        compose.onNodeWithTag("profile_edit_name").assertIsDisplayed()
    }

    @Test fun localNameOverridesGoogleName() {
        header("Sam", GoogleProfile("Alex Morgan", null, null))
        compose.onNodeWithText("Sam").assertIsDisplayed()
        compose.onNodeWithText("Signed in with Google").assertIsDisplayed()
    }

    @Test fun selectionDialogReturnsTappedOption() {
        var picked: String? = null
        compose.setContent {
            WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
                SelectionDialog(
                    title = "Select currency",
                    options = listOf("USD", "EUR", "INR"),
                    selected = "USD",
                    label = { it },
                    onSelect = { picked = it },
                    onDismiss = {}
                )
            }
        }
        compose.onNodeWithText("Select currency").assertIsDisplayed()
        compose.onNodeWithText("INR").performClick()
        assertEquals("INR", picked)
    }

    @Test fun signedOutStateShowsWhenProfileIsNull() {
        header("Sam", profile = null)
        compose.onNodeWithText("Sam").assertIsDisplayed()
        compose.onNodeWithTag("profile_signed_out").assertIsDisplayed()
        compose.onNodeWithText("Signed out · Working offline").assertIsDisplayed()
    }

    @Test fun signedOutStateDoesNotShowWhenProfileIsPresent() {
        header("Sam", GoogleProfile("Alex Morgan", "alex@example.com", null))
        compose.onNodeWithText("Sam").assertIsDisplayed()
        compose.onNodeWithText("alex@example.com").assertIsDisplayed()
        compose.onNodeWithTag("profile_signed_out").assertDoesNotExist()
    }
}
