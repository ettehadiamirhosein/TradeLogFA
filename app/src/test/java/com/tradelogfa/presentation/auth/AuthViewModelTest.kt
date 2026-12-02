package com.tradelogfa.presentation.auth

import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthProvider
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.repository.FakeAuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `session monitoring resolves signed out and unverified states`() = runTest(dispatcher) {
        val repository = configuredRepository(AuthSession.Resolving)
        val viewModel = AuthViewModel(repository)

        runCurrent()
        assertEquals(AuthSession.Resolving, viewModel.uiState.value.session)

        repository.emitSession(AuthSession.SignedOut)
        runCurrent()
        assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)

        val unverifiedUser = authUser(verified = false)
        repository.emitSession(AuthSession.SignedIn(unverifiedUser))
        runCurrent()
        assertEquals(AuthSession.SignedIn(unverifiedUser), viewModel.uiState.value.session)
    }

    @Test
    fun `registration validation rejects mismatched passwords without repository call`() =
        runTest(dispatcher) {
            val repository = configuredRepository(AuthSession.SignedOut)
            val viewModel = AuthViewModel(repository)
            runCurrent()

            viewModel.showRegister()
            viewModel.updateEmail("trader@example.com")
            viewModel.updatePassword("secret1")
            viewModel.updatePasswordConfirmation("secret2")
            viewModel.registerWithEmail()

            assertEquals(AuthUiError.PASSWORD_MISMATCH, viewModel.uiState.value.error)
            assertEquals(0, repository.emailSignUpAttempts)
        }

    @Test
    fun `successful registration clears passwords and requests verification`() =
        runTest(dispatcher) {
            val user = authUser(verified = false)
            val repository = configuredRepository(AuthSession.SignedOut).apply {
                nextUserResult = AuthResult.Success(user)
                nextUnitResult = AuthResult.Success(Unit)
            }
            val viewModel = AuthViewModel(repository)
            runCurrent()

            viewModel.showRegister()
            viewModel.updateEmail("trader@example.com")
            viewModel.updatePassword("secret1")
            viewModel.updatePasswordConfirmation("secret1")
            viewModel.registerWithEmail()
            runCurrent()

            assertEquals(1, repository.emailSignUpAttempts)
            assertEquals(1, repository.verificationEmailAttempts)
            assertEquals("", viewModel.uiState.value.passwordInput)
            assertEquals("", viewModel.uiState.value.passwordConfirmationInput)
            assertEquals(AuthUiNotice.VERIFICATION_EMAIL_SENT, viewModel.uiState.value.notice)
            assertEquals(AuthSession.SignedIn(user), viewModel.uiState.value.session)
        }

    @Test
    fun `password reset response stays neutral for unknown credentials`() = runTest(dispatcher) {
        val repository = configuredRepository(AuthSession.SignedOut).apply {
            nextUnitResult = AuthResult.Failure(AuthError.INVALID_CREDENTIALS)
        }
        val viewModel = AuthViewModel(repository)
        runCurrent()

        viewModel.showForgotPassword()
        viewModel.updateEmail("trader@example.com")
        viewModel.sendPasswordReset()
        runCurrent()

        assertEquals(1, repository.passwordResetAttempts)
        assertEquals(AuthUiNotice.PASSWORD_RESET_SENT, viewModel.uiState.value.notice)
        assertEquals(null, viewModel.uiState.value.error)
    }

    @Test
    fun `Google cancellation becomes a stable UI error and leaves loading state`() =
        runTest(dispatcher) {
            val repository = configuredRepository(AuthSession.SignedOut)
            val viewModel = AuthViewModel(repository)
            runCurrent()

            viewModel.signInWithGoogle {
                AuthResult.Failure(AuthError.CREDENTIAL_CANCELLED)
            }
            runCurrent()

            assertEquals(AuthUiError.CREDENTIAL_CANCELLED, viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    @Test
    fun `verification refresh publishes verified session without retaining password`() =
        runTest(dispatcher) {
            val unverifiedUser = authUser(verified = false)
            val verifiedUser = authUser(verified = true)
            val repository = configuredRepository(AuthSession.SignedIn(unverifiedUser)).apply {
                nextUserResult = AuthResult.Success(verifiedUser)
            }
            val viewModel = AuthViewModel(repository)
            runCurrent()
            viewModel.updatePassword("temporary-secret")

            viewModel.refreshVerificationStatus()
            runCurrent()

            assertEquals(AuthSession.SignedIn(verifiedUser), viewModel.uiState.value.session)
            assertTrue(viewModel.uiState.value.passwordInput.isEmpty())
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    @Test
    fun `logout immediately publishes signed out session and clears password`() =
        runTest(dispatcher) {
            val repository = configuredRepository(AuthSession.SignedIn(authUser())).apply {
                nextUnitResult = AuthResult.Success(Unit)
            }
            val viewModel = AuthViewModel(repository)
            runCurrent()
            viewModel.updatePassword("temporary-secret")

            viewModel.signOut()
            runCurrent()

            assertEquals(1, repository.signOutAttempts)
            assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)
            assertEquals("", viewModel.uiState.value.passwordInput)
        }
}

private fun configuredRepository(initialSession: AuthSession): FakeAuthRepository =
    FakeAuthRepository(initialSession).apply {
        nextUserResult = AuthResult.Success(authUser())
    }

private fun authUser(verified: Boolean = true): AuthUser = AuthUser(
    id = AuthUserId("auth-ui-user"),
    email = "trader@example.com",
    displayName = "Trader",
    isEmailVerified = verified,
    providers = setOf(AuthProvider.EMAIL_PASSWORD),
)
