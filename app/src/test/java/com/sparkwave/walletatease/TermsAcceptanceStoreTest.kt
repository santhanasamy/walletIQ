package com.sparkwave.walletatease

import android.content.Context
import android.content.SharedPreferences
import com.sparkwave.walletatease.core.legal.TermsAcceptanceStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test

class TermsAcceptanceStoreTest {

    @Test
    fun defaultsToZeroAndStoresVersion() {
        val storage = mutableMapOf<String, Int>()
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putInt(any(), any()) } answers {
            storage[firstArg()] = secondArg()
            editor
        }
        every { editor.commit() } returns true
        val prefs = mockk<SharedPreferences>()
        every { prefs.getInt(any(), any()) } answers { storage[firstArg()] ?: secondArg() }
        every { prefs.edit() } returns editor
        val context = mockk<Context>()
        every { context.getSharedPreferences("app_lock", Context.MODE_PRIVATE) } returns prefs

        val store = TermsAcceptanceStore(context)
        assertEquals(0, store.acceptedVersion())

        store.accept(1)

        verify { editor.putInt("terms_accepted_version", 1) }
        verify { editor.commit() }
        verify(exactly = 0) { editor.apply() }
        assertEquals(1, store.acceptedVersion())
    }
}
