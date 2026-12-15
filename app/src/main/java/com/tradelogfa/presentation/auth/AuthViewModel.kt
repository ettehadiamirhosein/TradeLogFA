package com.tradelogfa.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tradelogfa.domain.model.AuthError
import com.tradelogfa.domain.model.AuthRegistrationStatus
import com.tradelogfa.domain.model.AuthResult
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUser
import com.tradelogfa.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AuthUiState())

    val uiState: StateFlow<AuthUiState> = mutableState.asStateFlow()

    init {
        authRepository.session
            .onEach(::applySession)
            .launchIn(viewModelScope)
    }

    fun updateEmail(value: String) {
        mutableState.update { it.copy(emailInput = value, error = null, notice = null) }
    }

    fun updatePassword(value: String) {
        mutableState.update { it.copy(passwordInput = value, error = null, notice = null) }
    }

    fun updatePasswordConfirmation(value: String) {
        mutableState.update {
            it.copy(passwordConfirmationInput = value, error = null, notice = null)
        }
    }

    fun updateRecoveryCode(value: String) {
        val code = value.mapNotNull(Char::digitToIntOrNull).take(MAX_RECOVERY_CODE_LENGTH).joinToString("")
        mutableState.update { it.copy(recoveryCodeInput = code, error = null, notice = null) }
    }

    fun showLogin() {
        switchPage(AuthPage.LOGIN)
    }

    fun showRegister() {
        switchPage(AuthPage.REGISTER)
    }

    fun showForgotPassword() {
        switchPage(AuthPage.FORGOT_PASSWORD)
    }

    fun signInWithEmail() {
        val state = mutableState.value
        val email = state.emailInput.trim()
        when {
            !email.isPlausibleEmail() -> showLocalError(AuthUiError.INVALID_EMAIL)
            state.passwordInput.isBlank() -> showLocalError(AuthUiError.INVALID_CREDENTIALS)
            else -> runUserOperation {
                authRepository.signInWithEmail(email, state.passwordInput)
            }
        }
    }

    fun registerWithEmail() {
        val state = mutableState.value
        val email = state.emailInput.trim()
        when {
            !email.isPlausibleEmail() -> showLocalError(AuthUiError.INVALID_EMAIL)
            state.passwordInput.length < MIN_PASSWORD_LENGTH ->
                showLocalError(AuthUiError.WEAK_PASSWORD)

            state.passwordInput != state.passwordConfirmationInput ->
                showLocalError(AuthUiError.PASSWORD_MISMATCH)

            else -> runRegistration(email, state.passwordInput)
        }
    }

    fun signInWithGoogle(operation: suspend () -> AuthResult<AuthUser>) {
        runUserOperation(operation)
    }

    fun sendPasswordReset() {
        val email = mutableState.value.emailInput.trim()
        if (!email.isPlausibleEmail()) {
            showLocalError(AuthUiError.INVALID_EMAIL)
            return
        }
        if (!beginOperation()) return
        viewModelScope.launch {
            try {
                when (val result = authRepository.sendPasswordResetEmail(email)) {
                    is AuthResult.Success -> showResetPassword()
                    is AuthResult.Failure -> {
                        if (result.error == AuthError.INVALID_CREDENTIALS || result.error == AuthError.NO_CURRENT_USER) {
                            showResetPassword()
                        } else {
                            showProviderError(result.error)
                        }
                    }
                }
            } finally {
                finishOperation()
            }
        }
    }

    fun resetPassword() {
        val state = mutableState.value
        if (state.page != AuthPage.RESET_PASSWORD || state.session != AuthSession.SignedOut) return
        val email = state.emailInput.trim()
        val error = when {
            !email.isPlausibleEmail() -> AuthUiError.INVALID_EMAIL
            state.recoveryCodeInput.length !in MIN_RECOVERY_CODE_LENGTH..MAX_RECOVERY_CODE_LENGTH ->
                AuthUiError.INVALID_RECOVERY_CODE
            state.passwordInput.length < MIN_PASSWORD_LENGTH -> AuthUiError.WEAK_PASSWORD
            state.passwordInput != state.passwordConfirmationInput -> AuthUiError.PASSWORD_MISMATCH
            else -> null
        }
        if (error != null) {
            showLocalError(error)
            return
        }
        if (!beginOperation()) return
        viewModelScope.launch {
            try {
                when (val result = authRepository.completePasswordRecovery(email, state.recoveryCodeInput, state.passwordInput)) {
                    is AuthResult.Success -> mutableState.update {
                        it.copy(
                            page = AuthPage.LOGIN,
                            passwordInput = "",
                            passwordConfirmationInput = "",
                            recoveryCodeInput = "",
                            notice = AuthUiNotice.PASSWORD_UPDATED,
                        )
                    }

                    is AuthResult.Failure -> showProviderError(result.error)
                }
            } finally {
                finishOperation()
            }
        }
    }

    fun sendEmailVerification() {
        val state = mutableState.value
        val email = ((state.session as? AuthSession.SignedIn)?.user?.email ?: state.emailInput).trim()
        if (!email.isPlausibleEmail()) {
            showLocalError(AuthUiError.INVALID_EMAIL)
            return
        }
        if (!beginOperation()) return
        viewModelScope.launch {
            try {
                when (val result = authRepository.sendEmailVerification(email)) {
                    is AuthResult.Success -> showNotice(AuthUiNotice.VERIFICATION_EMAIL_SENT)
                    is AuthResult.Failure -> showProviderError(result.error)
                }
            } finally {
                finishOperation()
            }
        }
    }

    fun refreshVerificationStatus() {
        if (!beginOperation()) return
        viewModelScope.launch {
            try {
                when (val result = authRepository.refreshCurrentUser()) {
                    is AuthResult.Success -> {
                        clearSensitiveInputs()
                        if (!result.value.isEmailVerified) {
                            showNotice(AuthUiNotice.VERIFICATION_STATUS_REFRESHED)
                        }
                    }

                    is AuthResult.Failure -> showProviderError(result.error)
                }
            } finally {
                finishOperation()
            }
        }
    }

    fun signOut() {
        if (!beginOperation()) return
        viewModelScope.launch {
            try {
                when (val result = authRepository.signOut()) {
                    is AuthResult.Success -> clearSensitiveInputs()
                    is AuthResult.Failure -> showProviderError(result.error)
                }
            } finally {
                finishOperation()
            }
        }
    }

    private fun runRegistration(email: String, password: String) {
        if (!beginOperation()) return
        viewModelScope.launch {
            try {
                when (val registration = authRepository.signUpWithEmail(email, password)) {
                    is AuthResult.Failure -> showProviderError(registration.error)
                    is AuthResult.Success -> {
                        clearSensitiveInputs()
                        if (registration.value == AuthRegistrationStatus.CONFIRMATION_REQUIRED) {
                            mutableState.update {
                                it.copy(page = AuthPage.LOGIN, notice = AuthUiNotice.VERIFICATION_EMAIL_SENT)
                            }
                        }
                    }
                }
            } finally {
                finishOperation()
            }
        }
    }

    private fun runUserOperation(operation: suspend () -> AuthResult<AuthUser>) {
        if (!beginOperation()) return
        viewModelScope.launch {
            try {
                when (val result = operation()) {
                    is AuthResult.Success -> clearSensitiveInputs()
                    is AuthResult.Failure -> showProviderError(result.error)
                }
            } catch (error: CancellationException) {
                throw error
            } finally {
                finishOperation()
            }
        }
    }

    private fun applySession(session: AuthSession) {
        mutableState.update { current ->
            when (session) {
                AuthSession.Resolving -> current.copy(session = session)
                AuthSession.SignedOut -> current.copy(
                    session = session,
                    page = if (current.session is AuthSession.SignedIn) {
                        AuthPage.LOGIN
                    } else {
                        current.page
                    },
                    passwordInput = "",
                    passwordConfirmationInput = "",
                    recoveryCodeInput = "",
                )

                is AuthSession.SignedIn -> current.copy(
                    session = session,
                    emailInput = session.user.email ?: current.emailInput,
                    passwordInput = "",
                    passwordConfirmationInput = "",
                    recoveryCodeInput = "",
                    error = null,
                )
            }
        }
    }

    private fun switchPage(page: AuthPage) {
        if (mutableState.value.isSubmitting) return
        mutableState.update {
            it.copy(
                page = page,
                passwordInput = "",
                passwordConfirmationInput = "",
                recoveryCodeInput = "",
                error = null,
                notice = null,
            )
        }
    }

    private fun beginOperation(): Boolean {
        if (mutableState.value.isSubmitting) return false
        mutableState.update { it.copy(isSubmitting = true, error = null, notice = null) }
        return true
    }

    private fun finishOperation() {
        mutableState.update { it.copy(isSubmitting = false) }
    }

    private fun clearSensitiveInputs() {
        mutableState.update {
            it.copy(passwordInput = "", passwordConfirmationInput = "", recoveryCodeInput = "")
        }
    }

    private fun showResetPassword() {
        mutableState.update {
            it.copy(
                page = AuthPage.RESET_PASSWORD,
                passwordInput = "",
                passwordConfirmationInput = "",
                recoveryCodeInput = "",
                notice = AuthUiNotice.PASSWORD_RESET_SENT,
            )
        }
    }

    private fun showLocalError(error: AuthUiError) {
        mutableState.update { it.copy(error = error, notice = null) }
    }

    private fun showProviderError(error: AuthError) {
        showLocalError(error.toUiError())
    }

    private fun showNotice(notice: AuthUiNotice) {
        mutableState.update { it.copy(notice = notice, error = null) }
    }
}

class AuthViewModelFactory(
    private val authRepository: AuthRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(AuthViewModel::class.java)) {
            "Unsupported ViewModel class: ${modelClass.name}"
        }
        return AuthViewModel(authRepository) as T
    }
}

private fun String.isPlausibleEmail(): Boolean {
    val atIndex = indexOf('@')
    return atIndex > 0 && atIndex < lastIndex && indexOf(' ', startIndex = 0) == -1
}

private const val MIN_PASSWORD_LENGTH = 6
private const val MIN_RECOVERY_CODE_LENGTH = 6
private const val MAX_RECOVERY_CODE_LENGTH = 10
