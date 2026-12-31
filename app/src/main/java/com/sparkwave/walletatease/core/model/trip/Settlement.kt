package com.sparkwave.walletatease.core.model.trip

/**
 * A payment between two trip participants to settle debts.
 */
internal data class Settlement(
    val id: String,
    val fromMemberId: String,
    val toMemberId: String,
    val cents: Long,
    val date: String,  // ISO date string
    val note: String = ""
)

/**
 * Suggested transfer to settle debts.
 */
internal data class Transfer(
    val fromMemberId: String,
    val toMemberId: String,
    val cents: Long
)
