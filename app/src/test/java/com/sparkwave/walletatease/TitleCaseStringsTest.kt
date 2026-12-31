package com.sparkwave.walletatease

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TitleCaseStringsTest {
    companion object {
        val TITLE_KEYS = listOf(
            // Section titles
            "category_theme",
            "collab_members",
            "collab_pending_invites",
            "collab_title",
            "forecast_monthly_forecast",
            "insights_budget_vs_actual",
            "insights_category_spending",
            "insights_income_vs_expenses",
            "insights_monthly_spending",
            "insights_reports",
            "ledger_budget_progress",
            "ledger_category_budgets",
            "ledger_data_management",
            "ledger_preferences",
            "ledger_recent_transactions",
            "ledger_spending_overview",
            "ledger_transactions_title",
            "places_title",
            "settings_appearance",
            "settings_security",
            "settings_developer",
            "settings_app_toggles",
            "ledger_details_section_details",
            "ledger_details_section_manage",
            "ledger_details_title",
            "trip_budget_title",
            "trip_details_section_actions",
            "trip_details_section_details",
            "trip_details_section_summary",
            "trip_reports_by_person_title",
            "trip_who_owes_whom",
            // Tab labels
            "category_manage_expense",
            "category_manage_income",
            "ledger_recurring_expenses",
            "ledger_recurring_income",
            "ledger_v1_tab_shared",
            "ledger_v1_tab_trips",
            // Dialog titles
            "category_icons_title",
            "collab_create_ledger_title",
            "collab_delete_confirm_title",
            "collab_invite_to",
            "collab_leave_confirm_title",
            "category_manage_edit_title",
            "ledger_budget_alerts",
            "ledger_delete_category",
            "ledger_delete_schedule_title",
            "ledger_sync_merge_title",
            "ledger_sync_use_cloud_confirm_title",
            "plan_overallocation_title",
            "settings_your_name",
            "signin_passcode_tip_title",
            "signin_rebind_title",
            "trip_details_edit",
            "trip_details_rename_title",
            "trip_icon_picker_title",
            "trip_settle_up",
            "ledger_info_personal_title",
            "ledger_info_shared_title",
            "ledger_info_trip_title",
            // Screen and sheet titles
            "category_edit_title",
            "category_new_title",
            "category_new_subcategory_title",
            "category_edit_income_type_title",
            "category_new_income_type_title",
            "ledger_settings_title",
            "ledger_switcher_title",
            "ledger_v1_title",
            "recurring_new_expense_title",
            "recurring_new_income_title",
            "recurring_edit_expense_title",
            "recurring_edit_income_title",
            "signin_title",
            "signin_create_account_title",
            "signin_switch_title",
            "signin_wipe_pending_title",
            "signin_rebind_verify_title",
            "trip_add_participants_title",
            "trip_balances_title",
            "trip_create_title",
            "trip_details_title",
            "trip_details_archive_title",
            "trip_details_unarchive_title",
            "trip_details_delete_title",
            "trip_details_leave_title",
            "trip_details_remove_title",
            "settings_manage_categories",
            "ledger_recurring_payments",
            "ledger_location_reminders",
            "ledger_section_personal",
            "ledger_section_shared",
            "ledger_section_trips",
            "ledger_v1_shared_empty_title",
            "ledger_v1_trips_empty_title",
            "settings_legal",
            "legal_privacy_title",
            "legal_terms_title",
            "terms_gate_title",
            "settings_demo_data_title",
            "ledger_export_confirm_title",
            "reset_data_title",
            "reset_soft_title",
            "reset_hard_title",
            "reset_warning_soft_title",
            "reset_warning_hard_title",
            "reset_progress_title",
            "reset_result_title"
        )

        // Minor words from spec: a, an, the, and, or, of, to, in, on, for, by, vs, versus
        // Exception: last meaningful word may be capitalized even if it's a minor word (e.g., "Sign In")
        private val MINOR_WORDS = setOf(
            "a", "an", "the", "and", "or", "of", "to", "in", "on", "for", "by", "vs", "versus"
        )
    }

    @Test
    fun everyTitleKeyIsTitleCase() {
        val strings = loadStrings()
        val bad = TITLE_KEYS.filter { key -> !isTitleCase(strings.getValue(key)) }
            .map { "$it=${strings[it]}" }
        assertEquals(emptyList<String>(), bad)
    }

    @Test
    fun ruleExamples() {
        assertTrue(isTitleCase("Income versus Expenses"))
        assertTrue(isTitleCase("Delete This Ledger?"))
        assertTrue(isTitleCase("New Sub-Category"))
        assertFalse(isTitleCase("Switch ledger"))
        assertFalse(isTitleCase("Budget Versus Actual"))
    }

    private fun loadStrings(): Map<String, String> {
        val stringsFile = File("src/main/res/values/strings.xml")
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(stringsFile)

        val stringNodes = doc.getElementsByTagName("string")
        val result = mutableMapOf<String, String>()

        for (i in 0 until stringNodes.length) {
            val node = stringNodes.item(i)
            val name = node.attributes.getNamedItem("name")?.nodeValue
            val value = node.textContent?.replace("\\'", "'")
            if (name != null && value != null) {
                result[name] = value
            }
        }

        return result
    }

    private fun isTitleCase(value: String): Boolean {
        val words = value.split(' ')

        // Find the last word that starts with a letter (ignoring punctuation like ?)
        val lastWordIndex = words.indexOfLast { word ->
            word.any { it.isLetter() }
        }

        for (wordIndex in words.indices) {
            val word = words[wordIndex]
            val parts = word.split('-')

            // Find last part in this word that starts with a letter
            val lastPartIndex = parts.indexOfLast { it.isNotEmpty() && it[0].isLetter() }

            for (partIndex in parts.indices) {
                val part = parts[partIndex]

                // Skip tokens that don't start with a letter (placeholders, emoji, punctuation)
                if (part.isEmpty() || !part[0].isLetter()) {
                    continue
                }

                // First token must start uppercase
                if (wordIndex == 0 && partIndex == 0) {
                    if (!part[0].isUpperCase()) {
                        return false
                    }
                    continue
                }

                // Last meaningful token must start uppercase (even if it's a minor word)
                if (wordIndex == lastWordIndex && partIndex == lastPartIndex) {
                    if (!part[0].isUpperCase()) {
                        return false
                    }
                    continue
                }

                // Check if this is a minor word
                val lowerPart = part.lowercase()
                if (lowerPart in MINOR_WORDS) {
                    // Minor words must be all lowercase
                    if (part != lowerPart) {
                        return false
                    }
                } else {
                    // Non-minor words must start uppercase
                    if (!part[0].isUpperCase()) {
                        return false
                    }
                }
            }
        }

        return true
    }
}
