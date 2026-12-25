package com.app.walletiq.feature.authentication

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.app.walletiq.R
import com.app.walletiq.core.ui.UiText
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

internal sealed interface GoogleSignInResult {
    data class Success(val uid: String, val displayName: String?) : GoogleSignInResult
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

/** Who is signed in with Google, for the Settings profile header. Never stored by the app. */
internal data class GoogleProfile(val name: String?, val email: String?, val photoUrl: String?)

internal interface GoogleAuthenticator {
    val available: Boolean
    suspend fun signIn(activity: Activity): GoogleSignInResult
    fun signOut()
    fun currentUid(): String?
    fun currentProfile(): GoogleProfile? = null
}

internal class FirebaseGoogleAuthenticator @Inject constructor(
    @ApplicationContext private val context: Context
) : GoogleAuthenticator {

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

            GoogleSignInResult.Success(user.uid, user.displayName)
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

    override fun signOut() {
        if (available) {
            auth.signOut()
        }
    }

    override fun currentUid(): String? {
        return if (available) auth.currentUser?.uid else null
    }

    override fun currentProfile(): GoogleProfile? {
        val user = (if (available) auth.currentUser else null) ?: return null
        return GoogleProfile(user.displayName, user.email, user.photoUrl?.toString())
    }
}
