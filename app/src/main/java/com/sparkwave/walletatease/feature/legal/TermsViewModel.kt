package com.sparkwave.walletatease.feature.legal

import androidx.lifecycle.ViewModel
import com.sparkwave.walletatease.core.legal.LegalDocuments
import com.sparkwave.walletatease.core.legal.TermsAcceptanceStore
import com.sparkwave.walletatease.core.legal.needsTermsAcceptance
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Drives the one-time Terms acceptance gate shown after unlock. Never touches the unlock state. */
@HiltViewModel
internal class TermsViewModel @Inject constructor(
    private val store: TermsAcceptanceStore
) : ViewModel() {
    private val _needsAcceptance = MutableStateFlow(needsTermsAcceptance(store.acceptedVersion()))
    val needsAcceptance: StateFlow<Boolean> = _needsAcceptance.asStateFlow()

    /** Re-reads the store; an erase or account switch may have cleared the accepted version. */
    fun refresh() {
        _needsAcceptance.value = needsTermsAcceptance(store.acceptedVersion())
    }

    fun accept() {
        store.accept(LegalDocuments.VERSION)
        _needsAcceptance.value = false
    }
}
