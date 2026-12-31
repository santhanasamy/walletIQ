package com.sparkwave.walletatease.feature.settings.syncissues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.sync.quarantine.QuarantineItem
import com.sparkwave.walletatease.core.sync.quarantine.SyncQuarantineStore
import com.sparkwave.walletatease.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Couldn't sync page (Settings page 8): the quarantined rows grouped by ledger, with Retry and Discard.
 */
@HiltViewModel
internal class SyncIssuesViewModel @Inject constructor(
    private val store: SyncQuarantineStore,
    private val controller: SyncController,
    io: CoroutineDispatcher
) : ViewModel() {
    // Bumped after every action, so the list reloads even if the table change isn't observed in time.
    private val refresh = MutableStateFlow(0)

    /** (ledger name, its quarantined rows), in the order the rows were rejected. Updates live. */
    val state: StateFlow<List<Pair<String, List<QuarantineItem>>>> =
        combine(store.observeCount(), refresh) { _, _ ->
            store.entries()
                .map(store::describe)
                .groupBy { it.entry.ledgerId }
                .map { (_, items) -> items.first().ledgerName to items }
        }
            .flowOn(io)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun retry(item: QuarantineItem) = act {
        controller.retryQuarantined(item.entry.ledgerId, item.entry.collection, item.entry.rowId)
    }

    fun retryAll() = act { controller.retryQuarantined() }

    fun discard(item: QuarantineItem) = act {
        controller.discardQuarantined(item.entry.ledgerId, item.entry.collection, item.entry.rowId)
    }

    fun discardAll(ledgerId: String) = act { controller.discardQuarantined(ledgerId) }

    private val _message = MutableStateFlow<UiText?>(null)

    /** One-shot message for a Retry or Discard that failed; call [messageShown] once it is shown. */
    val message: StateFlow<UiText?> = _message.asStateFlow()

    fun messageShown() {
        _message.value = null
    }

    // Only a failed local step (the controller's result) or a throw shows a message; the follow-up
    // sync reports its own errors through the sync status. The list reloads either way.
    private fun act(action: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            val ok = try {
                action().isSuccess
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                false
            } finally {
                refresh.value++
            }
            if (!ok) _message.value = UiText.Res(R.string.sync_issues_action_failed)
        }
    }
}
