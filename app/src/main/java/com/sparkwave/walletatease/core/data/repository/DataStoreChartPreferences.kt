package com.sparkwave.walletatease.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sparkwave.walletatease.core.domain.repository.ChartPreferences
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class DataStoreChartPreferences @Inject constructor(
    private val preferences: DataStore<Preferences>,
    private val errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter
) : ChartPreferences {
    override fun observe(key: String) = preferences.data
        .map { Result.success(it[stringPreferencesKey(key)]) }
        .distinctUntilChanged()
        .catch { emit(Result.failure(it)) }

    override suspend fun select(key: String, mode: String) = attempt(errorReporter) {
        preferences.edit { it[stringPreferencesKey(key)] = mode }
        Unit
    }
}
