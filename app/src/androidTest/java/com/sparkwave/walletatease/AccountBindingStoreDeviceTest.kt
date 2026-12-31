package com.sparkwave.walletatease

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.PinStore
import com.sparkwave.walletatease.core.data.backup.BackupFileName
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class AccountBindingStoreDeviceTest {
    @get:Rule val hilt = HiltAndroidRule(this)
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var binding: AccountBindingStore
    private lateinit var pins: PinStore

    @Before
    fun setup() {
        hilt.inject()
        context.getSharedPreferences("app_lock", Context.MODE_PRIVATE).edit().clear().commit()
        binding = AccountBindingStore(context)
        pins = PinStore(context)
    }

    @After
    fun cleanup() {
        context.getSharedPreferences("app_lock", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun linkStoresEmailIdentity() {
        binding.link("uid-1", AccountBindingStore.PROVIDER_EMAIL, "sam@example.com")

        assertTrue(binding.matchesEmail("SAM@example.com"))
        assertEquals("sa•••@example.com", binding.emailHint())

        val expectedHash6 = BackupFileName.uidHash6("uid-1")
        assertEquals(expectedHash6, binding.uidHash6())

        val expectedTag = BackupFileName.accountTag("sam@example.com", "uid-1")
        assertEquals(expectedTag, binding.fileTag())
    }

    @Test
    fun rebindKeepsEmailAndPin() {
        pins.set("1234")
        binding.link("uid-1", AccountBindingStore.PROVIDER_EMAIL, "sam@example.com")

        binding.rebind("uid-2", AccountBindingStore.PROVIDER_GOOGLE, "sam@example.com")

        assertTrue(binding.matches("uid-2"))
        assertFalse(binding.matches("uid-1"))
        assertTrue(binding.matchesEmail("sam@example.com"))
        assertTrue(pins.configured())
        assertFalse(binding.linkedWithEmail())
    }

    @Test
    fun unbindKeepsPinKeysAndWipeMarker() {
        pins.set("1234")
        binding.link("uid-1", AccountBindingStore.PROVIDER_EMAIL, "sam@example.com")
        binding.markWipePending()

        binding.unbind()

        assertFalse(binding.linked())
        assertTrue(binding.wipePending())
        assertTrue(pins.configured())
    }

    @Test
    fun legacyBindingBackfillsOnlyOnUidMatch() {
        // Simulate legacy binding: only uid hash, no email
        val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)
        binding.link("uid-1", AccountBindingStore.PROVIDER_GOOGLE, null)

        // Try to backfill with a non-matching uid
        binding.recordIdentity("uid-2", "x@y.z")
        assertFalse(binding.matchesEmail("x@y.z"))

        // Now backfill with matching uid
        binding.recordIdentity("uid-1", "x@y.z")
        assertTrue(binding.matchesEmail("x@y.z"))
    }
}
