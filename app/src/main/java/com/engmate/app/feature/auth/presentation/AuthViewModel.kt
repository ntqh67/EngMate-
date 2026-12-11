package com.engmate.app.feature.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.engmate.app.feature.auth.domain.AuthFailure
import com.engmate.app.feature.auth.domain.AuthInput
import com.engmate.app.feature.auth.domain.AuthService
import com.engmate.app.feature.auth.domain.AuthValidator
import com.engmate.app.feature.auth.domain.UserSession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthPage { SIGN_IN, REGISTER, RESET }
data class AuthState(
    val page: AuthPage = AuthPage.SIGN_IN, val name: String = "", val email: String = "", val password: String = "", val confirm: String = "",
    val busy: Boolean = false, val message: String? = null, val error: Boolean = false,
    /** Problems shown under each field (UC02 exception 3a); [message] carries the service's answer. */
    val fieldErrors: Map<AuthInput, String> = emptyMap(),
)

@HiltViewModel
class AuthViewModel @Inject constructor(private val auth: AuthService, val session: UserSession) : ViewModel() {
    private val mutable = MutableStateFlow(AuthState())
    val state = mutable.asStateFlow()

    /** Editing a field clears the messages, so stale errors never sit next to new input. */
    fun update(block: (AuthState) -> AuthState) {
        if (!mutable.value.busy) mutable.update { block(it).copy(message = null, error = false, fieldErrors = emptyMap()) }
    }
    fun page(page: AuthPage) = update { it.copy(page = page, password = "", confirm = "") }

    fun submit() {
        val s = mutable.value
        if (s.busy) return
        val email = s.email.trim()
        val isDemoEntry = session.isDemo && s.page == AuthPage.SIGN_IN
        val problems = when {
            isDemoEntry -> emptyMap()
            s.page == AuthPage.SIGN_IN -> AuthValidator.signIn(email, s.password)
            s.page == AuthPage.REGISTER -> AuthValidator.register(s.name, email, s.password, s.confirm)
            else -> AuthValidator.reset(email)
        }
        if (problems.isNotEmpty()) { mutable.update { it.copy(fieldErrors = problems, message = null, error = true) }; return }
        run {
            when (s.page) {
                AuthPage.SIGN_IN -> auth.signIn(email, s.password)
                AuthPage.REGISTER -> auth.register(s.name.trim(), email, s.password)
                AuthPage.RESET -> auth.resetPassword(email)
            }
            mutable.update { it.copy(page = AuthPage.SIGN_IN, password = "", confirm = "", message = when (s.page) {
                AuthPage.REGISTER -> "Đã tạo tài khoản. Hãy kiểm tra email và xác minh trước khi đăng nhập."
                AuthPage.RESET -> "Nếu email hợp lệ, hãy kiểm tra hộp thư để đặt lại mật khẩu."
                else -> null
            }) }
        }
    }

    /** UC02 alternative flow 2a: [idToken] comes from Credential Manager in the screen. */
    fun signInWithGoogle(idToken: String) = run { auth.signInWithGoogle(idToken) }

    /** Shows a failure that happened before the ViewModel got a token, e.g. the account picker was closed. */
    fun showFailure(message: String) = mutable.update { it.copy(busy = false, message = message, error = true) }

    fun setBusy(busy: Boolean) = mutable.update { it.copy(busy = busy, message = null, error = false, fieldErrors = emptyMap()) }

    private fun run(action: suspend () -> Unit) {
        mutable.update { it.copy(busy = true, message = null, error = false, fieldErrors = emptyMap()) }
        viewModelScope.launch {
            try {
                action()
                mutable.update { it.copy(busy = false) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                val message = (e as? AuthFailure)?.message ?: e.message?.takeIf { e is IllegalStateException } ?: AuthFailure.UNKNOWN
                mutable.update { it.copy(busy = false, message = message, error = true) }
            }
        }
    }

    fun signOut() { auth.signOut(); mutable.value = AuthState() }
}
