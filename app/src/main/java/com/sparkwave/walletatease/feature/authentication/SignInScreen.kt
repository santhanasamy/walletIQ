package com.sparkwave.walletatease.feature.authentication

import com.sparkwave.walletatease.core.designsystem.BrandFont
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.data.PreferencesState
import com.sparkwave.walletatease.core.designsystem.AppGlyph
import com.sparkwave.walletatease.core.designsystem.AppIcon
import com.sparkwave.walletatease.core.designsystem.LightStatusBarIcons
import com.sparkwave.walletatease.core.designsystem.PanelCard
import com.sparkwave.walletatease.core.designsystem.SectionTitle
import com.sparkwave.walletatease.core.designsystem.WalletAtEaseTheme
import com.sparkwave.walletatease.core.designsystem.ExpensePalette
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.core.ui.asString
import com.sparkwave.walletatease.core.legal.LegalDocuments
import com.sparkwave.walletatease.feature.legal.LegalDocumentScreen
import com.sparkwave.walletatease.feature.legal.TermsAcceptanceScreen
import com.sparkwave.walletatease.feature.legal.TermsViewModel
import com.sparkwave.walletatease.feature.onboarding.OnboardingScreen
import com.sparkwave.walletatease.feature.onboarding.OnboardingViewModel
import com.sparkwave.walletatease.feature.accountlink.AccountLinkNoticeScreen
import com.sparkwave.walletatease.feature.accountlink.AccountNoticeViewModel
import com.sparkwave.walletatease.feature.accountlink.LocalLinkedAccount
import com.sparkwave.walletatease.feature.main.LedgerViewModel
import com.sparkwave.walletatease.feature.main.MainRoute
import com.sparkwave.walletatease.feature.transactioneditor.*

internal val LocalSignOut = staticCompositionLocalOf<(() -> Unit)?> { null }
internal val LocalProfile = staticCompositionLocalOf<GoogleProfile?> { null }
/** Settings → Switch account; null in previews. */
internal val LocalSwitchAccount = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Everything the sign-in screen can ask for. Defaults keep previews short. */
internal data class SignInActions(
 val onPinChange: (String) -> Unit = {},
 val onConfirmChange: (String) -> Unit = {},
 val onSubmit: () -> Unit = {},
 val onBiometrics: () -> Unit = {},
 val onPasscode: () -> Unit = {},
 val onGoogle: () -> Unit = {},
 val onBack: () -> Unit = {},
 val onAcceptTip: () -> Unit = {},
 val onDismissTip: () -> Unit = {},
 val onEmailChange: (String) -> Unit = {},
 val onPasswordChange: (String) -> Unit = {},
 val onPasswordConfirmChange: (String) -> Unit = {},
 val onEmailSubmit: () -> Unit = {},
 val onToggleSignUp: () -> Unit = {},
 val onForgotPassword: () -> Unit = {},
 val onSendVerification: () -> Unit = {},
 val onCheckVerification: () -> Unit = {},
 val onSwitchInstead: () -> Unit = {},
 val onAcknowledgeRebind: () -> Unit = {},
 val onRetryWipe: () -> Unit = {}
)

@Composable
internal fun SecureApp(activity: FragmentActivity, lock: SignInViewModel, ledger: LedgerViewModel,
                      editor: EditorViewModel, prefs: PreferencesState,
                      suggestion: String?, onSuggestionUsed: () -> Unit) {
 val state by lock.state.collectAsStateWithLifecycle()
 // Every picker result ends in saveRescue or rescueCancelled, so "Saving" never sticks.
 val rescueLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
  if (uri == null) lock.rescueCancelled() else lock.saveRescue(uri.toString())
 }
 if (state.unlocked) {
  // Account-link notice state. Re-read on every unlock, while Terms or onboarding may still be up:
  // a rebind, switch or sign-out changes the bound account and the session.
  val notice: AccountNoticeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
  // Refresh synchronously during the first composition so the first frame already has the
  // current binding (LaunchedEffect would run after it). Returns true: remember must not return Unit.
  remember { notice.refresh(); true }
  val noticeState by notice.state.collectAsStateWithLifecycle()
  // One-time legal acceptance. It sits after unlock and never changes the SignInViewModel state.
  val terms: TermsViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
  // Re-read on every unlock: an erase or account switch clears the accepted version.
  LaunchedEffect(Unit) { terms.refresh() }
  val needsAcceptance by terms.needsAcceptance.collectAsStateWithLifecycle()
  if (needsAcceptance) {
   var legalDoc by rememberSaveable { mutableStateOf<String?>(null) }
   val doc = legalDoc
   if (doc != null) {
    BackHandler { legalDoc = null }
    val privacy = doc == LegalDocuments.PRIVACY_URL
    LegalDocumentScreen(
     title = stringResource(if (privacy) R.string.legal_privacy_title else R.string.legal_terms_title),
     url = doc,
     onBack = { legalDoc = null }
    )
   } else {
    TermsAcceptanceScreen(
     onOpenPrivacy = { legalDoc = LegalDocuments.PRIVACY_URL },
     onOpenTerms = { legalDoc = LegalDocuments.TERMS_URL },
     onAccept = terms::accept,
     onSignOut = lock::signOut
    )
   }
   return
  }
  // One-time onboarding after the Terms gate. Skip and Start both open Home.
  val onboarding: OnboardingViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
  val needsOnboarding by onboarding.needsOnboarding.collectAsStateWithLifecycle()
  if (needsOnboarding) {
   OnboardingScreen(style = onboarding.style, onFinish = {
    onboarding.complete()
    ledger.navigate(0)
   })
   return
  }
  val account = noticeState.label?.asString()
  // One-time account-link notice after onboarding (once per bound account, toggle ACCOUNT_LINK_NOTICE).
  if (noticeState.linkNoticeDue && account != null) {
   val settingsVm: com.sparkwave.walletatease.feature.settings.SettingsViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
   AccountLinkNoticeScreen(
    account = account,
    kind = noticeState.kind,
    syncEnabled = noticeState.syncEnabled,
    signedIn = noticeState.signedIn,
    onGotIt = notice::acknowledgeLinkNotice,
    // Same enable path as Settings (merge question, errors); MainRoute shows its outcome.
    onTurnOnSync = {
     settingsVm.toggleSync(true)
     notice.acknowledgeLinkNotice()
    }
   )
   return
  }
  val profile = remember(state.unlocked) { lock.profile() }
  CompositionLocalProvider(
   LocalSignOut provides lock::signOut,
   LocalProfile provides profile,
   LocalSwitchAccount provides lock::beginSwitch,
   LocalLinkedAccount provides account
  ) {
   MainRoute(ledger, editor, prefs, suggestion, onSuggestionUsed)
  }
  return
 }
 // Locked: the next unlock always lands on Home, not the tab or Settings page open at sign-out.
 LaunchedEffect(Unit) { ledger.navigate(0) }
 val switch = state.switch
 if (state.mode == SignInMode.SwitchAccount && switch != null) {
  SwitchAccountScreen(
   state = switch,
   message = state.message,
   actions = SwitchAccountActions(
    onSaveBackup = { rescueLauncher.launch(lock.startRescue()) },
    onVerifyPin = lock::verifySwitchPin,
    onConfirmChange = lock::setSwitchConfirm,
    onErase = lock::confirmErase,
    onContinue = lock::continueSwitch,
    onCancel = lock::cancelSwitch
   )
  )
  return
 }
 val biometricsReady = state.configured && prefs.biometrics
 SignInScreen(
  state = state,
  showBiometrics = biometricsReady,
  actions = SignInActions(
   onPinChange = lock::enter,
   onConfirmChange = lock::confirm,
   onSubmit = { lock.checkPin() },
   onBiometrics = {
    if (!biometricsReady) {
     lock.error(UiText.Res(R.string.signin_error_biometric_unavailable))
    } else {
     val prompt = BiometricPrompt(
      activity, ContextCompat.getMainExecutor(activity),
      object : BiometricPrompt.AuthenticationCallback() {
       override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { lock.unlock() }
       override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
        when (errorCode) {
         // "Use PIN" goes to the passcode form; a plain cancel needs no message.
         BiometricPrompt.ERROR_NEGATIVE_BUTTON -> lock.showPasscode(activity)
         BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED -> Unit
         else -> lock.error(UiText.Raw(errString.toString()))
        }
       }
      }
     )
     prompt.authenticate(
      BiometricPrompt.PromptInfo.Builder()
       .setTitle(activity.getString(R.string.app_name))
       .setSubtitle(activity.getString(R.string.signin_biometric_subtitle))
       .setNegativeButtonText(activity.getString(R.string.signin_biometric_negative))
       .build()
     )
    }
   },
   onPasscode = { lock.showPasscode(activity) },
   onGoogle = { lock.signInWithGoogle(activity) },
   onBack = lock::back,
   onAcceptTip = lock::acceptPasscodeTip,
   onDismissTip = lock::dismissPasscodeTip,
   onEmailChange = lock::setEmail,
   onPasswordChange = lock::setPassword,
   onPasswordConfirmChange = lock::setPasswordConfirm,
   onEmailSubmit = lock::submitEmail,
   onToggleSignUp = lock::toggleSignUp,
   onForgotPassword = lock::resetPassword,
   onSendVerification = lock::sendVerification,
   onCheckVerification = lock::checkVerification,
   onSwitchInstead = lock::switchInsteadOfVerify,
   onAcknowledgeRebind = lock::acknowledgeRebind,
   onRetryWipe = lock::retryPendingWipe
  )
 )
}

@Composable
internal fun SignInScreen(
 state: SignInState,
 showBiometrics: Boolean,
 actions: SignInActions
) {
 val configured = state.configured
 val pin = state.pin
 val confirm = state.confirmation
 val message = state.message
 val colors = MaterialTheme.colorScheme

 BackHandler(
  enabled = state.mode == SignInMode.Passcode || state.mode == SignInMode.LinkConfirm || state.mode == SignInMode.VerifyEmail
 ) { actions.onBack() }
 BackHandler(enabled = state.mode == SignInMode.Choice && state.signUp && !state.emailBusy) { actions.onToggleSignUp() }

 LightStatusBarIcons()

 Column(
  Modifier
   .fillMaxSize()
   .background(colors.surface)
   .verticalScroll(rememberScrollState())
   .imePadding()
 ) {
  Hero()
  // The sheet rides up over the hero's bottom edge.
  Surface(
   shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
   color = colors.surface,
   modifier = Modifier
    .fillMaxWidth()
    .offset(y = (-SheetOverlap))
  ) {
   Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    Column(
     Modifier
      .widthIn(max = 420.dp)
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 8.dp),
     verticalArrangement = Arrangement.spacedBy(16.dp),
     horizontalAlignment = Alignment.CenterHorizontally
    ) {
     when (state.mode) {
      SignInMode.Choice, SignInMode.PasscodeTip, SignInMode.Rebound -> {
       EmailCard(state, actions)
       QuickSignInOptions(state, showBiometrics, actions)
      }
      SignInMode.Passcode -> PasscodeCard(state, configured, pin, confirm, message, showBiometrics, actions)
      SignInMode.LinkConfirm -> LinkConfirmCard(state, pin, message, actions)
      SignInMode.VerifyEmail -> VerifyEmailCard(state, actions)
      // No sign-in options: the interrupted erase must finish first.
      SignInMode.WipePending -> WipePendingCard(state, actions)
      // SecureApp draws SwitchAccountScreen for this mode.
      SignInMode.SwitchAccount -> Unit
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
    Button(onClick = actions.onAcceptTip) { Text(stringResource(R.string.signin_setup_passcode)) }
   },
   dismissButton = {
    TextButton(onClick = actions.onDismissTip) { Text(stringResource(R.string.signin_not_now)) }
   }
  )
 }

 if (state.mode == SignInMode.Rebound) {
  AlertDialog(
   onDismissRequest = {},
   title = { Text(stringResource(R.string.signin_rebind_title)) },
   text = { Text(stringResource(R.string.signin_rebind_message)) },
   confirmButton = {
    Button(onClick = actions.onAcknowledgeRebind) { Text(stringResource(R.string.common_continue)) }
   }
  )
 }
}

private val SheetOverlap = 28.dp

/** Brand panel: decorative rings, logo + name, and the illustration. */
@Composable
private fun Hero() {
 val colors = MaterialTheme.colorScheme
 val ring = colors.onPrimary.copy(alpha = 0.07f)
 Box(
  Modifier
   .fillMaxWidth()
   .background(colors.primary)
   .drawBehind {
    drawCircle(ring, radius = size.width * 0.42f, center = Offset(size.width * 0.02f, size.height * 0.05f))
    drawCircle(ring, radius = size.width * 0.30f, center = Offset(size.width * 1.02f, size.height * 0.78f))
    drawCircle(ring, radius = size.width * 0.12f, center = Offset(size.width * 0.86f, size.height * 0.12f), style = Stroke(10.dp.toPx()))
   }
   .statusBarsPadding()
   .padding(top = 16.dp, bottom = SheetOverlap + 12.dp)
 ) {
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
   Row(verticalAlignment = Alignment.CenterVertically) {
    // The mark's slot and clasp are cut out, so the hero colour shows through them.
    Image(painterResource(R.drawable.ic_wallet_mark), contentDescription = null, modifier = Modifier.size(60.dp))
    Spacer(Modifier.width(4.dp))
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontFamily = BrandFont, fontWeight = FontWeight.SemiBold, color = colors.onPrimary)
   }
   Spacer(Modifier.height(12.dp))
   FinanceIllustration(Modifier.widthIn(max = 360.dp).fillMaxWidth().height(170.dp).padding(horizontal = 24.dp))
  }
 }
}

/**
 * Wallet@Ease's own flat illustration: a phone with a spending chart, a card, a coin stack,
 * a budget pie and a trend card. Drawn on a 320 x 170 design grid and scaled to fit.
 */
@Composable
private fun FinanceIllustration(modifier: Modifier = Modifier) {
 val colors = MaterialTheme.colorScheme
 val light = colors.onPrimary
 val panel = colors.primaryContainer
 val ink = colors.primary
 val gold = Color(0xFFF6B93B)
 val goldEdge = Color(0xFFD9962A)
 val coral = Color(0xFFF2836B)
 Canvas(modifier) {
  val s = minOf(size.width / 320f, size.height / 170f)
  val ox = (size.width - 320f * s) / 2f
  val oy = (size.height - 170f * s) / 2f
  fun o(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)
  fun sz(w: Float, h: Float) = Size(w * s, h * s)
  fun r(v: Float) = CornerRadius(v * s, v * s)

  // Ground shadow and soft backdrop.
  drawOval(light.copy(alpha = 0.10f), o(40f, 150f), sz(240f, 16f))
  drawCircle(light.copy(alpha = 0.08f), 74f * s, o(160f, 86f))

  // Bank card, tilted behind the phone.
  rotate(-12f, pivot = o(92f, 92f)) {
   drawRoundRect(coral, o(42f, 66f), sz(100f, 62f), r(10f))
   drawRect(Color.Black.copy(alpha = 0.18f), o(42f, 80f), sz(100f, 11f))
   drawRoundRect(gold, o(54f, 98f), sz(18f, 13f), r(3f))
   drawRoundRect(light.copy(alpha = 0.8f), o(80f, 112f), sz(48f, 5f), r(2.5f))
  }

  // Phone.
  drawRoundRect(light, o(122f, 12f), sz(76f, 140f), r(14f))
  drawRoundRect(panel, o(129f, 24f), sz(62f, 114f), r(8f))
  drawRoundRect(light, o(150f, 16f), sz(20f, 4f), r(2f))
  // Balance line and bars on the phone screen.
  drawRoundRect(ink.copy(alpha = 0.55f), o(136f, 32f), sz(30f, 6f), r(3f))
  drawRoundRect(ink, o(136f, 42f), sz(44f, 9f), r(4.5f))
  listOf(26f, 44f, 34f, 58f).forEachIndexed { i, h ->
   drawRoundRect(if (i == 3) gold else ink.copy(alpha = 0.75f), o(138f + i * 13f, 128f - h), sz(8f, h), r(3f))
  }

  // Coin stack in front of the phone.
  for (i in 0 until 4) {
   val y = 140f - i * 8f
   drawOval(goldEdge, o(96f, y), sz(40f, 13f))
   drawOval(gold, o(96f, y - 3f), sz(40f, 13f))
  }
  drawOval(goldEdge, o(108f, 113f), sz(16f, 5f), style = Stroke(1.6f * s))

  // Budget pie, top right.
  drawCircle(light, 30f * s, o(252f, 46f))
  drawArc(gold, -90f, 120f, true, o(226f, 20f), sz(52f, 52f))
  drawArc(coral, 30f, 70f, true, o(226f, 20f), sz(52f, 52f))
  drawCircle(panel, 11f * s, o(252f, 46f))

  // Trend card, bottom right.
  drawRoundRect(light, o(222f, 94f), sz(80f, 48f), r(10f))
  val trend = listOf(o(232f, 130f), o(248f, 118f), o(262f, 124f), o(278f, 106f), o(292f, 110f))
  drawPath(Path().apply { moveTo(trend[0].x, trend[0].y); trend.drop(1).forEach { lineTo(it.x, it.y) } }, ink, style = Stroke(3f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
  drawCircle(gold, 4f * s, trend.last())

  // Sparkles.
  drawCircle(gold, 3.5f * s, o(40f, 30f))
  drawCircle(light.copy(alpha = 0.7f), 2.5f * s, o(212f, 84f))
  drawCircle(light.copy(alpha = 0.7f), 3f * s, o(28f, 112f))
 }
}

@Composable
private fun PasscodeCard(
 state: SignInState,
 configured: Boolean,
 pin: String,
 confirm: String,
 message: UiText?,
 showBiometrics: Boolean,
 actions: SignInActions
) {
 val colors = MaterialTheme.colorScheme
 Column(
  Modifier.fillMaxWidth(),
  verticalArrangement = Arrangement.spacedBy(16.dp),
  horizontalAlignment = Alignment.CenterHorizontally
 ) {
  Text(
   stringResource(if (configured) R.string.signin_enter_pin else R.string.signin_setup_pin),
   style = MaterialTheme.typography.headlineSmall,
   fontWeight = FontWeight.SemiBold
  )
  PinInput(pin, actions.onPinChange, label = stringResource(R.string.signin_pin_label))
  if (!configured) PinInput(confirm, actions.onConfirmChange, label = stringResource(R.string.signin_confirm_pin))
  if (message != null) Text(message.asString(), color = colors.error)
  Button(
   enabled = !state.busy && pin.length in 4..8,
   modifier = Modifier.fillMaxWidth().height(50.dp),
   shape = RoundedCornerShape(25.dp),
   onClick = actions.onSubmit
  ) { Text(stringResource(if (configured) R.string.signin_enter else R.string.signin_create_pin)) }
  if (showBiometrics) {
   OutlinedButton(
    modifier = Modifier.fillMaxWidth().height(50.dp),
    shape = RoundedCornerShape(25.dp),
    onClick = actions.onBiometrics
   ) {
    AppIcon(AppGlyph.Fingerprint, Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(stringResource(R.string.signin_biometrics))
   }
  } else if (!configured) {
   Text(stringResource(R.string.signin_pin_warning), style = MaterialTheme.typography.bodySmall)
  }
  TextButton(onClick = actions.onBack) { Text(stringResource(if (state.canSkipSetup) R.string.signin_skip else R.string.signin_back)) }
 }
}

@Composable
private fun LinkConfirmCard(
 state: SignInState,
 pin: String,
 message: UiText?,
 actions: SignInActions
) {
 val colors = MaterialTheme.colorScheme
 Column(
  Modifier.fillMaxWidth(),
  verticalArrangement = Arrangement.spacedBy(16.dp),
  horizontalAlignment = Alignment.CenterHorizontally
 ) {
  Text(
   stringResource(R.string.signin_link_google),
   style = MaterialTheme.typography.headlineSmall,
   fontWeight = FontWeight.SemiBold
  )
  PinInput(pin, actions.onPinChange, label = stringResource(R.string.signin_pin_label))
  if (message != null) Text(message.asString(), color = colors.error)
  Button(
   enabled = !state.busy && pin.length in 4..8,
   modifier = Modifier.fillMaxWidth().height(50.dp),
   shape = RoundedCornerShape(25.dp),
   onClick = actions.onSubmit
  ) { Text(stringResource(R.string.signin_enter)) }
  TextButton(onClick = actions.onBack) { Text(stringResource(R.string.signin_back)) }
 }
}

/** The signed-in email owns this device's data but isn't verified yet. */
@Composable
private fun VerifyEmailCard(state: SignInState, actions: SignInActions) {
 val colors = MaterialTheme.colorScheme
 Column(
  Modifier.fillMaxWidth(),
  verticalArrangement = Arrangement.spacedBy(16.dp),
  horizontalAlignment = Alignment.CenterHorizontally
 ) {
  Text(
   stringResource(R.string.signin_rebind_verify_title),
   style = MaterialTheme.typography.headlineSmall,
   fontWeight = FontWeight.SemiBold
  )
  Text(stringResource(R.string.signin_rebind_verify_message), style = MaterialTheme.typography.bodyMedium)
  state.verifyHint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) }
  state.message?.let { Text(it.asString(), color = colors.error, style = MaterialTheme.typography.bodyMedium) }
  state.notice?.let { Text(it.asString(), color = colors.primary, style = MaterialTheme.typography.bodyMedium) }
  Button(
   enabled = !state.busy,
   modifier = Modifier.fillMaxWidth().height(50.dp),
   shape = RoundedCornerShape(25.dp),
   onClick = actions.onSendVerification
  ) { Text(stringResource(R.string.signin_rebind_send)) }
  OutlinedButton(
   enabled = !state.busy,
   modifier = Modifier.fillMaxWidth().height(50.dp),
   shape = RoundedCornerShape(25.dp),
   onClick = actions.onCheckVerification
  ) { Text(stringResource(R.string.signin_rebind_check)) }
  TextButton(enabled = !state.busy, onClick = actions.onSwitchInstead) {
   Text(stringResource(R.string.signin_rebind_use_other), color = colors.error)
  }
  TextButton(onClick = actions.onBack) { Text(stringResource(R.string.signin_back)) }
 }
}

/** An account switch was interrupted mid-erase. Only a retry is offered until the erase finishes. */
@Composable
private fun WipePendingCard(state: SignInState, actions: SignInActions) {
 val colors = MaterialTheme.colorScheme
 Column(
  Modifier.fillMaxWidth(),
  verticalArrangement = Arrangement.spacedBy(16.dp),
  horizontalAlignment = Alignment.CenterHorizontally
 ) {
  Text(
   stringResource(R.string.signin_wipe_pending_title),
   style = MaterialTheme.typography.headlineSmall,
   fontWeight = FontWeight.SemiBold
  )
  if (state.busy) {
   CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
  } else {
   state.message?.let { Text(it.asString(), color = colors.error, style = MaterialTheme.typography.bodyMedium) }
   Button(
    modifier = Modifier.fillMaxWidth().height(50.dp),
    shape = RoundedCornerShape(25.dp),
    onClick = actions.onRetryWipe
   ) { Text(stringResource(R.string.signin_wipe_retry)) }
  }
 }
}

@Composable
private fun EmailCard(state: SignInState, actions: SignInActions) {
 val colors = MaterialTheme.colorScheme
 val focus = LocalFocusManager.current
 val busy = state.emailBusy || state.googleBusy || state.busy
 Column(
  Modifier.fillMaxWidth(),
  verticalArrangement = Arrangement.spacedBy(16.dp),
  horizontalAlignment = Alignment.CenterHorizontally
 ) {
  Text(
   stringResource(if (state.signUp) R.string.signin_create_account_title else R.string.signin_welcome_back),
   style = MaterialTheme.typography.headlineSmall,
   fontWeight = FontWeight.SemiBold
  )
  TextField(
   value = state.email,
   onValueChange = actions.onEmailChange,
   label = { Text(stringResource(R.string.signin_email_label)) },
   leadingIcon = { AppIcon(AppGlyph.Person, Modifier.size(20.dp)) },
   singleLine = true,
   enabled = !state.emailBusy,
   modifier = Modifier.fillMaxWidth(),
   shape = PillShape,
   colors = pillFieldColors(),
   keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
  )
  PasswordField(
   value = state.password,
   onChange = actions.onPasswordChange,
   label = stringResource(R.string.signin_password_label),
   enabled = !state.emailBusy,
   supporting = if (state.signUp) stringResource(R.string.signin_password_hint, MIN_PASSWORD_LENGTH) else null,
   imeAction = if (state.signUp) ImeAction.Next else ImeAction.Done,
   onDone = { focus.clearFocus(); actions.onEmailSubmit() }
  )
  if (state.signUp) {
   PasswordField(
    value = state.passwordConfirm,
    onChange = actions.onPasswordConfirmChange,
    label = stringResource(R.string.signin_password_confirm_label),
    enabled = !state.emailBusy,
    imeAction = ImeAction.Done,
    onDone = { focus.clearFocus(); actions.onEmailSubmit() }
   )
  } else {
   Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    TextButton(enabled = !busy, onClick = actions.onForgotPassword) {
     Text(stringResource(R.string.signin_forgot_password))
    }
   }
  }
  state.message?.let { Text(it.asString(), color = colors.error, style = MaterialTheme.typography.bodyMedium) }
  state.notice?.let { Text(it.asString(), color = colors.primary, style = MaterialTheme.typography.bodyMedium) }
  Button(
   modifier = Modifier
    .fillMaxWidth()
    .height(50.dp),
   enabled = !busy,
   shape = RoundedCornerShape(25.dp),
   onClick = { focus.clearFocus(); actions.onEmailSubmit() }
  ) {
   if (state.emailBusy) {
    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.onPrimary)
   } else {
    Text(stringResource(if (state.signUp) R.string.signin_email_create else R.string.signin_email_submit))
   }
  }
  Row(
   Modifier.fillMaxWidth(),
   horizontalArrangement = Arrangement.Center,
   verticalAlignment = Alignment.CenterVertically
  ) {
   Text(
    stringResource(if (state.signUp) R.string.signin_have_account else R.string.signin_new_here),
    style = MaterialTheme.typography.bodyMedium,
    color = colors.onSurfaceVariant
   )
   TextButton(enabled = !busy, onClick = actions.onToggleSignUp) {
    Text(
     stringResource(if (state.signUp) R.string.signin_switch_to_signin else R.string.signin_switch_to_signup),
     fontWeight = FontWeight.SemiBold
    )
   }
  }
 }
}

@Composable
private fun PasswordField(
 value: String,
 onChange: (String) -> Unit,
 label: String,
 enabled: Boolean,
 imeAction: ImeAction,
 onDone: () -> Unit,
 supporting: String? = null
) {
 var visible by rememberSaveable { mutableStateOf(false) }
 TextField(
  value = value,
  onValueChange = onChange,
  label = { Text(label) },
  leadingIcon = { AppIcon(AppGlyph.Lock, Modifier.size(20.dp)) },
  trailingIcon = {
   IconButton(onClick = { visible = !visible }) {
    AppIcon(
     AppGlyph.Eye,
     Modifier.size(20.dp).alpha(if (visible) 1f else 0.5f),
     description = stringResource(if (visible) R.string.signin_password_hide else R.string.signin_password_show)
    )
   }
  },
  supportingText = supporting?.let { { Text(it) } },
  singleLine = true,
  enabled = enabled,
  modifier = Modifier.fillMaxWidth(),
  shape = PillShape,
  colors = pillFieldColors(),
  visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
  keyboardActions = KeyboardActions(onDone = { onDone() })
 )
}

/** Passcode | Google | Biometric, side by side under an "or continue with" divider. */
@Composable
private fun QuickSignInOptions(state: SignInState, showBiometrics: Boolean, actions: SignInActions) {
 val colors = MaterialTheme.colorScheme
 val busy = state.emailBusy || state.googleBusy || state.busy
 Column(
  Modifier.fillMaxWidth(),
  verticalArrangement = Arrangement.spacedBy(16.dp),
  horizontalAlignment = Alignment.CenterHorizontally
 ) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   HorizontalDivider(Modifier.weight(1f), color = colors.outlineVariant)
   Text(
    stringResource(R.string.signin_or_continue),
    Modifier.padding(horizontal = 12.dp),
    style = MaterialTheme.typography.labelLarge,
    color = colors.onSurfaceVariant
   )
   HorizontalDivider(Modifier.weight(1f), color = colors.outlineVariant)
  }
  Row(
   Modifier.fillMaxWidth(),
   horizontalArrangement = Arrangement.SpaceEvenly,
   verticalAlignment = Alignment.Top
  ) {
   QuickOption(
    label = stringResource(R.string.signin_option_passcode),
    enabled = !busy,
    onClick = actions.onPasscode
   ) { AppIcon(AppGlyph.Lock, Modifier.size(26.dp)) }
   QuickOption(
    label = stringResource(R.string.signin_option_google),
    enabled = state.googleAvailable && !busy,
    onClick = actions.onGoogle
   ) {
    if (state.googleBusy) {
     CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    } else {
     Icon(
      painter = painterResource(R.drawable.ic_google_g),
      contentDescription = null,
      modifier = Modifier.size(26.dp),
      tint = Color.Unspecified
     )
    }
   }
   // Stays tappable when not set up, so the user hears how to turn it on.
   QuickOption(
    label = stringResource(R.string.signin_option_biometric),
    enabled = !busy,
    dimmed = !showBiometrics,
    onClick = actions.onBiometrics
   ) { AppIcon(AppGlyph.Fingerprint, Modifier.size(26.dp)) }
  }
  val hint = when {
   state.passcodeNeedsGoogle -> stringResource(if (state.linkedWithEmail) R.string.signin_error_email_first else R.string.signin_error_google_first)
   !state.googleAvailable -> stringResource(R.string.signin_error_not_configured)
   else -> null
  }
  if (hint != null) {
   Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
  }
 }
}

@Composable
private fun QuickOption(
 label: String,
 enabled: Boolean,
 onClick: () -> Unit,
 dimmed: Boolean = false,
 icon: @Composable () -> Unit
) {
 val colors = MaterialTheme.colorScheme
 // The icon and its label are one tap target, announced as a single button.
 Column(
  Modifier
   .width(88.dp)
   .clip(RoundedCornerShape(16.dp))
   .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
   .padding(vertical = 4.dp)
   .alpha(if (!enabled || dimmed) 0.45f else 1f),
  horizontalAlignment = Alignment.CenterHorizontally,
  verticalArrangement = Arrangement.spacedBy(8.dp)
 ) {
  Surface(
   shape = CircleShape,
   color = colors.surface,
   contentColor = colors.primary,
   border = BorderStroke(1.dp, colors.outlineVariant),
   shadowElevation = 3.dp,
   modifier = Modifier.size(64.dp)
  ) {
   Box(contentAlignment = Alignment.Center) { icon() }
  }
  Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
 }
}

private val PillShape = RoundedCornerShape(28.dp)

/** Soft filled pill with no underline; the label colour shows focus. */
@Composable
private fun pillFieldColors() = TextFieldDefaults.colors(
 focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
 unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
 disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
 errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
 focusedIndicatorColor = Color.Transparent,
 unfocusedIndicatorColor = Color.Transparent,
 disabledIndicatorColor = Color.Transparent,
 errorIndicatorColor = Color.Transparent
)

@Composable
internal fun PinInput(value: String, onChange: (String) -> Unit, label: String) {
 TextField(
  value = value,
  onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) onChange(it) },
  label = { Text(label) },
  leadingIcon = { AppIcon(AppGlyph.Lock, Modifier.size(20.dp)) },
  singleLine = true,
  modifier = Modifier.fillMaxWidth(),
  shape = PillShape,
  colors = pillFieldColors(),
  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
  visualTransformation = PasswordVisualTransformation()
 )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - email sign in")
@Composable
private fun SignInScreenChoicePreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, mode = SignInMode.Choice, googleAvailable = true, emailAvailable = true, email = "sam@example.com"), showBiometrics = true, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 900, name = "Sign-In - create account")
@Composable
private fun SignInScreenSignUpPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.Choice, googleAvailable = true, emailAvailable = true, signUp = true, message = UiText.Res(R.string.signin_error_password_mismatch)), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Sign-In - email (dark)")
@Composable
private fun SignInScreenChoiceDarkPreview() {
 WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, mode = SignInMode.Choice, googleAvailable = true, emailAvailable = true, notice = UiText.Res(R.string.signin_notice_reset_sent)), showBiometrics = true, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - Google unavailable")
@Composable
private fun SignInScreenGoogleUnavailablePreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.Choice, googleAvailable = false), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - passcode tip")
@Composable
private fun SignInScreenTipPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.PasscodeTip, googleAvailable = true), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - enter PIN")
@Composable
private fun SignInScreenEnterPinPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, pin = "12", mode = SignInMode.Passcode), showBiometrics = true, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - set up PIN")
@Composable
private fun SignInScreenSetupPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, pin = "1234", confirmation = "12", mode = SignInMode.Passcode), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Sign-In - error (dark)")
@Composable
private fun SignInScreenErrorPreview() {
 WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, message = UiText.Res(R.string.signin_error_incorrect_pin), mode = SignInMode.Passcode), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - link Google")
@Composable
private fun SignInScreenLinkConfirmPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, pin = "12", mode = SignInMode.LinkConfirm, googleAvailable = true), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - Google only, no PIN")
@Composable
private fun SignInScreenGoogleOnlyNoPinPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = false, mode = SignInMode.Choice, googleAvailable = true, passcodeNeedsGoogle = true), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - verify email")
@Composable
private fun SignInScreenVerifyEmailPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, mode = SignInMode.VerifyEmail, googleAvailable = true, emailAvailable = true, verifyHint = "sa•••@example.com", notice = UiText.Res(R.string.signin_rebind_sent, listOf("sa•••@example.com"))), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - account re-created")
@Composable
private fun SignInScreenReboundPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, mode = SignInMode.Rebound, googleAvailable = true, emailAvailable = true), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, name = "Sign-In - finishing account switch")
@Composable
private fun SignInScreenWipePendingPreview() {
 WalletAtEaseTheme(palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, mode = SignInMode.WipePending, busy = true), showBiometrics = false, SignInActions())
 }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Sign-In - account switch erase failed (dark)")
@Composable
private fun SignInScreenWipeFailedPreview() {
 WalletAtEaseTheme(dark = true, palette = ExpensePalette.Emerald) {
  SignInScreen(SignInState(configured = true, mode = SignInMode.WipePending, message = UiText.Res(R.string.signin_switch_error_erase)), showBiometrics = false, SignInActions())
 }
}
