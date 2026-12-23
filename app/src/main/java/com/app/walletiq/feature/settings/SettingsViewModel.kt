package com.app.walletiq.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import com.app.walletiq.*
import com.app.walletiq.core.domain.repository.*
import java.time.LocalDate
import java.time.YearMonth

import com.app.walletiq.core.data.*

internal data class PinChange(
    val changing: Boolean = false, val current: String = "", val next: String = "",
    val confirm: String = "", val message: String = "", val busy: Boolean = false
) {
    val canSave = !busy && current.length in 4..8 && next.length in 4..8 && next == confirm
}

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val charts: ChartPreferences,
    private val pins: PinStore
) : ViewModel() {
    val state = settings.state
    fun update(change: PreferencesState.() -> PreferencesState) = settings.update(state.value.change())
    fun move(siblings: List<String>, index: Int, offset: Int) {
        val ordered = siblings.toMutableList()
        java.util.Collections.swap(ordered, index, index + offset)
        update { copy(order = order.filterNot { it in siblings } + ordered) }
    }

    private val modes = mutableMapOf<String, StateFlow<String?>>()
    fun mode(key: String) = modes.getOrPut(key) {
        charts.observe(key).map { it.getOrNull() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    }
    fun select(key: String, mode: String) {
        viewModelScope.launch { charts.select(key, mode) }
    }

    private val change = MutableStateFlow(PinChange())
    val pin = change.asStateFlow()
    fun editPin(value: PinChange) {
        if (!change.value.busy) change.value = value.copy(message = "")
    }

    fun changePin() {
        val request = change.value
        if (!request.canSave) return
        change.value = request.copy(busy = true)
        viewModelScope.launch {
            try {
                val changed = withContext(Dispatchers.Default) {
                    if (!pins.verify(request.current)) false else { pins.set(request.next); true }
                }
                change.value = if (changed) PinChange(message = "PIN changed")
                    else request.copy(message = "Current PIN did not match.")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                change.value = PinChange(changing = true, message = "Could not change PIN. Please try again.")
            }
        }
    }
}
