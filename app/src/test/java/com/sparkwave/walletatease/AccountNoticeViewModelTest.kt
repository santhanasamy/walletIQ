package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.account.AccountNoticeStore
import com.sparkwave.walletatease.core.data.account.LinkNoticeKind
import com.sparkwave.walletatease.core.domain.account.AccountIdentity
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggle
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggleKeys
import com.sparkwave.walletatease.core.featuretoggle.FeatureToggles
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.SyncStatus
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.accountlink.AccountNoticeViewModel
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** S1 (account-link notice) and S4 (first-sync confirmation) due logic. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountNoticeViewModelTest {
    private val email = "sa•••@gmail.com"

    // Binding
    private var uid6: String? = "abc123"
    private var hint: String? = email
    private var provider: String? = AccountBindingStore.PROVIDER_GOOGLE
    private val identity = mockk<AccountIdentity> {
        every { uidHash6() } answers { uid6 }
        every { emailHint() } answers { hint }
        every { provider() } answers { provider }
        every { fileTag() } returns "account"
    }

    // Notice store, in memory
    private var linkAck: String? = null
    private var firstSyncAck: String? = null
    private var kind = LinkNoticeKind.Bind
    private val store = object : AccountNoticeStore {
        override fun linkNoticeUid6() = linkAck
        override fun acknowledgeLinkNotice(uidHash6: String) { linkAck = uidHash6 }
        override fun firstSyncUid6() = firstSyncAck
        override fun acknowledgeFirstSync(uidHash6: String) { firstSyncAck = uidHash6 }
        override fun linkNoticeKind() = kind
        override fun setLinkNoticeKind(kind: LinkNoticeKind) { this@AccountNoticeViewModelTest.kind = kind }
    }

    // Toggle
    private var noticesOn = true
    private val toggleList = MutableStateFlow<List<FeatureToggle>>(emptyList())
    private val toggles = mockk<FeatureToggles> {
        every { toggles } returns toggleList
        every { isEnabled(FeatureToggleKeys.ACCOUNT_LINK_NOTICE) } answers { noticesOn }
    }

    // Session and sync
    private var uid: String? = "u1"
    private val authenticator = mockk<GoogleAuthenticator>(relaxed = true) {
        every { currentUid() } answers { uid }
    }
    private val status = MutableStateFlow(SyncStatus(false, SyncStatus.State.IDLE, null, 0, null))
    private val sync = mockk<SyncController> {
        every { status } returns this@AccountNoticeViewModelTest.status
        every { isEnabled } answers { this@AccountNoticeViewModelTest.status.value.enabled }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm() = AccountNoticeViewModel(identity, store, toggles, authenticator, sync)

    private fun synced(at: Long = 5_000L) {
        status.value = SyncStatus(true, SyncStatus.State.IDLE, at, 0, null, personalLastSyncAt = at)
    }

    @Test
    fun boundAccountNotYetShownIsDueWithBindWording() {
        val state = vm().state.value
        assertTrue(state.linkNoticeDue)
        assertEquals(LinkNoticeKind.Bind, state.kind)
        assertEquals(UiText.Raw(email), state.label)
        assertFalse(state.syncEnabled)
        assertTrue(state.signedIn)
    }

    @Test
    fun gotItAcknowledgesForThisUidHash6Only() {
        val vm = vm()
        vm.acknowledgeLinkNotice()
        assertEquals("abc123", linkAck)
        assertFalse(vm.state.value.linkNoticeDue)

        // A switch or rebind gives a new uid_hash6: the notice comes back by itself.
        uid6 = "zzz999"
        vm.refresh()
        assertTrue(vm.state.value.linkNoticeDue)
    }

    @Test
    fun rebindKindPicksTheRebindWording() {
        kind = LinkNoticeKind.Rebind
        assertEquals(LinkNoticeKind.Rebind, vm().state.value.kind)
    }

    @Test
    fun syncStateFollowsTheController() {
        val vm = vm()
        assertFalse(vm.state.value.syncEnabled)
        status.value = status.value.copy(enabled = true)
        assertTrue(vm.state.value.syncEnabled)
    }

    @Test
    fun noFirebaseUserStillShowsTheNoticeButSignedOut() {
        uid = null
        val state = vm().state.value
        assertTrue(state.linkNoticeDue)
        assertFalse(state.signedIn)
    }

    @Test
    fun notBoundShowsNothing() {
        uid6 = null
        hint = null
        provider = null
        val state = vm().state.value
        assertFalse(state.linkNoticeDue)
        assertEquals(null, state.label)
    }

    @Test
    fun oldLinkWithoutHintUsesTheProviderFallback() {
        hint = null
        provider = AccountBindingStore.PROVIDER_EMAIL
        val state = vm().state.value
        assertTrue(state.linkNoticeDue)
        assertEquals(UiText.Res(R.string.account_link_fallback_email), state.label)
    }

    @Test
    fun toggleOffHidesBothNoticesButKeepsTheLabel() {
        noticesOn = false
        linkAck = "abc123"
        synced()
        val state = vm().state.value
        assertFalse(state.linkNoticeDue)
        assertFalse(state.firstSyncDue)
        assertEquals(UiText.Raw(email), state.label)
    }

    @Test
    fun toggleChangeIsPickedUpWithoutRefresh() {
        val vm = vm()
        assertTrue(vm.state.value.linkNoticeDue)
        noticesOn = false
        toggleList.value = listOf(FeatureToggle(FeatureToggleKeys.ACCOUNT_LINK_NOTICE, "t", "d", default = true, enabled = false, overridden = true))
        assertFalse(vm.state.value.linkNoticeDue)
    }

    @Test
    fun firstSyncIsSuppressedWhileTheLinkNoticeIsDue() {
        synced()
        val vm = vm()
        assertTrue(vm.state.value.linkNoticeDue)
        assertFalse(vm.state.value.firstSyncDue)

        vm.acknowledgeLinkNotice()
        assertTrue(vm.state.value.firstSyncDue)
    }

    @Test
    fun firstSyncNeedsSyncOnAndAPersonalSync() {
        linkAck = "abc123"
        val vm = vm()
        assertFalse(vm.state.value.firstSyncDue)                 // sync off

        status.value = SyncStatus(true, SyncStatus.State.IDLE, 9_000L, 0, null, personalLastSyncAt = null)
        assertFalse(vm.state.value.firstSyncDue)                 // only the active (trip) ledger synced

        synced()
        assertTrue(vm.state.value.firstSyncDue)                  // level check: a background sync counts
    }

    @Test
    fun okAcknowledgesTheFirstSyncForThisAccount() {
        linkAck = "abc123"
        synced()
        val vm = vm()
        vm.acknowledgeFirstSync()
        assertEquals("abc123", firstSyncAck)
        assertFalse(vm.state.value.firstSyncDue)
    }

    @Test
    fun oldBindingWithoutUidHash6UsesLegacyFallbackForNotices() {
        // Old binding: has hint and provider, but no uid_hash6
        uid6 = null
        hint = email
        provider = AccountBindingStore.PROVIDER_GOOGLE

        val vm = vm()
        val state = vm.state.value

        // S1 is due, keyed by "legacy"
        assertTrue(state.linkNoticeDue)
        assertEquals(UiText.Raw(email), state.label)

        // Acknowledge writes "legacy" as the key
        vm.acknowledgeLinkNotice()
        assertEquals("legacy", linkAck)
        assertFalse(vm.state.value.linkNoticeDue)

        // S4 also uses "legacy"
        linkAck = "legacy"
        synced()
        vm.refresh()
        assertTrue(vm.state.value.firstSyncDue)

        vm.acknowledgeFirstSync()
        assertEquals("legacy", firstSyncAck)
        assertFalse(vm.state.value.firstSyncDue)
    }
}
