package com.sparkwave.walletatease

import com.sparkwave.walletatease.R
import com.sparkwave.walletatease.core.ui.UiText
import com.sparkwave.walletatease.feature.authentication.GoogleSignInResult
import com.sparkwave.walletatease.feature.authentication.mapEmailFailure
import com.sparkwave.walletatease.feature.authentication.weakPasswordMessage
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class EmailFailureMappingTest {

    @Test
    fun weakPasswordReturnsWeakPasswordError() {
        val exception = mockk<FirebaseAuthWeakPasswordException>(relaxed = true)
        val result = mapEmailFailure(exception)
        assertTrue(result is GoogleSignInResult.Error)
        assertEquals(weakPasswordMessage(), (result as GoogleSignInResult.Error).message)
    }

    @Test
    fun userCollisionReturnsEmailInUseError() {
        val exception = mockk<FirebaseAuthUserCollisionException>(relaxed = true)
        val result = mapEmailFailure(exception)
        assertTrue(result is GoogleSignInResult.Error)
        assertEquals(UiText.Res(R.string.signin_error_email_in_use), (result as GoogleSignInResult.Error).message)
    }

    @Test
    fun invalidCredentialsReturnsWrongCredentialsError() {
        val exception = mockk<FirebaseAuthInvalidCredentialsException>(relaxed = true)
        val result = mapEmailFailure(exception)
        assertTrue(result is GoogleSignInResult.Error)
        assertEquals(UiText.Res(R.string.signin_error_wrong_credentials), (result as GoogleSignInResult.Error).message)
    }

    @Test
    fun invalidUserReturnsWrongCredentialsError() {
        val exception = mockk<FirebaseAuthInvalidUserException>(relaxed = true)
        val result = mapEmailFailure(exception)
        assertTrue(result is GoogleSignInResult.Error)
        assertEquals(UiText.Res(R.string.signin_error_wrong_credentials), (result as GoogleSignInResult.Error).message)
    }

    @Test
    fun tooManyRequestsReturnsTooManyAttemptsError() {
        val exception = mockk<FirebaseTooManyRequestsException>(relaxed = true)
        val result = mapEmailFailure(exception)
        assertTrue(result is GoogleSignInResult.Error)
        assertEquals(UiText.Res(R.string.signin_error_too_many_attempts), (result as GoogleSignInResult.Error).message)
    }

    @Test
    fun networkExceptionReturnsNetwork() {
        val exception = mockk<FirebaseNetworkException>(relaxed = true)
        val result = mapEmailFailure(exception)
        assertEquals(GoogleSignInResult.Network, result)
    }

    @Test
    fun ioExceptionReturnsNetwork() {
        val exception = IOException("Network error")
        val result = mapEmailFailure(exception)
        assertEquals(GoogleSignInResult.Network, result)
    }

    @Test
    fun genericExceptionReturnsGenericError() {
        val exception = RuntimeException("Something went wrong")
        val result = mapEmailFailure(exception)
        assertTrue(result is GoogleSignInResult.Error)
        assertEquals(UiText.Res(R.string.signin_error_email_generic), (result as GoogleSignInResult.Error).message)
    }

    @Test(expected = CancellationException::class)
    fun cancellationExceptionRethrown() {
        val exception = CancellationException("Cancelled")
        mapEmailFailure(exception)
    }

    @Test
    fun weakPasswordWinsOverInvalidCredentials() {
        // This tests the priority: weak password should be checked before invalid credentials
        // In the actual implementation, FirebaseAuthWeakPasswordException is a subclass of
        // FirebaseAuthInvalidCredentialsException, so we test that the more specific error wins
        val exception = mockk<FirebaseAuthWeakPasswordException>(relaxed = true)
        val result = mapEmailFailure(exception)
        assertTrue(result is GoogleSignInResult.Error)
        assertEquals(weakPasswordMessage(), (result as GoogleSignInResult.Error).message)
    }
}
