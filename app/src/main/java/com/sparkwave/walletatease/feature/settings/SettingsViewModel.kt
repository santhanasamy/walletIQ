package com.sparkwave.walletatease.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.domain.repository.*
import java.time.LocalDate
import java.time.YearMonth

import com.sparkwave.walletatease.core.data.*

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
    private val pins: PinStore,
    private val syncController: com.sparkwave.walletatease.core.sync.SyncController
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

    // Sync controls
    val syncStatus = syncController.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.sparkwave.walletatease.core.sync.SyncStatus(
        enabled = false,
        state = com.sparkwave.walletatease.core.sync.SyncStatus.State.IDLE,
        lastSyncAt = null,
        dirtyCount = 0,
        error = null
    ))

    val mergeChoice = syncController.mergeChoice.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _syncOperation = MutableStateFlow<SyncOperation?>(null)
    val syncOperation = _syncOperation.asStateFlow()

    fun toggleSync(enabled: Boolean) {
        viewModelScope.launch {
            _syncOperation.value = SyncOperation.InProgress
            try {
                val result = if (enabled) syncController.enable() else Result.success(syncController.disable())
                _syncOperation.value = result.exceptionOrNull()?.let { syncFailure(it, R.string.ledger_sync_error_toggle) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                _syncOperation.value = SyncOperation.Error(UiText.Res(R.string.ledger_sync_error_toggle))
            }
        }
    }

    /** Sync calls report failure through Result; log the cause and show it instead of failing silently. */
    private fun syncFailure(error: Throwable, fallback: Int): SyncOperation.Error {
        android.util.Log.e("WalletAtEase", "Sync action failed", error)
        return SyncOperation.Error(UiText.Res(when (error.message) {
            "Not signed in" -> if (fallback == R.string.ledger_sync_error_now) R.string.ledger_sync_error_signed_out_now else R.string.ledger_sync_error_signed_out
            "Personal ledger not found" -> R.string.ledger_sync_error_no_personal
            else -> fallback
        }))
    }

    /** Queues one background sync (a no-op while sync is off), so shared ledgers are discovered after unlock. */
    fun requestBackgroundSync() = syncController.scheduleExpeditedSync()

    fun syncNow() {
        viewModelScope.launch {
            _syncOperation.value = SyncOperation.InProgress
            try {
                _syncOperation.value = syncController.syncNow().exceptionOrNull()
                    ?.let { syncFailure(it, R.string.ledger_sync_error_now) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                _syncOperation.value = SyncOperation.Error(UiText.Res(R.string.ledger_sync_error_now))
            }
        }
    }

    fun resolveMergeConflict(decision: com.sparkwave.walletatease.core.sync.MergeDecision) {
        viewModelScope.launch {
            _syncOperation.value = SyncOperation.InProgress
            try {
                _syncOperation.value = syncController.resolveMergeConflict(decision).exceptionOrNull()
                    ?.let { syncFailure(it, R.string.ledger_sync_error_resolve) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                _syncOperation.value = SyncOperation.Error(UiText.Res(R.string.ledger_sync_error_resolve))
            }
        }
    }

    fun clearSyncOperation() {
        _syncOperation.value = null
    }
}

internal sealed interface SyncOperation {
    object InProgress : SyncOperation
    data class Error(val message: UiText) : SyncOperation
}
