package com.sparkwave.walletatease.feature.settings.sections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.demo.DemoDataSeeder
import com.sparkwave.walletatease.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.Job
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

    /** The running load job, if any. Guards against concurrent or duplicate loads. */
    private var loadJob: Job? = null

    fun load(includeCollaboration: Boolean) {
        if (!available || loadJob?.isActive == true) return
        _loading.value = true
        loadJob = viewModelScope.launch {
            val demo = seeder.get()
            // Refuse a second load: demo data already on the device would be duplicated.
            val alreadyLoaded = runCatching { demo.isLoaded() }
            _result.value = when {
                alreadyLoaded.isFailure -> {
                    val exception = alreadyLoaded.exceptionOrNull()
                    if (exception is kotlinx.coroutines.CancellationException) throw exception
                    UiText.Res(R.string.settings_demo_data_failed)
                }
                alreadyLoaded.getOrThrow() -> UiText.Res(R.string.settings_demo_data_already_loaded)
                else -> demo.seed(includeCollaboration).fold(
                    onSuccess = { UiText.Res(R.string.settings_demo_data_done, listOf(it)) },
                    onFailure = { e ->
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        UiText.Res(R.string.settings_demo_data_failed)
                    }
                )
            }
            _loading.value = false
        }
    }

    fun consumed() {
        _result.value = null
    }
}
