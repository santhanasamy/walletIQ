package com.app.walletiq.feature.settings.sections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.walletiq.R
import com.app.walletiq.core.demo.DemoDataSeeder
import com.app.walletiq.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Drives Settings → Load demo data. [available] is false in release builds, which bind no seeder. */
@HiltViewModel
internal class DemoDataViewModel @Inject constructor(
    private val seeder: Optional<DemoDataSeeder>
) : ViewModel() {
    val available: Boolean = seeder.isPresent

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _result = MutableStateFlow<UiText?>(null)
    /** The outcome of the last load, cleared by [consumed] once shown. */
    val result: StateFlow<UiText?> = _result.asStateFlow()

    fun load(includeCollaboration: Boolean) {
        if (!available || _loading.value) return
        _loading.value = true
        viewModelScope.launch {
            _result.value = seeder.get().seed(includeCollaboration).fold(
                onSuccess = { UiText.Res(R.string.settings_demo_data_done, listOf(it)) },
                onFailure = { UiText.Res(R.string.settings_demo_data_failed) }
            )
            _loading.value = false
        }
    }

    fun consumed() {
        _result.value = null
    }
}
