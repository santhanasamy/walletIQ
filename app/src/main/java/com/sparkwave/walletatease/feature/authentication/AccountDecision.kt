package com.sparkwave.walletatease.feature.authentication

internal data class BindingCheck(
    val bound: Boolean,
    val uidMatches: Boolean,
    val emailMatches: Boolean,
    val pinConfigured: Boolean
)

internal enum class AccountDecision {
    Bind,
    LinkConfirm,
    Unlock,
    Rebind,
    VerifyEmail,
    SwitchAccount
}

internal fun decideAccount(binding: BindingCheck, result: GoogleSignInResult.Success): AccountDecision {
    // Rule: !bound && !pin → Bind
    if (!binding.bound && !binding.pinConfigured) return AccountDecision.Bind

    // Rule 9: !bound && pin → LinkConfirm
    if (!binding.bound && binding.pinConfigured) return AccountDecision.LinkConfirm

    // Rule: uidMatches → Unlock
    if (binding.uidMatches) return AccountDecision.Unlock

    // Rule: emailMatches && emailVerified → Rebind
    if (binding.emailMatches && result.emailVerified) return AccountDecision.Rebind

    // Rule: emailMatches → VerifyEmail
    if (binding.emailMatches) return AccountDecision.VerifyEmail

    // Otherwise: SwitchAccount
    return AccountDecision.SwitchAccount
}
