package com.app.walletiq.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.walletiq.ReminderPlace
import com.app.walletiq.ReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
internal class ReminderViewModel @Inject constructor(private val repository: ReminderRepository) : ViewModel() {
    val state = repository.locations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun remove(place: ReminderPlace) = repository.remove(place)
    fun save(label: String, category: String, latitude: Double, longitude: Double, home: Boolean) =
        repository.save(label, category, latitude, longitude, home)
}
