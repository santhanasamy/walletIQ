package com.app.walletiq.feature.authentication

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

import com.app.walletiq.core.data.PinStore

internal data class LockState(val configured: Boolean, val unlocked: Boolean = false,
    val pin: String = "", val confirmation: String = "", val message: String = "", val busy: Boolean = false)

@HiltViewModel
internal class LockViewModel @Inject constructor(private val store: PinStore) : ViewModel() {
    private val lock = MutableStateFlow(LockState(store.configured()))
    val state = lock.asStateFlow()
    private var pending: Job? = null

    fun enter(pin: String) {
        if (lock.value.busy) return
        pending?.cancel()
        lock.update { it.copy(pin = pin, message = "") }
        if (lock.value.configured && pin.length in 4..8) checkPin(true)
    }
    fun confirm(value: String) { lock.update { it.copy(confirmation = value) } }
    fun error(message: String) { lock.update { it.copy(message = message, busy = false) } }
    fun unlock() { lock.value = LockState(configured = true, unlocked = true) }

    fun checkPin(auto: Boolean = false) {
        val input = lock.value
        if (input.busy || input.pin.length !in 4..8) return
        if (!input.configured && input.pin != input.confirmation) return error("PINs do not match")
        pending?.cancel()
        pending = viewModelScope.launch {
            if (auto) delay(150) else lock.update { it.copy(busy = true) }
            try {
                val ok = withContext(Dispatchers.Default) {
                    if (input.configured) store.verify(input.pin) else { store.set(input.pin); true }
                }
                if (!lock.value.unlocked && lock.value.pin == input.pin) {
                    if (ok) unlock()
                    else if (!auto) lock.value = LockState(true, message = "Incorrect PIN")
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error("Could not check PIN. Try again.")
            }
        }
    }
}
