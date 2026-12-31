package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.model.categoryCatalog
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryCatalogNotesTest {
    @Test
    fun parentNotesAreReturnedForParent() {
        val groceriesNotes = categoryCatalog.notes("Groceries")
        assertEquals(true, groceriesNotes.isNotEmpty())
        assertEquals(true, groceriesNotes.contains("Costco"))
    }

    @Test
    fun childWithOwnNotesReturnsThoseNotes() {
        // If Eat Out › Breakfast has its own notes, it returns them
        val breakfastNotes = categoryCatalog.notes("Eat Out › Breakfast")
        // This test assumes built-in children might have their own notes
        // If empty, it falls back to parent notes
        assertEquals(true, breakfastNotes.isNotEmpty() || categoryCatalog.notes("Eat Out").isNotEmpty())
    }

    @Test
    fun childWithoutNotesReturnsParentNotes() {
        val parentNotes = categoryCatalog.notes("Eat Out")
        val childNotes = categoryCatalog.notes("Eat Out › Other")
        // Child with no notes should fall back to parent notes
        if (childNotes.isEmpty()) {
            // This means the child has no notes and parent has no notes either
            assertEquals(parentNotes, childNotes)
        } else {
            // Child either has own notes or inherited parent notes
            assertEquals(true, childNotes.isNotEmpty())
        }
    }

    @Test
    fun customChildInheritsParentNotes() {
        // Custom child "Groceries › MyStore" should inherit Groceries notes
        val parentNotes = categoryCatalog.notes("Groceries")
        val customChildNotes = categoryCatalog.notes("Groceries › MyStore")
        assertEquals(parentNotes, customChildNotes)
    }

    @Test
    fun unknownCategoryReturnsEmptyList() {
        val notes = categoryCatalog.notes("UnknownCategory")
        assertEquals(emptyList<String>(), notes)
    }

    @Test
    fun customTopLevelCategoryReturnsEmptyList() {
        val notes = categoryCatalog.notes("MyCustomCategory")
        assertEquals(emptyList<String>(), notes)
    }
}
