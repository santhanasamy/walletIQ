package com.app.walletiq

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import com.app.walletiq.feature.main.LedgerViewModel
import com.app.walletiq.feature.transactioneditor.EditorViewModel
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.feature.authentication.SignInViewModel
import com.app.walletiq.feature.authentication.SecureApp
import com.app.walletiq.feature.settings.SettingsViewModel
import com.app.walletiq.feature.splash.SplashScreen
import com.app.walletiq.core.designsystem.Appearance
import com.app.walletiq.core.designsystem.ContentWidthLimit
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.designsystem.LocalAppearance
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.ui.expenseMoney
import com.app.walletiq.core.ui.displaySettings
import com.app.walletiq.feature.categories.LocalSettings
import com.app.walletiq.feature.reminders.reminderCategory
import com.app.walletiq.feature.reminders.restorePlaceAlerts

internal fun dollars(cents: Long) = expenseMoney(java.math.BigDecimal.valueOf(cents))


@dagger.hilt.android.AndroidEntryPoint
class MainActivity : FragmentActivity() {
 private val ledger by viewModels<LedgerViewModel>()
 private val settings by viewModels<SettingsViewModel>()
 private val signIn by viewModels<SignInViewModel>()
 private val editor by viewModels<EditorViewModel>()
 private var suggestion by mutableStateOf<String?>(null)

 override fun onCreate(savedInstanceState: Bundle?) {
  installSplashScreen()
  super.onCreate(savedInstanceState)
  enableEdgeToEdge(
   statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
   navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, 0xFF182D25.toInt())
  )
  if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false

  suggestion = reminderCategory(this, intent)
  setContent {
   val prefs by settings.state.collectAsStateWithLifecycle()
   androidx.compose.runtime.SideEffect { displaySettings = prefs }
   val palette = ExpensePalette.entries.firstOrNull { it.name == prefs.palette } ?: ExpensePalette.Emerald
   val night = if (prefs.system) androidx.compose.foundation.isSystemInDarkTheme() else prefs.dark
   LaunchedEffect(night) {
    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
     isAppearanceLightStatusBars = !night
     isAppearanceLightNavigationBars = !night
    }
   }
   CompositionLocalProvider(LocalSettings provides settings, LocalAppearance provides Appearance(
       night, palette,
       change = { value -> settings.update { copy(dark = value, system = false) } },
       followSystem = prefs.system,
       useSystem = { settings.update { copy(system = true) } },
       selectPalette = { value -> settings.update { copy(palette = value.name) } }
   )) {
    WalletIQTheme(night, palette) {
     var showSplash by rememberSaveable { mutableStateOf(true) }
     val splashStartTime = rememberSaveable { android.os.SystemClock.elapsedRealtime() }
     LaunchedEffect(Unit) {
      if (showSplash) {
       val elapsed = android.os.SystemClock.elapsedRealtime() - splashStartTime
       delay((2000 - elapsed).coerceAtLeast(0))
       showSplash = false
      }
     }
     ContentWidthLimit {
      if (showSplash) {
       SplashScreen(BuildConfig.VERSION_NAME)
      } else {
       SecureApp(this, signIn, ledger, editor, prefs, suggestion) {
        suggestion = null
        setIntent(Intent(this, MainActivity::class.java))
       }
      }
     }
    }
   }
  }
 }

 override fun onNewIntent(intent: Intent) {
  super.onNewIntent(intent)
  suggestion = reminderCategory(this, intent)
 }

 override fun onResume() {
  super.onResume()
  restorePlaceAlerts(this)
  ledger.resume()
 }
}
