package com.app.walletiq.feature.authentication

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.*
import com.app.walletiq.core.data.PreferencesState
import com.app.walletiq.core.designsystem.PanelCard
import com.app.walletiq.core.designsystem.SectionTitle
import com.app.walletiq.core.designsystem.WalletIQTheme
import com.app.walletiq.core.designsystem.ExpensePalette
import com.app.walletiq.core.ui.UiText
import com.app.walletiq.core.ui.asString
import com.app.walletiq.feature.main.LedgerViewModel
import com.app.walletiq.feature.main.MainRoute
import com.app.walletiq.feature.transactioneditor.*

internal val LocalSignOut = staticCompositionLocalOf<(() -> Unit)?> { null }
internal val LocalProfile = staticCompositionLocalOf<GoogleProfile?> { null }

@Composable
internal fun SecureApp(activity: FragmentActivity, lock: SignInViewModel, ledger: LedgerViewModel,
                      editor: EditorViewModel, prefs: PreferencesState,
                      suggestion: String?, onSuggestionUsed: () -> Unit) {
 val state by lock.state.collectAsStateWithLifecycle()
 if (state.unlocked) {
  val profile = remember(state.unlocked) { lock.profile() }
  CompositionLocalProvider(LocalSignOut provides lock::signOut, LocalProfile provides profile) {
   MainRoute(ledger, editor, prefs, suggestion, onSuggestionUsed)
  }
  return
 }
 SignInScreen(
  state = state,
  showBiometrics = state.configured && prefs.biometrics,
  onPinChange = lock::enter,
  onConfirmChange = lock::confirm,
  onSubmit = { lock.checkPin() },
  onBiometrics = {
   val prompt = BiometricPrompt(
    activity, ContextCompat.getMainExecutor(activity),
    object : BiometricPrompt.AuthenticationCallback() {
     override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { lock.unlock() }
     override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { lock.error(UiText.Raw(errString.toString())) }
    }
   )
   prompt.authenticate(
    BiometricPrompt.PromptInfo.Builder()
     .setTitle(activity.getString(R.string.app_name))
     .setSubtitle(activity.getString(R.string.signin_biometric_subtitle))
     .setNegativeButtonText(activity.getString(R.string.signin_biometric_negative))
     .build()
   )
  },
  onPasscode = { lock.showPasscode(activity) },
  onGoogle = { lock.signInWithGoogle(activity) },
  onBack = lock::back,
  onAcceptTip = lock::acceptPasscodeTip,
  onDismissTip = lock::dismissPasscodeTip
 )
}

@Composable
internal fun SignInScreen(
 state: SignInState,
 showBiometrics: Boolean,
 onPinChange: (String) -> Unit,
 onConfirmChange: (String) -> Unit,
 onSubmit: () -> Unit,
 onBiometrics: () -> Unit,
 onPasscode: () -> Unit,
 onGoogle: () -> Unit,
 onBack: () -> Unit,
 onAcceptTip: () -> Unit,
 onDismissTip: () -> Unit
) {
 val configured = state.configured
 val pin = state.pin
 val confirm = state.confirmation
 val message = state.message
 val colors = MaterialTheme.colorScheme

 BackHandler(enabled = state.mode == SignInMode.Passcode || state.mode == SignInMode.LinkConfirm) { onBack() }

 Box(
  Modifier
   .fillMaxSize()
   .background(
    Brush.verticalGradient(
     listOf(
      colors.secondaryContainer,
      colors.background,
      colors.background
     )
    )
   )
   .safeDrawingPadding()
   .verticalScroll(rememberScrollState())
   .padding(horizontal = 24.dp, vertical = 32.dp),
  contentAlignment = Alignment.TopCenter
 ) {
  Column(
   Modifier
    .widthIn(max = 400.dp)
    .fillMaxWidth(),
   verticalArrangement = Arrangement.spacedBy(20.dp),
   horizontalAlignment = Alignment.CenterHorizontally
  ) {
   Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    horizontalAlignment = Alignment.CenterHorizontally
   ) {
    Surface(color = colors.primaryContainer, shape = RoundedCornerShape(25.dp)) {
     Image(
      painterResource(R.drawable.wallet_icon_art),
      contentDescription = null,
      modifier = Modifier.size(100.dp)
     )
    }
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
   }
   PanelCard {
    when (state.mode) {
     SignInMode.Choice, SignInMode.PasscodeTip -> {
      SectionTitle(stringResource(R.string.signin_title))
      Button(
       modifier = Modifier.fillMaxWidth(),
       enabled = !state.googleBusy,
       onClick = onPasscode
      ) { Text(stringResource(R.string.signin_passcode_login)) }
      if (state.passcodeNeedsGoogle) {
       Text(stringResource(R.string.signin_error_google_first), style = MaterialTheme.typography.bodySmall)
      }
      OutlinedButton(
       modifier = Modifier.fillMaxWidth(),
       enabled = state.googleAvailable && !state.googleBusy,
       onClick = onGoogle
      ) {
       if (state.googleBusy) {
        CircularProgressIndicator(
         modifier = Modifier.size(18.dp),
         strokeWidth = 2.dp
        )
        Spacer(Modifier.width(8.dp))
       } else {
        Icon(
         painter = painterResource(R.drawable.ic_google_g),
         contentDescription = null,
         modifier = Modifier.size(18.dp),
         tint = androidx.compose.ui.graphics.Color.Unspecified
        )
        Spacer(Modifier.width(8.dp))
       }
       Text(stringResource(R.string.signin_google))
      }
      if (!state.googleAvailable) {
       Text(stringResource(R.string.signin_error_not_configured), style = MaterialTheme.typography.bodySmall)
      }
      if (message != null) {
       Text(message.asString(), color = colors.error)
      }
     }
     SignInMode.Passcode -> {
      SectionTitle(stringResource(if (configured) R.string.signin_enter_pin else R.string.signin_setup_pin))
      PinInput(pin, onPinChange, label = stringResource(R.string.signin_pin_label))
      if (!configured) PinInput(confirm, onConfirmChange, label = stringResource(R.string.signin_confirm_pin))
      if (message != null) Text(message.asString(), color = colors.error)
      Button(
       enabled = !state.busy && pin.length in 4..8,
       modifier = Modifier.fillMaxWidth(),
       onClick = onSubmit
      ) { Text(stringResource(if (configured) R.string.signin_enter else R.string.signin_create_pin)) }
      if (showBiometrics) {
       OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onBiometrics) { Text(stringResource(R.string.signin_biometrics)) }
      } else if (!configured) {
       Text(stringResource(R.string.signin_pin_warning), style = MaterialTheme.typography.bodySmall)
      }
      TextButton(onClick = onBack) { Text(stringResource(if (state.canSkipSetup) R.string.signin_skip else R.string.signin_back)) }
     }
     SignInMode.LinkConfirm -> {
      SectionTitle(stringResource(R.string.signin_link_google))
      PinInput(pin, onPinChange, label = stringResource(R.string.signin_pin_label))
      if (message != null) Text(message.asString(), color = colors.error)
      Button(
       enabled = !state.busy && pin.length in 4..8,
       modifier = Modifier.fillMaxWidth(),
       onClick = onSubmit
      ) { Text(stringResource(R.string.signin_enter)) }
      TextButton(onClick = onBack) { Text(stringResource(R.string.signin_back)) }
     }
    }
   }
  }
 }

 if (state.mode == SignInMode.PasscodeTip) {
  AlertDialog(
   onDismissRequest = {},
   title = { Text(stringResource(R.string.signin_passcode_tip_title)) },
   text = { Text(stringResource(R.string.signin_passcode_tip_message)) },
   confirmButton = {
    Button(onClick = onAcceptTip) { Text(stringResource(R.string.signin_setup_passcode)) }
   },
   dismissButton = {
    TextButton(onClick = onDismissTip) { Text(stringResource(R.string.signin_not_now)) }
   }
  )
 }
}

@Composable
internal fun PinInput(value: String, onChange: (String) -> Unit, label: String) {
 OutlinedTextField(
  value = value,
  onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) onChange(it) },
  label = { Text(label) },
  singleLine = true,
  modifier = Modifier.fillMaxWidth(),
  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
  visualTransformation = PasswordVisualTransformation()
 )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - choice")
@Composable
private fun SignInScreenChoicePreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.Choice, googleAvailable = true), showBiometrics = false, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - Google unavailable")
@Composable
private fun SignInScreenGoogleUnavailablePreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.Choice, googleAvailable = false), showBiometrics = false, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - passcode tip")
@Composable
private fun SignInScreenTipPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.PasscodeTip, googleAvailable = true), showBiometrics = false, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - enter PIN")
@Composable
private fun SignInScreenEnterPinPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, pin = "12", mode = SignInMode.Passcode), showBiometrics = true, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - set up PIN")
@Composable
private fun SignInScreenSetupPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, pin = "1234", confirmation = "12", mode = SignInMode.Passcode), showBiometrics = false, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Sign-In - error (dark)")
@Composable
private fun SignInScreenErrorPreview() {
 WalletIQTheme(dark = true, palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, message = UiText.Res(R.string.signin_error_incorrect_pin), mode = SignInMode.Passcode), showBiometrics = false, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - link Google")
@Composable
private fun SignInScreenLinkConfirmPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, pin = "12", mode = SignInMode.LinkConfirm, googleAvailable = true), showBiometrics = false, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - Google only, no PIN")
@Composable
private fun SignInScreenGoogleOnlyNoPinPreview() {
 WalletIQTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.Choice, googleAvailable = true, passcodeNeedsGoogle = true), showBiometrics = false, {}, {}, {}, {}, {}, {}, {}, {}, {})
 }
}
