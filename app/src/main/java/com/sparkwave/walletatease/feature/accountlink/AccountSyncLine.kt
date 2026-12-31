package com.sparkwave.walletatease.feature.accountlink

import android.text.format.DateUtils
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.sync.SyncStatus
import com.sparkwave.walletatease.core.ui.UiText

/** What the account line says about the Personal ledger's sync, before any wording. */
internal sealed interface AccountSyncState {
    data object SignedOut : AccountSyncState
    data object Off : AccountSyncState
    data object Syncing : AccountSyncState
    data object Offline : AccountSyncState
    data object Error : AccountSyncState
    data class Waiting(val count: Int) : AccountSyncState
    data class Synced(val at: Long) : AccountSyncState
    data object Never : AccountSyncState
}

/**
 * The sync state of a bound device, first match wins (design §5.5). ATTENTION is not a row of its
 * own: it falls through to the waiting or synced row, and Settings keeps its "couldn't sync" row.
 * The synced time is the Personal ledger's, so an active trip doesn't show the trip's time.
 */
internal fun accountSyncState(status: SyncStatus, signedIn: Boolean): AccountSyncState {
    val lastSyncAt = status.personalLastSyncAt
    return when {
        !signedIn -> AccountSyncState.SignedOut
        !status.enabled -> AccountSyncState.Off
        status.state == SyncStatus.State.SYNCING -> AccountSyncState.Syncing
        status.state == SyncStatus.State.OFFLINE -> AccountSyncState.Offline
        status.state == SyncStatus.State.ERROR -> AccountSyncState.Error
        status.dirtyCount > 0 -> AccountSyncState.Waiting(status.dirtyCount)
        lastSyncAt != null -> AccountSyncState.Synced(lastSyncAt)
        else -> AccountSyncState.Never
    }
}

/**
 * S2, the line under Online sync: which account the Personal ledger syncs to and how it is doing.
 * [emailHint] is the account label (masked email, or the provider fallback); null means the
 * device is not bound, and the line is hidden. [relativeTime] formats the synced time against [now].
 */
internal fun accountSyncLine(
    status: SyncStatus,
    emailHint: String?,
    signedIn: Boolean,
    now: Long,
    relativeTime: (at: Long, now: Long) -> String = ::relativeSyncTime
): UiText? {
    val email = emailHint ?: return null
    return when (val state = accountSyncState(status, signedIn)) {
        AccountSyncState.SignedOut -> UiText.Res(R.string.account_sync_signed_out, listOf(email))
        AccountSyncState.Off -> UiText.Res(R.string.account_sync_off, listOf(email))
        AccountSyncState.Syncing -> UiText.Res(R.string.account_sync_syncing, listOf(email))
        AccountSyncState.Offline -> UiText.Res(R.string.account_sync_offline, listOf(email))
        AccountSyncState.Error -> UiText.Res(R.string.account_sync_error, listOf(email))
        is AccountSyncState.Waiting -> UiText.Plural(R.plurals.account_sync_waiting, state.count, listOf(state.count, email))
        is AccountSyncState.Synced -> UiText.Res(R.string.account_sync_synced, listOf(email, relativeTime(state.at, now)))
        AccountSyncState.Never -> UiText.Res(R.string.account_sync_never, listOf(email))
    }
}

/** S3's second line: the S2 state without the email, for the Personal Ledger Details row. */
internal fun ledgerDetailsSyncLine(
    status: SyncStatus,
    signedIn: Boolean,
    now: Long,
    relativeTime: (at: Long, now: Long) -> String = ::relativeSyncTime
): UiText = when (val state = accountSyncState(status, signedIn)) {
    AccountSyncState.SignedOut -> UiText.Res(R.string.ledger_details_sync_signed_out)
    AccountSyncState.Off -> UiText.Res(R.string.ledger_details_sync_off)
    AccountSyncState.Syncing -> UiText.Res(R.string.ledger_details_sync_syncing)
    AccountSyncState.Offline -> UiText.Res(R.string.ledger_details_sync_offline)
    AccountSyncState.Error -> UiText.Res(R.string.ledger_details_sync_error)
    is AccountSyncState.Waiting -> UiText.Plural(R.plurals.ledger_details_sync_waiting, state.count, listOf(state.count))
    is AccountSyncState.Synced -> UiText.Res(R.string.ledger_details_sync_synced, listOf(relativeTime(state.at, now)))
    AccountSyncState.Never -> UiText.Res(R.string.ledger_details_sync_never)
}

/**
 * The bound account as the notices name it: the masked email hint, or "your Google account" /
 * "your email account" from the provider when an old link has no hint. Null when not bound.
 */
internal fun accountLabel(emailHint: String?, provider: String?): UiText? = when {
    provider == null -> null
    !emailHint.isNullOrBlank() -> UiText.Raw(emailHint)
    provider == AccountBindingStore.PROVIDER_EMAIL -> UiText.Res(R.string.account_link_fallback_email)
    else -> UiText.Res(R.string.account_link_fallback_google)
}

/**
 * "2 minutes ago", at minute resolution, so the 1-minute ticker keeps it current. A sync that
 * finished after the last tick is clamped to now, so it never reads "in 0 minutes".
 */
internal fun relativeSyncTime(at: Long, now: Long): String =
    DateUtils.getRelativeTimeSpanString(minOf(at, now), now, DateUtils.MINUTE_IN_MILLIS).toString()

/** How often the account line recomposes so its relative time stays current. */
internal const val ACCOUNT_LINE_TICK_MS = 60_000L
