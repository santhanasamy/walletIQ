package com.sparkwave.walletatease

import androidx.compose.ui.text.font.FontFamily
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.designsystem.PaletteFont
import com.sparkwave.walletatease.core.designsystem.paletteTypography
import com.sparkwave.walletatease.core.model.DEFAULT_EXPENSE_CATEGORY
import com.sparkwave.walletatease.core.model.defaultCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCleanupTest {
    private val pickable = listOf("Groceries", "Eat Out", "Other", "Utilities › Electric")

    @Test fun savedDefaultWinsWhenStillPickable() {
        assertEquals("Eat Out", defaultCategory("Eat Out", pickable))
    }

    @Test fun emptyDefaultFallsBackToOtherNotFirst() {
        assertEquals(DEFAULT_EXPENSE_CATEGORY, defaultCategory("", pickable))
    }

    @Test fun deletedDefaultFallsBackToOther() {
        assertEquals("Other", defaultCategory("Travel", pickable))
    }

    @Test fun withoutOtherFallsBackToFirstPickable() {
        assertEquals("Groceries", defaultCategory("", listOf("Groceries", "Eat Out")))
    }

    @Test fun noCategoriesGivesEmpty() {
        assertEquals("", defaultCategory("", emptyList()))
    }

    @Test fun newPalettesKeepStablePersistedNames() {
        val names = ExpensePalette.entries.map { it.name }
        assertTrue(names.containsAll(listOf("Indigo", "Emerald", "Amber", "Orchid", "Slate", "Ocean", "Rose")))
    }

    @Test fun onlyNewPalettesChangeFont() {
        assertEquals(PaletteFont.Mono, ExpensePalette.Ocean.font)
        assertEquals(PaletteFont.Serif, ExpensePalette.Rose.font)
        ExpensePalette.entries.filterNot { it == ExpensePalette.Ocean || it == ExpensePalette.Rose }
            .forEach { assertEquals(it.name, PaletteFont.Default, it.font) }
    }

    @Test fun roseUsesSerifEverywhere() {
        val type = paletteTypography(ExpensePalette.Rose)
        assertEquals(FontFamily.Serif, type.bodyLarge.fontFamily)
        assertEquals(FontFamily.Serif, type.titleLarge.fontFamily)
        assertEquals(FontFamily.Serif, type.labelSmall.fontFamily)
    }

    @Test fun oceanUsesMonospaceForHeadingsOnly() {
        val type = paletteTypography(ExpensePalette.Ocean)
        assertEquals(FontFamily.Monospace, type.titleLarge.fontFamily)
        assertEquals(FontFamily.Monospace, type.headlineMedium.fontFamily)
        assertNotEquals(FontFamily.Monospace, type.bodyLarge.fontFamily)
    }

    @Test fun defaultPalettesShareTypography() {
        assertEquals(paletteTypography(ExpensePalette.Emerald), paletteTypography(ExpensePalette.Indigo))
    }
}
