package com.sparkwave.walletatease.core.data

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.data.backup.BackupPreferences
import com.sparkwave.walletatease.core.ui.currencyCodes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal data class PreferencesState(
    val dark: Boolean, val system: Boolean, val palette: String,
    val currency: String, val name: String, val preferred: String,
    val threshold: Int, val biometrics: Boolean, val colors: Map<String, Int>, val order: List<String>
)

@Singleton
internal class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val appearance = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val finance = context.getSharedPreferences("finance_preferences", Context.MODE_PRIVATE)
    private val preferences = MutableStateFlow(read())
    val state = preferences.asStateFlow()

    private fun read() = PreferencesState(
        appearance.getBoolean("dark", false), appearance.getBoolean("follow_system", false),
        appearance.getString("palette", null) ?: "Emerald",
        finance.getString("currency", null)?.takeIf { it in currencyCodes } ?: DEFAULT_FINANCE.currency,
        finance.getString("greeting_name", DEFAULT_FINANCE.greetingName).orEmpty(),
        finance.getString("default_category", DEFAULT_FINANCE.defaultCategory).orEmpty(),
        finance.getInt("budget_threshold", DEFAULT_FINANCE.budgetThreshold), finance.getBoolean("biometrics", true),
        finance.all.mapNotNull { (key, value) ->
            if (key.startsWith("category_color:") && value is Int) key.substringAfter(':') to value else null
        }.toMap(),
        runCatching {
            val array = JSONArray(finance.getString("category_order", "[]"))
            List(array.length()) { array.getString(it) }
        }.getOrDefault(emptyList())
    )

    fun update(next: PreferencesState) {
        val old = state.value
        if (old == next) return
        appearance.edit().putBoolean("dark", next.dark).putBoolean("follow_system", next.system)
            .putString("palette", next.palette).apply()
        finance.edit().apply {
            putString("currency", next.currency)
            putString("greeting_name", next.name.trim())
            putString("default_category", next.preferred)
            putInt("budget_threshold", next.threshold)
            putBoolean("biometrics", next.biometrics)
            if (old.order != next.order) putString("category_order", JSONArray(next.order).toString())
            next.colors.forEach { (key, value) ->
                if (old.colors[key] != value) putInt("category_color:$key", value)
            }
        }.apply()
        preferences.value = next
    }

    /** The finance preferences a backup carries. */
    fun financeSnapshot(): BackupPreferences = state.value.let {
        BackupPreferences(it.currency, it.name, it.preferred, it.threshold, it.colors, it.order)
    }

    /** Replaces the finance preferences from a backup. `biometrics` stays a device choice. */
    fun restoreFinance(value: BackupPreferences) {
        finance.edit().apply {
            finance.all.keys.filter { it.startsWith("category_color:") }.forEach(::remove)
            putString("currency", value.currency)
            putString("greeting_name", value.greetingName.trim())
            putString("default_category", value.defaultCategory)
            putInt("budget_threshold", value.budgetThreshold)
            putString("category_order", JSONArray(value.categoryOrder).toString())
            value.categoryColors.forEach { (key, color) -> putInt("category_color:$key", color) }
        }.commit()
        preferences.value = read()
    }

    /**
     * Erases all finance preferences, so they read as [DEFAULT_FINANCE] again. `biometrics` lives in the same
     * file, so it goes back to its default (on). `appearance` is never touched.
     */
    fun resetFinance() {
        finance.edit().clear().commit()
        preferences.value = read()
    }

    companion object {
        /** The finance preferences of a fresh install, which [read] falls back to for every missing key. */
        val DEFAULT_FINANCE = BackupPreferences("USD", "", "", 80, emptyMap(), emptyList())
    }
}

internal class PinStore @Inject constructor(@ApplicationContext context: Context) {
 private val prefs=context.getSharedPreferences("app_lock",Context.MODE_PRIVATE)
 fun configured()=prefs.contains("hash")
 fun set(pin:String) {val salt=ByteArray(24).also {SecureRandom().nextBytes(it)};prefs.edit().putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP)).putString("hash",hash(pin,salt)).apply()}
 fun verify(pin:String):Boolean {val salt=prefs.getString("salt",null) ?: return false;val actual=hash(pin,Base64.decode(salt,Base64.NO_WRAP));val expected=prefs.getString("hash","") ?: "";return MessageDigest.isEqual(actual.toByteArray(),expected.toByteArray())}
 fun clear() {prefs.edit().remove("salt").remove("hash").commit()}
 private fun hash(pin:String,salt:ByteArray):String {val spec=javax.crypto.spec.PBEKeySpec(pin.toCharArray(),salt,120000,256);val bytes=javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded;return Base64.encodeToString(bytes,Base64.NO_WRAP)}
}