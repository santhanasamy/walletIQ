package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.backup.BackupVerifier
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for BackupVerifier counting logic across different formats.
 * Verifies that format 11 (budgets as array, categories with builtinKey)
 * and format 1-10 (budgets as object, customCategories) are counted correctly.
 */
class BackupVerifierFormatTest {

    @Test
    fun countsFormat11Correctly() {
        val format11 = """
            {
                "format": 11,
                "ledger": {"id": "test-ledger", "type": "PERSONAL", "name": "Test", "emoji": "🏠", "currency": "USD"},
                "categories": [
                    {"id": "b:food", "name": "Food", "icon": "🍔", "parentId": null, "hidden": false, "deleted": false, "builtinKey": "food"},
                    {"id": "b:transport", "name": "Transport", "icon": "🚗", "parentId": null, "hidden": false, "deleted": false, "builtinKey": "transport"},
                    {"id": "uuid-1", "name": "Pets", "icon": "🐶", "parentId": null, "hidden": false, "deleted": false, "builtinKey": null}
                ],
                "entries": [
                    {"id": "e1", "cents": 105, "categoryId": "b:food", "note": "lunch", "description": "", "date": "2026-12-01", "income": false, "recurringId": null, "occurrenceDate": null},
                    {"id": "e2", "cents": 990, "categoryId": "uuid-1", "note": "food", "description": "", "date": "2026-12-02", "income": false, "recurringId": null, "occurrenceDate": null}
                ],
                "budgets": [
                    {"categoryId": "b:food", "cents": 50000}
                ],
                "rules": [
                    {"id": "r1", "cents": 35000, "categoryId": "b:transport", "note": "rent", "start": "2026-12-01", "frequency": "Monthly", "active": true, "endDate": null, "income": false, "effectiveOn": "2026-12-01"}
                ]
            }
        """.trimIndent()

        val counts = BackupVerifier.countsOf(
            Json.parseToJsonElement(format11).jsonObject
        )

        // 2 entries, 1 rule, 1 budget, 1 custom category (Pets)
        assertEquals(BackupCounts(entries = 2, rules = 1, budgets = 1, categories = 1), counts)
    }

    @Test
    fun countsFormat10Correctly() {
        val format10 = """
            {
                "format": 10,
                "deletedCategories": [],
                "hiddenCategories": [],
                "customCategories": [
                    {"name": "Pets", "icon": "🐶"}
                ],
                "categoryIcons": [],
                "entries": [
                    {"id": 1, "cents": 105, "category": "Food", "note": "", "date": "2026-12-01", "income": false, "description": "Lunch"},
                    {"id": 2, "cents": 990, "category": "Pets", "note": "", "date": "2026-12-02", "income": false, "description": "Food"}
                ],
                "budgets": {"Food": 50000},
                "rules": [
                    {"id": 1, "cents": 35000, "category": "Housing", "note": "rent", "start": "2026-12-01", "frequency": "Monthly", "active": true, "endDate": "", "income": false, "effectiveOn": "2026-12-01"}
                ],
                "occurrences": []
            }
        """.trimIndent()

        val counts = BackupVerifier.countsOf(
            Json.parseToJsonElement(format10).jsonObject
        )

        // 2 entries, 1 rule, 1 budget (from object keys), 1 custom category
        assertEquals(BackupCounts(entries = 2, rules = 1, budgets = 1, categories = 1), counts)
    }

    @Test
    fun countsFormat9Correctly() {
        val format9 = """
            {
                "format": 9,
                "customCategories": [
                    {"name": "Hobbies", "icon": "🎨"},
                    {"name": "Dining", "icon": "🍽️"}
                ],
                "entries": [],
                "budgets": {},
                "rules": []
            }
        """.trimIndent()

        val counts = BackupVerifier.countsOf(
            Json.parseToJsonElement(format9).jsonObject
        )

        assertEquals(BackupCounts(entries = 0, rules = 0, budgets = 0, categories = 2), counts)
    }

    @Test
    fun countsFormat11WithNoCustomCategories() {
        val format11 = """
            {
                "format": 11,
                "ledger": {"id": "test-ledger", "type": "PERSONAL", "name": "Test", "emoji": "🏠", "currency": "USD"},
                "categories": [
                    {"id": "b:food", "name": "Food", "icon": "🍔", "parentId": null, "hidden": false, "deleted": false, "builtinKey": "food"},
                    {"id": "b:transport", "name": "Transport", "icon": "🚗", "parentId": null, "hidden": false, "deleted": false, "builtinKey": "transport"}
                ],
                "entries": [],
                "budgets": [],
                "rules": []
            }
        """.trimIndent()

        val counts = BackupVerifier.countsOf(
            Json.parseToJsonElement(format11).jsonObject
        )

        // No custom categories (all have builtinKey)
        assertEquals(BackupCounts(entries = 0, rules = 0, budgets = 0, categories = 0), counts)
    }
}
