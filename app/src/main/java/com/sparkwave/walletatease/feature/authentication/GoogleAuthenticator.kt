package com.sparkwave.walletatease.feature.authentication

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.ui.UiText
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

internal sealed interface GoogleSignInResult {
    data class Success(
        val uid: String,
        val displayName: String?,
        val email: String? = null,
        val emailVerified: Boolean = false
    ) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data object NoCredential : GoogleSignInResult
    data object Network : GoogleSignInResult
    data class Error(val message: UiText) : GoogleSignInResult
}

private const val TAG = "GoogleAuth"

/** Maps a sign-in failure to a result. Rethrows coroutine cancellation. */
internal fun mapSignInFailure(e: Throwable): GoogleSignInResult = when (e) {
    is CancellationException -> throw e
    is GetCredentialCancellationException -> GoogleSignInResult.Cancelled
    is NoCredentialException -> GoogleSignInResult.NoCredential
    is FirebaseNetworkException, is IOException -> GoogleSignInResult.Network
    is GetCredentialInterruptedException -> GoogleSignInResult.Error(UiText.Res(R.string.signin_error_interrupted))
    else -> GoogleSignInResult.Error(UiText.Res(R.string.signin_error_generic))
}

/**
 * Maps an email/password failure to a result. Wrong email and wrong password share one message,
 * so the screen never reveals which emails have accounts. Rethrows coroutine cancellation.
 */
internal fun mapEmailFailure(e: Throwable): GoogleSignInResult = when (e) {
    is CancellationException -> throw e
    is FirebaseAuthWeakPasswordException -> GoogleSignInResult.Error(weakPasswordMessage())
    is FirebaseAuthUserCollisionException -> GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_in_use))
    is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException ->
        GoogleSignInResult.Error(UiText.Res(R.string.signin_error_wrong_credentials))
    is FirebaseTooManyRequestsException -> GoogleSignInResult.Error(UiText.Res(R.string.signin_error_too_many_attempts))
    is FirebaseNetworkException, is IOException -> GoogleSignInResult.Network
    else -> GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_generic))
}

/** Who is signed in with Google, for the Settings profile header. Never stored by the app. */
internal data class GoogleProfile(val name: String?, val email: String?, val photoUrl: String?)

internal interface GoogleAuthenticator {
    val available: Boolean
    suspend fun signIn(activity: Activity): GoogleSignInResult
    fun signOut()
    fun currentUid(): String?
    fun currentProfile(): GoogleProfile? = null

    /** Current user's email (null if not signed in). */
    val currentEmail: String? get() = currentProfile()?.email

    /** Whether the current user's email is verified. */
    val isEmailVerified: Boolean get() = false

    /** Flow of auth state changes (emits current uid or null on sign-in/out). */
    fun authStateFlow(): kotlinx.coroutines.flow.Flow<String?> = kotlinx.coroutines.flow.flowOf(null)

    /** Email/password needs Firebase but not the Google web client id. */
    val emailAvailable: Boolean get() = available

    /** Signs in with email and password, or creates the account when [create] is true. */
    suspend fun signInWithEmail(email: String, password: String, create: Boolean): GoogleSignInResult =
        GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_unavailable))

    /** Sends a password reset email. Returns null when it was sent, otherwise the error to show. */
    suspend fun sendPasswordReset(email: String): UiText? = UiText.Res(R.string.signin_error_email_unavailable)

    /** Sends an email verification. Returns null when sent, otherwise the error to show. */
    suspend fun sendEmailVerification(): UiText? = UiText.Res(R.string.signin_error_email_unavailable)

    /** Reloads the current user and returns a fresh Success result. */
    suspend fun reloadUser(): GoogleSignInResult = GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_unavailable))
}

internal class FirebaseGoogleAuthenticator @Inject constructor(
    @ApplicationContext private val context: Context
) : GoogleAuthenticator {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val webClientId: String? by lazy {
        @Suppress("DiscouragedApi")
        val resourceId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resourceId == 0) null else context.getString(resourceId)
    }

    override val available: Boolean
        get() = FirebaseApp.getApps(context).isNotEmpty() && webClientId != null

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    override suspend fun signIn(activity: Activity): GoogleSignInResult {
        val clientId = webClientId
        if (!available || clientId == null) {
            return GoogleSignInResult.Error(UiText.Res(R.string.signin_error_not_configured))
        }

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(clientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val credentialManager = CredentialManager.create(activity)
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val error = IllegalStateException("Unexpected credential type")
                if (available) {
                    FirebaseCrashlytics.getInstance().recordException(error)
                }
                throw error
            }

            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val authCredential = GoogleAuthProvider.getCredential(idToken, null)
            val user = auth.signInWithCredential(authCredential).await().user
            if (user == null) {
                val error = IllegalStateException("Firebase returned no user")
                if (available) {
                    FirebaseCrashlytics.getInstance().recordException(error)
                }
                throw error
            }

            GoogleSignInResult.Success(user.uid, user.displayName, user.email, emailVerified = true)
        } catch (e: Throwable) {
            if (e !is CancellationException) {
                Log.w(TAG, "Google sign-in failed: ${e.javaClass.simpleName}: ${e.message}")
                if (available) {
                    FirebaseCrashlytics.getInstance().recordException(e)
                }
            }
            mapSignInFailure(e)
        }
    }

    /** Firebase itself is set up. Sessions (email or Google) only need this. */
    private val firebaseReady: Boolean
        get() = FirebaseApp.getApps(context).isNotEmpty()

    override val emailAvailable: Boolean
        get() = firebaseReady

    override suspend fun signInWithEmail(email: String, password: String, create: Boolean): GoogleSignInResult {
        if (!emailAvailable) return GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_unavailable))
        return try {
            val result = if (create) auth.createUserWithEmailAndPassword(email, password).await()
            else auth.signInWithEmailAndPassword(email, password).await()
            val user = result.user ?: throw IllegalStateException("Firebase returned no user")

            // When creating a new account, send verification email (best-effort)
            if (create) {
                runCatching { user.sendEmailVerification().await() }
            }

            GoogleSignInResult.Success(user.uid, user.displayName, user.email, user.isEmailVerified)
        } catch (e: Throwable) {
            if (e !is CancellationException) {
                Log.w(TAG, "Email sign-in failed: ${e.javaClass.simpleName}")
                // Expected user-side failures are not crashes.
                if (e !is FirebaseAuthInvalidCredentialsException && e !is FirebaseAuthInvalidUserException &&
                    e !is FirebaseAuthUserCollisionException && e !is FirebaseNetworkException &&
                    e !is FirebaseTooManyRequestsException && e !is IOException) {
                    FirebaseCrashlytics.getInstance().recordException(e)
                }
            }
            mapEmailFailure(e)
        }
    }

    override suspend fun sendPasswordReset(email: String): UiText? {
        if (!emailAvailable) return UiText.Res(R.string.signin_error_email_unavailable)
        return try {
            auth.sendPasswordResetEmail(email).await()
            null
        } catch (e: Throwable) {
            when (e) {
                is CancellationException -> throw e
                // Unknown emails get the same "sent" answer, so the screen never confirms an account exists.
                is FirebaseAuthInvalidUserException -> null
                is FirebaseNetworkException, is IOException -> UiText.Res(R.string.signin_error_no_internet)
                else -> UiText.Res(R.string.signin_error_email_generic)
            }
        }
    }

    override fun signOut() {
        if (firebaseReady) {
            auth.signOut()
            // Clear Credential Manager state so the next Google sign-in shows the account picker
            appScope.launch {
                try {
                    val credentialManager = CredentialManager.create(context)
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                }
            }
        }
    }

    override fun currentUid(): String? {
        return if (firebaseReady) auth.currentUser?.uid else null
    }

    override fun currentProfile(): GoogleProfile? {
        val user = (if (firebaseReady) auth.currentUser else null) ?: return null
        return GoogleProfile(user.displayName, user.email, user.photoUrl?.toString())
    }

    override fun authStateFlow(): kotlinx.coroutines.flow.Flow<String?> = kotlinx.coroutines.flow.callbackFlow {
        if (!firebaseReady) {
            send(null)
            close()
            return@callbackFlow
        }

        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser?.uid)
        }

        auth.addAuthStateListener(listener)

        // Send current state immediately
        send(auth.currentUser?.uid)

        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    override val currentEmail: String?
        get() = if (firebaseReady) auth.currentUser?.email else null

    override val isEmailVerified: Boolean
        get() = if (firebaseReady) auth.currentUser?.isEmailVerified == true else false

    override suspend fun sendEmailVerification(): UiText? {
        if (!emailAvailable) return UiText.Res(R.string.signin_error_email_unavailable)
        return try {
            val user = auth.currentUser ?: return UiText.Res(R.string.signin_error_email_generic)
            user.sendEmailVerification().await()
            null
        } catch (e: Throwable) {
            when (e) {
                is CancellationException -> throw e
                is FirebaseNetworkException, is IOException -> UiText.Res(R.string.signin_error_no_internet)
                else -> UiText.Res(R.string.signin_error_email_generic)
            }
        }
    }

    override suspend fun reloadUser(): GoogleSignInResult {
        if (!emailAvailable) return GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_unavailable))
        return try {
            val user = auth.currentUser ?: return GoogleSignInResult.Error(UiText.Res(R.string.signin_error_email_generic))
            user.reload().await()
            // The rules read email_verified from the ID token, which keeps the old claim until refreshed.
            if (user.isEmailVerified) user.getIdToken(true).await()
            GoogleSignInResult.Success(user.uid, user.displayName, user.email, user.isEmailVerified)
        } catch (e: Throwable) {
            if (e !is CancellationException) {
                Log.w(TAG, "User reload failed: ${e.javaClass.simpleName}")
            }
            mapEmailFailure(e)
        }
    }
}
