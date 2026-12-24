package com.app.walletiq.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.walletiq.R
import com.app.walletiq.core.ui.UiText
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
    val confirm: String = "", val message: UiText? = null, val busy: Boolean = false,
    /** No PIN exists yet, so the dialog sets one without asking for a current PIN. */
    val setting: Boolean = false
) {
    val canSave = !busy && (setting || current.length in 4..8) && next.length in 4..8 && next == confirm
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
    fun pinConfigured() = pins.configured()

    fun editPin(value: PinChange) {
        if (change.value.busy) return
        val opening = value.changing && !change.value.changing
        change.value = value.copy(
            message = null,
            setting = if (opening) !pins.configured() else value.setting
        )
    }

    fun changePin() {
        val request = change.value
        if (!request.canSave) return
        change.value = request.copy(busy = true)
        viewModelScope.launch {
            try {
                // Setting a first PIN is safe here: the app is already unlocked.
                val setting = request.setting && !pins.configured()
                val changed = withContext(Dispatchers.Default) {
                    if (setting) { pins.set(request.next); true }
                    else if (!pins.verify(request.current)) false else { pins.set(request.next); true }
                }
                change.value = if (changed) PinChange(message = if (setting) UiText.Res(R.string.settings_passcode_set) else UiText.Res(R.string.settings_pin_changed))
                    else request.copy(message = UiText.Res(R.string.settings_error_pin_mismatch), busy = false, setting = false)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                change.value = PinChange(changing = true, message = UiText.Res(R.string.settings_error_change_pin), setting = request.setting)
            }
        }
    }
}
