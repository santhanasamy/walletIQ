package com.sparkwave.walletatease

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkwave.walletatease.core.data.AccountBindingStore
import com.sparkwave.walletatease.core.data.PinStore
import com.sparkwave.walletatease.core.data.SettingsRepository
import com.sparkwave.walletatease.core.data.account.AccountDataEraser
import com.sparkwave.walletatease.core.data.database.ExpenseDatabase
import com.sparkwave.walletatease.core.data.database.LedgerStore
import com.sparkwave.walletatease.core.data.repository.RoomLedgerRepository
import com.sparkwave.walletatease.core.domain.backup.BackupCounts
import com.sparkwave.walletatease.feature.reminders.ReminderRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class AccountDataEraserDeviceTest {
    @get:Rule val hilt = HiltAndroidRule(this)
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: ExpenseDatabase
    private lateinit var repo: RoomLedgerRepository
    private lateinit var settings: SettingsRepository
    private lateinit var places: ReminderRepository
    private lateinit var pins: PinStore
    private lateinit var binding: AccountBindingStore
    private lateinit var eraser: AccountDataEraser

    @Before
    fun setup() {
        hilt.inject()
        com.sparkwave.walletatease.core.model.CategoryCatalogSource.install(context.assets)
        com.sparkwave.walletatease.core.model.IconPackSource.install(context.assets)

        // Clear all relevant SharedPreferences
        context.getSharedPreferences("app_lock", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("finance_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("expense_places", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().clear().commit()

        db = Room.inMemoryDatabaseBuilder(context, ExpenseDatabase::class.java).build()
        val activeLedgerStore = mockk<com.sparkwave.walletatease.core.data.ActiveLedgerStore>(relaxed = true) {
            io.mockk.every { activeLedgerId } returns kotlinx.coroutines.flow.MutableStateFlow("local-personal")
        }
        val authenticator = mockk<com.sparkwave.walletatease.feature.authentication.GoogleAuthenticator>(relaxed = true)
        val syncController = mockk<com.sparkwave.walletatease.core.sync.SyncController>(relaxed = true)
        val errorReporter = mockk<com.sparkwave.walletatease.core.domain.account.ErrorReporter>(relaxed = true)
        val store = LedgerStore(db, activeLedgerStore, authenticator)
        repo = RoomLedgerRepository(db, store, activeLedgerStore, syncController, errorReporter, Dispatchers.IO)
        settings = SettingsRepository(context)
        places = ReminderRepository(context)
        pins = PinStore(context)
        binding = AccountBindingStore(context)
        eraser = AccountDataEraser(repo, settings, places, pins, binding, Dispatchers.IO)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun erasesAccountDataButKeepsAppearance() = runBlocking {
        // 1. Seed data
        val entry = Entry("", 105, "Groceries", "memo", "2026-12-01", false, "Milk")
        repo.save(entry).getOrThrow()
        repo.budget("Groceries", 700).getOrThrow()

        val financePrefs = context.getSharedPreferences("finance_preferences", Context.MODE_PRIVATE)
        financePrefs.edit().putString("currency", "EUR").commit()

        val placesPrefs = context.getSharedPreferences("expense_places", Context.MODE_PRIVATE)
        val placeJson = JSONObject()
            .put("name", "Store")
            .put("category", "Groceries")
            .put("lat", 37.7749)
            .put("lon", -122.4194)
            .put("home", false)
        placesPrefs.edit().putString("place:1", placeJson.toString()).commit()

        pins.set("1234")

        binding.link("u1", AccountBindingStore.PROVIDER_EMAIL, "sam@example.com")

        val appearancePrefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        appearancePrefs.edit().putBoolean("dark", true).commit()

        // The repo should have data
        assertFalse(repo.isEmpty().getOrThrow())

        // 2. Erase
        eraser.erase().getOrThrow()

        // 3. Assert
        assertEquals(BackupCounts(0, 0, 0, 0), repo.counts().getOrThrow())
        assertTrue(repo.isEmpty().getOrThrow())

        assertTrue(financePrefs.all.isEmpty())

        val placeKeys = placesPrefs.all.keys.filter { it.startsWith("place:") }
        assertTrue(placeKeys.isEmpty())

        assertFalse(pins.configured())

        assertFalse(binding.linked())
        assertFalse(binding.wipePending())

        assertTrue(appearancePrefs.getBoolean("dark", false))
    }
}
