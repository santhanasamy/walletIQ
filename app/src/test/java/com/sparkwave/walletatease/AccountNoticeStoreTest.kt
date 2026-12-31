package com.sparkwave.walletatease

import android.content.SharedPreferences
import com.sparkwave.walletatease.core.data.account.LinkNoticeKind
import com.sparkwave.walletatease.core.data.account.SharedPrefsAccountNoticeStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountNoticeStoreTest {
    private val storage = mutableMapOf<String, String>()
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true).also { editor ->
        every { editor.putString(any(), any()) } answers {
            storage[firstArg()] = secondArg()
            editor
        }
        every { editor.commit() } returns true
    }
    private val prefs = mockk<SharedPreferences>().also { prefs ->
        every { prefs.getString(any(), any()) } answers { storage[firstArg()] ?: secondArg() }
        every { prefs.edit() } returns editor
    }
    private val store = SharedPrefsAccountNoticeStore(prefs)

    @Test
    fun emptyStoreHasNoAcknowledgementsAndBindKind() {
        assertNull(store.linkNoticeUid6())
        assertNull(store.firstSyncUid6())
        assertEquals(LinkNoticeKind.Bind, store.linkNoticeKind())
    }

    @Test
    fun acknowledgementsAreStoredPerUidHash6WithCommit() {
        store.acknowledgeLinkNotice("abc123")
        store.acknowledgeFirstSync("def456")

        assertEquals("abc123", store.linkNoticeUid6())
        assertEquals("def456", store.firstSyncUid6())
        assertEquals("abc123", storage[SharedPrefsAccountNoticeStore.KEY_LINK_NOTICE])
        assertEquals("def456", storage[SharedPrefsAccountNoticeStore.KEY_FIRST_SYNC])
        verify(exactly = 2) { editor.commit() }
        verify(exactly = 0) { editor.apply() }
    }

    @Test
    fun kindRoundTripsAndUnknownValuesFallBackToBind() {
        store.setLinkNoticeKind(LinkNoticeKind.Rebind)
        assertEquals("rebind", storage[SharedPrefsAccountNoticeStore.KEY_KIND])
        assertEquals(LinkNoticeKind.Rebind, store.linkNoticeKind())

        store.setLinkNoticeKind(LinkNoticeKind.Move)
        assertEquals(LinkNoticeKind.Move, store.linkNoticeKind())

        storage[SharedPrefsAccountNoticeStore.KEY_KIND] = "something-else"
        assertEquals(LinkNoticeKind.Bind, store.linkNoticeKind())
    }

    @Test
    fun usesItsOwnFileNotAppLock() {
        assertEquals("account_notices", SharedPrefsAccountNoticeStore.FILE)
    }

    @Test
    fun legacyFallbackKeyCanBeStoredAndRetrieved() {
        store.acknowledgeLinkNotice("legacy")
        assertEquals("legacy", store.linkNoticeUid6())
        assertEquals("legacy", storage[SharedPrefsAccountNoticeStore.KEY_LINK_NOTICE])

        store.acknowledgeFirstSync("legacy")
        assertEquals("legacy", store.firstSyncUid6())
        assertEquals("legacy", storage[SharedPrefsAccountNoticeStore.KEY_FIRST_SYNC])
    }
}
