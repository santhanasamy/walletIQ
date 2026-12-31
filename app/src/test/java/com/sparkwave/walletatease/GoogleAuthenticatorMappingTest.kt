package com.sparkwave.walletatease

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.authentication.GoogleSignInResult
import com.sparkwave.walletatease.feature.authentication.mapSignInFailure
import com.google.firebase.FirebaseNetworkException
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class GoogleAuthenticatorMappingTest {

    @Test
    fun mapSignInFailureTable() {
        // GetCredentialCancellationException -> Cancelled
        val cancelled = mapSignInFailure(GetCredentialCancellationException("user cancelled"))
        assertEquals(GoogleSignInResult.Cancelled, cancelled)

        // NoCredentialException -> NoCredential
        val noCredential = mapSignInFailure(NoCredentialException("no account"))
        assertEquals(GoogleSignInResult.NoCredential, noCredential)

        // FirebaseNetworkException -> Network (use mock to avoid TextUtils)
        val network1 = mapSignInFailure(mockk<FirebaseNetworkException>(relaxed = true))
        assertEquals(GoogleSignInResult.Network, network1)

        // IOException -> Network
        val network2 = mapSignInFailure(IOException("network error"))
        assertEquals(GoogleSignInResult.Network, network2)

        // GetCredentialInterruptedException -> Error with specific message
        val interrupted = mapSignInFailure(GetCredentialInterruptedException("interrupted"))
        assertTrue(interrupted is GoogleSignInResult.Error)
        assertEquals(UiText.Res(R.string.signin_error_interrupted), (interrupted as GoogleSignInResult.Error).message)

        // Any other exception -> Error with generic message
        val generic = mapSignInFailure(RuntimeException("unknown"))
        assertTrue(generic is GoogleSignInResult.Error)
        assertEquals(UiText.Res(R.string.signin_error_generic), (generic as GoogleSignInResult.Error).message)
    }

    @Test(expected = CancellationException::class)
    fun mapSignInFailureRethrowsCancellation() {
        mapSignInFailure(CancellationException("cancelled"))
    }
}
