package com.sparkwave.walletatease.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.repository.*
import com.sparkwave.walletatease.core.domain.account.AccountIdentity
import com.sparkwave.walletatease.core.domain.repository.*
import com.sparkwave.walletatease.core.sync.SyncAdapter
import com.sparkwave.walletatease.core.sync.fake.FakeSyncAdapter
import com.sparkwave.walletatease.feature.authentication.FirebaseGoogleAuthenticator
import com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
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
    @Binds abstract fun identity(impl: AccountBindingStore): AccountIdentity
    @Binds @Singleton abstract fun errorReporter(impl: com.sparkwave.walletatease.core.data.account.FirebaseErrorReporter): com.sparkwave.walletatease.core.domain.account.ErrorReporter

    // Phase 6: SyncDataSafetyGate replaces BackupDataSafetyGate
    @Binds abstract fun gate(impl: com.sparkwave.walletatease.core.data.account.SyncDataSafetyGate): com.sparkwave.walletatease.core.domain.account.DataSafetyGate

    // Phase 4: Production sync with FirestoreSyncAdapter
    @Binds @Singleton abstract fun syncAdapter(impl: com.sparkwave.walletatease.core.sync.firestore.FirestoreSyncAdapter): SyncAdapter

    // Phase 5: Collaboration service
    @Binds @Singleton abstract fun collaboration(impl: com.sparkwave.walletatease.core.sync.firestore.FirestoreCollaborationService): com.sparkwave.walletatease.core.domain.collab.CollaborationService

    // Demo data: only debug builds bind a seeder (DebugDemoModule), so release gets an empty Optional.
    @BindsOptionalOf abstract fun demoSeeder(): com.sparkwave.walletatease.core.demo.DemoDataSeeder

    // Feature toggles
    @Binds @Singleton abstract fun featureToggles(impl: com.sparkwave.walletatease.core.featuretoggle.LocalFeatureToggles): com.sparkwave.walletatease.core.featuretoggle.FeatureToggles

    // Reset data service
    @Binds @Singleton abstract fun resetService(impl: com.sparkwave.walletatease.core.datareset.LocalDataResetService): com.sparkwave.walletatease.core.datareset.DataResetService

    companion object {
        @Provides @Singleton
        fun database(@ApplicationContext context: Context): ExpenseDatabase =
            Room.databaseBuilder(context, ExpenseDatabase::class.java, "expenses.db")
                .addMigrations(*ExpenseDatabase.migrations(context))
                .addCallback(ExpenseDatabase.callback())
                .build()

        @Provides fun io(): CoroutineDispatcher = Dispatchers.IO

        @Provides fun clock(): Clock = Clock.systemDefaultZone()

        @Provides @Singleton
        fun preferences(@ApplicationContext context: Context): DataStore<Preferences> = context.charts

        @Provides @Singleton
        fun featureToggles(@ApplicationContext context: Context): com.sparkwave.walletatease.core.featuretoggle.LocalFeatureToggles {
            val json: () -> String? = {
                try {
                    context.assets.open("feature_toggles.json").bufferedReader().use { it.readText() }
                } catch (e: Exception) {
                    null
                }
            }
            val prefs = context.getSharedPreferences("feature_toggles", Context.MODE_PRIVATE)
            return com.sparkwave.walletatease.core.featuretoggle.LocalFeatureToggles(json, prefs)
        }

        // Account-link notice and first-sync confirmation flags: own file, outside app_lock.
        @Provides @Singleton
        fun accountNotices(@ApplicationContext context: Context): com.sparkwave.walletatease.core.data.account.AccountNoticeStore =
            com.sparkwave.walletatease.core.data.account.SharedPrefsAccountNoticeStore(
                context.getSharedPreferences(com.sparkwave.walletatease.core.data.account.SharedPrefsAccountNoticeStore.FILE, Context.MODE_PRIVATE)
            )
    }
}
