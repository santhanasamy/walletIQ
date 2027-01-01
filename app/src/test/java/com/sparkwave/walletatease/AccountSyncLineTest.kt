package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.sync.SyncStatus
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.accountlink.accountLabel
import com.sparkwave.walletatease.feature.accountlink.accountSyncLine
import com.sparkwave.walletatease.feature.accountlink.ledgerDetailsSyncLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Every row of the §5.5 table, first match wins, plus the S3 variant and the account label. */
class AccountSyncLineTest {
    private val email = "sa•••@gmail.com"
    private val now = 1_000_000L
    private val relative: (Long, Long) -> String = { at, n -> "${(n - at) / 60_000} min ago" }

    private fun status(
        enabled: Boolean = true,
        state: SyncStatus.State = SyncStatus.State.IDLE,
        dirty: Int = 0,
        personal: Long? = null,
        active: Long? = null
    ) = SyncStatus(enabled, state, active, dirty, null, personalLastSyncAt = personal)

    private fun line(status: SyncStatus, signedIn: Boolean = true, hint: String? = email) =
        accountSyncLine(status, hint, signedIn, now, relative)

    @Test
    fun notBoundIsHidden() {
        assertNull(line(status(), hint = null))
    }

    @Test
    fun noFirebaseUserWinsOverEverything() {
        assertEquals(
            UiText.Res(R.string.account_sync_signed_out, listOf(email)),
            line(status(state = SyncStatus.State.ERROR, dirty = 3), signedIn = false)
        )
    }

    @Test
    fun syncOff() {
        assertEquals(UiText.Res(R.string.account_sync_off, listOf(email)), line(status(enabled = false, dirty = 2)))
    }

    @Test
    fun syncing() {
        assertEquals(UiText.Res(R.string.account_sync_syncing, listOf(email)), line(status(state = SyncStatus.State.SYNCING, dirty = 2)))
    }

    @Test
    fun offline() {
        assertEquals(UiText.Res(R.string.account_sync_offline, listOf(email)), line(status(state = SyncStatus.State.OFFLINE)))
    }

    @Test
    fun error() {
        assertEquals(UiText.Res(R.string.account_sync_error, listOf(email)), line(status(state = SyncStatus.State.ERROR, dirty = 1)))
    }

    @Test
    fun waitingUsesPlurals() {
        assertEquals(
            UiText.Plural(R.plurals.account_sync_waiting, 3, listOf(3, email)),
            line(status(dirty = 3, personal = now - 60_000))
        )
    }

    @Test
    fun syncedUsesThePersonalLedgerTimeNotTheActiveOne() {
        assertEquals(
            UiText.Res(R.string.account_sync_synced, listOf(email, "2 min ago")),
            line(status(personal = now - 120_000, active = now - 600_000))
        )
    }

    @Test
    fun attentionFallsThroughToTheSyncedRow() {
        assertEquals(
            UiText.Res(R.string.account_sync_synced, listOf(email, "1 min ago")),
            line(status(state = SyncStatus.State.ATTENTION, personal = now - 60_000))
        )
    }

    @Test
    fun enabledNeverSynced() {
        // An active trip that synced doesn't count: only the Personal ledger's time is read.
        assertEquals(UiText.Res(R.string.account_sync_never, listOf(email)), line(status(active = now - 60_000)))
    }

    @Test
    fun ledgerDetailsLineDropsTheEmail() {
        fun details(s: SyncStatus, signedIn: Boolean = true) = ledgerDetailsSyncLine(s, signedIn, now, relative)
        assertEquals(UiText.Res(R.string.ledger_details_sync_signed_out), details(status(), signedIn = false))
        assertEquals(UiText.Res(R.string.ledger_details_sync_off), details(status(enabled = false)))
        assertEquals(UiText.Res(R.string.ledger_details_sync_syncing), details(status(state = SyncStatus.State.SYNCING)))
        assertEquals(UiText.Res(R.string.ledger_details_sync_offline), details(status(state = SyncStatus.State.OFFLINE)))
        assertEquals(UiText.Res(R.string.ledger_details_sync_error), details(status(state = SyncStatus.State.ERROR)))
        assertEquals(UiText.Plural(R.plurals.ledger_details_sync_waiting, 2, listOf(2)), details(status(dirty = 2)))
        assertEquals(UiText.Res(R.string.ledger_details_sync_synced, listOf("2 min ago")), details(status(personal = now - 120_000)))
        assertEquals(UiText.Res(R.string.ledger_details_sync_never), details(status()))
    }

    @Test
    fun accountLabelUsesTheHintElseTheProviderFallback() {
        assertNull(accountLabel(email, null))
        assertEquals(UiText.Raw(email), accountLabel(email, AccountBindingStore.PROVIDER_GOOGLE))
        assertEquals(UiText.Res(R.string.account_link_fallback_google), accountLabel(null, AccountBindingStore.PROVIDER_GOOGLE))
        assertEquals(UiText.Res(R.string.account_link_fallback_email), accountLabel("", AccountBindingStore.PROVIDER_EMAIL))
    }
}
