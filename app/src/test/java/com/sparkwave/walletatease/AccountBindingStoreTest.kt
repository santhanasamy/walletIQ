package com.sparkwave.walletatease

import android.content.Context
import android.content.SharedPreferences
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.backup.BackupFileName
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64

class AccountBindingStoreTest {

    @Test
    fun hashUidIsDeterministicAndSaltSensitive() {
        val uid = "test-uid-12345"
        val salt1 = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val salt2 = ByteArray(24).also { SecureRandom().nextBytes(it) }

        // Same input produces same output
        val hash1a = AccountBindingStore.hashUid(uid, salt1)
        val hash1b = AccountBindingStore.hashUid(uid, salt1)
        assertEquals(hash1a, hash1b)

        // Different salt produces different output
        val hash2 = AccountBindingStore.hashUid(uid, salt2)
        assertNotEquals(hash1a, hash2)

        // Different uid produces different output
        val hash3 = AccountBindingStore.hashUid("different-uid", salt1)
        assertNotEquals(hash1a, hash3)
    }

    @Test
    fun emailHashIgnoresCaseAndSpaces() {
        val s = ByteArray(24) { 1 }
        assertEquals(
            AccountBindingStore.hashEmail("sam@example.com", s),
            AccountBindingStore.hashEmail(" Sam@Example.COM ", s)
        )
        assertNotEquals(
            AccountBindingStore.hashEmail("sam@example.com", s),
            AccountBindingStore.hashEmail("sam2@example.com", s)
        )
    }

    @Test
    fun masksEmail() {
        assertEquals("sa•••@gmail.com", AccountBindingStore.maskEmail("santhana@gmail.com"))
        assertEquals("j•••@x.com", AccountBindingStore.maskEmail("jo@x.com"))
        assertEquals("•••", AccountBindingStore.maskEmail("bad"))
    }

    @Test
    fun recordIdentityBackfillsUidHash6() {
        val uid = "test-uid-legacy"
        val email = "legacy@example.com"

        // Simulate legacy binding: has uid hash but no email data or uid_hash6
        val salt = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val saltString = Base64.getEncoder().encodeToString(salt)
        val uidHash = AccountBindingStore.hashUid(uid, salt)

        val storage = mutableMapOf<String, Any>(
            "google_uid_salt" to saltString,
            "google_uid_hash" to uidHash,
            "account_provider" to "google"
        )

        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putString(any(), any()) } answers {
            storage[firstArg()] = secondArg<String>()
            editor
        }
        every { editor.apply() } returns Unit

        val prefs = mockk<SharedPreferences>()
        every { prefs.contains(any()) } answers { storage.containsKey(firstArg()) }
        every { prefs.getString(any(), any()) } answers {
            storage[firstArg()] as? String ?: secondArg()
        }
        every { prefs.edit() } returns editor

        val context = mockk<Context>()
        every { context.getSharedPreferences("app_lock", Context.MODE_PRIVATE) } returns prefs

        val store = AccountBindingStore(context)
        store.recordIdentity(uid, email)

        // Verify uidHash6() returns the expected value
        val expectedHash6 = BackupFileName.uidHash6(uid)
        assertEquals(expectedHash6, storage["uid_hash6"])
        assertEquals(expectedHash6, store.uidHash6())
        assertNotNull(store.uidHash6())
    }

    @Test
    fun rebindStoresNewProvider() {
        val storage = mutableMapOf<String, Any>("account_provider" to AccountBindingStore.PROVIDER_GOOGLE)
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putString(any(), any()) } answers {
            storage[firstArg()] = secondArg<String>()
            editor
        }
        every { editor.commit() } returns true
        val prefs = mockk<SharedPreferences>()
        every { prefs.contains(any()) } answers { storage.containsKey(firstArg()) }
        every { prefs.getString(any(), any()) } answers { storage[firstArg()] as? String ?: secondArg() }
        every { prefs.edit() } returns editor
        val context = mockk<Context>()
        every { context.getSharedPreferences("app_lock", Context.MODE_PRIVATE) } returns prefs

        val store = AccountBindingStore(context)
        store.rebind("uid-2", AccountBindingStore.PROVIDER_EMAIL, "sam@example.com")

        assertEquals(AccountBindingStore.PROVIDER_EMAIL, storage["account_provider"])
        assertTrue(store.linkedWithEmail())
        verify { editor.commit() }
        verify(exactly = 0) { editor.apply() }
    }

    private fun storeWith(editor: SharedPreferences.Editor): AccountBindingStore {
        every { editor.putString(any(), any()) } returns editor
        every { editor.remove(any()) } returns editor
        every { editor.commit() } returns true
        val prefs = mockk<SharedPreferences>()
        every { prefs.contains(any()) } returns false
        every { prefs.getString(any(), any()) } answers { secondArg() }
        every { prefs.edit() } returns editor
        val context = mockk<Context>()
        every { context.getSharedPreferences("app_lock", Context.MODE_PRIVATE) } returns prefs
        return AccountBindingStore(context)
    }

    @Test
    fun unbindClearsTermsAcceptance() {
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        storeWith(editor).unbind()

        verify { editor.remove("terms_accepted_version") }
        verify { editor.commit() }
    }

    @Test
    fun rebindKeepsTermsAcceptance() {
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        storeWith(editor).rebind("uid-2", AccountBindingStore.PROVIDER_EMAIL, "sam@example.com")

        verify(exactly = 0) { editor.remove("terms_accepted_version") }
    }
}
