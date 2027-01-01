package com.sparkwave.walletatease

import com.sparkwave.walletatease.core.legal.LegalDocuments
import com.sparkwave.walletatease.core.legal.TermsAcceptanceStore
import com.sparkwave.walletatease.feature.legal.TermsViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TermsViewModelTest {

    @Test
    fun needsAcceptanceUntilAccepted() {
        val store = mockk<TermsAcceptanceStore>(relaxed = true)
        every { store.acceptedVersion() } returns 0
        val vm = TermsViewModel(store)
        assertTrue(vm.needsAcceptance.value)

        vm.accept()

        verify { store.accept(LegalDocuments.VERSION) }
        assertFalse(vm.needsAcceptance.value)
    }

    @Test
    fun refreshReReadsStore() {
        var accepted = 0
        val store = mockk<TermsAcceptanceStore>()
        every { store.acceptedVersion() } answers { accepted }
        every { store.accept(any()) } answers { accepted = firstArg() }
        val vm = TermsViewModel(store)
        vm.accept()
        assertFalse(vm.needsAcceptance.value)

        // The account was erased: unbind() removed the stored version.
        accepted = 0
        vm.refresh()

        assertTrue(vm.needsAcceptance.value)
    }

    @Test
    fun alreadyAcceptedSkipsGate() {
        val store = mockk<TermsAcceptanceStore>(relaxed = true)
        every { store.acceptedVersion() } returns LegalDocuments.VERSION
        assertFalse(TermsViewModel(store).needsAcceptance.value)
    }

    @Test
    fun termsAcceptedBeforeTheRenameAreAskedAgain() {
        val store = mockk<TermsAcceptanceStore>(relaxed = true)
        every { store.acceptedVersion() } returns 1
        assertTrue(TermsViewModel(store).needsAcceptance.value)
    }
}
