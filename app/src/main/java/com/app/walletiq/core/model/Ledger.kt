package com.app.walletiq.core.model

internal data class Entry(
    val id: String,
    val cents: Long,
    val category: String,
    val note: String,
    val date: String,
    val income: Boolean,
    val description: String = ""
)

internal data class RecurringRule(
    val id: String,
    val cents: Long,
    val category: String,
    val note: String,
    val start: String,
    val frequency: String,
    val active: Boolean,
    val endDate: String?,
    val income: Boolean,
    val effectiveOn: String? = null
)

internal data class RecurringOccurrence(val ruleId: String, val date: String, val entryId: String)

internal data class Ledger(
    val entries: List<Entry>,
    val budgets: Map<String, Long>,
    val rules: List<RecurringRule>,
    val occurrences: List<RecurringOccurrence>,
    val categories: List<String>,
    val icons: Map<String, String>,
    val iconOverrides: Set<String> = emptySet()
)
