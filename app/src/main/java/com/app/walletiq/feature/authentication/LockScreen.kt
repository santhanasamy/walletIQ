package com.app.walletiq.feature.authentication

import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.walletiq.*
import com.app.walletiq.core.data.PreferencesState
import com.app.walletiq.feature.authentication.LockViewModel
import com.app.walletiq.feature.home.*
import com.app.walletiq.feature.transactioneditor.*

@Composable
internal fun SecureApp(activity: FragmentActivity, lock: LockViewModel, ledger: LedgerViewModel,
                      editor: EditorViewModel, prefs: PreferencesState,
                      suggestion: String?, onSuggestionUsed: () -> Unit) {
 val state by lock.state.collectAsStateWithLifecycle()
 if (state.unlocked) {
  LedgerRoute(ledger, editor, prefs, suggestion, onSuggestionUsed)
  return
 }
 val configured = state.configured
 val pin = state.pin
 val confirm = state.confirmation
 val message = state.message
 val colors = MaterialTheme.colorScheme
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
   LedgerPanel {
    SectionTitle(if (configured) "Enter your PIN" else "Set up app PIN")
    PinInput(pin, lock::enter, label = "PIN (4â€“8 digits)")
    if (!configured) PinInput(confirm, lock::confirm, label = "Confirm PIN")
    if (message.isNotEmpty()) Text(message, color = colors.error)
    Button(
     enabled = !state.busy && pin.length in 4..8,
     modifier = Modifier.fillMaxWidth(),
      onClick = { lock.checkPin() }
    ) { Text(if (configured) "Enter" else "Create PIN") }
    if (configured && prefs.biometrics) {
     OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
      val prompt = BiometricPrompt(
       activity, ContextCompat.getMainExecutor(activity),
       object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { lock.unlock() }
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { lock.error(errString.toString()) }
       }
      )
      prompt.authenticate(
       BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.app_name))
        .setSubtitle("Use device biometrics")
        .setNegativeButtonText("Use PIN")
        .build()
      )
     }) { Text("Biometrics") }
    } else if (!configured) {
     Text("Your PIN stays on this device. Keep it safe; there is no PIN recovery.", style = MaterialTheme.typography.bodySmall)
    }
   }
  }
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
