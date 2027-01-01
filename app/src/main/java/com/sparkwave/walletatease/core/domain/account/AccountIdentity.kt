package com.sparkwave.walletatease.core.domain.account

internal interface AccountIdentity {
    fun fileTag(): String
    fun uidHash6(): String?
    fun emailHint(): String?
    fun provider(): String?
}
