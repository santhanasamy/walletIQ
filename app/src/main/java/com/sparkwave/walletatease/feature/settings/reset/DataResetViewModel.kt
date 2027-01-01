package com.sparkwave.walletatease.feature.settings.reset

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.datareset.DataResetService
import com.sparkwave.walletatease.core.datareset.HardAction
import com.sparkwave.walletatease.core.datareset.HardTarget
import com.sparkwave.walletatease.core.datareset.PersonScope
import com.sparkwave.walletatease.core.datareset.ResetKind
import com.sparkwave.walletatease.core.datareset.ResetPlanner
import com.sparkwave.walletatease.core.datareset.ResetProgress
import com.sparkwave.walletatease.core.datareset.ResetUiState
import com.sparkwave.walletatease.core.datareset.SoftTarget
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.sync.SyncController
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Drives Settings → Data management → Reset data (page 10).
 * Manages soft/hard target selection, preview, and execution.
 */
@HiltViewModel
internal class DataResetViewModel @Inject constructor(
	private val repository: LedgerRepository,
	private val service: DataResetService,
	private val authenticator: GoogleAuthenticator,
	private val syncController: SyncController
) : ViewModel() {

	private val _state = MutableStateFlow(ResetUiState(emptyList(), emptyList(), false))
	val state: StateFlow<ResetUiState> = _state.asStateFlow()

	private var resetJob: Job? = null

	init {
		load()
	}

	private fun load() {
		viewModelScope.launch {
			val ledgers = repository.ledgers.first().getOrElse { emptyList() }
			val uid = authenticator.currentUid()
			val syncEnabled = syncController.isEnabled

			// Determine unsynced ledgers
			val unsynced = ledgers.mapNotNull { ledger ->
				val hasUnsynced = repository.hasUnsyncedChanges(ledger.id).getOrElse { false }
				if (hasUnsynced) ledger.id else null
			}.toSet()

			val softTargets = ResetPlanner.softTargets(ledgers, uid)
			val hardTargets = ResetPlanner.hardTargets(ledgers, uid, unsynced)

			_state.update { it.copy(soft = softTargets, hard = hardTargets, syncEnabled = syncEnabled) }
		}
	}

	fun refresh() {
		_state.update { it.copy(warning = null, warningKind = null, error = null) }
		load()
	}

	fun onSoftScope(ledgerId: String, scope: PersonScope) {
		val current = _state.value
		val updated = current.soft.map { target ->
			if (target.ledger.id == ledgerId) {
				target.copy(scope = scope, selected = emptySet())
			} else {
				target
			}
		}
		_state.value = current.copy(soft = updated)
	}

	fun onTogglePerson(ledgerId: String, memberId: String) {
		val current = _state.value
		val updated = current.soft.map { target ->
			if (target.ledger.id == ledgerId) {
				val newSelected = if (memberId in target.selected) {
					target.selected - memberId
				} else {
					target.selected + memberId
				}
				target.copy(selected = newSelected)
			} else {
				target
			}
		}
		_state.value = current.copy(soft = updated)
	}

	fun onToggleHard(ledgerId: String) {
		val current = _state.value
		val updated = current.hard.map { target ->
			if (target.ledger.id == ledgerId) {
				target.copy(selected = !target.selected)
			} else {
				target
			}
		}
		_state.value = current.copy(hard = updated)
	}

	fun onSelectAllHard() {
		val current = _state.value
		val anySelectable = current.hard.any { it.action != HardAction.SKIP_VIEWER && !it.selected }
		val updated = current.hard.map { target ->
			if (target.action == HardAction.SKIP_VIEWER) {
				target
			} else {
				target.copy(selected = anySelectable)
			}
		}
		_state.value = current.copy(hard = updated)
	}

	fun onSoftReset() {
		val targets = _state.value.soft
		if (targets.isEmpty()) return
		viewModelScope.launch {
			try {
				val counts = service.previewSoft(targets)
				_state.update { it.copy(warning = counts, warningKind = ResetKind.SOFT, error = null) }
			} catch (e: Exception) {
				if (e is kotlinx.coroutines.CancellationException) throw e
				_state.update { it.copy(error = UiText.Res(R.string.reset_error_preview)) }
			}
		}
	}

	fun onHardReset() {
		val targets = _state.value.hard.filter { it.selected }
		if (targets.isEmpty()) return
		viewModelScope.launch {
			try {
				val counts = service.previewHard(targets)
				_state.update { it.copy(warning = counts, warningKind = ResetKind.HARD, error = null) }
			} catch (e: Exception) {
				if (e is kotlinx.coroutines.CancellationException) throw e
				_state.update { it.copy(error = UiText.Res(R.string.reset_error_preview)) }
			}
		}
	}

	fun onConfirmSoft() {
		if (resetJob?.isActive == true) return
		val targets = _state.value.soft
		resetJob = viewModelScope.launch {
			_state.update { it.copy(warning = null, warningKind = null, busy = ResetProgress(0, targets.size)) }
			val results = service.softReset(targets) { progress ->
				_state.update { it.copy(busy = progress) }
			}
			_state.update { it.copy(busy = null, results = results) }
			// Reload to reflect changes
			load()
		}
	}

	fun onConfirmHard() {
		if (resetJob?.isActive == true) return
		val targets = _state.value.hard
		val selected = targets.filter { it.selected }
		resetJob = viewModelScope.launch {
			_state.update { it.copy(warning = null, warningKind = null, busy = ResetProgress(0, selected.size)) }
			val results = service.hardReset(targets) { progress ->
				_state.update { it.copy(busy = progress) }
			}
			_state.update { it.copy(busy = null, results = results) }
			// Reload to reflect changes
			load()
		}
	}

	fun dismissWarning() {
		_state.update { it.copy(warning = null, warningKind = null) }
	}

	fun dismissResults() {
		_state.update { it.copy(results = null) }
	}
}
