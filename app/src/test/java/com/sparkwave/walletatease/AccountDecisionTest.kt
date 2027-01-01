package com.sparkwave.walletatease

import com.sparkwave.walletatease.feature.authentication.AccountDecision
import com.sparkwave.walletatease.feature.authentication.BindingCheck
import com.sparkwave.walletatease.feature.authentication.GoogleSignInResult
import com.sparkwave.walletatease.feature.authentication.decideAccount
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountDecisionTest {
    private fun ok(verified: Boolean) = GoogleSignInResult.Success("u2", null, "sam@example.com", verified)

    @Test
    fun unboundWithoutPinBinds() = assertEquals(
        AccountDecision.Bind,
        decideAccount(BindingCheck(false, false, false, false), ok(true))
    )

    @Test
    fun unboundWithPinNeedsLinkConfirm() = assertEquals(
        AccountDecision.LinkConfirm,
        decideAccount(BindingCheck(false, false, false, true), ok(true))
    )

    @Test
    fun sameUidUnlocks() = assertEquals(
        AccountDecision.Unlock,
        decideAccount(BindingCheck(true, true, false, true), ok(false))
    )

    @Test
    fun verifiedEmailMatchRebinds() = assertEquals(
        AccountDecision.Rebind,
        decideAccount(BindingCheck(true, false, true, true), ok(true))
    )

    @Test
    fun unverifiedEmailMatchNeverRebinds() = assertEquals(
        AccountDecision.VerifyEmail,
        decideAccount(BindingCheck(true, false, true, false), ok(false))
    )

    @Test
    fun differentAccountSwitches() {
        assertEquals(
            AccountDecision.SwitchAccount,
            decideAccount(BindingCheck(true, false, false, true), ok(true))
        )
        assertEquals(
            AccountDecision.SwitchAccount,
            decideAccount(BindingCheck(true, false, false, true), ok(false))
        )
    }

    @Test
    fun noEmailOnBoundMismatchSwitches() = assertEquals(
        AccountDecision.SwitchAccount,
        decideAccount(BindingCheck(true, false, false, true), GoogleSignInResult.Success("u2", null))
    )
}
