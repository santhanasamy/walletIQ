package com.sparkwave.walletatease.feature.accountlink

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.core.data.account.AccountNoticeStore
import com.sparkwave.walletatease.core.data.account.LinkNoticeKind
import com.sparkwave.walletatease.core.domain.account.AccountIdentity
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggleKeys
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggles
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.SyncStatus
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the account notices need from the binding and the notice store, read on [AccountNoticeViewModel.refresh]. */
internal data class AccountSnapshot(
    val uidHash6: String?,
    val label: UiText?,               // null: not bound
    val kind: LinkNoticeKind,
    val signedIn: Boolean,            // a Firebase user is present (not a passcode-only session)
    val linkNoticeUid6: String?,
    val firstSyncUid6: String?,
    val noticesEnabled: Boolean       // the ACCOUNT_LINK_NOTICE toggle
)

/** The S1 and S4 surfaces' state. [label] also feeds the S2 line and the S3 row. */
internal data class AccountNoticeUi(
    val label: UiText? = null,
    val kind: LinkNoticeKind = LinkNoticeKind.Bind,
    val signedIn: Boolean = false,
    val syncEnabled: Boolean = false,
    val linkNoticeDue: Boolean = false,
    val firstSyncDue: Boolean = false
)

/**
 * S1 is due when the bound account's `uid_hash6` is not the one last shown the notice.
 * Old bindings without `uid_hash6` use "legacy" as a stable fallback key.
 */
internal fun linkNoticeDue(snapshot: AccountSnapshot): Boolean {
    if (!snapshot.noticesEnabled || snapshot.label == null) return false
    val uid6 = snapshot.uidHash6 ?: "legacy"
    return uid6 != snapshot.linkNoticeUid6
}

/**
 * S4 is a level check, so a first sync run by SyncWorker in the background shows it next time the
 * app is open: sync on, the Personal ledger has synced, not yet confirmed for this `uid_hash6`, and
 * never while S1 is still due for the same account.
 * Old bindings without `uid_hash6` use "legacy" as a stable fallback key.
 */
internal fun firstSyncDue(snapshot: AccountSnapshot, status: SyncStatus): Boolean {
    if (!snapshot.noticesEnabled || snapshot.label == null) return false
    val uid6 = snapshot.uidHash6 ?: "legacy"
    return status.enabled &&
        (status.personalLastSyncAt ?: 0L) > 0L &&
        snapshot.firstSyncUid6 != uid6 &&
        snapshot.linkNoticeUid6 == uid6
}

/**
 * Drives the one-time account-link notice (S1, a SecureApp gate after onboarding) and the
 * first-sync confirmation (S4, a MainRoute dialog). Reads only the binding, so it works offline
 * and in a passcode session. Never touches the unlock state or the `app_lock` keys.
 */
@HiltViewModel
internal class AccountNoticeViewModel @Inject constructor(
    private val identity: AccountIdentity,
    private val store: AccountNoticeStore,
    private val toggles: FeatureToggles,
    private val authenticator: GoogleAuthenticator,
    private val syncController: SyncController
) : ViewModel() {
    private val snapshot = MutableStateFlow(read())
    private val _state = MutableStateFlow(toUi(snapshot.value, syncController.isEnabled, firstSyncDue = false))
    private var lastSyncStatus: SyncStatus = SyncStatus(syncController.isEnabled, SyncStatus.State.IDLE, null, 0, null)

    // The toggle flow is combined so App Toggles hides or brings back S1 and S4 without a refresh.
    val state: StateFlow<AccountNoticeUi> = _state

    init {
        // Update state when sync status or toggles change
        viewModelScope.launch {
            combine(snapshot, syncController.status, toggles.toggles) { snap, status, _ ->
                lastSyncStatus = status
                val updated = snap.copy(noticesEnabled = toggles.isEnabled(FeatureToggleKeys.ACCOUNT_LINK_NOTICE))
                toUi(updated, status.enabled, firstSyncDue(updated, status))
            }.collect { _state.value = it }
        }
    }

    /** Re-reads the binding and the flags; a rebind, switch or sign-out may have changed them. */
    fun refresh() {
        val snap = read()
        snapshot.value = snap
        // Update state synchronously using the last seen sync status
        _state.value = toUi(snap, lastSyncStatus.enabled, firstSyncDue(snap, lastSyncStatus))
    }

    /** "Got it" (and "Turn on sync"): the notice is done for this account. */
    fun acknowledgeLinkNotice() {
        val uid6 = snapshot.value.uidHash6 ?: "legacy"
        store.acknowledgeLinkNotice(uid6)
        refresh()
    }

    /** "OK" on the first-sync confirmation. */
    fun acknowledgeFirstSync() {
        val uid6 = snapshot.value.uidHash6 ?: "legacy"
        store.acknowledgeFirstSync(uid6)
        refresh()
    }

    private fun read() = AccountSnapshot(
        uidHash6 = identity.uidHash6(),
        label = accountLabel(identity.emailHint(), identity.provider()),
        kind = store.linkNoticeKind(),
        signedIn = authenticator.currentUid() != null,
        linkNoticeUid6 = store.linkNoticeUid6(),
        firstSyncUid6 = store.firstSyncUid6(),
        noticesEnabled = toggles.isEnabled(FeatureToggleKeys.ACCOUNT_LINK_NOTICE)
    )

    private fun toUi(snap: AccountSnapshot, syncEnabled: Boolean, firstSyncDue: Boolean) = AccountNoticeUi(
        label = snap.label,
        kind = snap.kind,
        signedIn = snap.signedIn,
        syncEnabled = syncEnabled,
        linkNoticeDue = linkNoticeDue(snap),
        firstSyncDue = firstSyncDue
    )
}
