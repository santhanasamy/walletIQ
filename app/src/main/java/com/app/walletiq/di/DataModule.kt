package com.app.walletiq.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.app.walletiq.core.data.database.ExpenseDatabase
import com.app.walletiq.core.data.repository.*
import com.app.walletiq.core.domain.repository.*
import com.app.walletiq.feature.authentication.FirebaseGoogleAuthenticator
import com.app.walletiq.feature.authentication.GoogleAuthenticator
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

private val Context.charts by preferencesDataStore(
    name = "chart_display",
    produceMigrations = { listOf(SharedPreferencesMigration(it, "chart_display")) }
)

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds @Singleton abstract fun ledger(repository: RoomLedgerRepository): LedgerRepository
    @Binds @Singleton abstract fun charts(repository: DataStoreChartPreferences): ChartPreferences
    @Binds @Singleton abstract fun googleAuth(impl: FirebaseGoogleAuthenticator): GoogleAuthenticator

    companion object {
        @Provides @Singleton
        fun database(@ApplicationContext context: Context): ExpenseDatabase =
            Room.databaseBuilder(context, ExpenseDatabase::class.java, "expenses.db")
                .addMigrations(*ExpenseDatabase.migrations)
                .build()

        @Provides fun io(): CoroutineDispatcher = Dispatchers.IO

        @Provides @Singleton
        fun preferences(@ApplicationContext context: Context): DataStore<Preferences> = context.charts
    }
}
